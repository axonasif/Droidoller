package dev.droidoller

import android.bluetooth.BluetoothAdapter
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small app-owned journal. Callers record lifecycle events and API outcomes, never host identifiers. */
internal class BluetoothJournal(
    saved: String,
    private val persist: (String) -> Unit,
    private val mirror: (String) -> Unit = {},
    private val now: () -> Instant = Instant::now,
) {
    private val events = MutableStateFlow(saved.takeLast(MAX_EVENTS * MAX_LINE)
        .lineSequence().filter { it.isNotBlank() }.map { it.take(MAX_LINE) }.toList().takeLast(MAX_EVENTS))
    val entries = events.asStateFlow()

    @Synchronized
    fun record(event: String) {
        val detail = event.replace('\n', ' ').replace('\r', ' ').take(MAX_LINE - 36)
        val recent = (events.value + "${now()}  $detail").takeLast(MAX_EVENTS)
        events.value = recent
        persist(recent.joinToString("\n"))
        mirror(detail)
    }

    private companion object {
        const val MAX_EVENTS = 120
        const val MAX_LINE = 240
    }
}

internal enum class HidStartupFailure(val message: String, val retryable: Boolean = true) {
    PROXY_UNAVAILABLE("Android could not open the Bluetooth HID service."),
    PROXY_TIMEOUT("Android did not connect to the Bluetooth HID service."),
    FOREGROUND_TIMEOUT("Android did not make Droidoller ready to register in the foreground."),
    REGISTRATION_REJECTED("Android refused Bluetooth gamepad registration."),
    REGISTRATION_TIMEOUT("Android did not confirm Bluetooth gamepad registration."),
    REGISTRATION_LOST("Android stopped Bluetooth gamepad mode."),
    SERVICE_LOST("Android disconnected the Bluetooth HID service."),
    PERMISSION("Allow Nearby devices to use Bluetooth gamepad mode.", retryable = false);

    val terminalMessage: String
        get() = if (this == REGISTRATION_TIMEOUT) "$message Try Fix Bluetooth. Restart your phone if recovery fails." else message
}

internal enum class BluetoothRecoveryStep {
    TURN_OFF_RADIO, CHECK_SCANNING, TURN_OFF_SCANNING, ENABLE_RADIO, STARTING_GAMEPAD, RESTORE_SCANNING;

    fun afterSettings(radioOff: Boolean, scanning: Boolean?, confirmed: Boolean = false): BluetoothRecoveryStep? =
        when (this) {
            RESTORE_SCANNING -> if (scanning == true || scanning == null && confirmed) null else this
            ENABLE_RADIO, STARTING_GAMEPAD -> this
            CHECK_SCANNING -> if (radioOff) this else TURN_OFF_RADIO
            else -> when {
                !radioOff -> TURN_OFF_RADIO
                scanning == false -> ENABLE_RADIO
                scanning == true -> TURN_OFF_SCANNING
                this == TURN_OFF_SCANNING && confirmed -> ENABLE_RADIO
                this == TURN_OFF_SCANNING -> this
                else -> CHECK_SCANNING
            }
        }

    companion object {
        fun afterRepair(scanningWasOn: Boolean, scanning: Boolean?): BluetoothRecoveryStep? =
            if (scanningWasOn && scanning != true) RESTORE_SCANNING else null
    }
}

internal enum class BluetoothStartAction {
    WAIT, REQUEST_PERMISSION, REQUEST_ENABLE, WAIT_FOR_RADIO, REGISTER;

    companion object {
        fun next(windowReady: Boolean, promptOpen: Boolean, permissionGranted: Boolean,
            radio: Int, enableAccepted: Boolean,
        ): BluetoothStartAction = when {
            !windowReady || promptOpen -> WAIT
            !permissionGranted -> REQUEST_PERMISSION
            radio == BluetoothAdapter.STATE_ON -> REGISTER
            enableAccepted || radio == BluetoothAdapter.STATE_TURNING_ON || radio == BluetoothAdapter.STATE_TURNING_OFF ->
                WAIT_FOR_RADIO
            else -> REQUEST_ENABLE
        }
    }
}

internal enum class BluetoothForeground {
    ACTIVITY, PICKER;

    fun canResume(registered: Boolean) = this == ACTIVITY || registered

    companion object {
        fun active(resumed: Boolean, activityFocused: Boolean, pickerOpen: Boolean): BluetoothForeground? = when {
            !resumed -> null
            pickerOpen -> PICKER
            activityFocused -> ACTIVITY
            else -> null
        }
    }
}

/** The initial attempt and one automatic retry share a budget. A manual retry or a new foreground session resets it. */
internal class HidStartupRecovery {
    var attempt = 1
        private set

    fun reset() { attempt = 1 }

    fun nextDelay(failure: HidStartupFailure): Long? {
        if (!failure.retryable || attempt >= MAX_ATTEMPTS) return null
        attempt++
        return 750L
    }

    companion object {
        const val MAX_ATTEMPTS = 2
    }
}
