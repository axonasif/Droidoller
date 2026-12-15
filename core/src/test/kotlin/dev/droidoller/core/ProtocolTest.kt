package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32

internal fun bytes(hex: String): ByteArray = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
private fun ByteBuffer.take(): ByteArray = ByteArray(remaining()).also { get(it) }
private val identity = Identity(0x7fa9be00, bytes("020304050607"))
private val version = bytes("44535543e9030400ef02b82e4433221100001000")
private val ports = bytes("44535543e9030c006ac4742c44332211010010000400000000010203")
private val slot = bytes("44535543e9030c00f141f7b944332211020010000100000000000000")
private val versionResponse = bytes("44535553e9030600c85bf52100bea97f00001000e903")
private val activeSlot = bytes("44535553e9031000699f946300bea97f0100100000020202020304050607ee00")
private val emptySlot = bytes("44535553e90310005e4b00a600bea97f01001000030000000000000000000000")
private val motorQuery = bytes("44535543e9030c003ff8ab2144332211010011000100000000000000")
private val rumble = bytes("44535543e9030e003b18f6c04433221102001100010000000000000001a0")
private val motorsEnabled = bytes("44535553e9031000331f951000bea97f0100110000020202020304050607ee02")
private val motorsDisabled = bytes("44535553e90310001f7e9bfe00bea97f0100110000020202020304050607ee00")

class ProtocolTest {
    private val codec = DsuCodec(identity)

    @Test fun versionAndDiscoveryUseIndependentWireFixtures() {
        assertEquals(Request.Version(0x11223344), codec.read(ByteBuffer.wrap(version)))
        assertEquals(Request.Ports(0x11223344, 15), codec.read(ByteBuffer.wrap(ports)))
        assertEquals(Request.Subscribe(0x11223344, true), codec.read(ByteBuffer.wrap(slot)))
        assertArrayEquals(versionResponse, codec.version().take())
        assertArrayEquals(activeSlot, codec.info(0, 0xee).take())
        assertArrayEquals(emptySlot, codec.info(3, 0xee).take())
    }

    @Test fun serializesSignedAxesPressuresCounterAndMotionAgainstIndependentFixture() {
        val state = PadState(
            Button.LEFT.bit or Button.UP.bit or Button.SOUTH.bit or Button.EAST.bit or Button.ZR.bit or
                Button.ZL.bit or Button.HOME.bit or Button.CAPTURE.bit,
            -1f, 1f, 64f / 127f, -.5f,
            Pressures.from(intArrayOf(255, 0, 0, 180, 0, 255, 255, 0, 0, 0, 160, 64)),
            MotionSample(999888777, 1.25f, -.5f, .75f, 150f, -90f, 3.5f),
        )
        val actual = codec.pad(state, 0xee, 0xf1020304.toInt()).take()
        val expected = bytes("44535553e9035400b3211a0100bea97f0200100000020202020304050607ee01040302f1" +
            "9063010100ffc040ff0000b400ffff000000a0400000000000000000000000008917993b00000000" +
            "0000a03f000000bf0000403f000016430000b4c200006040")
        assertArrayEquals(expected, actual)
        assertEquals(128, Dsu.stickByte(0f))
        assertEquals(0, Dsu.stickByte(-1f))
        assertEquals(255, Dsu.stickByte(1f))
    }

    @Test fun rejectsBadMagicVersionCrcLengthTypeAndSlot() {
        assertNull(codec.read(ByteBuffer.wrap(version.copyOf(19))))
        assertNull(codec.read(ByteBuffer.wrap(ports.copyOf(27))))
        assertNull(codec.read(ByteBuffer.wrap(version.copyOf(129))))
        assertNull(codec.read(ByteBuffer.wrap(version.copyOf().apply { this[3] = 'S'.code.toByte() })))
        assertNull(codec.read(ByteBuffer.wrap(version.copyOf().apply { this[12] = 0 })))
        assertNull(codec.read(ByteBuffer.wrap(version.copyOf().apply { this[4] = -1; seal(this) })))
        assertNull(codec.read(ByteBuffer.wrap(version.copyOf().apply { this[16] = -1; seal(this) })))
        assertNull(codec.read(ByteBuffer.wrap(ports.copyOf().apply { this[20] = 5; seal(this) })))
        assertNull(codec.read(ByteBuffer.wrap(ports.copyOf().apply { this[27] = 4; seal(this) })))
        assertNull(codec.read(ByteBuffer.wrap(slot.copyOf().apply { this[20] = 4; seal(this) })))
        assertNull(codec.read(ByteBuffer.wrap(slot.copyOf().apply { this[21] = 4; seal(this) })))
        assertEquals(Request.Version(0x11223344), codec.read(ByteBuffer.wrap(version.copyOf(24))))
    }

