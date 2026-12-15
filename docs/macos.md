# Set up Droidoller on macOS

Use [Wi-Fi DSU](#astris-over-wi-fi-dsu) for the shortest Astris setup and for two-phone multiplayer. For a game that expects a regular Mac controller, try [Bluetooth](#bluetooth-on-macos). If the game omits the phone from its controller list, [OpenJoystickDriver](#bluetooth-with-openjoystickdriver) can present a virtual Xbox controller, or you can use the [Wi-Fi gamepad bridge](#wi-fi-gamepad-bridge).

## Astris over Wi-Fi DSU

Use an Astris build that includes full DSU controller input. That feature appears in the Astris 1.0.32 changelog. Menu labels can vary by version. [Astris changelog](https://github.com/V380-Ori/Astris.Binaries/blob/main/CHANGELOG.md)

1. **On Android**, [start the Wi-Fi DSU server](../README.md#start-the-wi-fi-dsu-server-on-android) and copy the address from **Local connection** or the top of the gameplay screen. Leave Droidoller open.
2. **On the Mac**, open Astris **Settings → Input** and select **Player 1**. Choose **DSU Controller** as the input, then add the phone manually. Enter the phone’s IP address, port **26760** unless you changed it, and **slot 0** if a slot field appears. If macOS asks for **Local Network** access, allow it for Astris.
3. Select the emulated controller type your game expects, such as **Pro Controller**. Open the bindings, move a stick and press a few buttons to confirm that Astris sees them. Droidoller shows **1 subscribed** when the client is receiving updates.

### Two Android phones for Mario Kart

Install Droidoller on both phones. Connect both phones and the Mac to the same network, then repeat the setup for **Player 2** with the second phone’s IP. Both phones can use the same port and slot because their IP addresses differ.

| Astris player | Example phone IP | UDP port | Slot |
| --- | --- | --- | --- |
| Player 1 | `192.168.1.105` | `26760` | `0` |
| Player 2 | `192.168.1.106` | `26760` | `0` |

Use your own phone addresses. Test each player’s bindings separately in Astris, then open **Multiplayer** in Mario Kart 8 Deluxe and join with both phones. Start with **Standard gamepad** for familiar bindings, or try **Combined racing** for [analog steering and throttle on one stick](../README.md#combined-joystick-mode).

## Bluetooth on macOS

1. **On Android**, open **Play → Bluetooth → Start Bluetooth**. Allow **Nearby devices** if asked. For the first pairing, tap **Make discoverable** and accept the Android prompt.
2. **On the Mac**, open **System Settings → Bluetooth**. Pair the phone under its Bluetooth name or **Wireless Gamepad**. For an existing pairing, choose the Mac from **Recent hosts** or **All paired devices** in Droidoller, or connect from the Mac. **Automatically reconnect** is on by default and tries the most recently used paired host on start and when you return to the app.
3. Wait for **Bluetooth connected** in Droidoller and tap **Play**. Open the game’s ordinary controller list. In Astris this is **Settings → Input → Player 1 → Input → Controller**, followed by the **Controller** picker. Test the sticks and buttons there. Use the same picker for a virtual pad if you add one below.

macOS may label the pair as a mobile phone even when it exposes gamepad inputs. If a keyboard identification prompt appears, close it and check the game’s controller list. Some versions of macOS only show **Game Controllers** in System Settings when macOS recognizes a compatible controller. If the game omits the device, try the OpenJoystickDriver setup below or use Astris over Wi-Fi DSU. [Astris maintainer’s explanation of controller support](https://github.com/V380-Ori/Astris.Binaries/issues/195#issuecomment-5441391987)

### Bluetooth with OpenJoystickDriver

1. Install and open [OpenJoystickDriver 0.8.0](https://gitlab.com/xte/openjoystickdriver/OpenJoystickDriver/-/releases/0.8.0). With Droidoller connected over Bluetooth, select the phone in OpenJoystickDriver’s **Controllers** list. It may appear as **Generic HID** under the phone’s own name.
2. Use **Open Input Test** to check the phone’s buttons and sticks. Choose **Xbox Wireless Controller** as the virtual gamepad kind, or leave **Automatic** if it already shows **Xbox Wireless Controller**.
3. In Astris, choose **Input → Controller**, then select **Xbox Wireless Controller** in the **Controller** picker. Open Astris’s input bindings to confirm that the virtual pad responds. The mapping follows button positions. A switch from Nintendo labels to Xbox names can make **A** and **B** look swapped, so bind the physical positions you want.
4. For game rumble, install the [Droidoller Bluetooth rumble mod](../tools/README-ojd-rumble.md) once. Turn on **Bluetooth rumble** in Droidoller and **Rumble** in Astris. Use **Open Input Test → Test Rumble** in OpenJoystickDriver, then test an effect in the game. Keep OpenJoystickDriver running while you play.

The mod sends the motor reports over the existing Bluetooth connection. Once installed, its setup script can be closed. A Droidoller user reported that input and rumble worked through this route in Astris. Effect strength and duration can vary with the reports the game sends.

### Wi-Fi gamepad bridge

Use the [Mac gamepad bridge guide](../tools/README-macos-bridge.md) if you want the phone on Wi-Fi and the game accepts ordinary gamepads. **Android** runs the Wi-Fi DSU server. **The Mac bridge** connects to that server and gives the game a virtual Xbox controller. Select the Xbox controller in the game’s regular input picker. Keep the bridge terminal and OpenJoystickDriver open while you play. For game rumble, enable **DSU rumble** on the phone.

The bridge guide describes its pinned broker version. Check its setup instructions if you already use a different version of OpenJoystickDriver for Bluetooth. Direct Wi-Fi DSU in Astris works with the phone alone and is the simpler setup for two players.

## If something is missing

| Symptom | Check |
| --- | --- |
| Wi-Fi shows **Listening** with no subscription | Confirm both devices are on the same network, the client uses the phone’s IP, and the port and slot match. On the Mac, check **System Settings → Privacy & Security → Local Network** for Astris, or for the Terminal app if running the bridge or diagnostic client. Guest Wi-Fi can isolate devices from each other. |
| Wi-Fi is subscribed but the game shows no input | Enter **Play** on the phone and verify the emulator’s player and button mappings. Try the [Python DSU test](other-hosts.md#test-dsu-without-an-emulator) to confirm that buttons and axes reach the Mac. |
| The phone disconnects after an app switch or a lock | Android may release Bluetooth gamepad mode in the background. Open Droidoller again with **Automatically reconnect** enabled. If the Mac is asleep or the attempt times out, wake it and choose it under **Play → Bluetooth → Recent hosts**. |
| The phone is paired but the game lacks a controller entry | Confirm **Bluetooth connected** in Droidoller. In OpenJoystickDriver, check **Open Input Test** and select the virtual Xbox controller in the game. For SDL-based emulators, also see the [SDL mapping helper](#sdl-mapping-helper). |
| Input works but there is no rumble | Use **Test vibration** in Droidoller’s Feedback settings to check the phone motor. In Bluetooth mode, use OpenJoystickDriver’s **Test Rumble** and compare the phone’s **Diagnostics → Bluetooth HID → Nonzero rumble reports** before and after the test. For the Wi-Fi bridge, look for **Phone accepts game rumble** in Terminal and the DSU report count on Android. A flat count during an isolated test means no active motor report reached the phone during that test. |
| Astris shows **Light** | This controls LEDs on a compatible physical controller. It can stay off with the Droidoller virtual Xbox controller. **Rumble** is a separate switch. |

### SDL mapping helper

This optional helper is for SDL-based builds, such as Ryujinx. Astris uses Apple’s GameController framework, so use one of the Astris paths above for that emulator.

Get the repository with **Code → Download ZIP** and open Terminal in the extracted folder, or clone it with Git. Keep the phone connected in Droidoller’s Bluetooth mode. Run the helper from the repository root, changing the application path if needed.

```sh
python3 tools/macos_sdl_pad.py --app /Applications/Ryujinx.app
```

The command reports whether SDL sees the phone and whether it advertises rumble. Quit the emulator and add `--launch` to start it with the generated mapping for that session. If the helper finds no bundled SDL library, supply `--sdl /path/to/libSDL.dylib` for an appropriate library on your Mac. If your phone has different HID IDs, use `hidutil list` to find them and pass `--vid-pid VVVV:PPPP` in hexadecimal. Mapping buttons does not add rumble support to the host.
