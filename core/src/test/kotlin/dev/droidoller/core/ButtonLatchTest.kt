package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class ButtonLatchTest {
    private val latch = Control("trailing-item", ControlKind.BUTTON, .20f, .30f, .10f,
        button = Button.L, tapToHold = true)
    private val normal = latch.copy(id = "item", x = .70f, tapToHold = false)
    private val face = normal.copy(id = "face", x = .83f, button = Button.EAST)
    private val clock = TestInputScheduler()
    private val profile = Profile("test", "Test", listOf(latch, normal, face), swipeButtons = true)
    private val input = InputState(profile, clock, { clock.now })
    private val router = PointerRouter(input, clock)

    @Test fun latchSurvivesLiftAndOtherTouchesUntilTappedAgain() {
        down(1, latch)
        assertHeld(Button.L.bit)
        router.up(1)
        clock.advanceBy(100)
        down(2, face)
        assertHeld(Button.L.bit or Button.EAST.bit)
        router.up(2)
        clock.advanceBy(35)
        assertHeld(Button.L.bit)
        down(1, latch)
        assertHeld(0)
        router.up(1)
        assertHeld(0)
    }

    @Test fun ordinaryDuplicateReleasesAndPressesAgainEvenWhenLiftedDuringTheGap() {
        down(1, latch)
        router.up(1)
        clock.advanceBy(100)
        input.frame { down(2, normal) }
        assertEquals(Button.L.bit, input.heldButtons)
        assertFalse(input.snapshot.pressed(Button.L))
        router.move(2, 701f, 151f, .5f)
        router.up(2)
        clock.advanceBy(16)
        assertHeld(0)
        clock.advanceBy(1)
        assertEquals(0, input.heldButtons)
        assertTrue(input.snapshot.pressed(Button.L))
        clock.advanceBy(35)
        assertHeld(0)
    }

    @Test fun onlyTheControlOwningTheLatchIsHighlightedAsLatched() {
        val anotherLatch = normal.copy(tapToHold = true)
        input.setProfile(profile.copy(controls = listOf(latch, anotherLatch, normal.copy(id = "ordinary", x = .5f))))
        val ordinary = input.profile.controls.last()
        down(1, ordinary)
        assertHeld(Button.L.bit)
        assertFalse(input.isLatched(latch))
        assertFalse(input.isLatched(anotherLatch))
        router.up(1)
        clock.advanceBy(100)
        down(2, latch)
        router.up(2)
        assertHeld(Button.L.bit)
        assertTrue(input.isLatched(latch))
        assertFalse(input.isLatched(anotherLatch))
        clock.advanceBy(100)
        down(3, ordinary)
        assertFalse(input.isLatched(latch))
    }

    @Test fun swipingOntoOrdinaryDuplicateReplaysOnceAndKeepsThePrimaryButtonHeld() {
        down(1, latch)
        router.up(1)
        clock.advanceBy(100)
        down(2, face)
        router.move(2, 700f, 150f, 1f)
        assertEquals(Button.EAST.bit, input.snapshot.buttons)
        router.move(2, 710f, 150f, .5f)
        clock.advanceBy(17)
        assertHeld(Button.EAST.bit or Button.L.bit)
        router.move(2, 800f, 450f, 1f)
        clock.advanceBy(35)
        assertHeld(Button.EAST.bit)
    }

    @Test fun releasingLatchLeavesAnIndependentSourceHeld() {
        input.button("volume-up", Button.L)
        down(1, latch)
        router.up(1)
        down(2, normal)
        assertHeld(Button.L.bit)
        clock.advanceBy(100)
        input.release("volume-up")
        assertHeld(Button.L.bit)
        router.up(2)
        assertHeld(0)
    }

    @Test fun cancellingPointerClearsItsLatchAndCancellingTouchesClearsReleasedLatches() {
        down(1, latch)
        router.cancelPointer(1)
        assertHeld(0)
        down(2, latch)
        router.up(2)
        assertHeld(Button.L.bit)
        router.cancelTouches()
        assertHeld(0)
        clock.advanceBy(100)
        assertHeld(0)
    }

    @Test fun faceLatchRequiresDirectTouchAndRollCanReleaseItsOrdinaryDuplicate() {
        val toggleA = latch.copy(button = Button.EAST)
        val b = normal.copy(button = Button.SOUTH)
        input.setProfile(profile.copy(controls = listOf(toggleA, b, face), swipeButtons = false, rollButtons = true))
        down(1, toggleA)
        router.up(1)
        clock.advanceBy(100)
        down(2, b)
        router.move(2, 830f, 150f, 1f)
        assertEquals(Button.EAST.bit, input.heldButtons)
        clock.advanceBy(35)
        assertHeld(Button.EAST.bit)
        router.move(2, 200f, 150f, 1f)
        clock.advanceBy(35)
        assertHeld(0)
        router.up(2)
        down(1, toggleA)
        router.up(1)
        router.cancel()
        assertHeld(0)
    }

    @Test fun aDirectionalLatchAlsoGetsOneFreshPress() {
        val held = latch.copy(button = Button.UP)
        val duplicate = normal.copy(button = Button.UP)
        input.setProfile(profile.copy(controls = listOf(held, duplicate)))
        down(1, held)
        router.up(1)
        assertHeld(Button.UP.bit)
        down(2, duplicate)
        router.up(2)
        assertHeld(0)
        clock.advanceBy(17)
        assertTrue(input.snapshot.pressed(Button.UP))
        clock.advanceBy(35)
        assertHeld(0)
    }

    @Test fun aCancelledDuplicateDoesNotLeaveAPendingReplay() {
        down(1, latch)
        router.up(1)
        clock.advanceBy(100)
        input.frame { down(2, normal) }
        router.cancelPointer(2)
        clock.advanceBy(100)
        assertHeld(0)
    }

    private fun down(id: Int, control: Control) {
        assertEquals(control, router.down(id, control.x * 1000f, control.y * 500f, 1f, 1000f, 500f))
    }

    private fun assertHeld(buttons: Int) {
        assertEquals(buttons, input.heldButtons)
        assertEquals(buttons, input.snapshot.buttons)
    }
}
