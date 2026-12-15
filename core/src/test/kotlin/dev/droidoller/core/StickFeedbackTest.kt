package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class StickFeedbackTest {
    @Test fun onlyTheVisualCenterCueIsEnabledByDefault() {
        val defaults = StickFeedbackSettings()
        assertTrue(defaults.visualCenter)
        assertFalse(defaults.enabled)
        assertFalse(defaults.pickup)
        assertFalse(defaults.center)
        assertFalse(defaults.edge)
        assertFalse(defaults.straight)
        assertTrue(StickCue.entries.none(defaults::vibrates))
    }

    @Test fun centerRearmsOnlyAfterLeavingTheDeadzoneAndItsMargin() {
        val config = StickConfig(deadzone = .10f)
        val tracker = StickCueTracker(config, StickFeedbackSettings())
        fun move(x: Float) = tracker.move(Vec(x, 0f), config.transform(Vec(x, 0f)), false)

        assertNull(move(.03f))
        assertNull(move(.30f))
        assertEquals(StickCue.CENTER, move(.09f))
        assertNull(move(.13f))
        assertNull(move(.06f))
        assertNull(move(.25f))
        assertEquals(StickCue.CENTER, move(0f))
    }

    @Test fun edgeCueRespectsSquareNormalizationAndDoesNotRepeatAtTheRim() {
        val config = StickConfig(shape = Shape.SQUARE)
        val tracker = StickCueTracker(config, StickFeedbackSettings(enabled = true, edge = true))
        assertNull(tracker.move(Vec(.8f, .8f), Vec(.8f, .8f), false))
        assertEquals(StickCue.EDGE, tracker.move(Vec(1f, .6f), Vec(1f, .6f), false))
        assertNull(tracker.move(Vec(.98f, .6f), Vec(.98f, .6f), false))
        assertNull(tracker.move(Vec(.90f, .8f), Vec(.90f, .8f), false))
        assertNull(tracker.move(Vec(.86f, .6f), Vec(.86f, .6f), false))
        assertEquals(StickCue.EDGE, tracker.move(Vec(.7f, 1f), Vec(.7f, 1f), false))
    }

    @Test fun straightSteeringTicksOnlyWithCombinedOwnershipAndThrottle() {
        val tracker = StickCueTracker(StickConfig(), StickFeedbackSettings(enabled = true, straight = true))
        val diagonal = Vec(.3f, .6f)
        val straight = Vec(.02f, .6f)
        assertNull(tracker.move(diagonal, diagonal, false))
        assertNull(tracker.move(straight, straight, true))
        assertNull(tracker.move(diagonal, diagonal, true))
        assertEquals(StickCue.STRAIGHT, tracker.move(straight, straight, true))
        assertNull(tracker.move(straight, straight, true))
        assertNull(tracker.move(diagonal, diagonal, true))
        assertNull(tracker.move(Vec(.02f, .08f), Vec(.02f, .08f), true))
    }

    @Test fun floatingPickupAndCenterCuesLeaveAnalogInputAndCancellationIntact() {
        val stick = Control("stick", ControlKind.STICK, .5f, .5f, .1f, stick = StickConfig(floating = true))
        val input = InputState(Profile("test", "Test", listOf(stick)))
        val router = PointerRouter(input, TestInputScheduler()).apply {
            stickFeedback = StickFeedbackSettings(enabled = true, pickup = true)
        }
        router.down(1, 410f, 200f, 1f, 800f, 400f)
        assertEquals(StickFeedbackEvent(stick.id, StickCue.PICKUP), router.takeStickCue())
        assertEquals(0f, input.snapshot.lx, 0f)
        router.move(1, 432f, 200f, 1f)
        assertTrue(input.snapshot.lx > 0f)
        router.move(1, 410f, 200f, 1f)
        assertEquals(StickFeedbackEvent(stick.id, StickCue.CENTER), router.takeStickCue())
        router.cancel()
        assertNull(router.takeStickCue())
        assertEquals(PadState(), input.snapshot)
    }
}
