# Droidoller

Droidoller turns an Android phone into a wireless touchscreen gamepad. It sends DSU/Cemuhook 1001 over UDP directly to an emulator on the local network. Each phone has its own address and controller identity, so two phones can both serve slot 0 on port 26760. Bluetooth mode sends controller input and receives Switch-compatible rumble from supported hosts.

Droidoller is built with native Kotlin and Jetpack Compose Material 3. Gameplay uses an immersive, AMOLED-black native touch surface. The app runs on Android 8.0 and later, compiles against the stable Android 17.2 SDK, and targets Android 17 behavior. Android 17 requires Nearby devices access for local UDP. The app uses local storage and works without internet access, accounts or a desktop companion.

## Install Droidoller

- On the project’s GitHub page, open **Releases** and download the signed APK. If a signed release is unavailable, open **Actions → Android**, choose a successful run, download **Droidoller-debug** from **Artifacts**, and extract `app-debug.apk`. GitHub may require you to sign in for artifact downloads.
- On your Android phone, open the APK and allow installation from that source if Android asks. Droidoller requires Android 8.0 or later. Bluetooth mode requires Android 9 or later and a phone that supports the Bluetooth HID Device profile.
- Droidoller 1.4.4 has a new Android app identity and installs separately from earlier builds. To bring over a controller layout, export its profile from the earlier app and import the JSON under **Profiles** in Droidoller. Future signed Droidoller releases can update this installation in place.

## Bluetooth reconnect

Open **Play → Bluetooth → Start Bluetooth**. Turn on **Automatically reconnect** to reconnect to the most recently used host that is still paired. It is on by default and runs when Bluetooth gamepad mode starts or when you return after switching apps or unlocking the phone. **Recent hosts** shows successful connections, newest first. **All paired devices** lets you connect manually. Android can release the gamepad connection when the app is in the background. If a host is asleep or declines a reconnect, wake it and select it manually.

## Choose a connection

