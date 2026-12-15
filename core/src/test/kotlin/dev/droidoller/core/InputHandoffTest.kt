package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class InputHandoffTest {
    @Test fun onlyTouchFrameChangesAreTimestamped() {
        val input = InputState(Presets.profiles.first())
        input.button("volume", Button.L)
        assertEquals(-1L, input.snapshot.touchEventMillis)
        input.frame(100) { input.button("touch", Button.R) }
        assertEquals(100L, input.snapshot.touchEventMillis)
        input.sensor(MotionSample(micros = 10))
        assertEquals(100L, input.snapshot.touchEventMillis)
        input.frame(105) { input.button("second-finger", Button.R) }
        assertEquals(100L, input.snapshot.touchEventMillis)
        input.clear()
        assertEquals(-1L, input.snapshot.touchEventMillis)
    }

    @Test fun firstSendWinsAndAnIdleOrResetReadoutReturnsNoSample() {
        var now = 106L
        val timing = InputHandoff { now }
        val snapshot = PadState(touchEventMillis = 100)
        assertNull(timing.latestMillis())
        timing.sent(snapshot)
        assertEquals(6L, timing.latestMillis())
        now += 50
        timing.sent(snapshot)
        timing.sent(PadState())
        assertEquals(6L, timing.latestMillis())
        now += 2_000
        assertNull(timing.latestMillis())
        timing.sent(PadState(touchEventMillis = now - 5))
        assertEquals(5L, timing.latestMillis())
        timing.clear()
        timing.sent(PadState(touchEventMillis = now - 1))
        assertNull(timing.latestMillis())
    }
}
