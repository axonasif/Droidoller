package dev.droidoller.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.roundToInt

object Dsu {
    const val VERSION = 1001
    const val DEFAULT_PORT = 26760
    const val SLOT = 0
    const val VERSION_TYPE = 0x100000
    const val PORTS_TYPE = 0x100001
    const val PAD_TYPE = 0x100002
    const val MOTORS_TYPE = 0x110001
    const val RUMBLE_TYPE = 0x110002
    const val MOTORS = 2
    const val PAD_SIZE = 100
    const val MAX_REQUEST = 128
    val RATES = listOf(60, 100, 125, 200, 250)

    fun stickByte(value: Float): Int {
        val scale = if (value < 0f) 128 else 127
        return (128 + (value.coerceIn(-1f, 1f) * scale).roundToInt()).coerceIn(0, 255)
    }
}

data class Identity(val serverId: Int, val mac: ByteArray, val model: Int = 2) {
    init { require(mac.size == 6 && model in 1..2) }
}

sealed interface Request {
    val clientId: Int
    data class Version(override val clientId: Int) : Request
    data class Ports(override val clientId: Int, val slots: Int) : Request
    data class Subscribe(override val clientId: Int, val matches: Boolean) : Request
    data class Motors(override val clientId: Int, val matches: Boolean) : Request
    data class Rumble(override val clientId: Int, val matches: Boolean, val motor: Int, val intensity: Int) : Request
}

/** Owned by one thread. Replies share a buffer until the next codec call. */
class DsuCodec(private val identity: Identity) {
    private val response = ByteBuffer.allocate(Dsu.PAD_SIZE).order(ByteOrder.LITTLE_ENDIAN)
    private val crc = CRC32()

    fun read(buffer: ByteBuffer): Request? {
        if (buffer.limit() !in 20..Dsu.MAX_REQUEST) return null
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.getInt(0) != CLIENT_MAGIC || u16(buffer, 4) !in 1..Dsu.VERSION) return null
        val size = u16(buffer, 6) + 16
        if (size !in 20..buffer.limit() || buffer.getInt(8) != checksum(buffer.array(), size)) return null
        val id = buffer.getInt(12)
        return when (buffer.getInt(16)) {
            Dsu.VERSION_TYPE -> if (size == 20) Request.Version(id) else null
            Dsu.PORTS_TYPE -> {
                if (size < 24) return null
                val count = buffer.getInt(20)
                // Common clients send all four slot bytes even with a smaller count.
                if (count !in 1..4 || size !in (24 + count)..28) return null
                var slots = 0
                repeat(count) { index ->
                    val slot = u8(buffer, 24 + index)
                    if (slot !in 0..3) return null
                    slots = slots or (1 shl slot)
                }
                Request.Ports(id, slots)
            }
            Dsu.PAD_TYPE, Dsu.MOTORS_TYPE, Dsu.RUMBLE_TYPE -> {
                val type = buffer.getInt(16)
                if (size != (if (type == Dsu.RUMBLE_TYPE) 30 else 28)) return null
                val flags = u8(buffer, 20)
                val slot = u8(buffer, 21)
                if (flags !in 0..3 || (flags and 1 != 0 && slot !in 0..3)) return null
                val slotMatches = flags and 1 != 0 && slot == Dsu.SLOT
                val macMatches = flags and 2 != 0 && identity.mac.indices.all { buffer[22 + it] == identity.mac[it] }
                val matches = flags == 0 || slotMatches || macMatches
                when (type) {
                    Dsu.PAD_TYPE -> Request.Subscribe(id, matches)
                    Dsu.MOTORS_TYPE -> Request.Motors(id, matches)
                    else -> {
                        val motor = u8(buffer, 28)
                        if (motor >= Dsu.MOTORS) return null
                        Request.Rumble(id, matches, motor, u8(buffer, 29))
                    }
                }
            }
            else -> null
        }
    }

    fun version(): ByteBuffer {
        header(22, Dsu.VERSION_TYPE)
        response.putShort(Dsu.VERSION.toShort())
        return finish()
    }

    fun info(slot: Int, battery: Int): ByteBuffer {
        header(32, Dsu.PORTS_TYPE)
        metadata(slot, battery)
        response.put(0)
        return finish()
    }

    fun motors(battery: Int, enabled: Boolean): ByteBuffer {
        header(32, Dsu.MOTORS_TYPE)
        metadata(Dsu.SLOT, battery)
        response.put(if (enabled) Dsu.MOTORS.toByte() else 0)
        return finish()
    }

    fun pad(state: PadState, battery: Int, counter: Int): ByteBuffer {
        header(Dsu.PAD_SIZE, Dsu.PAD_TYPE)
        metadata(Dsu.SLOT, battery)
        response.put(1).putInt(counter)
        response.put(state.buttons.toByte()).put((state.buttons ushr 8).toByte())
        response.put(if (state.pressed(Button.HOME)) 1 else 0)
        response.put(if (state.pressed(Button.CAPTURE)) 1 else 0)
        response.put(Dsu.stickByte(state.lx).toByte()).put(Dsu.stickByte(state.ly).toByte())
        response.put(Dsu.stickByte(state.rx).toByte()).put(Dsu.stickByte(state.ry).toByte())
        for (index in Pressures.buttons.indices) response.put(state.pressures[index].toByte())
        response.putLong(0L).putInt(0) // Two inactive touch contacts.
        val motion = state.motion
        response.putLong(motion.micros).putFloat(motion.ax).putFloat(motion.ay).putFloat(motion.az)
        response.putFloat(motion.pitch).putFloat(motion.yaw).putFloat(motion.roll)
        return finish()
    }

    private fun metadata(slot: Int, battery: Int) {
        response.put(slot.toByte())
        if (slot == Dsu.SLOT) {
            // DSU has no Wi-Fi enum. Virtual wireless pads conventionally report type 2.
            response.put(2).put(identity.model.toByte()).put(2).put(identity.mac).put(battery.toByte())
        } else {
            response.putLong(0L).putShort(0)
        }
    }

    private fun header(size: Int, type: Int) {
        response.clear()
        response.putInt(SERVER_MAGIC).putShort(Dsu.VERSION.toShort()).putShort((size - 16).toShort())
        response.putInt(0).putInt(identity.serverId).putInt(type)
    }

    private fun finish(): ByteBuffer {
        response.putInt(8, checksum(response.array(), response.position()))
        return response.flip()
    }

    private fun checksum(bytes: ByteArray, size: Int): Int {
        crc.reset()
        crc.update(bytes, 0, 8)
        repeat(4) { crc.update(0) }
        crc.update(bytes, 12, size - 12)
        return crc.value.toInt()
    }

    private fun u16(buffer: ByteBuffer, offset: Int) = buffer.getShort(offset).toInt() and 0xffff
    private fun u8(buffer: ByteBuffer, offset: Int) = buffer.get(offset).toInt() and 255

    companion object {
        private const val CLIENT_MAGIC = 0x43555344
        private const val SERVER_MAGIC = 0x53555344
    }
}
