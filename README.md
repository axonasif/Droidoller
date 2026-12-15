# Droidoller

Turn your Android phone into a wireless touchscreen gamepad for a computer. Use Bluetooth for ordinary controller input, or Wi-Fi DSU for compatible emulators. Droidoller works offline, requires no account, and stores your layouts on the phone.

![Droidoller’s landscape touchscreen gamepad](docs/screenshots/gameplay.png)

## Install

Download the signed APK from [GitHub Releases](https://github.com/github-activity/Droidoller/releases). For development builds, download **Droidoller-debug** from a successful [Android workflow run](https://github.com/github-activity/Droidoller/actions/workflows/android.yml) and extract the APK. GitHub may ask you to sign in. Debug builds use a different Android signing key from published releases.

Droidoller supports Android 8.0 and later. Bluetooth gamepad mode needs Android 9 or later and support for Bluetooth HID Device on the phone. Bluetooth is the default where supported. If you’re moving from a build older than 1.4.4, export your layouts from the earlier app and import them under **Profiles**.

## Choose one of three connection methods

### 1. Direct Bluetooth gamepad

Use this with a game or runtime that accepts Droidoller as a Bluetooth HID controller. It works well with NX2Apple on macOS, based on reported use. Similar hosts that accept Bluetooth HID gamepads can use the same setup. [NX2Apple](https://github.com/LNPANDY/NX2Apple)

1. On the phone, choose **Play → Bluetooth → Start Bluetooth**. Allow **Nearby devices** if asked. For the first pairing, tap **Make discoverable**.
2. Pair the phone in the computer’s Bluetooth settings. After pairing, let **Automatically reconnect** try your last host or select it from **Recent hosts**.
3. Once Droidoller shows **Bluetooth connected**, tap **Play** and select the controller in the game or runtime.

[Direct Bluetooth setup on macOS](docs/macos.md#direct-bluetooth-gamepad) · [Windows and Linux](docs/other-hosts.md#regular-games-on-windows-and-linux)

### 2. Bluetooth + OpenJoystickDriver on macOS

Use this when the phone pairs but the game’s controller list expects a controller model it recognizes. OpenJoystickDriver presents Droidoller as a virtual Xbox controller. The input setup runs through the Mac app’s UI.

1. Pair Droidoller over Bluetooth and open the latest **OpenJoystickDriver**. Select the phone under **Controllers**.
2. Choose **Xbox Wireless Controller** as the virtual gamepad kind, or leave it on **Automatic** if it already picks Xbox. In the game, select the virtual Xbox controller.
3. For games that send rumble, the Droidoller rumble mod forwards the effect over Bluetooth.

[Latest OpenJoystickDriver](https://gitlab.com/xte/openjoystickdriver/OpenJoystickDriver/-/releases/permalink/latest) · [Full setup and rumble](docs/macos.md#bluetooth-with-openjoystickdriver)

### 3. Wi-Fi DSU

Use this when your emulator accepts full DSU controller input, as in Cemu, Dolphin and supported Astris builds. Put the phone and computer on the same local network, select **Wi-Fi DSU** in Droidoller and tap **Start server** or **Start & play**. In the emulator, enter the phone’s shown IP address, UDP port **26760** by default, and **slot 0** if requested. Each phone has its own IP, so two players can both use port 26760 and slot 0.

[Wi-Fi DSU setup and troubleshooting](docs/dsu.md) · [Emulator settings](docs/other-hosts.md) · [Astris example](docs/macos.md#astris-over-wi-fi-dsu)

**On a Mac, try Game Mode in fullscreen.** It doubles Bluetooth controller polling and lowers audio latency. If the frame rate drops after a few minutes, switch Game Mode off. NX2Apple documents that some Macs can hold the GPU at a low clock in that mode. [Game Mode setup](docs/macos.md#macos-game-mode)

## Set up your controller

![Droidoller’s Play screen with connection controls and an interactive profile preview](docs/screenshots/play.png)

Pick a standard, racing, or tilt-steering profile. **Edit layout** lets you move controls, resize them, change mappings, and test changes on the same canvas. Game rumble starts at **100%** and touch haptics at **50%**. Adjust either under **Settings → Feedback**.

- [Profiles, button gestures, macros, combined racing sticks and tilt calibration](docs/controller.md)
- [Other connection methods, including the Wi-Fi virtual gamepad bridge and SDL mapping](docs/macos.md#other-macos-methods)
- [DSU diagnostics](docs/dsu.md#diagnostics) · [Building and testing](docs/development.md) · [Maintainer release setup](docs/releasing.md)
- [Compatibility and verification](docs/verification.md) · [Protocol and third-party references](docs/references.md) · [MIT License](LICENSE)
