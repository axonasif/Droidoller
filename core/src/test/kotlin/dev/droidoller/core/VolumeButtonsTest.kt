package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class VolumeButtonsTest {
    private val scheduler = TestInputScheduler()
    private val changes = mutableListOf<Int>()
    private val input = InputState(Presets.baseline("standard"), scheduler, { scheduler.now }) { changes += it }
    private val volume = VolumeButtons(input)

    @Test fun shortTapPublishesPressImmediatelyAndKeepsItThroughTwo60HzTicks() {
        volume.down(24, Button.L)
        assertEquals(listOf(Button.L.bit), changes)
        volume.up(24)
        scheduler.advanceBy(33)
        assertTrue(input.snapshot.pressed(Button.L))
        scheduler.advanceBy(2)
        assertEquals(listOf(Button.L.bit, 0), changes)
    }

    @Test fun sustainedPressReleasesImmediatelyAndDoesNotRetriggerOnRepeat() {
        volume.down(24, Button.L)
        scheduler.advanceBy(80)
        volume.down(24, Button.L)
        assertEquals(listOf(Button.L.bit), changes)
        volume.up(24)
        assertFalse(volume.owns(24))
        assertEquals(listOf(Button.L.bit, 0), changes)
    }

    @Test fun sameMappingRemainsHeldWhenOneSourceLetsGo() {
        input.button("volume.24", Button.L)
        volume.down(24, Button.L)
        volume.up(24)
        scheduler.advanceBy(20)
        volume.down(24, Button.L)
        scheduler.advanceBy(20)
        input.release("volume.24")
        assertTrue(input.snapshot.pressed(Button.L))
        volume.up(24, cancelled = true)
        assertFalse(input.snapshot.pressed(Button.L))
        scheduler.advanceBy(100)
        assertEquals(listOf(Button.L.bit, 0), changes)
    }

    @Test fun clearingCancelsPendingReleasesForBothVolumeKeys() {
        volume.down(24, Button.L)
        volume.down(25, Button.R)
        volume.up(24)
        input.frame {
            volume.clear()
            input.clear()
        }
        assertFalse(volume.owns(24))
        assertFalse(volume.owns(25))
        assertEquals(0, input.snapshot.buttons)
        scheduler.advanceBy(100)
        assertEquals(listOf(Button.L.bit, Button.L.bit or Button.R.bit, 0), changes)
    }

    @Test fun androidTouchCancellationLeavesTheVolumeButtonHeld() {
        val touchA = Control("a", ControlKind.BUTTON, .25f, .5f, .08f, button = Button.EAST)
        val macro = Control("macro", ControlKind.BUTTON, .75f, .5f, .08f, button = Button.R,
            macro = ButtonMacro(listOf(Button.ZR)))
        input.setProfile(input.profile.copy(controls = listOf(touchA, macro)))
        val router = PointerRouter(input, scheduler)
        volume.down(24, Button.L)
        router.down(1, 200f, 250f, 1f, 800f, 500f)
        router.down(2, 600f, 250f, 1f, 800f, 500f)
        router.up(2)
        assertEquals(Button.L.bit or Button.EAST.bit or Button.R.bit, input.snapshot.buttons)
        router.cancelTouches()
        scheduler.advanceBy(200)
        assertEquals(Button.L.bit, input.snapshot.buttons)
        volume.up(24)
        assertEquals(0, input.snapshot.buttons)
    }
}
