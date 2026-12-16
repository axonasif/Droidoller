---
name: droidoller-testing
description: Test Droidoller changes to touch input, controller profiles, DSU, motion, Android UI, or APK builds. Use to reproduce input regressions and verify what reaches a client.
---

# Test Droidoller

Run commands from the repository root. Check [the build guide](../../../docs/development.md) for the current SDK and JDK. Read [verification notes](../../../docs/verification.md) for previously reproduced cases.

## Follow one input through the app

1. Record the APK version and application ID, the active profile, its mapped button or axes, and the selected transport. Reproduce the first failing press, especially after switching a profile from the in-game menu or Profiles. Opening the editor and saving can mask a profile handoff failure.
2. Use **Diagnostics → Live controller input** to compare physical touch positions with logical axes, button states, and combined-stick ownership. If the physical stick stays centered, inspect pointer pickup and cancellation first. If the physical stick moves but the logical output stays centered, check routing, deadzone, and combined ownership. If the logical state is correct, inspect transmission and host bindings.
3. Preserve the event order in the regression test. For a dropped press, check press and release as distinct edges. For a stuck input, also assert the final neutral state. Use a deterministic test clock where timing matters, as in `ButtonTimingTest`.

Pick the narrowest regression case that matches the change.

| Area | Check |
| --- | --- |
| Multitouch and sticks | Steer while pressing a button with a second finger. Lift or cancel the fingers in both orders. Test rim pickup, surface movement, and neutral on focus loss. For combined mode, test diagonal movement, ownership handoff, and fallback with a profile that actually contains two participating sticks. |
| Buttons, macros, and volume keys | Hold one button and swipe onto another. Compare touch and volume-key presses mapped to the same button. Test a brief tap at 60 Hz, release of a latch through its regular duplicate, and a macro's final hold. |
| Profiles and editor | Test a fresh install and an upgrade with saved edits. Check the first press after switching profiles, save and discard, editor/test/gameplay proportions, and restore defaults. Verify that profile imports preserve author, control mappings, and motion settings where the change touches those fields. |
| Sensors and haptics | Test settings and mapping in unit tests. Use a physical phone to calibrate tilt, check landscape orientation, and evaluate the vibrator. |

```sh
./gradlew :core:test --tests '*InputTest'
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## Verify DSU independently

Use `ProtocolTest` for independent wire fixtures and UDP socket coverage. For an independent client, run the fixture server and, once it prints Ready, start the Python client in a second shell. The fixture serves for 20 seconds.

```sh
./gradlew :core:serveFixture --args='26761 125'
python3 tools/dsu_client.py --host 127.0.0.1 --port 26761 --slot 0 --duration 4 --json
```

Expect protocol version 1001, active slot 0, West and ZR pressed, and stick axes near `(-0.50, 0.25, 0.75, -1.00)`. Check invalid packets, counter gaps, duplicates, and reorder counts. To test touch through Android, start Wi-Fi DSU on the device and point the client at the phone's LAN IP. On an emulator with UDP redirection, use `adb emu redir add udp:26760:26760` and point the client at localhost. Use a real second client when testing multiple subscriptions. Measure packet timing without a Gradle build running in parallel.

## Verify the APK and report evidence

- For an Android smoke test, check `adb devices -l` and wait for the selected device's package manager to respond. Install with `adb install -r` if testing an upgrade. Use an emulator or physical device that is actually available. Record boot or installation blockers separately from app failures.
- Before delivering a signed build, inspect package ID and version with `aapt2 dump badging` and verify the certificate with `apksigner verify --print-certs`. If it should upgrade an existing build, compare the certificate to that exact APK and test the upgrade when a device is available. Follow [the release guide](../../../docs/releasing.md) for signing and publication.
- Report JVM tests, lint/build, independent UDP verification, emulator testing, physical phone testing, and host or game testing as separate results. DSU receive rate and jitter describe packet arrivals. The app's touch-to-send indicator measures part of the phone's own input path. Measuring end-to-end latency requires observing the matching game response.
