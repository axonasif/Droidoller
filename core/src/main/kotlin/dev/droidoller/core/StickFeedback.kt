package dev.droidoller.core

import kotlin.math.abs

enum class StickFeel(val label: String) { SOFT("Soft click"), MECHANICAL("Mechanical click"), FIRM("Firm bump") }

enum class StickCue(val label: String) {
    PICKUP("Floating pickup"), CENTER("Return to center"), EDGE("Full analog output"), STRAIGHT("Straight steering"),
}

data class StickFeedbackSettings(
    val enabled: Boolean = false,
    val strength: Float = .65f,
    val feel: StickFeel = StickFeel.MECHANICAL,
    val pickup: Boolean = false,
    val center: Boolean = false,
    val edge: Boolean = false,
    val straight: Boolean = false,
    val visualCenter: Boolean = true,
) {
    fun vibrates(cue: StickCue): Boolean = enabled && when (cue) {
        StickCue.PICKUP -> pickup
        StickCue.CENTER -> center
        StickCue.EDGE -> edge
        StickCue.STRAIGHT -> straight
    }
}

data class StickFeedbackEvent(val controlId: String, val cue: StickCue)

/** One tracker per touch. Separate entry and rearm thresholds keep thumb noise quiet. */
internal class StickCueTracker(private val config: StickConfig, private val settings: StickFeedbackSettings) {
    private val centerRadius = maxOf(.035f, config.deadzone)
    private val rearmRadius = centerRadius + .07f
    private var centerArmed = false
    private var rimArmed = true
    private var straightArmed = false

    private fun magnitudeSquared(value: Vec) = if (config.shape == Shape.SQUARE) {
        maxOf(value.x * value.x, value.y * value.y)
    } else {
        value.x * value.x + value.y * value.y
    }

    fun move(raw: Vec, output: Vec, combinedOwner: Boolean): StickCue? {
        var cue: StickCue? = null
        if (settings.visualCenter || settings.vibrates(StickCue.CENTER)) {
            val radiusSquared = magnitudeSquared(raw)
            if (radiusSquared >= rearmRadius * rearmRadius) centerArmed = true
            if (centerArmed && radiusSquared <= centerRadius * centerRadius) {
                centerArmed = false
                cue = StickCue.CENTER
            }
        }
        if (settings.vibrates(StickCue.STRAIGHT)) {
            if (!combinedOwner || abs(output.y) < .15f) {
                straightArmed = false
            } else if (abs(output.x) >= .14f) {
                straightArmed = true
            } else if (straightArmed && abs(output.x) <= .035f) {
                straightArmed = false
                if (cue == null) cue = StickCue.STRAIGHT
            }
        }
        if (settings.vibrates(StickCue.EDGE)) {
            val magnitude = magnitudeSquared(output)
            if (magnitude <= .88f * .88f) rimArmed = true
            if (rimArmed && magnitude >= .98f * .98f) {
                rimArmed = false
                if (cue == null) cue = StickCue.EDGE
            }
        }
        return cue
    }
}