| What you want to do | Setup |
| --- | --- |
| Play Astris on a Mac, including two-phone Mario Kart | [Wi-Fi DSU in Astris](docs/macos.md#astris-over-wi-fi-dsu). The phone hosts the connection and Astris connects directly. |
| Play a Mac game that expects a regular gamepad | [Bluetooth on macOS](docs/macos.md#bluetooth-on-macos). If the game does not list the phone, see the virtual-controller options in the guide. |
| Get game rumble in Astris over Bluetooth | [OpenJoystickDriver Bluetooth setup](docs/macos.md#bluetooth-with-openjoystickdriver). |
| Use Wi-Fi with a Mac game that expects a regular gamepad | [Mac Wi-Fi gamepad bridge](docs/macos.md#wi-fi-gamepad-bridge). |
| Play Dolphin or Cemu on a Mac, Windows PC, or Linux PC | [Dolphin and Cemu setup](docs/other-hosts.md). |
| Use the phone for gyro while a separate controller handles buttons | [Motion-only DSU in Ryujinx](docs/other-hosts.md#motion-only-dsu-in-ryujinx). |
| Check whether the computer can see the phone over Wi-Fi | [Test DSU without an emulator](docs/other-hosts.md#test-dsu-without-an-emulator). |

### Start the Wi-Fi DSU server on Android

1. Put the phone and computer on the same local network. A phone hotspot can also work. The connection can run without internet access.
2. In Droidoller, open **Play**, select **Wi-Fi DSU** and choose a profile. **Standard gamepad** is a good starting point. Use **Local connection → Start server** to copy the address first, or tap **Start & play** to start the server and enter gameplay together. On Android 17, allow **Nearby devices** if asked.
3. Copy the address under **Local connection**, or tap the address at the top of the gameplay screen. For `192.168.1.105:26760`, enter `192.168.1.105` as the host and `26760` as the port in the computer’s DSU client. Use **slot 0** if the client asks. Use the actual address and port shown on your phone.
4. Open the client and check for **1 subscribed** on the phone. **Listening** means Droidoller is waiting for a client. Tap **Play** if you started the server from the connection panel, then move a stick and verify it registers in the client’s controller settings.
5. Use **Exit** to leave gameplay. To end the Wi-Fi connection, tap **Stop server** under **Local connection** or **Settings → Network**.

The Android phone is the DSU server. The computer is the client, whether it runs an emulator directly, the optional Mac bridge, or the Python diagnostic tool. Each phone uses its own IP address. Two phones can both use UDP port **26760** and **slot 0**.

### Connect Astris on your Mac

Open **Astris → Settings → Input → Player 1**. Choose **DSU Controller** as the input and enter the phone’s IP address and UDP port. Select **slot 0** if asked, then choose the emulated controller type, such as **Pro Controller**. For a second phone, repeat under **Player 2** with its own IP address. See the [macOS guide](docs/macos.md) for pairing over Bluetooth, receiving rumble through OpenJoystickDriver, and using a virtual Xbox controller over Wi-Fi.

## Interface previews

![Preview of the full-screen Combined racing controls](docs/combined-racing-preview.png)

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

In **Settings → Layout**, **Snap to grid** aligns centers on a square grid. Set **Spacing** to 8, 12, 16, 24 or 32 dp. A guide and, with touch haptics enabled, a tick indicate each new grid position. Pinch a selected control to resize it directly on the canvas. Use **Mirror** to move the layout to the other hand. Add buttons, sticks or D-pads, and duplicate them for alternate touch positions. Where controls overlap, the last drawn visible control owns a direct touch. The editor can show and select hidden controls. Use **Save** to apply changes to gameplay. Import and export use versioned JSON through Android’s file picker. Imports are limited to 256 KiB and 48 controls. Droidoller creates a new profile ID on import.

### Button gestures

Open the layout editor and choose **Settings → Layout → Button gestures**. With **Hold and swipe**, hold a regular button such as **A**, then slide onto **B** or **R** without lifting your thumb. A stays held and the second button follows your thumb. With **Roll between face buttons**, slide from A to B to switch the held button. The space between two close face buttons can press both, and a small drift at the edge keeps a held button steady. Shoulders and macros use a direct press in Roll mode. **Direct press** keeps the initial control held until lift. In every mode, lifting your thumb leaves inputs from other fingers active.

### Game rumble

In **Settings → Feedback → Game rumble**, turn on **Bluetooth rumble** or **DSU rumble**, depending on which connection you selected on Play. Use **Test vibration** to check the phone motor. Touch haptics have their own switch. The Wi-Fi bridge supports the optional DSU motor extension. Direct DSU game rumble from Astris remains unverified. If a DSU client checked motor support before you enabled rumble, reconnect it.

In **Settings → Feedback → Game rumble → Rumble playback**, **Immersive** is the default. It preserves brief peaks, combines both Bluetooth motors and frequency bands, and uses the same vibration envelope for DSU’s scalar motor signal. **Direct** uses the strongest incoming motor level and the earlier Droidoller envelope. Older settings adopt **Immersive** on upgrade. Choose **Direct** to keep the earlier behavior.

Compare **Nonzero rumble reports** under **Diagnostics → Bluetooth HID** before and after reproducing a missing effect. Use the corresponding DSU counter for the Wi-Fi bridge. When the count stays flat, no active motor command reached Droidoller during that interval. **Last nonzero level** shows the strongest band in the latest positive input on a 0–255 scale. Both playback modes require the host to send the effect.

### Volume buttons and touch haptics

Use **Settings → Feedback → Volume button mappings** to assign either physical key during gameplay. Droidoller sends new button presses promptly. After merging touch and hardware inputs, it keeps brief taps visible for 35 ms and separates rapid taps on the same logical button with a 17 ms release. A button held by either source stays held until both sources release it. The D-pad follows direction changes immediately. For touch feedback, higher **Haptic intensity** settings increase pulse duration and, on supported phones, amplitude.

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

Droidoller uses standard, unauthenticated, unencrypted UDP. Use a trusted LAN. The listener runs while the app is visible, clears input when focus is lost, and stops when the app goes into the background. It resumes listening when the app returns if the server was previously enabled.

## Diagnostics

Use the touchscreen layout in **Diagnostics** to compare raw physical joystick positions with the logical stick plots, button indicators and trigger values. Combined mode shows the active owner and group output. The network panel shows the subscription count, last registration time, cadence, and packet totals. Run the Python client from a second device to inspect the actual bytes arriving on the network.

## Build and test

Use JDK 21 and an up-to-date Android Studio with stable SDK Platform **37.2** and Build Tools **37.0.0**. Open the repository as an Android Studio project, or run the wrapper from the project root.

```sh
sdkmanager "platforms;android-37.2" "build-tools;37.0.0" "platform-tools"
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is under `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions validates the wrapper, runs tests and lint, and uploads the debug APK. A version tag such as `v1.4.4` also builds the optimized APK. With signing configured, the workflow publishes the signed APK and SHA-256 checksum under GitHub Releases. [Maintainer release instructions](docs/releasing.md)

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

## Compatibility and testing

Wi-Fi DSU sends buttons, sticks, triggers and native motion to full-input clients. Motion-only clients read the sensor fields. Bluetooth gamepad support depends on the phone and host, and game rumble depends on the host sending a compatible signal. The [verification notes](docs/verification.md) list what has been tested and where device testing is still needed.

See the [third-party license and source notes](docs/references.md). Droidoller is released under the [MIT License](LICENSE).
