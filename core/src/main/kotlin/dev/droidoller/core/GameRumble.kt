package dev.droidoller.core

import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A transport's peak survives a stop report arriving before the rendering thread samples it. */
class RumbleInput {
    private val peak = AtomicInteger()
    @Volatile var nonzeroReports = 0L
        private set
    @Volatile var lastNonzeroLevel = 0
        private set

    /** Called only by the transport worker. The renderer drains the peak on its own thread. */
    fun record(level: Int, retainPeak: Boolean = true, playbackLevel: Int = level) {
        if (level <= 0) return
        lastNonzeroLevel = level
        nonzeroReports++
        if (retainPeak) peak.accumulateAndGet(playbackLevel, ::maxOf)
    }

    fun takePeak(): Int = peak.getAndSet(0)

    fun reset() {
        peak.set(0)
        lastNonzeroLevel = 0
        nonzeroReports = 0
    }
}

enum class RumblePlayback(val pulseMillis: Long, internal val renewalMillis: Long) {
    DROIDOLLER(500, 250),
    PEANUTS(2_000, 1_000),
}

/** Turns fast game reports into the envelope of a phone's single vibration motor. */
class GameRumble {
    private var envelope = 0f
    private var lastSignal = 0L
    private var renderedAt = 0L
    private var sentAt = 0L
    private var sent = 0

    val vibrating get() = sent != 0

    /** Returns a new motor amplitude, zero to stop, or null to leave Android's current pulse alone. */
    fun update(now: Long, level: Int, peak: Int, gain: Float, amplitudeControl: Boolean = true,
               playback: RumblePlayback = RumblePlayback.DROIDOLLER): Int? {
        val strongest = maxOf(level, peak).coerceIn(0, 255)
        val amplitude = when (playback) {
            RumblePlayback.DROIDOLLER -> droidollerAmplitude(now, strongest, gain)
            RumblePlayback.PEANUTS -> peanutsAmplitude(strongest, gain)
        }
        val next = if (amplitude <= 0f) 0
            else if (!amplitudeControl) 255
            else (255 * amplitude).roundToInt().coerceIn(1, 255)
        if (next == 0 && sent == 0) return null
        val renew = next != 0 && now - sentAt >= playback.renewalMillis
        if (!renew && next != 0 && sent != 0 && abs(next - sent) < MIN_CHANGE) return null
        sent = next
        sentAt = now
        return next
    }

    private fun droidollerAmplitude(now: Long, level: Int, gain: Float): Float {
        val target = if (level == 0) 0f else .12f + .88f * sqrt(level / 255f)
        if (level > 0) lastSignal = now
        val elapsed = (now - renderedAt).coerceAtLeast(0)
        envelope = if (now - lastSignal >= MAX_RELEASE_MILLIS) 0f
            else maxOf(target, envelope * .60f.pow(elapsed.toFloat() / INTERVAL_MILLIS))
        renderedAt = now
        return if (envelope < .02f) 0f else gain * envelope
    }

    // Peanuts Native applies gain and release in the linear domain before shaping motor amplitude.
    private fun peanutsAmplitude(level: Int, gain: Float): Float {
        val target = (level / 255f * gain).coerceIn(0f, 1f)
        envelope = maxOf(target, envelope * .60f)
        if (envelope < .02f) envelope = 0f
        return sqrt(envelope)
    }

    fun clear(): Boolean {
        val wasVibrating = vibrating
        envelope = 0f
        lastSignal = 0
        renderedAt = 0
        sentAt = 0
        sent = 0
        return wasVibrating
    }

    companion object {
        const val INTERVAL_MILLIS = 40L
        private const val MAX_RELEASE_MILLIS = 180L
        private const val MIN_CHANGE = 6
    }
}
