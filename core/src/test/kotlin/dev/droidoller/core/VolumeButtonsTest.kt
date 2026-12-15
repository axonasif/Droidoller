package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class VolumeButtonsTest {
    private val scheduler = TestInputScheduler()
    private val changes = mutableListOf<Int>()
    private val preset = Presets.baseline("standard")
    private val l = preset.controls.first { it.button == Button.L }.copy(volumeKeys = setOf(VolumeKey.UP))
    private val r = preset.controls.first { it.button == Button.R }.copy(volumeKeys = setOf(VolumeKey.DOWN))
    private val input = InputState(preset.copy(controls = listOf(l, r)), scheduler, { scheduler.now }) { changes += it }
    private val volume = VolumeButtons(input, scheduler)

    @Test fun shortTapPublishesPressImmediatelyAndKeepsItThroughTwo60HzTicks() {
        volume.down(VolumeKey.UP)
        assertEquals(listOf(Button.L.bit), changes)
        volume.up(VolumeKey.UP)
        scheduler.advanceBy(33)
        assertTrue(input.snapshot.pressed(Button.L))
        scheduler.advanceBy(2)
        assertEquals(listOf(Button.L.bit, 0), changes)
    }

    @Test fun sustainedPressReleasesImmediatelyAndDoesNotRetriggerOnRepeat() {
        volume.down(VolumeKey.UP)
        scheduler.advanceBy(80)
        volume.down(VolumeKey.UP)
        assertEquals(listOf(Button.L.bit), changes)
        volume.up(VolumeKey.UP)
        assertFalse(volume.owns(VolumeKey.UP))
        assertEquals(listOf(Button.L.bit, 0), changes)
    }

    @Test fun sameMappingRemainsHeldWhenOneSourceLetsGo() {
        input.button("volume.24", Button.L)
        volume.down(VolumeKey.UP)
        volume.up(VolumeKey.UP)
        scheduler.advanceBy(20)
        volume.down(VolumeKey.UP)
        scheduler.advanceBy(20)
        input.release("volume.24")
        assertTrue(input.snapshot.pressed(Button.L))
        volume.up(VolumeKey.UP, cancelled = true)
        assertFalse(input.snapshot.pressed(Button.L))
        scheduler.advanceBy(100)
        assertEquals(listOf(Button.L.bit, 0), changes)
    }

    @Test fun clearingCancelsPendingReleasesForBothVolumeKeys() {
        volume.down(VolumeKey.UP)
        volume.down(VolumeKey.DOWN)
        volume.up(VolumeKey.UP)
        input.frame {
            volume.clear()
            input.clear()
        }
        assertFalse(volume.owns(VolumeKey.UP))
        assertFalse(volume.owns(VolumeKey.DOWN))
        assertEquals(0, input.snapshot.buttons)
        scheduler.advanceBy(100)
        assertEquals(listOf(Button.L.bit, Button.L.bit or Button.R.bit, 0), changes)
    }

    @Test fun androidTouchCancellationLeavesTheVolumeButtonHeld() {
        val touchA = Control("a", ControlKind.BUTTON, .25f, .5f, .08f, button = Button.EAST)
        val macro = Control("macro", ControlKind.BUTTON, .75f, .5f, .08f, button = Button.R,
            macro = ButtonMacro(listOf(Button.ZR)))
        input.setProfile(input.profile.copy(controls = listOf(touchA, macro, l)))
        val router = PointerRouter(input, scheduler)
        volume.down(VolumeKey.UP)
        router.down(1, 200f, 250f, 1f, 800f, 500f)
        router.down(2, 600f, 250f, 1f, 800f, 500f)
        router.up(2)
        assertEquals(Button.L.bit or Button.EAST.bit or Button.R.bit, input.snapshot.buttons)
        router.cancelTouches()
        scheduler.advanceBy(200)
        assertEquals(Button.L.bit, input.snapshot.buttons)
        volume.up(VolumeKey.UP)
        assertEquals(0, input.snapshot.buttons)
    }

    @Test fun oneKeyActivatesAllItsAssignmentsOnlyInTheActiveProfile() {
        input.setProfile(input.profile.copy(controls = listOf(l, r.copy(volumeKeys = setOf(VolumeKey.UP)))))
        volume.down(VolumeKey.UP)
        assertEquals(Button.L.bit or Button.R.bit, input.snapshot.buttons)
        volume.up(VolumeKey.UP)
        scheduler.advanceBy(35)
        assertEquals(0, input.snapshot.buttons)
        input.setProfile(preset)
        assertFalse(volume.isMapped(VolumeKey.UP))
        volume.down(VolumeKey.UP)
        assertFalse(volume.owns(VolumeKey.UP))
        assertEquals(0, input.snapshot.buttons)
    }

    @Test fun aVolumeKeyCanStartAMacroAndHoldItsFinalOutput() {
        val control = l.copy(macro = ButtonMacro(listOf(Button.EAST), tapMillis = 60))
        input.setProfile(preset.copy(controls = listOf(control)))
        volume.down(VolumeKey.UP)
        assertTrue(input.snapshot.pressed(Button.L))
        scheduler.advanceBy(100)
        assertTrue(input.snapshot.pressed(Button.EAST))
        scheduler.advanceBy(100)
        assertTrue(input.snapshot.pressed(Button.EAST))
        volume.up(VolumeKey.UP)
        assertEquals(0, input.snapshot.buttons)
    }

    @Test fun aHardwareLatchSurvivesTouchCancellationAndReplaysOnItsDuplicateKey() {
        val latch = l.copy(tapToHold = true)
        val duplicate = r.copy(button = Button.L)
        input.setProfile(preset.copy(controls = listOf(latch, duplicate)))
        val router = PointerRouter(input, scheduler)
        volume.down(VolumeKey.UP)
        volume.up(VolumeKey.UP)
        router.cancelTouches()
        assertTrue(input.snapshot.pressed(Button.L))
        scheduler.advanceBy(100)
        volume.down(VolumeKey.DOWN)
        volume.up(VolumeKey.DOWN)
        assertFalse(input.snapshot.pressed(Button.L))
        scheduler.advanceBy(17)
        assertTrue(input.snapshot.pressed(Button.L))
        scheduler.advanceBy(35)
        assertFalse(input.snapshot.pressed(Button.L))
    }
}
