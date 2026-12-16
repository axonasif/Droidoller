---
name: droidoller-bluetooth-debugging
description: Diagnose Droidoller Bluetooth HID registration, pairing, reconnect, missing game input, or weak or missing rumble on Android and host systems such as macOS and OpenJoystickDriver.
---

# Debug Droidoller Bluetooth

Use the current [host setup and recovery guide](../../../docs/macos.md#if-something-is-missing) for user-facing steps. Main entry points are `BluetoothPad.kt`, `BluetoothDiagnostics.kt`, the Bluetooth lifecycle in `MainActivity.kt`, and the protocol code in `core`.

## Capture the failure before changing the radio

1. Record Droidoller version and application ID, phone model and Android version, host OS, game and input path. Distinguish direct Bluetooth from Bluetooth through OpenJoystickDriver. Record which action triggers the issue, such as accepting Android's enable prompt, returning from lock, changing hosts, or starting a game.
2. Reproduce once and use **Diagnostics → Bluetooth HID → Bluetooth event log → Copy log** or **Export .txt**. The app's bounded journal covers radio state, HID registration callbacks, and host transitions. Use it before asking for broader system logs.
3. If the journal lacks the system-side cause and ADB is available, collect a short trace covering the reproduction. Keep raw captures local and redact device names and addresses before sharing excerpts.

```sh
adb logcat -v threadtime -T 1 DroidollerHID:I '*:S'
adb shell dumpsys bluetooth_manager > droidoller-bluetooth-service.txt
```

The tag-filtered capture shows the app's view. To inspect Android's own Bluetooth tags, capture just the reproduction window without the app-only tag filter and find lines matching the same timestamps. Collect the service dump before toggling Bluetooth or restarting the phone.

## Determine which step failed

| Evidence | Next check |
| --- | --- |
| HID proxy or permission failure | Check Nearby devices permission, the adapter state, and whether the foreground app gets the HID service proxy. |
| `registerApp returned true`, then registration callback timeout | The platform accepted the API call. Look for the callback and the system service state before troubleshooting pairing. Test with Bluetooth already on and with the app's enable prompt. |
| HID registers, then drops on lock or app switch | Test resume with auto-reconnect on and off. Check retry count, the saved host, whether the host is awake, and whether a manual host switch interrupts the old attempt. Verify the first input after reconnect. |
| Android shows connected, game sees no controller | Confirm host-side HID input first. On macOS use `hidutil list` and the host's input tester. With OpenJoystickDriver, verify both the physical input and the virtual gamepad selected by the game. The Bluetooth settings device label alone does not establish HID visibility. |
| Input works, rumble is missing or too short | Test the phone motor locally, then invoke host test rumble if available. Compare Android's rumble command and nonzero counts before and after an isolated effect. A host can accept input while sending no output. |

On a registration timeout use **Play → Fix Bluetooth** with the tester's consent. The observed recovery sequence on the affected Samsung was turning Bluetooth off, temporarily disabling Bluetooth scanning under Android Location services, and returning to Droidoller to use Android's enable prompt. Check that the Play card offers to restore scanning if it was on. Test scanning initially on, initially off, and cancellation after changing it. Re-test the same scenario before attributing the cause. Restart is the fallback after guided recovery.

When rumble reports arrive but feel different, compare the same isolated action on both paths. Correlate the arrival time, nonzero level, stop reports, and pauses. This distinguishes host output or forwarding from Android's playback. A counter delta shows that reports arrived. Compare duration and strength on a physical phone.

## Re-test the boundary you changed

```sh
./gradlew :app:testDebugUnitTest --tests '*Bluetooth*'
./gradlew :core:test --tests '*SwitchHidTest' --tests '*GameRumbleTest'
```

Use an Android phone and the relevant host for HID registration, pairing, reconnect, and vibration tests. Report those independently from JVM tests. For retry fixes, verify the current attempt limits in code and test fresh start, retry, failure text, manual stop, and resume. For supported host paths, test input and rumble separately.