    @Test fun acceptsPaddedDiscoveryAndAllSlotAndMacRegistrations() {
        val padded = ports.copyOf().apply { this[20] = 1; seal(this) }
        assertEquals(Request.Ports(0x11223344, 1), codec.read(ByteBuffer.wrap(padded)))
        fun registration(flags: Int, index: Int, match: Boolean) = slot.copyOf().apply {
            this[20] = flags.toByte()
            this[21] = index.toByte()
            if (match) identity.mac.copyInto(this, 22)
            seal(this)
        }
        for ((flags, index, matches) in listOf(Triple(0, 2, true), Triple(1, 1, false),
            Triple(2, 3, true), Triple(3, 2, true))) {
            val accepted = codec.read(ByteBuffer.wrap(registration(flags, index, matches)))
            assertEquals(Request.Subscribe(0x11223344, matches), accepted)
        }
        assertEquals(Request.Subscribe(0x11223344, false), codec.read(ByteBuffer.wrap(registration(2, 0, false))))
    }

    @Test fun reportKeepsOriginalSchedulingPhaseAfterMissedIntervals() {
        assertEquals(110, nextDeadline(100, 100, 10))
        assertEquals(140, nextDeadline(100, 135, 10))
        assertEquals(150, nextDeadline(100, 140, 10))
    }

    @Test fun rumbleUsesIndependentFixturesAndValidatesMotorAndSelector() {
        assertEquals(Request.Motors(0x11223344, true), codec.read(ByteBuffer.wrap(motorQuery)))
        assertEquals(Request.Rumble(0x11223344, true, 1, 160), codec.read(ByteBuffer.wrap(rumble)))
        assertArrayEquals(motorsEnabled, codec.motors(0xee, true).take())
        assertArrayEquals(motorsDisabled, codec.motors(0xee, false).take())
        assertNull(codec.read(ByteBuffer.wrap(rumble.copyOf(29))))
        assertNull(codec.read(ByteBuffer.wrap(rumble.copyOf().apply { this[28] = 2; seal(this) })))
        assertEquals(Request.Rumble(0x11223344, false, 1, 160),
            codec.read(ByteBuffer.wrap(rumble.copyOf().apply { this[21] = 1; seal(this) })))
    }

    @Test fun sendsMotorInfoAndAcceptsRumbleOnlyFromTheMatchingSubscriber() {
        val port = DatagramSocket(0).use { it.localPort }
        DsuServer(identity, { PadState() }, { 0xee }).use { server ->
            server.start(port)
            waitFor { server.stats.state == ServerState.RUNNING }
            DatagramSocket().use { client ->
                client.soTimeout = 1_000
                fun send(data: ByteArray) {
                    client.send(DatagramPacket(data, data.size, InetAddress.getLoopbackAddress(), port))
                }
                send(motorQuery)
                assertArrayEquals(motorsDisabled, receive(client))
                server.rumbleEnabled = true
                send(motorQuery)
                assertArrayEquals(motorsEnabled, receive(client))
                send(rumble)
                waitFor { server.stats.received >= 3 }
                assertEquals(0, server.rumbleLevel)
                send(slot)
                assertEquals(Dsu.PAD_SIZE, receive(client).size)
                send(rumble.copyOf().apply { this[12] = 1; seal(this) })
                waitFor { server.stats.received >= 5 }
                assertEquals(0, server.rumbleLevel)
                send(rumble)
                waitFor { server.rumbleLevel == 160 }
                assertEquals(160, server.takeRumblePeak())
                assertEquals(0, server.takeRumblePeak())
                waitFor { server.stats.nonzeroRumbleCommands == 1L }
                assertEquals(160, server.stats.lastNonzeroRumbleLevel)
                send(rumble.copyOf().apply { this[28] = 0; this[29] = 85; seal(this) })
                send(rumble.copyOf().apply { this[29] = 0; seal(this) })
                waitFor { server.rumbleLevel == 85 }
                waitFor { server.rumbleLevel == 0 }
                assertEquals(85, server.takeRumblePeak())
                send(rumble)
                waitFor { server.rumbleLevel == 160 }
                server.stop()
                assertEquals(0, server.rumbleLevel)
            }
        }
    }

