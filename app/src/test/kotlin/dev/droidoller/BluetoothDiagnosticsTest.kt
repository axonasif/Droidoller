package dev.droidoller

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class BluetoothDiagnosticsTest {
    @Test fun missingRegistrationConfirmationRecoversTwiceAndThenWaitsForANewStart() {
        val recovery = HidStartupRecovery()
        assertEquals(1, recovery.attempt)
        assertEquals(750L, recovery.nextDelay(HidStartupFailure.REGISTRATION_TIMEOUT))
        assertEquals(2, recovery.attempt)
        assertEquals(1_500L, recovery.nextDelay(HidStartupFailure.REGISTRATION_REJECTED))
        assertEquals(3, recovery.attempt)
        assertNull(recovery.nextDelay(HidStartupFailure.SERVICE_LOST))
        recovery.reset()
        assertEquals(1, recovery.attempt)
        assertNull(recovery.nextDelay(HidStartupFailure.PERMISSION))
        assertEquals(750L, recovery.nextDelay(HidStartupFailure.PROXY_TIMEOUT))
    }

    @Test fun journalKeepsTheNewestEventsAcrossRelaunchAndMirrorsOneLinePerEvent() {
        var saved = ""
        var mirrored = ""
        val clock = { Instant.parse("2026-12-15T14:27:18Z") }
        val journal = BluetoothJournal("", { saved = it }, { mirrored = it }, clock)
        repeat(130) { journal.record("HID attempt event $it") }
        assertEquals(120, journal.entries.value.size)
        assertEquals("2026-12-15T14:27:18Z  HID attempt event 10", journal.entries.value.first())
        assertEquals("HID attempt event 129", mirrored)

        val restart = BluetoothJournal(saved, { saved = it }, { mirrored = it }, clock)
        assertEquals(journal.entries.value, restart.entries.value)
        restart.record("Registration callback\nreceived")
        assertEquals(120, saved.lines().size)
        assertEquals("Registration callback received", mirrored)
        assertEquals("2026-12-15T14:27:18Z  Registration callback received", restart.entries.value.last())
    }
}
