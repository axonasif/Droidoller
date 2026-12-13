# NexusPad

NexusPad turns an Android phone into a wireless touchscreen gamepad. It sends DSU/Cemuhook 1001 over UDP directly to an emulator on the local network. Each phone has its own address and controller identity, so two phones can both serve slot 0 on port 26760. An experimental Bluetooth mode can also send controller input and receive Switch-compatible rumble from supported hosts.

NexusPad is built with native Kotlin and Jetpack Compose Material 3. Gameplay uses an immersive, AMOLED-black native touch surface. The app runs on Android 8.0 and later, compiles against the stable Android 17.2 SDK, and targets Android 17 behavior. Android 17 requires Nearby devices access for local UDP. The app uses local storage and works without internet access, accounts or a desktop companion.

## Interface previews

These illustrations show the Play screen and Combined racing layout. They use the app’s control positions and colors.

![Interface preview of the Play screen and Standard gamepad layout](docs/home-preview.png)

![Interface preview of the full-screen Combined racing controls](docs/combined-racing-preview.png)

![NexusPad 1.0.2 Controller settings on an Android 15 emulator](docs/controller-settings.png)

## Install and play

1. Download `NexusPad-<version>-release.apk` from the latest [GitHub release](https://github.com/github-activity/NexusPad/releases). Development builds are available as **NexusPad-debug** in GitHub Actions.
2. Open the APK on the phone and allow installation from that source if Android asks. With the APK in your current directory, run `adb install -r NexusPad-1.4.3-release.apk` for USB installation. Use signed release APKs to upgrade an existing release installation and retain its profiles.
3. Join the same Wi-Fi network as the emulator, or connect the emulator to the phone’s hotspot. Launch NexusPad in landscape.
4. On **Play**, choose a profile and tap **Start & play**. On Android 17, grant Nearby devices access. You can also start the server from **Local connection**.
5. Copy the local address and enter it in the emulator. The default UDP port is **26760** and the controller slot is **0**. **Listening** means the server is ready for an emulator to subscribe.
6. Tap **Exit** to leave immersive gameplay. **Stop server** is available under **Local connection** and **Settings → Network**.

### Astris with two Android phones

Astris first lists full DSU controller input in release **1.0.32**. Labels and placement can vary between releases. This setup uses the manual-IP workflow described by Astris users. The project’s verification section records the tests performed here. [Astris release changelog](https://github.com/V380-Ori/Astris.Binaries/blob/main/CHANGELOG.md)

1. Install NexusPad on both Android phones.
2. Connect both phones and the Mac to the same local network.
3. Start the DSU server on each phone.
4. Copy the two phone IP addresses from NexusPad.
5. Open Astris controller settings.
6. Set **Player 1** to **DSU Controller**.
7. Manually enter the first phone’s IP address.
8. Set UDP port **26760**, or the custom port shown on that phone.
9. Select controller slot **0** if Astris exposes a slot selector. NexusPad advertises a single active controller per address.
10. Choose the emulated controller type, such as a **Pro Controller** for a full layout, and check the bindings in Astris.
11. Repeat for **Player 2**, using the second phone’s IP address. Both phones can use port **26760**, slot **0**.
12. Open Mario Kart 8 Deluxe, confirm both pads can join, and set up local multiplayer in the game.

A full-input DSU client uses the buttons, pressure and analog stick fields along with motion. A motion-only DSU client reads the sensor fields and requires another supported input device for buttons and sticks. Tilt-to-stick steering works with any client that consumes the configured DSU stick axis.

### Bluetooth gamepad and rumble

Bluetooth mode needs Android 9 or later and a phone that implements the Bluetooth HID Device profile.

1. On NexusPad’s **Play** screen, select **Bluetooth**, then tap **Start Bluetooth**. Grant Nearby devices access if prompted.
2. Tap **Make discoverable** and accept the system prompt. On the Mac, open **System Settings → Bluetooth**, find the phone or **Wireless Gamepad**, and pair it. Keep NexusPad open. For an existing pairing, select the Mac in NexusPad’s paired-device list or connect from the Mac.
3. When NexusPad shows **Bluetooth connected**, select the Bluetooth gamepad in the emulator’s regular controller list. Open the profile bindings and check the axes and buttons. Tap **Play** on the phone.
4. Under **Settings → Feedback → Game rumble**, check **Bluetooth rumble** and set the intensity. Back in gameplay, trigger an in-game rumble effect. **Diagnostics → Bluetooth HID** counts rumble reports received from the host. **Test vibration** checks the phone motor locally.

Rumble requires the host to recognize the controller’s Switch-compatible protocol and send its motor reports. The public Android HID API lets NexusPad set the HID service name and descriptor, while the Android system supplies the Bluetooth vendor and product identity. macOS or SDL can classify the phone as a generic gamepad, in which case input may work without rumble. Physical Bluetooth pairing and rumble with Astris and Ryujinx are unverified. Each phone connects to one host. Bluetooth mode sends four analog stick axes and digital buttons, including ZL and ZR. Tilt steering still works through the mapped stick axis. Native motion and analog trigger pressure are available through Wi-Fi DSU.

Astris uses Apple's GameController framework for Bluetooth controllers. While NexusPad shows **Bluetooth connected**, check **System Settings → Game Controllers** if that panel appears. A phone can appear in `hidutil list` and work in a browser tester even when the panel is missing or omits the phone. Use **Wi-Fi DSU** in Astris in either case. [Maintainer explanation](https://github.com/V380-Ori/Astris.Binaries/issues/195#issuecomment-5441391987) · [Generic HID support request](https://github.com/V380-Ori/Astris.Binaries/issues/293)

The optional **Mac gamepad bridge** receives the phone's Wi-Fi DSU stream and presents a virtual Xbox controller through the signed OpenJoystickDriver component. It also forwards game rumble back to NexusPad. [Mac bridge setup](tools/README-macos-bridge.md)

When direct Bluetooth input already works through **Generic HID** in OpenJoystickDriver, the optional rumble mod for OpenJoystickDriver 0.8.0 adds Switch-compatible motor output without changing the input path. [Direct Bluetooth rumble setup](tools/README-ojd-rumble.md)

For SDL-based emulators such as Ryujinx, try the SDL mapping helper if macOS sees the phone in `hidutil list` but the emulator leaves it out. Keep NexusPad open with **Bluetooth connected** and quit the emulator before using `--launch`.

```sh
python3 tools/macos_sdl_pad.py --app /Applications/Ryujinx.app --launch
```

The helper uses the emulator's bundled SDL library to read the actual joystick identifier, verify the four axes, 14 buttons and D-pad hat, and report whether SDL exposes rumble. It launches one emulator session with a mapping for that identifier. The default vendor and product target is `0075:0100`, observed on a Galaxy S24 Ultra. For another phone, pass its IDs with `--vid-pid VVVV:PPPP`. Omit `--launch` to inspect the device without starting the emulator. An SDL mapping provides input bindings. Bluetooth rumble still depends on hardware identification and driver support.

## Controller profiles

| Preset | Layout |
| --- | --- |
| Standard gamepad | Independent left and right sticks, D-pad, Nintendo face buttons, shoulders, triggers, plus/minus, stick clicks, Home and Capture |
| Conventional racing | Upper-right steering, lower-right throttle and brake, drift/item on the left, rear-view and pause in the middle |
| Combined racing | Two right-side sticks that each steer and control throttle, with drift and item accessible to the left thumb |
| Tilt steering | Phone tilt for steering, lower-right touch throttle and brake, and the same racing buttons |

All four presets are editable. **Profiles** lets you rename, duplicate, reset or delete profiles. **Restore missing presets** adds built-ins you previously deleted. A profile remembers its controls, appearance, axis routing and motion settings. App settings and calibration are stored locally on the phone.

### Button mappings

The DSU face-button fields are positional. The label style changes the text displayed on the phone. Each button’s logical field can be edited independently.

| Position | Default Nintendo label | Xbox label | DSU packet field | PlayStation position |
| --- | --- | --- | --- | --- |
| East | A | B | A, byte 37 bit 5, pressure byte 50 | Circle |
| South | B | A | B, byte 37 bit 6, pressure byte 49 | Cross |
| North | X | Y | X, byte 37 bit 4, pressure byte 51 | Triangle |
| West | Y | X | Y, byte 37 bit 7, pressure byte 48 | Square |

**+** uses Options, **−** uses Share, **Home** uses the system-button byte, and **Capture** uses the touch-click byte. The emulator determines how these inputs map to its emulated controller. Touch buttons use full pressure by default. The per-button touch-pressure option uses the value reported by Android. Physical pressure resolution varies by device.

### Combined joystick mode

In **Combined racing**, both joysticks route horizontal movement to **Left X** and vertical movement to **Right Y**. The preset is configured for positive Right Y as throttle and negative Right Y as brake. Match the axes and signed directions to your receiving emulator’s bindings. If your existing bindings have the opposite throttle polarity, flip both participating Y inversions or change the corresponding client binding.

| Physical stick | Left/right | Up | Down |
| --- | --- | --- | --- |
| Upper right | Steer left/right | Throttle | Brake |
| Lower right | Steer left/right | Brake | Throttle |

The upper stick’s Y starts uninverted and the lower stick’s Y starts inverted. The conventional and tilt presets also invert their lower throttle stick so a downward pull sends the same positive Right Y. Horizontal input remains consistent across both combined sticks. Diagonals carry steering and throttle/brake at the same time, proportionally. The feature never generates A or B presses.

Set **Combined sticks** in the editor, choose its shared X and Y targets, and mark each participating joystick **Use combined mapping**. Other joysticks retain their own axes. The most recently meaningfully moved group member owns both outputs. Small movement below the ownership threshold leaves the current owner in place. On release the group falls back to a joystick still held, or centers when all are released. If several sources write to the same logical axis, the strongest absolute value wins. Use distinct target axes when you want both dimensions independently.

### Layout editing

Open **Edit layout** from Play or Profiles. Drag controls directly on the full-size canvas. To resize or change a mapping, tap the control and open **Settings → Selected control**. Its settings include radius, label, opacity, color and visibility. Joystick settings also include inversion, deadzone, gain, response curve, travel range, fixed or floating origin, and circular or square normalization.

Switch between **Edit** and **Test** on the same canvas to try unsaved changes at gameplay size. The preview on the Play screen is also interactive and scales the gameplay proportions to fit its panel. Both previews show local input. Gameplay uses the saved layout.

### Stick pickup

A fixed stick accepts a touch just outside its ring and responds from its drawn center as soon as your thumb lands. Enable **Floating origin** in the selected stick’s settings to start from a neutral position wherever your thumb lands nearby. The floating area extends up to 2.5 stick radii. Direct touches on adjacent buttons and the D-pad still work. Once your thumb grabs a stick, it keeps it until lift, even if it travels across another control. **Movement range** adjusts how far you move your thumb to reach full input.

### Layout tools

In **Settings → Layout**, **Snap to grid** aligns centers on a square grid. Set **Spacing** to 8, 12, 16, 24 or 32 dp. A guide and, with touch haptics enabled, a tick indicate each new grid position. Pinch a selected control to resize it directly on the canvas. Use **Mirror** to move the layout to the other hand. Add buttons, sticks or D-pads, and duplicate them for alternate touch positions. Where controls overlap, the last drawn visible control owns a direct touch. The editor can show and select hidden controls. Use **Save** to apply changes to gameplay. Import and export use versioned JSON through Android’s file picker. Imports are limited to 256 KiB and 48 controls. NexusPad creates a new profile ID on import.

### Button gestures

Open the layout editor and choose **Settings → Layout → Button gestures**. With **Hold and swipe**, hold a regular button such as **A**, then slide onto **B** or **R** without lifting your thumb. A stays held and the second button follows your thumb. With **Roll between face buttons**, slide from A to B to switch the held button. The space between two close face buttons can press both, and a small drift at the edge keeps a held button steady. Shoulders and macros use a direct press in Roll mode. **Direct press** keeps the initial control held until lift. In every mode, lifting your thumb leaves inputs from other fingers active.

### Game rumble

Use **Settings → Feedback → Game rumble** to enable **DSU rumble**, adjust its intensity, and test the phone motor. Touch haptics have a separate setting. Game rumble requires a client that sends the unofficial DSU motor messages. Reconnect the client after enabling the option if it already queried motor support. Diagnostics counts rumble commands accepted from subscribed clients. Astris support for the extension remains unverified.

In **Settings → Feedback → Game rumble → Rumble playback**, choose **Peanuts Native · Experimental** to try its Android motor envelope. It applies the slider to the signal before the square-root intensity curve, preserves brief peaks, and uses two-second motor pulses renewed after one second at steady intensity. Over Bluetooth, it combines the energy from both motors and both frequency bands. The DSU extension carries scalar motor levels, so it uses the same envelope on NexusPad’s existing strongest-motor signal. **NexusPad** is the default playback mode and uses the 1.4.2 envelope. Use the same intensity slider setting for both runs to compare the algorithms.

Compare **Nonzero rumble reports** under **Diagnostics → Bluetooth HID** before and after reproducing a missing effect. Use the corresponding DSU counter for the Wi-Fi bridge. When the count stays flat, no active motor command reached NexusPad during that interval. **Last nonzero level** shows the strongest band in the latest positive input on a 0–255 scale. Both playback modes require the host to send the effect.

### Volume buttons and touch haptics

Use **Settings → Feedback → Volume button mappings** to assign either physical key during gameplay. NexusPad sends new button presses promptly. After merging touch and hardware inputs, it keeps brief taps visible for 35 ms and separates rapid taps on the same logical button with a 17 ms release. A button held by either source stays held until both sources release it. The D-pad follows direction changes immediately. For touch feedback, higher **Haptic intensity** settings increase pulse duration and, on supported phones, amplitude.

The four face positions have distinct pulses. Shoulders feel like a firmer bumper, triggers build in strength, and the D-pad uses a short step. Compare them under **Settings → Feedback → Test touch haptics**. To choose a different signature or silence one control, select the button or D-pad in **Edit layout**, then open **Settings → Selected control → Haptic feel**. Use **Test** on the editor canvas to try the result. Phones without amplitude control use pulse timing to distinguish the patterns.

### Button macros

Open **Edit layout**, tap a touchscreen button, and go to **Settings → Selected control**. Turn on **Button macro** in **Button actions**. Its DSU mapping becomes the first output. For **R → A** with Nintendo labels, set **First output** to **R** and **Final output** to **A**, then save the profile.

![The profile editor with R as the first macro output and A as the final output](docs/button-macro.png)

A quick tap plays the entire sequence, including a short tap of the final button. A held touch plays the earlier taps and keeps the final output held until you lift your finger. You can add up to seven follow-up outputs and set the tap length for the sequence. Consecutive steps are separated by a 40 ms release so repeated inputs can register separately. Pressing the same on-screen control again while its sequence is running restarts that sequence. Other touchscreen controls keep their own contributions if they map to the same logical button.

Macros save with the profile and are included in its JSON export. Leaving gameplay or cancelling input clears pending sequences and releases held outputs.

### Motion and tilt calibration

Open **Settings → Controller**. Choose **Disabled**, **Native DSU**, **Tilt steering**, or **Native and tilt**. Tilt steering uses the rotation vector or fused gravity sensor to measure rotation relative to gravity in screen coordinates. Hold the phone reasonably upright. Choose **Start calibration**, hold your comfortable neutral position, then choose **Save neutral**. The game toolbar also offers **Calibrate tilt** when tilt is enabled. **Reset neutral** restores the default upright reference.

Adjust the tilt axis, angular range, gain, deadzone, smoothing and inversion for the selected profile. Native DSU motion uses the accelerometer in g and gyroscope in degrees per second. The app remaps Android coordinates into the current landscape orientation before serializing DSU motion. Flat, face-up neutral corresponds to DSU acceleration `(0, -1, 0)`. The accelerometer timestamp uses Android’s monotonic sensor clock and only advances on new accelerometer samples.

## Network troubleshooting

- **No local IPv4 address.** Check Wi-Fi or hotspot settings. The phone can use a LAN with no internet. Settings lists alternate interface addresses when available.
- **Listening, no subscriptions.** Check the client’s host, UDP port and slot. Allow Nearby devices access on Android 17 and Local Network access for the emulator if macOS requests it. Check the Mac firewall and avoid guest Wi-Fi or access-point isolation.
- **The address changed.** Copy the new address and update the emulator entry. The UDP listener uses the current network interfaces without requiring automatic discovery.
- **Two phones, one responding player.** Check that the two emulator entries use different IP addresses. Start both servers and check subscriptions on each phone.
- **The emulator only receives motion.** Confirm that its DSU backend supports full gamepad input and that controller input is bound to that backend.
- **Steering works but throttle is reversed or unused.** Open **Diagnostics** and check Right Y while moving the stick vertically. Check the emulated controller’s analog bindings and the game’s controls. Use the layout editor to adjust the mapped axis or inversion.
- **The port is already in use.** Stop the other app on the phone or pick a new port in **Settings → Network** and update the emulator.

NexusPad uses standard, unauthenticated, unencrypted UDP. Use a trusted LAN. The listener runs while the app is visible, clears input when focus is lost, and stops when the app goes into the background. It resumes listening when the app returns if the server was previously enabled.

## Diagnostics

Use the touchscreen layout in **Diagnostics** to compare raw physical joystick positions with the logical stick plots, button indicators and trigger values. Combined mode shows the active owner and group output. The network panel shows the subscription count, last registration time, cadence, and packet totals. Run the Python client from a second device to inspect the actual bytes arriving on the network.

## Build and test

Use JDK 21 and an up-to-date Android Studio with stable SDK Platform **37.2** and Build Tools **37.0.0**. Open the repository as an Android Studio project, or run the wrapper from the project root.

```sh
sdkmanager "platforms;android-37.2" "build-tools;37.0.0" "platform-tools"
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is under `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions validates the wrapper, runs tests and lint, and uploads the debug APK. A version tag such as `v1.4.3` also builds the optimized APK and publishes the signed APK and SHA-256 checksum under GitHub Releases. [Maintainer release instructions](docs/releasing.md)

### DSU diagnostic client

```sh
python3 tools/dsu_client.py --host 192.168.1.105 --port 26760 --slot 0 --duration 10
python3 tools/dsu_client.py --host 192.168.1.105 --port 26760 --slot 0 --duration 4 --json
```

Python 3.10 or later suffices. The client requests the DSU version, discovers ports, renews its subscription, verifies CRC32, and decodes button positions, sticks, pressure, triggers, motion and controller counters. Its report includes packet frequency, inter-arrival standard deviation, maximum interval, forward counter gaps, duplicates and reordered packets. These measurements describe UDP arrival timing. Touchscreen-to-game latency requires a separate measurement across the phone, emulator and display.

To exercise the same server on the JVM, start `./gradlew :core:serveFixture --args="26760 125"` and run the client against `127.0.0.1` in another terminal. The fixture server stays up for 20 seconds once ready.

### Protocol and architecture

The `core` module implements the DSUC/DSUS codec and validates magic, version, declared lengths, CRC32, slot IDs and known message payloads. It answers version and slot queries and accepts subscriptions by slot, virtual MAC, or all slots. The virtual MAC is generated at install, persisted and independent of the hardware MAC. The slot reports battery status, model, and the conventional DSU wireless connection code.

One UDP worker owns its selector and buffers. It uses a monotonic deadline and skips missed periods to avoid catch-up bursts. Each pointer event publishes one immutable controller snapshot from the Android input thread. The server serializes a controller frame once per tick and gives each subscriber the same packet number. Renewing a subscription or rebinding the socket within the same server instance preserves packet sequencing. The server tracks up to 16 streams, expires subscriptions after five seconds and limits new requests per second. It sends a neutral snapshot before shutting down when the network permits.

The `app` module hosts Compose screens, the native pointer surface and Android sensors. Each pointer holds its control until release or cancellation, even if the surface changes size. A touch that starts just outside an unoccupied stick can grab it immediately. Profiles with Swipe buttons enabled allow a finger to press a secondary button while holding its original one. Duplicate mappings aggregate by source, and physical axis mapping is tested independently of Android. Profiles use versioned JSON persisted through SharedPreferences. Bluetooth uses the same input snapshot and a separate 60 Hz HID worker. A missing stop report expires after 250 ms, and leaving gameplay or disconnecting clears the motor and controller state. [Protocol and license notes](docs/references.md)

## Verification and limitations

Version 1.4.3 adds a selectable Peanuts Native rumble experiment. JVM tests cover sustained quiet rumble, repeated weak peaks, stop and release behavior, Bluetooth motor mixing, and persistence of the playback selection.

Version 1.4.1 fixes dropped touchscreen taps when a physical volume key and a touchscreen button share the same mapping. Regression tests cover individual short taps, quick alternation in both directions, overlapping holds, cancellation, and taps on the drawn edge of wide buttons. The UDP integration test verifies two separate CRC-checked L presses when a volume tap is followed immediately by a touchscreen tap at 60 Hz.

Version 1.4.2 adds peak retention, quiet-effect gain, and rumble diagnostics. The JVM suite tests short pulses, release timing, amplitude limits, and UDP peak retention. Version 1.4.0 adds experimental Bluetooth HID and Switch-format game rumble. Tests cover both HID input formats, descriptor lengths, initialization replies, malformed packets, vibration enable and stop, and Bluetooth settings persistence.

Version 1.3.2 routes mapped volume keys before the focused view, sends hardware key edges promptly, and protects short taps from falling between packets. It keeps volume buttons held if Android cancels a separate touchscreen gesture. The touch haptic slider now increases pulse duration at higher settings. The 59 automated tests include a CRC-checked UDP test for a brief L tap at 60 Hz and regressions for normal release, repeated keys, and touch cancellation.

Version 1.3.3 adds immediate fixed-stick pickup, a wider floating-stick reach, and configurable haptic signatures. The 62 automated tests cover rim pickup, floating origin, independent release, and haptic profile migration. Stick feel and vibration strength depend on the phone and have not been measured on physical hardware.

Version 1.3 adds adjustable square snapping, pinch resizing, face-button rollover and optional DSU game rumble. Version 1.3.1 uses the final lift coordinates to finish editor drags and pinches. The automated suite covers button overlap, independent finger releases, D-pad diagonals, edge-safe snapping and settings persistence. Independent wire fixtures and UDP tests verify motor discovery, subscription matching, explicit stop, command timeout and server shutdown.

The signed 1.3.1 APK upgraded 1.3.0 on an Android 15 emulator. A drag with different move and lift coordinates landed on the grid line nearest the lift. A two-finger pinch resized the selected control on that same canvas. The Android loopback client verified the A, A+B and B transitions from one rolling thumb while another held steering, followed by neutral on release. It validated 255 DSU frames for that gesture.

The 1.2.0 debug and signed release builds passed 46 JVM tests and Android lint reported zero errors. The new input tests cover holding the original button while entering and leaving other buttons, independent pressure and release for two fingers, steering during a swipe, macro isolation, and saving the option per profile.

On an Android 15 emulator, Edit, Test, and gameplay used the same controller bounds. After enabling and saving Swipe buttons in the editor, an injected two-finger gesture held steering and A, slid onto B and then R, released the buttons, and finally centered steering. The Android loopback client validated the resulting transitions across 293 DSU frames. After exiting gameplay, the Play preview visibly highlighted A while held.

Version 1.1.1 fixes stick capture around the edge of a touch target and preserves active touches through harmless layout changes. It handles Android palm rejection for individual fingers and prevents a non-owning combined stick from clearing the active stick’s output when it returns to center. Diagnostics shows missed scheduling ticks and the longest gap between successful sends since server start. These figures describe the device’s UDP sender. The Python client measures packet arrivals.

For 1.1.1, the debug and optimized release APKs built, all 40 JVM tests passed, and Android lint reported zero errors. Two concurrent Python clients each received 1,247 valid packets in ten seconds at a configured 125 Hz over JVM loopback, with zero counter gaps, reordered packets, or duplicates. The JVM suite also verifies that the same client endpoint can rejoin after expiry and continue receiving increasing packet numbers.

The signed 1.1.1 APK installed over 1.1.0 on an Android 15 emulator. An injected two-finger gesture began just outside the left stick, slid into it, and held A with the second finger. Android loopback received 187 CRC-checked DSU frames covering left and right steering while A was held, continued steering after A was lifted, and neutral after the stick was released. System UI interruptions prevented a valid side-by-side gesture recording on 1.1.0.

The debug and unsigned optimized release APKs built successfully. The debug APK’s signature verified, all 35 JVM tests passed, and Android lint reported zero errors. The JVM suite uses fixed wire fixtures generated from the protocol layout with Python `struct` and `zlib`, plus real UDP sockets for discovery, streaming, concurrent subscribers, timeout and shutdown checks. It also covers pointer cancellation, source aggregation, analog ownership, profile migrations, and macro tap and hold timing. Version 1.0.1 fixes a crash while saving profiles and settings. Version 1.0.2 restores readable text on dark backgrounds, improves controls and compact layouts, and includes contrast regression tests. Version 1.1.0 adds button macros with a holdable final output. A loopback DSU client verified ordered R and A packets, the release between them, and pressure data for both tap and hold. The signed 1.1.0 APK was also installed over 1.0.2 on an Android 15 emulator. An R → A macro configured in the editor produced a short A tap and a held A signal which cleared on release in the received DSU stream. The JVM persistence tests now use Android’s JSON API to check the same calls the app makes on a phone.

The independent Python client received and decoded the expected DSU data across all five rates in four-second JVM loopback runs.

| Configured Hz | Measured Hz | Inter-arrival SD | Counter gaps |
| ---: | ---: | ---: | ---: |
| 60 | 60.03 | 3.191 ms | 0 |
| 100 | 99.59 | 2.923 ms | 0 |
| 125 | 124.54 | 2.266 ms | 0 |
| 200 | 197.85 | 1.412 ms | 0 |
| 250 | 248.78 | 0.929 ms | 0 |

A separate run during release compilation measured 51.74 Hz at a 60 Hz setting, with zero counter gaps. The scheduler skips overdue ticks under load. These measurements describe the host UDP stream.

The cloud Android 17 emulator initially failed its free-disk check. It later started in software mode, but Android’s system process restarted during boot because the system image reported an invalid Advanced Protection feature flag. The package manager could not complete APK installation on that image. The signed 1.0.2 build installed on an Android 15 emulator, where the Play, Profiles, Network and Controller screens were opened and their text was inspected. To reproduce an Android smoke test on a workstation, boot an Android 17 device in Android Studio Device Manager and install the APK with `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Grant Nearby devices when prompted, open the app and start the server. Forward the emulator’s UDP port using `adb emu redir add udp:26760:26760`, then run the Python client against `127.0.0.1`. In Combined racing, hold a diagonal, hold Drift or Item with another touch, and verify in the client that both axes and the independent button appear. Release the owning stick, then leave gameplay and check that the released inputs return to neutral.

- Physical Android phone testing remains outstanding. Astris multiplayer, touchscreen ergonomics, battery life and end-to-end latency require separate device validation.
- Native gyro requires a gyroscope. Tilt steering requires a rotation-vector or fused gravity sensor, and its neutral reference requires an upright hold.
- Standard gamepad data sets the two DSU touch contacts inactive. Rumble uses a single phone vibrator, combining the two virtual motor channels by their strongest intensity.
- Android can reserve system gestures and can ignore an app’s landscape request on large displays. The UI uses safe display insets and normalized control positions.

See the [third-party license and source notes](docs/references.md). NexusPad is released under the [MIT License](LICENSE).