    @Test fun subscriptionCapacityAndRenewal() {
        val clients = Subscriptions(ttlNanos = 10, capacity = 1)
        val first = java.net.InetSocketAddress("127.0.0.1", 12345)
        val second = java.net.InetSocketAddress("127.0.0.1", 12346)
        assertTrue(clients.renew(first, 10))
        assertFalse(clients.renew(second, 15))
        assertTrue(clients.renew(first, 16))
        clients.expire(25)
        assertEquals(1, clients.entries.size)
        clients.expire(26)
        assertEquals(0, clients.entries.size)
        clients.expire(36)
        assertTrue(clients.renew(second, 36))
        assertEquals(1, clients.entries.size)
    }

    @Test fun socketServerHandlesIndependentClientsExpiryAndNeutralShutdown() {
        val available = DatagramSocket(0).use { it.localPort }
        val pressed = PadState(Button.EAST.bit, lx = .5f)
        DsuServer(identity, { pressed }, { 0xee }, TimeUnit.MILLISECONDS.toNanos(700)).use { server ->
            server.start(available, 125)
            waitFor { server.stats.state == ServerState.RUNNING }
            DatagramSocket().use { first ->
                DatagramSocket().use { second ->
                    first.soTimeout = 1_000
                    second.soTimeout = 1_000
                    fun send(socket: DatagramSocket, packet: ByteArray) {
                        socket.send(DatagramPacket(packet, packet.size, InetAddress.getLoopbackAddress(), available))
                    }
                    send(first, version)
                    assertArrayEquals(versionResponse, receive(first))
                    send(second, ports)
                    val records = (0..3).associate { receive(second).let { frame -> frame[20].toInt() to frame } }
                    assertArrayEquals(activeSlot, records.getValue(0))
                    assertArrayEquals(emptySlot, records.getValue(3))
                    send(first, version.copyOf(19))
                    send(first, slot)
                    send(second, slot)
                    val previousCounters = mutableMapOf<DatagramSocket, Int>()
                    repeat(3) {
                        for (sock in listOf(first, second)) {
                            val packet = receive(sock)
                            assertEquals(100, packet.size)
                            val number = packetNumber(packet)
                            previousCounters.put(sock, number)?.let { assertEquals(it + 1, number) }
                            assertEquals(0x20, packet[37].toInt())
                            assertEquals(192, packet[40].toInt() and 255)
                        }
                    }
                    waitFor { server.stats.clients == 2 && server.stats.invalid == 1L }
                    val refreshAfter = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(950)
                    while (System.nanoTime() < refreshAfter) {
                        send(second, slot)
                        Thread.sleep(110)
                    }
                    waitFor { server.stats.clients == 1 }
                    first.soTimeout = 100
                    var beforeExpiry = previousCounters.getValue(first)
                    try {
                        while (true) beforeExpiry = packetNumber(receive(first))
                    } catch (_: SocketTimeoutException) {
                        // The expired stream has stopped sending. Rejoin using the same endpoint and ID.
                    }
                    send(first, slot)
                    first.soTimeout = 1_000
                    assertTrue(packetNumber(receive(first)) > beforeExpiry)
                    assertTrue(server.stats.longestSendGapNanos > 0)
                    second.soTimeout = 300
                    server.stop()
                    var neutral = false
                    try {
                        repeat(200) {
                            val packet = receive(second)
                            if (packet[37] == 0.toByte() && packet[40] == 128.toByte()) neutral = true
                        }
                    } catch (_: SocketTimeoutException) {
                        assertTrue(neutral)
                    }
                    assertTrue(neutral)
                }
            }
        }
    }

