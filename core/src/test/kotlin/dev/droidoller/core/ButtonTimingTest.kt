package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class ButtonTimingTest {
    private val clock = TestInputScheduler()
    private val l = Control("l", ControlKind.BUTTON, .3f, .5f, .10f, "L/Item", Button.L, pressure = true,
        volumeKeys = setOf(VolumeKey.UP))
    private val dpad = Control("dpad", ControlKind.DPAD, .7f, .5f, .10f)
    private val edges = mutableListOf<Int>()
    private val input = InputState(Profile("test", "Test", listOf(l, dpad)), clock, { clock.now }) { edges += it }
    private val router = PointerRouter(input, clock)
    private val volume = VolumeButtons(input, clock)

    private fun touchL(id: Int = 1) = router.down(id, 240f, 250f, .6f, 800f, 500f)

    @Test fun shortTouchTapIsVisibleAndRetainsPressureAfterLift() {
        assertEquals(l, touchL())
        router.up(1)
        assertEquals(0, input.heldButtons)
        assertEquals(153, input.snapshot.pressures[9])
        clock.advanceBy(34)
        assertTrue(input.snapshot.pressed(Button.L))
        clock.advanceBy(1)
        assertEquals(listOf(Button.L.bit, 0), edges)
        assertEquals(0, input.snapshot.pressures[9])
    }

    @Test fun rapidVolumeAndTouchAlternationHasTwoObservablePressesInEitherOrder() {
        touchL()
        router.up(1)
        clock.advanceBy(5)
        volume.down(VolumeKey.UP)
        volume.up(VolumeKey.UP)
        clock.advanceBy(29)
        assertEquals(listOf(Button.L.bit), edges)
        clock.advanceBy(1)
        assertEquals(listOf(Button.L.bit, 0), edges)
        clock.advanceBy(16)
        assertFalse(input.snapshot.pressed(Button.L))
        clock.advanceBy(1)
        assertTrue(input.snapshot.pressed(Button.L))
        clock.advanceBy(35)
        assertEquals(listOf(Button.L.bit, 0, Button.L.bit, 0), edges)
    }

    @Test fun overlapFromTwoRealSourcesStaysHeldUntilBothRelease() {
        volume.down(VolumeKey.UP)
        touchL()
        router.up(1)
        clock.advanceBy(100)
        assertEquals(listOf(Button.L.bit), edges)
        volume.up(VolumeKey.UP)
        assertEquals(listOf(Button.L.bit, 0), edges)
    }

    @Test fun cancellingTouchOrResettingNeverLeavesAPendingPress() {
        touchL()
        router.cancelPointer(1)
        assertEquals(listOf(Button.L.bit, 0), edges)
        touchL()
        router.up(1)
        touchL()
        router.up(1)
        router.cancel()
        clock.advanceBy(200)
        assertEquals(listOf(Button.L.bit, 0, Button.L.bit, 0), edges)
    }

    @Test fun movingAcrossDpadImmediatelyReplacesThePreviousDirection() {
        assertEquals(dpad, router.down(1, 535f, 250f, 1f, 800f, 500f))
        assertTrue(input.snapshot.pressed(Button.LEFT))
        router.move(1, 585f, 250f, 1f)
        assertEquals(Button.RIGHT.bit, input.snapshot.buttons)
    }

    @Test fun wideButtonRegistersTouchesOnTheDrawnEdgeOutsideTheCircle() {
        val bounds = l.bounds(800f, 500f)
        val x = bounds.x + 48f
        val y = bounds.y + 15f
        assertFalse(bounds.contains(x, y))
        assertEquals(l, router.down(1, x, y, 1f, 800f, 500f))
        assertTrue(input.snapshot.pressed(Button.L))
    }

    @Test fun veryFastBurstsAreBoundedAndReturnToTheLatestState() {
        repeat(25) {
            touchL()
            router.up(1)
        }
        clock.advanceBy(500)
        assertEquals(0, input.snapshot.buttons)
        assertTrue(edges.size in 2..6)
        touchL()
        assertEquals(Button.L.bit, input.snapshot.buttons)
    }
}
