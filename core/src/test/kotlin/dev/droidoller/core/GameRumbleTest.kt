package dev.droidoller.core

import org.junit.Assert.*
import org.junit.Test

class GameRumbleTest {
    @Test fun briefPeakStillPlaysIfTransportStoppedBeforeRendering() {
        val input = RumbleInput()
        val motor = GameRumble()
        input.record(95)
        input.record(0)
        val peak = motor.update(40, 0, input.takePeak(), .65f)!!
        assertTrue(peak > 0)
        val tail = motor.update(80, 0, input.takePeak(), .65f)!!
        assertTrue(tail in 1 until peak)
        assertEquals(0, motor.update(240, 0, 0, .65f))
        assertFalse(motor.vibrating)
        assertNull(motor.update(280, 0, 0, .65f))
    }

    @Test fun quietEffectsReceiveGainWithoutBoostingTheLoudestReportPastTheSlider() {
        val quiet = GameRumble().update(1, 1, 0, .65f)!!
        val medium = GameRumble().update(1, 64, 0, .65f)!!
        val loud = GameRumble().update(1, 255, 0, .65f)!!
        assertTrue(quiet >= 25)
        assertTrue(medium > quiet)
        assertTrue(loud > medium)
        assertEquals(166, loud)
        assertEquals(255, GameRumble().update(1, 255, 0, 1f))
    }

    @Test fun steadyOrNearlySteadyReportsDoNotRestartTheMotorEachTick() {
        val motor = GameRumble()
        val initial = motor.update(0, 48, 0, 1f)!!
        for (time in 40L..240L step 40L) {
            assertNull(motor.update(time, 49, 0, 1f))
        }
        assertTrue(motor.update(280, 49, 0, 1f)!! >= initial)
        assertNull(motor.update(320, 48, 0, 1f))
    }

    @Test fun silenceStaysSilentAndClearingStopsWithoutATail() {
        val motor = GameRumble()
        assertNull(motor.update(0, 0, 0, 1f))
        assertTrue(motor.update(40, 95, 0, 1f)!! > 0)
        assertTrue(motor.clear())
        assertFalse(motor.vibrating)
        assertNull(motor.update(80, 0, 0, 1f))
        assertFalse(motor.clear())
    }

    @Test fun hardwareWithoutAmplitudeControlKeepsOneStableMotorEffect() {
        val motor = GameRumble()
        assertEquals(255, motor.update(0, 4, 0, .65f, false))
        assertNull(motor.update(40, 200, 0, .65f, false))
        assertNull(motor.update(80, 0, 0, .65f, false))
        assertEquals(0, motor.update(240, 0, 0, .65f, false))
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

    @Test fun peanutsAppliesGainAndDecayBeforeTheSquareRoot() {
        val motor = GameRumble()
        val playback = RumblePlayback.PEANUTS
        assertNull(motor.update(0, 5, 0, 1f, playback = playback))
        assertEquals(111, motor.update(40, 0, 64, .75f, playback = playback))
        val tail = (80L..240L step 40).map { motor.update(it, 0, 0, .75f, playback = playback) }
        assertEquals(listOf(86, 66, 51, 40, 0), tail)
        assertNull(motor.update(280, 0, 0, .75f, playback = playback))
    }

    @Test fun peanutsSustainsQuietRumbleAndRenewsAfterOneSecond() {
        val motor = GameRumble()
        val playback = RumblePlayback.PEANUTS
        assertEquals(2_000L, playback.pulseMillis)
        for (time in 0L..3_000L step 40L) {
            val amplitude = motor.update(time, 18, 0, 1f, playback = playback)
            if (time % 1_000L == 0L) assertEquals(68, amplitude) else assertNull(amplitude)
            assertTrue(motor.vibrating)
        }
        assertTrue(motor.clear())
        assertNull(motor.update(3_040, 0, 0, 1f, playback = playback))
    }

    @Test fun peanutsKeepsTheMotorActiveBetweenRepeatedWeakPeaksAndStopsAfterSilence() {
        val motor = GameRumble()
        val playback = RumblePlayback.PEANUTS
        for (time in 0L..1_200L step 40L) {
            val peak = if (time % 120L == 0L) 32 else 0
            motor.update(time, 0, peak, .75f, playback = playback)
            assertTrue(motor.vibrating)
        }
        for (time in 1_240L..1_360L step 40L) motor.update(time, 0, 0, .75f, playback = playback)
        assertFalse(motor.vibrating)
    }
}
