package dev.droidoller.core

import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.DatagramChannel
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class ServerState { STOPPED, STARTING, RUNNING, ERROR }

data class ServerStats(
    val state: ServerState = ServerState.STOPPED,
    val port: Int = Dsu.DEFAULT_PORT,
    val rate: Int = 125,
    val clients: Int = 0,
    val actualHz: Double = 0.0,
    val transmitted: Long = 0,
    val received: Long = 0,
    val invalid: Long = 0,
    val failures: Long = 0,
    val limited: Long = 0,
    val lastClientNanos: Long = 0,
    val error: String? = null,
    val skippedTicks: Long = 0,
    val longestSendGapNanos: Long = 0,
    val rumbleCommands: Long = 0,
    val nonzeroRumbleCommands: Long = 0,
    val lastNonzeroRumbleLevel: Int = 0,
)

/** Renewals extend a bounded lease for the client's source endpoint. */
internal class Subscriptions(private val ttlNanos: Long, private val capacity: Int = 16) {
    class Client(var renewed: Long, val id: Int) {
        private var motors: RumbleMotors? = null

        fun rumble(motor: Int, intensity: Int, now: Long) {
            val state = motors ?: RumbleMotors().also { motors = it }
            state.set(motor, intensity, now)
        }

        fun rumbleLevel(now: Long) = motors?.level(now) ?: 0
    }

    val entries = LinkedHashMap<InetSocketAddress, Client>()

    fun expire(now: Long) {
        entries.values.removeIf { now - it.renewed >= ttlNanos }
    }

    fun renew(endpoint: InetSocketAddress, now: Long, id: Int = 0): Boolean {
        val existing = entries[endpoint]
        if (existing?.id == id) {
            existing.renewed = now
            return true
        }
        if (existing == null && entries.size >= capacity) return false
        entries[endpoint] = Client(now, id)
        return true
    }
}

internal class RumbleMotors {
    private val intensity = IntArray(Dsu.MOTORS)
    private val seen = LongArray(Dsu.MOTORS)

    fun set(motor: Int, value: Int, now: Long) {
        intensity[motor] = value
        seen[motor] = now
    }

    fun level(now: Long): Int {
        var strongest = 0
        for (motor in intensity.indices) {
            if (now - seen[motor] < TimeUnit.MILLISECONDS.toNanos(1_250)) {
                strongest = maxOf(strongest, intensity[motor])
            }
        }
        return strongest
    }
}

internal fun nextDeadline(previous: Long, now: Long, period: Long): Long =
    previous + ((now - previous) / period + 1) * period

