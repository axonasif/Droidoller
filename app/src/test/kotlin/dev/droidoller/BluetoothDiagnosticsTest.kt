package dev.droidoller

import android.bluetooth.BluetoothAdapter
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class BluetoothDiagnosticsTest {
    @Test fun returningFromAndroidPairingResumesTheRegisteredPadWhileManageOwnsFocus() {
        val access = BluetoothForeground.active(resumed = true, activityFocused = false, pickerOpen = true)
        assertEquals(BluetoothForeground.PICKER, access)
        assertTrue(checkNotNull(access).canResume(registered = true))
        assertFalse(access.canResume(registered = false))
    }

    @Test fun newHidRegistrationStillWaitsForTheActivityWindow() {
        assertNull(BluetoothForeground.active(resumed = false, activityFocused = true, pickerOpen = true))
        assertNull(BluetoothForeground.active(resumed = true, activityFocused = false, pickerOpen = false))
        val access = BluetoothForeground.active(resumed = true, activityFocused = true, pickerOpen = false)
        assertEquals(BluetoothForeground.ACTIVITY, access)
        assertTrue(checkNotNull(access).canResume(registered = false))
    }

    @Test fun startFromManageWaitsUntilTheActivityCanShowSystemPrompts() {
        fun next(windowReady: Boolean, promptOpen: Boolean, permitted: Boolean) = BluetoothStartAction.next(
            windowReady, promptOpen, permitted, BluetoothAdapter.STATE_OFF, enableAccepted = false,
        )
        assertEquals(BluetoothStartAction.WAIT, next(windowReady = false, promptOpen = false, permitted = false))
        assertEquals(BluetoothStartAction.REQUEST_PERMISSION, next(windowReady = true, promptOpen = false, permitted = false))
        assertEquals(BluetoothStartAction.WAIT, next(windowReady = true, promptOpen = true, permitted = true))
        assertEquals(BluetoothStartAction.REQUEST_ENABLE, next(windowReady = true, promptOpen = false, permitted = true))
    }

    @Test fun startRegistersOnceTheRadioTurnsOnWithoutReopeningTheEnablePrompt() {
        fun next(radio: Int, accepted: Boolean) = BluetoothStartAction.next(
            windowReady = true, promptOpen = false, permissionGranted = true, radio = radio, enableAccepted = accepted,
        )
        assertEquals(BluetoothStartAction.WAIT_FOR_RADIO, next(BluetoothAdapter.STATE_TURNING_OFF, false))
        assertEquals(BluetoothStartAction.WAIT_FOR_RADIO, next(BluetoothAdapter.STATE_OFF, true))
        assertEquals(BluetoothStartAction.WAIT_FOR_RADIO, next(BluetoothAdapter.STATE_TURNING_ON, true))
        assertEquals(BluetoothStartAction.REGISTER, next(BluetoothAdapter.STATE_ON, true))
        assertEquals(BluetoothStartAction.REGISTER, next(BluetoothAdapter.STATE_ON, false))
    }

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

    @Test fun guidedRecoveryPrecedesRestartAfterAnUnconfirmedRegistration() {
        val timeout = HidStartupFailure.REGISTRATION_TIMEOUT
        assertEquals("Android did not confirm Bluetooth gamepad registration.", timeout.message)
        assertTrue(timeout.terminalMessage.endsWith("Try Fix Bluetooth. Restart your phone if recovery fails."))
        assertTrue(BluetoothStatus(BluetoothState.ERROR, startupFailure = timeout).canRecoverRegistration)
        assertTrue(BluetoothStatus(BluetoothState.OFF, startupFailure = timeout).canRecoverRegistration)
        assertFalse(BluetoothStatus(BluetoothState.STARTING, startupFailure = timeout).canRecoverRegistration)
        assertEquals(HidStartupFailure.PERMISSION.message, HidStartupFailure.PERMISSION.terminalMessage)
        assertEquals(HidStartupFailure.REGISTRATION_REJECTED.message, HidStartupFailure.REGISTRATION_REJECTED.terminalMessage)
    }

    @Test fun guidedRecoveryWaitsForRadioAndScanningToTurnOff() {
        val off = BluetoothRecoveryStep.TURN_OFF_RADIO
        val scan = BluetoothRecoveryStep.TURN_OFF_SCANNING
        val enable = BluetoothRecoveryStep.ENABLE_RADIO
        assertEquals(off, off.afterSettings(radioOff = false, scanning = false))
        assertEquals(scan, off.afterSettings(radioOff = true, scanning = true))
        assertEquals(scan, scan.afterSettings(radioOff = true, scanning = true, confirmed = true))
        assertEquals(enable, scan.afterSettings(radioOff = true, scanning = false))
        assertEquals(enable, off.afterSettings(radioOff = true, scanning = false))
    }

    @Test fun unknownOriginalScanningRequiresUserConfirmation() {
        val off = BluetoothRecoveryStep.TURN_OFF_RADIO
        val check = BluetoothRecoveryStep.CHECK_SCANNING
        val scan = BluetoothRecoveryStep.TURN_OFF_SCANNING
        val enable = BluetoothRecoveryStep.ENABLE_RADIO
        assertEquals(check, off.afterSettings(radioOff = true, scanning = null))
        assertEquals(check, check.afterSettings(radioOff = true, scanning = false))
        assertEquals(off, check.afterSettings(radioOff = false, scanning = null))
        assertEquals(scan, scan.afterSettings(radioOff = true, scanning = null))
        assertEquals(enable, scan.afterSettings(radioOff = true, scanning = null, confirmed = true))
    }

    @Test fun repairRestoresOnlyScanningThatWasOriginallyEnabled() {
        val restore = BluetoothRecoveryStep.RESTORE_SCANNING
        assertNull(BluetoothRecoveryStep.afterRepair(scanningWasOn = false, scanning = false))
        assertNull(BluetoothRecoveryStep.afterRepair(scanningWasOn = true, scanning = true))
        assertEquals(restore, BluetoothRecoveryStep.afterRepair(scanningWasOn = true, scanning = false))
        assertEquals(restore, BluetoothRecoveryStep.afterRepair(scanningWasOn = true, scanning = null))
        assertEquals(restore, restore.afterSettings(radioOff = false, scanning = false, confirmed = true))
        assertNull(restore.afterSettings(radioOff = false, scanning = true))
        assertEquals(restore, restore.afterSettings(radioOff = false, scanning = null))
        assertNull(restore.afterSettings(radioOff = false, scanning = null, confirmed = true))
    }

    @Test fun hostManagementStaysAvailableDuringReconnectAndWhileConnected() {
        val mac = BluetoothHost("00:00:00:00:00:01", "Mac")
        val anotherHost = BluetoothHost("00:00:00:00:00:02", "Laptop")
        val ready = BluetoothStatus(BluetoothState.READY).withHosts(listOf(mac, anotherHost), listOf(mac.address))
        val connecting = ready.copy(state = BluetoothState.CONNECTING, host = mac.name)
        assertTrue(connecting.canManageHosts)
        assertEquals(ready.paired, connecting.paired)
        assertEquals(listOf(mac), connecting.recent)

        val connected = connecting.copy(state = BluetoothState.CONNECTED)
            .withHosts(listOf(mac, anotherHost), listOf(anotherHost.address, "unpaired", mac.address))
        assertTrue(connected.canManageHosts)
        assertEquals(listOf(anotherHost, mac), connected.recent)
        assertEquals(BluetoothState.CONNECTED, connected.state)
        assertEquals(mac.name, connected.host)
        assertFalse(BluetoothStatus(BluetoothState.STARTING).canManageHosts)
        assertFalse(BluetoothStatus(BluetoothState.ERROR).canManageHosts)
    }

    @Test fun pairingShowsOnlyDevicesAddedSinceDiscoveryStarted() {
        val previous = BluetoothHost("00:00:00:00:00:01", "Existing device")
        val recent = BluetoothHost("00:00:00:00:00:02", "Recent device")
        val newHost = BluetoothHost("00:00:00:00:00:03", "New device")
        val existingAddresses = setOf(previous.address, recent.address)
        val status = BluetoothStatus(BluetoothState.READY).withHosts(listOf(previous, recent), listOf(recent.address))
        assertTrue(status.devicesPairedSince(existingAddresses).isEmpty())

        val refreshed = status.withHosts(listOf(previous.copy(name = "Renamed"), newHost), listOf(recent.address))
        assertEquals(listOf(newHost), refreshed.devicesPairedSince(existingAddresses))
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
