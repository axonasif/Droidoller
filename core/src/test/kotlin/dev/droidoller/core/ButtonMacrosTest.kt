package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

internal class TestInputScheduler : MacroScheduler {
    private class Event(val at: Long, val action: () -> Unit)
    private val events = mutableListOf<Event>()
    var now = 0L
        private set

    override fun post(delayMillis: Long, action: () -> Unit): () -> Unit {
        val event = Event(now + delayMillis, action)
        events.add(event)
        return { events.remove(event) }
    }

    fun advanceBy(milliseconds: Long) {
        val end = now + milliseconds
        while (true) {
            val event = events.minByOrNull { it.at } ?: break
            if (event.at > end) break
            now = event.at
            events.remove(event)
            event.action()
        }
        now = end
    }
}

class ButtonMacrosTest {
    private class Game(followUps: List<Button> = listOf(Button.EAST)) {
        val clock = TestInputScheduler()
        val r = Control("r", ControlKind.BUTTON, .25f, .3f, .12f, button = Button.R,
            macro = ButtonMacro(followUps))
        val a = Control("a", ControlKind.BUTTON, .75f, .3f, .12f, button = Button.EAST)
        val l = Control("l", ControlKind.BUTTON, .25f, .7f, .12f, button = Button.L,
            macro = ButtonMacro(listOf(Button.SOUTH)))
        val input = InputState(Profile("test", "Test", listOf(r, a, l)))
        val router = PointerRouter(input, clock)

        fun down(id: Int, control: Control = r) {
            assertEquals(control, router.down(id, 800f * control.x, 500f * control.y, .4f, 800f, 500f))
        }

        fun requireButtons(vararg buttons: Button) {
            assertEquals(buttons.toSet(), Button.entries.filter(input.snapshot::pressed).toSet())
        }
    }

    @Test fun holdingRunsRThenKeepsAHeldUntilFingerUp() = with(Game()) {
        down(12)
        assertTrue(router.isHeld(r.id))
        requireButtons(Button.R)
        assertEquals(255, input.snapshot.pressures[8])
        clock.advanceBy(79)
        requireButtons(Button.R)
        clock.advanceBy(1)
        requireButtons()
        clock.advanceBy(40)
        requireButtons(Button.EAST)
        router.move(12, 500f, 300f, .5f)
        clock.advanceBy(10_000)
        requireButtons(Button.EAST)
        router.up(12)
        assertFalse(router.isHeld(r.id))
        requireButtons()
    }

    @Test fun quickTapPlaysEveryOutputOnce() = with(Game(listOf(Button.HOME, Button.EAST))) {
        down(5)
        router.up(5)
        requireButtons(Button.R)
        clock.advanceBy(120)
        requireButtons(Button.HOME)
        clock.advanceBy(120)
        requireButtons(Button.EAST)
        clock.advanceBy(79)
        requireButtons(Button.EAST)
        clock.advanceBy(1)
        requireButtons()
        clock.advanceBy(5_000)
        requireButtons()
    }

    @Test fun releaseDuringFinalStepStillProducesAFullTap() = with(Game()) {
        down(15)
        clock.advanceBy(130)
        requireButtons(Button.EAST)
        router.up(15)
        clock.advanceBy(69)
        requireButtons(Button.EAST)
        clock.advanceBy(1)
        requireButtons()
    }

    @Test fun cancellingInputStopsQueuedStepsAndReleasesHeldOutputs() = with(Game()) {
        down(1)
        clock.advanceBy(95)
        router.cancel()
        clock.advanceBy(5_000)
        requireButtons()

        down(1)
        clock.advanceBy(5_000)
        requireButtons(Button.EAST)
        router.cancel()
        clock.advanceBy(5_000)
        requireButtons()
    }

    @Test fun anotherTouchKeepsItsOwnButtonWhenMacroReleasesTheSameOutput() = with(Game()) {
        down(1, a)
        down(2)
        requireButtons(Button.EAST, Button.R)
        clock.advanceBy(210)
        requireButtons(Button.EAST)
        router.up(2)
        requireButtons(Button.EAST)
        router.up(1)
        requireButtons()
    }

    @Test fun twoMacrosCanRunTogetherAndReleaseIndependently() = with(Game()) {
        down(2)
        down(3, l)
        requireButtons(Button.R, Button.L)
        clock.advanceBy(210)
        requireButtons(Button.EAST, Button.SOUTH)
        router.up(2)
        requireButtons(Button.SOUTH)
        router.up(3)
        requireButtons()
    }

    @Test fun cancellingOneFingerStopsItsMacroAndLeavesOtherButtonsHeld() = with(Game()) {
        down(1, a)
        down(2)
        requireButtons(Button.EAST, Button.R)
        router.cancelPointer(2)
        requireButtons(Button.EAST)
        router.up(1)
        clock.advanceBy(5_000)
        requireButtons()
    }

    @Test fun consecutiveIdenticalStepsHaveAnObservableRelease() = with(Game(listOf(Button.R))) {
        down(2)
        router.up(2)
        clock.advanceBy(80)
        requireButtons()
        clock.advanceBy(40)
        requireButtons(Button.R)
        clock.advanceBy(80)
        requireButtons()
    }

    @Test fun aRapidRetriggerRestartsWithoutAnOldTimerChangingTheNewRun() = with(Game()) {
        down(2)
        router.up(2)
        clock.advanceBy(30)
        down(6)
        requireButtons()
        clock.advanceBy(40)
        requireButtons(Button.R)
        clock.advanceBy(120)
        requireButtons(Button.EAST)
        router.up(6)
        clock.advanceBy(80)
        requireButtons()
    }
}
