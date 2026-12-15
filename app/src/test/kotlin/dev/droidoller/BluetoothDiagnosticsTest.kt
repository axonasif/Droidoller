package dev.droidoller

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class BluetoothDiagnosticsTest {
    @Test fun missingRegistrationConfirmationRetriesOnceAndThenWaitsForANewStart() {
        val recovery = HidStartupRecovery()
        assertEquals(1, recovery.attempt)
        assertEquals(750L, recovery.nextDelay(HidStartupFailure.REGISTRATION_TIMEOUT))
        assertEquals(2, recovery.attempt)
        assertNull(recovery.nextDelay(HidStartupFailure.REGISTRATION_REJECTED))
        assertEquals(2, recovery.attempt)
        assertNull(recovery.nextDelay(HidStartupFailure.SERVICE_LOST))
        recovery.reset()
        assertEquals(1, recovery.attempt)
        assertNull(recovery.nextDelay(HidStartupFailure.PERMISSION))
        assertEquals(750L, recovery.nextDelay(HidStartupFailure.PROXY_TIMEOUT))
    }

    @Test fun retryKeepsTheLastErrorUntilBluetoothSucceedsOrIsStopped() {
        val timeout = BluetoothStatus(BluetoothState.ERROR, error = HidStartupFailure.REGISTRATION_TIMEOUT.message)
        val retry = BluetoothStatus(BluetoothState.STARTING).retainingRetryErrorFrom(timeout)
        assertEquals(BluetoothState.STARTING, retry.state)
        assertEquals(timeout.error, retry.error)

        val newFailure = BluetoothStatus(BluetoothState.STARTING, error = HidStartupFailure.SERVICE_LOST.message)
        assertEquals(newFailure, newFailure.retainingRetryErrorFrom(retry))
        assertNull(BluetoothStatus(BluetoothState.READY).retainingRetryErrorFrom(retry).error)
        assertNull(BluetoothStatus().retainingRetryErrorFrom(retry).error)

        val hostFailure = BluetoothStatus(BluetoothState.READY, error = "Could not connect")
        val hostRetry = BluetoothStatus(BluetoothState.CONNECTING).retainingRetryErrorFrom(hostFailure)
        assertEquals(hostFailure.error, hostRetry.error)
        assertNull(BluetoothStatus(BluetoothState.CONNECTED).retainingRetryErrorFrom(hostRetry).error)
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
