# Set up Droidoller on macOS

Use [Direct Bluetooth](#direct-bluetooth-gamepad) if the game or runtime accepts the phone as a controller. [OpenJoystickDriver](#bluetooth-with-openjoystickdriver) gives games an Xbox-compatible virtual pad when their input picker omits the phone. For software with full DSU controller input, use the [Wi-Fi DSU guide](dsu.md).

## Direct Bluetooth gamepad

1. **On Android**, open **Play → Bluetooth → Manage** and tap **Start Bluetooth**. Allow **Nearby devices** if asked. Choose **Pair new device** and accept the Android prompt.
2. **On the Mac**, open **System Settings → Bluetooth** and pair the phone under its Bluetooth name or **Wireless Gamepad**. The phone may be listed as a mobile phone. If a keyboard identification prompt opens, close it and continue in the game’s controller list.
3. If the Mac does not connect during pairing, select it in the Droidoller device picker. Once its name appears below the Play controls, tap **Play** and select the controller in the game or runtime.

Droidoller works well over direct Bluetooth in user-reported NX2Apple play. Other games and runtimes can use this path when they accept a Bluetooth HID gamepad. macOS can expose raw gamepad input even when **System Settings → Game Controllers** is absent. [NX2Apple](https://github.com/LNPANDY/NX2Apple) · [Astris maintainer’s notes on generic controllers](https://github.com/V380-Ori/Astris.Binaries/issues/195#issuecomment-5441391987)

**Manage → Automatically reconnect** is on by default. Droidoller tries the most recent still-paired device when Bluetooth gamepad mode starts or you return to the app. It retries that device once after a connection failure. Tap **Play** while reconnecting to open the controller when the connection is ready. To switch, open **Manage** and select another device from **Recent devices** or **Other paired devices**.

## Bluetooth with OpenJoystickDriver

1. [Pair the phone over Bluetooth](#direct-bluetooth-gamepad) and open the latest OpenJoystickDriver. Select the phone under **Controllers**. It may appear under the phone’s name as **Generic HID**.
2. Select **Xbox Wireless Controller** as the virtual gamepad kind. **Automatic** is fine when it already shows **Xbox Wireless Controller**. In the game, select that virtual controller. **Open Input Test** in OpenJoystickDriver shows whether the Mac is receiving the phone’s inputs.
3. For game rumble, use the [Droidoller Bluetooth rumble mod](../tools/README-ojd-rumble.md). The mod was checked for OpenJoystickDriver 0.8.0, the latest public release at the time of writing. Enable rumble in the game and check **Bluetooth rumble** on the phone. **Open Input Test → Test Rumble** checks the path before you launch gameplay.

Keep OpenJoystickDriver running while you play. Button bindings follow positions, so Nintendo and Xbox labels can differ. In Astris, select the virtual pad under **Settings → Input → Player 1 → Input → Controller**, then choose **Xbox Wireless Controller** in its picker. A Droidoller user reported working input and rumble through this path in Astris. [Latest OpenJoystickDriver release](https://gitlab.com/xte/openjoystickdriver/OpenJoystickDriver/-/releases/permalink/latest)

## macOS Game Mode

On a compatible Mac, run the game or emulator in fullscreen and turn on **Game Mode** from the macOS menu bar when available. In NX2Apple, use the per-game **Mac Game Mode** setting. Game Mode doubles Bluetooth controller polling and lowers audio latency in fullscreen. If the frame rate drops after a few minutes, turn Game Mode off for that title. NX2Apple documents that some Macs can hold their GPU at a low clock in that mode. [Apple Game Mode guide](https://support.apple.com/en-us/105118) · [NX2Apple Game Mode implementation](https://github.com/LNPANDY/NX2Apple/blob/main/frontend/Sources/NXCore/MacGameMode.swift)

## Astris over Wi-Fi DSU

Use an Astris build that includes full DSU controller input. That feature appears in the Astris 1.0.32 changelog. Menu labels can vary by version. [Astris changelog](https://github.com/V380-Ori/Astris.Binaries/blob/main/CHANGELOG.md)

1. **On Android**, [start the Wi-Fi DSU server](dsu.md#start-the-server-on-android) and copy the address from **Local connection** or the top of the gameplay screen. Leave Droidoller open.
2. **On the Mac**, open Astris **Settings → Input** and select **Player 1**. Choose **DSU Controller** as the input, then add the phone manually. Enter the phone’s IP address, port **26760** unless you changed it, and **slot 0** if a slot field appears. If macOS asks for **Local Network** access, allow it for Astris.
3. Select the emulated controller type your game expects, such as **Pro Controller**. Open the bindings, move a stick and press a few buttons to confirm that Astris sees them. Droidoller shows **1 subscribed** when the client is receiving updates.

### Two Android phones for Mario Kart

Install Droidoller on both phones. Connect both phones and the Mac to the same network, then repeat the setup for **Player 2** with the second phone’s IP. Both phones can use the same port and slot because their IP addresses differ.

| Astris player | Example phone IP | UDP port | Slot |
| --- | --- | --- | --- |
| Player 1 | `192.168.1.105` | `26760` | `0` |
| Player 2 | `192.168.1.106` | `26760` | `0` |

Use your own phone addresses. Test each player’s bindings separately in Astris, then open **Multiplayer** in Mario Kart 8 Deluxe and join with both phones. Start with **Standard gamepad** for familiar bindings, or try **Combined racing** for [analog steering and throttle on one stick](controller.md#combined-joystick-mode).

## Other macOS methods

### Wi-Fi gamepad bridge

Use the [Mac gamepad bridge guide](../tools/README-macos-bridge.md) if you want the phone on Wi-Fi and the game accepts ordinary gamepads. **Android** runs the Wi-Fi DSU server. **The Mac bridge** connects to that server and gives the game a virtual Xbox controller. Select the Xbox controller in the game’s regular input picker. Keep the bridge terminal and OpenJoystickDriver open while you play. For game rumble, check that **DSU rumble** is enabled on the phone.

The bridge guide describes its pinned broker version. Check its setup instructions if you already use a different version of OpenJoystickDriver for Bluetooth. Direct Wi-Fi DSU in Astris works with the phone alone and is the simpler setup for two players.

### SDL mapping helper

This optional helper is for SDL-based builds, such as Ryujinx. For Astris, use [the OpenJoystickDriver path](#bluetooth-with-openjoystickdriver) or [direct DSU](#astris-over-wi-fi-dsu). Astris enumerates controllers through Apple’s GameController framework.

Get the repository with **Code → Download ZIP** and open Terminal in the extracted folder, or clone it with Git. Keep the phone connected in Droidoller’s Bluetooth mode. Run the helper from the repository root, changing the application path if needed.

```sh
python3 tools/macos_sdl_pad.py --app /Applications/Ryujinx.app
```

The command reports whether SDL sees the phone and whether it advertises rumble. Quit the emulator and add `--launch` to start it with the generated mapping for that session. If the helper finds no bundled SDL library, supply `--sdl /path/to/libSDL.dylib` for an appropriate library on your Mac. If your phone has different HID IDs, use `hidutil list` to find them and pass `--vid-pid VVVV:PPPP` in hexadecimal. Mapping buttons does not add rumble support to the host.

## If something is missing

If Bluetooth stops during startup, keep Droidoller in the foreground while it makes one automatic retry. The latest error stays visible until registration succeeds or you stop Bluetooth. **Retry Bluetooth** starts a fresh registration.

If Android still fails to confirm registration, **Fix Bluetooth** appears in place of **Play**. Use **Bluetooth settings** in the Play card to switch the radio off. Return to Droidoller and, if Bluetooth scanning was on, use **Scanning settings** to turn it off temporarily under **Location services → Bluetooth scanning**. Accept Android’s prompt to turn Bluetooth back on. If Droidoller asked you to switch scanning off, the Play card asks you to restore it after the repair or if you cancel. If guided recovery fails, restart the phone. Pair on the Mac once Droidoller is ready to pair.

Open **Manage** to switch devices during a connection attempt, disconnect the current device, or stop Bluetooth gamepad mode. During pairing, the popup shows pairing instructions and any newly paired devices. Go **Back** to see your existing devices.

For a recurring startup issue, open **Diagnostics → Bluetooth event log** below **Bluetooth HID** and choose **Copy log** or **Export .txt**. The report includes timestamped radio changes, startup attempts, Android’s registration response and callback, cleanup results and host connection states. Droidoller saves the most recent 120 events locally as they happen, and the log panel updates only while Diagnostics is open. Exports include the phone model and Android version. Host names, Bluetooth addresses and controller input are excluded.

| Symptom | Check |
| --- | --- |
| Wi-Fi shows **Listening** with no subscription | Check the [Wi-Fi troubleshooting guide](dsu.md#network-troubleshooting), including **System Settings → Privacy & Security → Local Network** for the client or for Terminal when running a bridge or diagnostic tool. |
| Wi-Fi is subscribed but the game shows no input | Enter **Play** on the phone and verify the emulator’s player and button mappings. Try the [Python DSU test](other-hosts.md#test-dsu-without-an-emulator) to confirm that buttons and axes reach the Mac. |
| The phone disconnects after an app switch or a lock | Android may release Bluetooth gamepad mode in the background. Open Droidoller again with **Automatically reconnect** enabled. If the Mac is asleep or the attempt times out, wake it and choose it under **Play → Bluetooth → Manage**. |
| The phone pairs but the game omits it | Confirm **Bluetooth connected** on the phone. In OpenJoystickDriver, use **Open Input Test**, then select the virtual Xbox controller in the game. For SDL-based software, the [SDL mapping helper](#sdl-mapping-helper) can confirm the device and mapping. |
| Input works but there is no rumble | Use **Test vibration** in **Settings → Controller → Game rumble** to check the phone motor. In Bluetooth mode, use OpenJoystickDriver’s **Test Rumble** and compare the phone’s **Diagnostics → Bluetooth HID → Nonzero rumble reports** before and after the test. For the Wi-Fi bridge, look for **Phone accepts game rumble** in Terminal and the DSU report count on Android. A flat count during an isolated test means no active motor report reached the phone during that test. |
| Astris shows **Light** | This controls LEDs on a compatible physical controller. It can stay off with the Droidoller virtual Xbox controller. **Rumble** is a separate switch. |
