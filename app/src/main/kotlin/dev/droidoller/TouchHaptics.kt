package dev.droidoller

import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import dev.droidoller.core.HapticStyle
import dev.droidoller.core.StickCue
import dev.droidoller.core.StickFeel
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal class TouchHaptics(private val motor: Vibrator) {
    private val amplitudeControl = motor.hasAmplitudeControl()
    private val cached = mutableMapOf<HapticStyle, VibrationEffect>()
    private var lastStrength = -1f
    private val stickEffects = mutableMapOf<StickCue, VibrationEffect>()
    private var lastStickStrength = -1f
    private var lastStickFeel: StickFeel? = null
    private var lastPulse = -1L

    fun play(style: HapticStyle, strength: Float) {
        if (style == HapticStyle.OFF || style == HapticStyle.AUTO) return
        if (!reservePulse()) return
        if (strength != lastStrength) {
            cached.clear()
            lastStrength = strength
        }
        motor.vibrate(cached.getOrPut(style) { effect(style, strength) })
    }

    fun playStick(cue: StickCue, feel: StickFeel, strength: Float) {
        if (!reservePulse()) return
        if (feel != lastStickFeel || strength != lastStickStrength) {
            stickEffects.clear()
            lastStickFeel = feel
            lastStickStrength = strength
        }
        motor.vibrate(stickEffects.getOrPut(cue) {
            val pulse = when (cue) {
                StickCue.PICKUP -> when (feel) {
                    StickFeel.SOFT -> Pulse(longArrayOf(10), intArrayOf(140))
                    StickFeel.MECHANICAL -> Pulse(longArrayOf(12), intArrayOf(175))
                    StickFeel.FIRM -> Pulse(longArrayOf(18), intArrayOf(220))
                }
                StickCue.CENTER -> when (feel) {
                    StickFeel.SOFT -> Pulse(longArrayOf(16), intArrayOf(175))
                    StickFeel.MECHANICAL -> Pulse(longArrayOf(10, 9, 17), intArrayOf(255, 0, 190))
                    StickFeel.FIRM -> Pulse(longArrayOf(12, 27), intArrayOf(255, 210))
                }
                StickCue.EDGE -> when (feel) {
                    StickFeel.SOFT -> Pulse(longArrayOf(24), intArrayOf(220))
                    StickFeel.MECHANICAL -> Pulse(longArrayOf(11, 25), intArrayOf(255, 185))
                    StickFeel.FIRM -> Pulse(longArrayOf(16, 31), intArrayOf(255, 230))
                }
                StickCue.STRAIGHT -> when (feel) {
                    StickFeel.SOFT -> Pulse(longArrayOf(13), intArrayOf(165))
                    StickFeel.MECHANICAL -> Pulse(longArrayOf(9, 10), intArrayOf(240, 135))
                    StickFeel.FIRM -> Pulse(longArrayOf(22), intArrayOf(245))
                }
            }
            waveform(pulse, strength)
        })
    }

    private fun reservePulse(): Boolean {
        val now = SystemClock.uptimeMillis()
        // A single motor cannot layer these pulses. Coalesce contacts arriving in the same instant.
        if (lastPulse >= 0 && now - lastPulse < 14) return false
        lastPulse = now
        return true
    }

    private fun effect(style: HapticStyle, strength: Float): VibrationEffect {
        val pulse = when (style) {
            HapticStyle.FIRM -> Pulse(longArrayOf(22, 20), intArrayOf(255, 155))
            HapticStyle.LIGHT -> Pulse(longArrayOf(20), intArrayOf(195))
            HapticStyle.SNAP -> Pulse(longArrayOf(9, 18), intArrayOf(255, 100))
            HapticStyle.DOUBLE -> Pulse(longArrayOf(14, 22, 17), intArrayOf(240, 0, 170))
            HapticStyle.BUMPER -> Pulse(longArrayOf(32), intArrayOf(250))
            HapticStyle.TRIGGER -> Pulse(longArrayOf(12, 13, 23), intArrayOf(105, 175, 255))
            HapticStyle.ROCKER -> Pulse(longArrayOf(16), intArrayOf(230))
            HapticStyle.STICK_CLICK -> Pulse(longArrayOf(10, 12, 13), intArrayOf(115, 0, 255))
            HapticStyle.SYSTEM -> Pulse(longArrayOf(24), intArrayOf(160))
            HapticStyle.AUTO, HapticStyle.OFF -> error("A haptic style must resolve to a pulse")
        }
        return waveform(pulse, strength)
    }

    private fun waveform(pulse: Pulse, strength: Float): VibrationEffect {
        for (i in pulse.durations.indices) {
            val level = pulse.amplitudes[i]
            if (level == 0) continue
            pulse.durations[i] = (pulse.durations[i] * (.52f + .48f * strength)).roundToLong()
            pulse.amplitudes[i] = if (amplitudeControl) (level * strength).roundToInt().coerceIn(1, 255)
                else VibrationEffect.DEFAULT_AMPLITUDE
        }
        return VibrationEffect.createWaveform(pulse.durations, pulse.amplitudes, -1)
    }

    private data class Pulse(val durations: LongArray, val amplitudes: IntArray)
}
