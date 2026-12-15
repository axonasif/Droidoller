package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class ControllerFeelTest {
    private val a = Control("a", ControlKind.BUTTON, .72f, .5f, .10f, button = Button.EAST)
    private val b = Control("b", ControlKind.BUTTON, .83f, .5f, .10f, button = Button.SOUTH)
    private val r = Control("r", ControlKind.BUTTON, .83f, .22f, .10f, button = Button.R)
    private val profile = Presets.baseline("standard").copy(controls = listOf(a, b, r), swipeButtons = false, rollButtons = true)

    @Test fun oneThumbRollsAcrossFaceButtonsWithAnOverlapAndAQuietGap() {
        val input = InputState(profile)
        val router = PointerRouter(input, TestInputScheduler())
        assertEquals(a, router.down(1, 720f, 250f, 1f, 1000f, 500f))
        assertEquals(Button.EAST.bit, input.snapshot.buttons)
        router.move(1, 660f, 250f, 1f)
        assertEquals(Button.EAST.bit, input.snapshot.buttons)
        assertEquals(b, router.move(1, 775f, 250f, 1f))
        assertEquals(Button.EAST.bit or Button.SOUTH.bit, input.snapshot.buttons)
        router.move(1, 812f, 250f, 1f)
        assertEquals(Button.SOUTH.bit, input.snapshot.buttons)
        router.move(1, 830f, 110f, 1f)
        assertEquals(0, input.snapshot.buttons)
        router.move(1, 830f, 250f, 1f)
        assertEquals(Button.SOUTH.bit, input.snapshot.buttons)
        router.cancelPointer(1)
        assertEquals(PadState(), input.snapshot)
    }

    @Test fun midpointPressAndIndependentFingersReleaseCleanly() {
        val input = InputState(profile)
        val router = PointerRouter(input, TestInputScheduler())
        assertNotNull(router.down(1, 775f, 250f, 1f, 1000f, 500f))
        assertEquals(Button.EAST.bit or Button.SOUTH.bit, input.snapshot.buttons)
        router.down(2, 720f, 250f, 1f, 1000f, 500f)
        router.up(1)
        assertEquals(Button.EAST.bit, input.snapshot.buttons)
        router.cancel()
        assertEquals(PadState(), input.snapshot)
    }

    @Test fun rollKeepsADirectHitOnAnElongatedFaceButtonBesideADuplicate() {
        val wide = b.copy(x = .8f, label = "Brake")
        val duplicate = b.copy(id = "other-brake", x = .8955f, y = .552f)
        val start = r.copy(id = "x", button = Button.NORTH)
        val input = InputState(profile.copy(controls = listOf(wide, duplicate, start)))
        val router = PointerRouter(input, TestInputScheduler())
        assertEquals(start, router.down(1, 830f, 110f, 1f, 1000f, 500f))
        assertEquals(wide, router.move(1, 845f, 276f, 1f))
        assertEquals(Button.SOUTH.bit, input.snapshot.buttons)
    }

    @Test fun dpadHasACenterAndStableTransitionsIntoDiagonals() {
        val diagonal = Button.RIGHT.bit or Button.UP.bit
        assertEquals(0, dpadDirection(.14f, .12f, 0))
        assertEquals(Button.RIGHT.bit, dpadDirection(.9f, .40f, 0))
        assertEquals(diagonal, dpadDirection(.80f, .43f, Button.RIGHT.bit))
        assertEquals(diagonal, dpadDirection(.9f, .40f, diagonal))
        assertEquals(Button.RIGHT.bit, dpadDirection(.9f, .30f, diagonal))
        assertEquals(Button.DOWN.bit, dpadDirection(0f, -.9f, 0))
    }

    @Test fun gridUsesEqualPixelStepsAndKeepsWholeControlsInBounds() {
        assertEquals(480f, snapControlCenter(487f, 960f, 51f, 16f), 0f)
        assertEquals(496f, snapControlCenter(489f, 960f, 51f, 16f), 0f)
        assertEquals(256f, snapControlCenter(249f, 480f, 51f, 16f), 0f)
        assertEquals(64f, snapControlCenter(12f, 960f, 51f, 16f), 0f)
        assertEquals(896f, snapControlCenter(945f, 960f, 51f, 16f), 0f)
        assertEquals(51f, snapControlCenter(12f, 960f, 51f, 0f), 0f)
        assertEquals(50f, snapControlCenter(0f, 100f, 49f, 32f), 0f)
    }
}
