package dev.droidoller

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RequiresApi
import dev.droidoller.core.PadState
import dev.droidoller.core.RumbleInput
import dev.droidoller.core.RumblePlayback
import dev.droidoller.core.SwitchHid

internal enum class BluetoothState { OFF, STARTING, READY, CONNECTING, CONNECTED, ERROR }

internal data class BluetoothHost(val address: String, val name: String)

internal data class BluetoothStatus(
    val state: BluetoothState = BluetoothState.OFF,
    val host: String? = null,
    val error: String? = null,
    val paired: List<BluetoothHost> = emptyList(),
)

/** Classic HID device and its report state live on one worker. Android controls pairing and encryption. */
@RequiresApi(28)
@SuppressLint("MissingPermission") // The activity requests permission before starting. Calls also handle revocation.
internal class BluetoothPad(
    context: Context,
    private val serial: ByteArray,
    private val state: () -> PadState,
    private val battery: () -> Int,
    private val statusChanged: (BluetoothStatus) -> Unit,
) {
    private val app = context.applicationContext
    private val adapter get() = app.getSystemService(BluetoothManager::class.java)?.adapter
    private val worker = HandlerThread("Droidoller Bluetooth").apply { start() }
    private val queue = Handler(worker.looper)
    private val main = Handler(Looper.getMainLooper())
    private val callbacks = java.util.concurrent.Executor { queue.post(it) }
    private var session: Session? = null
    private var status = BluetoothStatus()
    @Volatile private var playing = false
    @Volatile private var motor = 0
    @Volatile private var motorAt = 0L
    @Volatile var rumblePlayback = RumblePlayback.DROIDOLLER
    @Volatile var rumbleCommands = 0L
        private set
    val rumbleInput = RumbleInput()

    val rumbleLevel get() = if (playing && SystemClock.uptimeMillis() - motorAt < 250) motor else 0

    fun start() = enqueue {
        if (session != null) return@enqueue
        if (adapter?.isEnabled != true) {
            stopOnWorker("Turn on Bluetooth, then try again.")
            return@enqueue
        }
        rumbleCommands = 0
        rumbleInput.reset()
        publish(BluetoothStatus(BluetoothState.STARTING))
        val next = Session()
        session = next
        if (adapter?.getProfileProxy(app, next, BluetoothProfile.HID_DEVICE) != true) {
            stopOnWorker("This phone does not offer Bluetooth HID Device mode.")
        } else queue.postDelayed({
            if (session === next && status.state == BluetoothState.STARTING) {
                stopOnWorker("Android did not activate Bluetooth gamepad mode on this phone.")
            }
        }, 5_000)
    }

    fun refreshHosts() = enqueue { session?.refreshHosts() }

    fun connect(address: String) = enqueue { session?.connect(address) }

    fun setPlaying(enabled: Boolean) {
        if (playing == enabled) return
        playing = enabled
        enqueue {
            if (!playing) clearMotor()
            session?.sendInput()
        }
    }

    fun flushInput() = enqueue { session?.sendInput() }

    fun stop() = enqueue { stopOnWorker() }

    fun close() {
        queue.post {
            stopOnWorker()
            worker.quitSafely()
        }
    }

    private fun enqueue(action: () -> Unit) {
        queue.post { guarded(action) }
    }

    private fun guarded(action: () -> Unit) {
        try {
            action()
        } catch (_: SecurityException) {
            stopOnWorker("Allow Nearby devices to use Bluetooth gamepad mode.")
        }
    }

    private fun publish(value: BluetoothStatus) {
        if (value == status) return
        status = value
        main.post { statusChanged(value) }
    }

    private fun setMotor(value: Int) {
        motor = value
        motorAt = SystemClock.uptimeMillis()
    }

    private fun clearMotor() {
        setMotor(0)
        rumbleInput.takePeak()
    }

    private fun stopOnWorker(error: String? = null) {
        val previous = session
        session = null
        previous?.close()
        clearMotor()
        publish(BluetoothStatus(if (error == null) BluetoothState.OFF else BluetoothState.ERROR, error = error))
    }

    private inner class Session : BluetoothHidDevice.Callback(), BluetoothProfile.ServiceListener {
        private var hid: BluetoothHidDevice? = null
        private var device: BluetoothDevice? = null
        private var pending: BluetoothDevice? = null
        private var codec = SwitchHid(serial)
        private var reportProtocol = true
        private var epoch = 0L
        private val neutral = PadState()
        private val ticks = object : Runnable {
            override fun run() = current {
                if (device == null) return@current
                sendInput()
                val now = SystemClock.uptimeMillis()
                // Skip elapsed ticks when Android stalls the worker.
                val tick = (now - epoch) * 60L / 1000 + 1
                queue.postAtTime(this, epoch + (tick * 1000 + 59) / 60)
            }
        }

        private fun current(action: () -> Unit) {
            if (session === this) guarded(action)
        }

        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) = enqueue {
            if (session !== this) {
                adapter?.closeProfileProxy(profile, proxy)
                return@enqueue
            }
            hid = proxy as BluetoothHidDevice
            val sdp = BluetoothHidDeviceAppSdpSettings("Wireless Gamepad", "Droidoller gamepad", "",
                BluetoothHidDevice.SUBCLASS2_GAMEPAD, SwitchHid.descriptor())
            if (hid?.registerApp(sdp, null, null, callbacks, this) != true) {
                stopOnWorker("Android refused to register the Bluetooth gamepad.")
            }
        }

        override fun onServiceDisconnected(profile: Int) =
            enqueue { current { stopOnWorker("Bluetooth disconnected. Start Bluetooth to reconnect.") } }

        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) = current {
            if (!registered) {
                stopOnWorker("Android stopped Bluetooth gamepad mode.")
            } else {
                val connected = hid?.connectedDevices?.firstOrNull()
                if (connected != null) attach(connected) else publish(BluetoothStatus(BluetoothState.READY, paired = hosts()))
            }
        }

        override fun onConnectionStateChanged(peer: BluetoothDevice, connection: Int) = current {
            when (connection) {
                BluetoothProfile.STATE_CONNECTED -> attach(peer)
                BluetoothProfile.STATE_CONNECTING -> {
                    if (device == null) {
                        pending = peer
                        publish(BluetoothStatus(BluetoothState.CONNECTING, peer.name ?: peer.address))
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> detach(peer)
            }
        }

        override fun onVirtualCableUnplug(peer: BluetoothDevice) = current { detach(peer) }

        private fun attach(peer: BluetoothDevice) {
            if (peer.bondState != BluetoothDevice.BOND_BONDED || (device != null && device != peer)) {
                hid?.disconnect(peer)
                return
            }
            if (device == peer) return
            device = peer
            pending = null
            reportProtocol = true
            codec = SwitchHid(serial)
            clearMotor()
            publish(BluetoothStatus(BluetoothState.CONNECTED, peer.name ?: peer.address))
            epoch = SystemClock.uptimeMillis()
            queue.removeCallbacks(ticks)
            ticks.run()
        }

        private fun detach(peer: BluetoothDevice) {
            if (device != peer && pending != peer) return
            device = null
            pending = null
            queue.removeCallbacks(ticks)
            clearMotor()
            publish(BluetoothStatus(BluetoothState.READY, paired = hosts()))
        }

        private fun hosts(): List<BluetoothHost> = adapter?.bondedDevices.orEmpty().map {
            BluetoothHost(it.address, it.name ?: it.address)
        }.sortedBy { it.name.lowercase() }

        fun refreshHosts() {
            if (status.state == BluetoothState.READY) publish(status.copy(paired = hosts()))
        }

        fun connect(address: String) {
            if (status.state != BluetoothState.READY) return
            val peer = adapter?.bondedDevices?.firstOrNull { it.address == address } ?: return
            if (hid?.connect(peer) == true) {
                pending = peer
                publish(BluetoothStatus(BluetoothState.CONNECTING, peer.name ?: address))
                queue.postDelayed({
                    current {
                        if (pending == peer) {
                            hid?.disconnect(peer)
                            detach(peer)
                            publish(status.copy(error = "Open Bluetooth settings on the host and try connecting there."))
                        }
                    }
                }, 12_000)
            } else publish(status.copy(error = "Open Bluetooth settings on the host and try connecting there."))
        }

        fun sendInput() {
            val peer = device ?: return
            if (!reportProtocol) return
            val id = codec.inputId
            val report = codec.input(id, padState(), battery(), SystemClock.uptimeMillis()) ?: return
            hid?.sendReport(peer, id, report)
        }

        override fun onGetReport(peer: BluetoothDevice, type: Byte, id: Byte, size: Int) = current {
            if (device != peer) return@current
            val report = if (type == BluetoothHidDevice.REPORT_TYPE_INPUT)
                codec.input(id.toInt() and 0xff, padState(), battery(), SystemClock.uptimeMillis()) else null
            if (report != null) hid?.replyReport(peer, type, id, report)
            else hid?.reportError(peer, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID)
        }

        override fun onSetProtocol(peer: BluetoothDevice, protocol: Byte) = current {
            if (device == peer) reportProtocol = protocol == BluetoothHidDevice.PROTOCOL_REPORT_MODE
        }

        override fun onSetReport(peer: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) = current {
            if (device != peer) return@current
            val result = type == BluetoothHidDevice.REPORT_TYPE_OUTPUT && acceptOutput(peer, id, data)
            hid?.reportError(peer, if (result) BluetoothHidDevice.ERROR_RSP_SUCCESS
                else BluetoothHidDevice.ERROR_RSP_INVALID_PARAM)
        }

        override fun onInterruptData(peer: BluetoothDevice, reportId: Byte, data: ByteArray) = current {
            if (device == peer) acceptOutput(peer, reportId, data)
        }

        private fun acceptOutput(peer: BluetoothDevice, id: Byte, data: ByteArray): Boolean {
            val result = codec.receive(id.toInt() and 0xff, data, padState(), battery(), SystemClock.uptimeMillis())
                ?: return false
            result.reply?.let { hid?.sendReport(peer, SwitchHid.REPLY, it) }
            result.rumble?.let { level ->
                if (id.toInt() == SwitchHid.RUMBLE || level > 0) rumbleCommands++
                val playbackLevel = if (rumblePlayback == RumblePlayback.PEANUTS) result.mixedRumble ?: level else level
                val active = playing
                if (active) setMotor(playbackLevel)
                rumbleInput.record(level, retainPeak = active, playbackLevel = playbackLevel)
            }
            return true
        }

        private fun padState() = if (playing) state() else neutral

        fun close() {
            queue.removeCallbacks(ticks)
            val proxy = hid ?: return
            runCatching {
                val peer = device
                if (peer != null) {
                    val id = codec.inputId
                    if (reportProtocol) codec.input(id, neutral, battery(), SystemClock.uptimeMillis())?.let {
                        proxy.sendReport(peer, id, it)
                    }
                    proxy.disconnect(peer)
                }
            }
            runCatching { proxy.unregisterApp() }
            runCatching { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy) }
        }
    }
}
