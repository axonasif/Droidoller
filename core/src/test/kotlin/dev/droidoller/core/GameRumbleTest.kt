package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class GameRumbleTest {
    private fun GameRumble.direct(now: Long, level: Int, peak: Int, gain: Float, amplitudeControl: Boolean = true) =
        update(now, level, peak, gain, amplitudeControl, RumblePlayback.DIRECT)

    @Test fun briefPeakStillPlaysIfTransportStoppedBeforeRendering() {
        val input = RumbleInput()
        val motor = GameRumble()
        input.record(95)
        input.record(0)
        val peak = motor.direct(40, 0, input.takePeak(), .65f)!!
        assertTrue(peak > 0)
        val tail = motor.direct(80, 0, input.takePeak(), .65f)!!
        assertTrue(tail in 1 until peak)
        assertEquals(0, motor.direct(240, 0, 0, .65f))
        assertFalse(motor.vibrating)
        assertNull(motor.direct(280, 0, 0, .65f))
    }

    @Test fun quietEffectsReceiveGainWithoutBoostingTheLoudestReportPastTheSlider() {
        val quiet = GameRumble().direct(1, 1, 0, .65f)!!
        val medium = GameRumble().direct(1, 64, 0, .65f)!!
        val loud = GameRumble().direct(1, 255, 0, .65f)!!
        assertTrue(quiet >= 25)
        assertTrue(medium > quiet)
        assertTrue(loud > medium)
        assertEquals(166, loud)
        assertEquals(255, GameRumble().direct(1, 255, 0, 1f))
    }

    @Test fun steadyOrNearlySteadyReportsDoNotRestartTheMotorEachTick() {
        val motor = GameRumble()
        val initial = motor.direct(0, 48, 0, 1f)!!
        for (time in 40L..240L step 40L) {
            assertNull(motor.direct(time, 49, 0, 1f))
        }
        assertTrue(motor.direct(280, 49, 0, 1f)!! >= initial)
        assertNull(motor.direct(320, 48, 0, 1f))
    }

    @Test fun silenceStaysSilentAndClearingStopsWithoutATail() {
        val motor = GameRumble()
        assertNull(motor.direct(0, 0, 0, 1f))
        assertTrue(motor.direct(40, 95, 0, 1f)!! > 0)
        assertTrue(motor.clear())
        assertFalse(motor.vibrating)
        assertNull(motor.direct(80, 0, 0, 1f))
        assertFalse(motor.clear())
    }

    @Test fun hardwareWithoutAmplitudeControlKeepsOneStableMotorEffect() {
        val motor = GameRumble()
        assertEquals(255, motor.direct(0, 4, 0, .65f, false))
        assertNull(motor.direct(40, 200, 0, .65f, false))
        assertNull(motor.direct(80, 0, 0, .65f, false))
        assertEquals(0, motor.direct(240, 0, 0, .65f, false))
    }

    @Test fun diagnosticsCountDistinctNonzeroReportsAndTrackTheLastLevel() {
        val input = RumbleInput()
        input.record(60, playbackLevel = 100)
        input.record(4)
        input.record(0)
        input.record(80, retainPeak = false)
        assertEquals(3L, input.nonzeroReports)
        assertEquals(80, input.lastNonzeroLevel)
        assertEquals(100, input.takePeak())
        assertEquals(0, input.takePeak())
        input.reset()
        assertEquals(0L, input.nonzeroReports)
        assertEquals(0, input.lastNonzeroLevel)
    }

    @Test fun immersiveAppliesGainAndDecayBeforeTheSquareRoot() {
        val motor = GameRumble()
        val playback = RumblePlayback.IMMERSIVE
        assertNull(motor.update(0, 5, 0, 1f))
        assertEquals(111, motor.update(40, 0, 64, .75f, playback = playback))
        val tail = (80L..240L step 40).map { motor.update(it, 0, 0, .75f, playback = playback) }
        assertEquals(listOf(86, 66, 51, 40, 0), tail)
        assertNull(motor.update(280, 0, 0, .75f, playback = playback))
    }

    @Test fun immersiveSustainsQuietRumbleAndRenewsAfterOneSecond() {
        val motor = GameRumble()
        val playback = RumblePlayback.IMMERSIVE
        assertEquals(2_000L, playback.pulseMillis)
        for (time in 0L..3_000L step 40L) {
            val amplitude = motor.update(time, 18, 0, 1f, playback = playback)
            if (time % 1_000L == 0L) assertEquals(68, amplitude) else assertNull(amplitude)
            assertTrue(motor.vibrating)
        }
        assertTrue(motor.clear())
        assertNull(motor.update(3_040, 0, 0, 1f, playback = playback))
    }

    @Test fun immersiveKeepsTheMotorActiveBetweenRepeatedWeakPeaksAndStopsAfterSilence() {
        val motor = GameRumble()
        val playback = RumblePlayback.IMMERSIVE
        for (time in 0L..1_200L step 40L) {
            val peak = if (time % 120L == 0L) 32 else 0
            motor.update(time, 0, peak, .75f, playback = playback)
            assertTrue(motor.vibrating)
        }
        for (time in 1_240L..1_360L step 40L) motor.update(time, 0, 0, .75f, playback = playback)
        assertFalse(motor.vibrating)
    }
}