/** Each session has one UDP worker, selector, codec and reusable buffer pair. */
class DsuServer(
    private val identity: Identity,
    private val input: () -> PadState,
    private val battery: () -> Int = { 0 },
    private val leaseNanos: Long = TimeUnit.SECONDS.toNanos(5),
    private val handoff: InputHandoff? = null,
) : Closeable {
    private class Session(val port: Int, val rate: Int) {
        @Volatile var selector: Selector? = null
        @Volatile var rumble = 0
        val rumbleInput = RumbleInput()
        val sendInput = AtomicBoolean()
    }

    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Droidoller UDP").apply { isDaemon = true }
    }
    // Owned by the worker. A renewed subscription or socket must not replay old sequence numbers.
    private var packetNumber = 0
    @Volatile private var requested: Session? = null
    @Volatile var stats = ServerStats()
        private set
    @Volatile var rumbleEnabled = false
    val rumbleLevel get() = if (rumbleEnabled && stats.state == ServerState.RUNNING) requested?.rumble ?: 0 else 0
    fun takeRumblePeak() = requested?.rumbleInput?.takePeak() ?: 0

    /** Wake the UDP worker for a digital edge while keeping the regular tick schedule. */
    fun requestInputSend() {
        val session = requested ?: return
        if (!session.sendInput.getAndSet(true)) session.selector?.wakeup()
    }

    @Synchronized
    fun start(port: Int = Dsu.DEFAULT_PORT, rate: Int = 125) {
        require(port in 1..65535 && rate in Dsu.RATES)
        val old = requested
        val session = Session(port, rate)
        requested = session
        stats = ServerStats(ServerState.STARTING, port, rate)
        old?.selector?.wakeup()
        worker.execute { if (requested === session) run(session) }
    }

    @Synchronized
    fun stop() {
        val old = requested
        requested = null
        old?.selector?.wakeup()
        stats = stats.copy(state = ServerState.STOPPED, clients = 0, actualHz = 0.0, error = null)
    }

    override fun close() {
        stop()
        worker.shutdown()
    }

    @Synchronized
    private fun report(session: Session, current: ServerStats) {
        if (requested === session) stats = current
    }

    private fun run(session: Session) {
        try {
            Selector.open().use { selector ->
                session.selector = selector
                DatagramChannel.open().use { socket ->
                    socket.configureBlocking(false)
                    socket.bind(InetSocketAddress(session.port))
                    val key = socket.register(selector, SelectionKey.OP_READ)
                    pump(session, socket, selector, key)
                }
            }
        } catch (error: IOException) {
            report(session, ServerStats(ServerState.ERROR, session.port, session.rate, error = error.message))
        } catch (error: SecurityException) {
            report(session, ServerStats(ServerState.ERROR, session.port, session.rate, error = error.message))
        } finally {
            session.selector = null
        }
    }

    private fun pump(session: Session, socket: DatagramChannel, selector: Selector, key: SelectionKey) {
        val clients = Subscriptions(leaseNanos)
        val codec = DsuCodec(identity)
        val incoming = ByteBuffer.allocate(Dsu.MAX_REQUEST + 1)
        val period = 1_000_000_000L / session.rate
        var nextTick = System.nanoTime()
        var rateSince = nextTick
        var nextReport = nextTick
        var requestWindow = nextTick + 1_000_000_000L
        var processed = 0
        var transmitted = 0L
        var received = 0L
        var invalid = 0L
        var failures = 0L
        var limited = 0L
        var lastClient = 0L
        var ticks = 0
        var actualHz = 0.0
        var skippedTicks = 0L
        var lastSend = 0L
        var longestSendGap = 0L
        var rumbleCommands = 0L

        fun send(buffer: ByteBuffer, destination: InetSocketAddress): Boolean {
            return try {
                if (socket.send(buffer, destination) > 0) {
                    transmitted++
                    true
                } else {
                    failures++
                    false
                }
            } catch (_: IOException) {
                failures++
                false
            }
        }

        fun broadcast(state: PadState): Boolean {
            var any = false
            val packet = codec.pad(state, battery(), packetNumber++)
            for (endpoint in clients.entries.keys) {
                packet.position(0)
                if (send(packet, endpoint)) {
                    if (!any && state.touchEventMillis >= 0) handoff?.sent(state)
                    any = true
                }
            }
            return any
        }

        fun updateRumble(now: Long) {
            var level = 0
            if (rumbleEnabled) {
                for (client in clients.entries.values) level = maxOf(level, client.rumbleLevel(now))
            }
            if (level != session.rumble) session.rumble = level
        }

        while (requested === session) {
            val now = System.nanoTime()
            if (now >= requestWindow) {
                requestWindow = now + 1_000_000_000L
                processed = 0
                key.interestOps(SelectionKey.OP_READ)
            }
            clients.expire(now)
            updateRumble(now)
            if (clients.entries.isEmpty()) lastSend = 0L
            val sendInput = session.sendInput.getAndSet(false)
            val regularTick = now >= nextTick
            if (regularTick) {
                val deadline = nextDeadline(nextTick, now, period)
                if (clients.entries.isNotEmpty()) {
                    skippedTicks += (deadline - nextTick) / period - 1
                }
                nextTick = deadline
            }
            if ((regularTick || sendInput) && clients.entries.isNotEmpty() && broadcast(input())) {
                val sent = System.nanoTime()
                if (lastSend != 0L) longestSendGap = maxOf(longestSendGap, sent - lastSend)
                lastSend = sent
                ticks++
            }
            if (now - rateSince >= 1_000_000_000L) {
                actualHz = ticks * 1_000_000_000.0 / (now - rateSince)
                rateSince = now
                ticks = 0
            }
            if (now >= nextReport) {
                report(session, ServerStats(ServerState.RUNNING, session.port, session.rate, clients.entries.size,
                    if (clients.entries.isEmpty()) 0.0 else actualHz, transmitted, received, invalid, failures,
                    limited, lastClient, skippedTicks = skippedTicks, longestSendGapNanos = longestSendGap,
                    rumbleCommands = rumbleCommands, nonzeroRumbleCommands = session.rumbleInput.nonzeroReports,
                    lastNonzeroRumbleLevel = session.rumbleInput.lastNonzeroLevel))
                nextReport = now + 250_000_000L
            }

            val deadline = minOf(nextReport, requestWindow, if (clients.entries.isEmpty()) nextReport else nextTick)
            val remaining = deadline - System.nanoTime()
            if (remaining <= 0) selector.selectNow()
            else selector.select((remaining + 999_999L) / 1_000_000L)
            selector.selectedKeys().clear()
            for (index in 0 until 24) {
                if (requested !== session || processed >= 256) break
                incoming.clear()
                val endpoint = try {
                    socket.receive(incoming) as? InetSocketAddress ?: break
                } catch (_: java.net.PortUnreachableException) {
                    break
                }
                received++
                processed++
                if (processed == 256) {
                    limited++
                    key.interestOps(0)
                }
                incoming.flip()
                when (val request = codec.read(incoming)) {
                    null -> invalid++
                    is Request.Version -> send(codec.version(), endpoint)
                    is Request.Ports -> for (slot in 0..3) {
                        if (request.slots and (1 shl slot) != 0) send(codec.info(slot, battery()), endpoint)
                    }
                    is Request.Subscribe -> if (request.matches) {
                        val seen = System.nanoTime()
                        if (clients.entries.isEmpty()) nextTick = seen
                        if (clients.renew(endpoint, seen, request.clientId)) {
                            lastClient = seen
                        } else limited++
                    }
                    is Request.Motors -> if (request.matches) {
                        send(codec.motors(battery(), rumbleEnabled), endpoint)
                    }
                    is Request.Rumble -> if (request.matches && rumbleEnabled) {
                        val client = clients.entries[endpoint]
                        if (client?.id == request.clientId) {
                            client.rumble(request.motor, request.intensity, System.nanoTime())
                            session.rumbleInput.record(request.intensity)
                            rumbleCommands++
                        }
                    }
                }
            }
        }
        if (clients.entries.isNotEmpty()) {
            broadcast(PadState(motion = MotionSample(micros = input().motion.micros)))
        }
    }
}