    @Test fun volumeAndTouchTapsSendTwoSeparateLPressesAtTheLowestStreamRate() {
        val port = DatagramSocket(0).use { it.localPort }
        val clock = TestInputScheduler()
        val l = Control("item", ControlKind.BUTTON, .3f, .5f, .10f, "L/Item", Button.L,
            volumeKeys = setOf(VolumeKey.UP))
        val latch = l.copy(id = "hold", x = .72f, tapToHold = true, volumeKeys = emptySet())
        var wake: () -> Unit = {}
        val input = InputState(Profile("racing", "Racing", listOf(l, latch)), clock, { clock.now }) { wake() }
        val router = PointerRouter(input, clock)
        DsuServer(identity, { input.snapshot }).use { server ->
            wake = server::requestInputSend
            server.start(port, 60)
            waitFor { server.stats.state == ServerState.RUNNING }
            DatagramSocket().use { client ->
                client.soTimeout = 500
                client.send(DatagramPacket(slot, slot.size, InetAddress.getLoopbackAddress(), port))
                assertEquals(Dsu.PAD_SIZE, receive(client).size)
                val volume = VolumeButtons(input, clock)
                fun receiveL(pressed: Boolean) {
                    for (attempt in 1..30) {
                        val packet = receive(client)
                        assertEquals(Dsu.PAD_SIZE, packet.size)
                        if ((packet[37].toInt() and 0x04 != 0) == pressed) return
                    }
                    fail("DSU stream did not report L pressed=$pressed")
                }
                volume.down(VolumeKey.UP)
                volume.up(VolumeKey.UP)
                clock.advanceBy(8)
                assertEquals(l, router.down(1, 240f, 250f, 1f, 800f, 500f))
                router.up(1)
                receiveL(true)
                clock.advanceBy(ButtonTiming.PRESS_MILLIS - 8)
                receiveL(false)
                clock.advanceBy(ButtonTiming.RELEASE_MILLIS)
                receiveL(true)
                clock.advanceBy(ButtonTiming.PRESS_MILLIS)
                receiveL(false)

                clock.advanceBy(ButtonTiming.RELEASE_MILLIS)
                assertEquals(latch, router.down(2, 576f, 250f, 1f, 800f, 500f))
                router.up(2)
                receiveL(true)
                clock.advanceBy(100)
                assertEquals(l, router.down(3, 240f, 250f, 1f, 800f, 500f))
                router.up(3)
                receiveL(false)
                clock.advanceBy(ButtonTiming.RELEASE_MILLIS)
                receiveL(true)
                clock.advanceBy(ButtonTiming.PRESS_MILLIS)
                receiveL(false)
            }
        }
    }

    @Test fun touchTimingIsRecordedOnlyWhenAnInputPacketIsSentToASubscriber() {
        val port = DatagramSocket(0).use { it.localPort }
        val input = InputState(Presets.profiles.first())
        val timing = InputHandoff { 107L }
        input.frame(100) { input.button("touch", Button.EAST) }
        DsuServer(identity, { input.snapshot }, handoff = timing).use { server ->
            server.start(port)
            waitFor { server.stats.state == ServerState.RUNNING }
            DatagramSocket().use { client ->
                client.soTimeout = 1_000
                fun send(bytes: ByteArray) {
                    client.send(DatagramPacket(bytes, bytes.size, InetAddress.getLoopbackAddress(), port))
                }
                send(version)
                assertArrayEquals(versionResponse, receive(client))
                assertNull(timing.latestMillis())
                send(slot)
                val packet = receive(client)
                assertEquals(Dsu.PAD_SIZE, packet.size)
                assertEquals(0x20, packet[37].toInt())
                waitFor { timing.latestMillis() == 7L }
            }
        }
    }

    private fun packetNumber(packet: ByteArray) =
        ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).getInt(32)

    private fun receive(socket: DatagramSocket): ByteArray {
        val data = ByteArray(256)
        val packet = DatagramPacket(data, data.size)
        socket.receive(packet)
        val copy = data.copyOf(packet.length)
        val checksum = ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN).getInt(8)
        seal(copy)
        assertEquals(checksum, ByteBuffer.wrap(copy).order(ByteOrder.LITTLE_ENDIAN).getInt(8))
        return copy
    }

    private fun seal(packet: ByteArray) {
        packet.fill(0, 8, 12)
        val signature = CRC32().apply { update(packet) }.value
        ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).putInt(8, signature.toInt())
    }

    private fun waitFor(condition: () -> Boolean) {
        repeat(250) {
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue("Server condition timed out", condition())
    }
}
