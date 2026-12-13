# NexusPad Mac gamepad bridge

The bridge reads NexusPad over Wi-Fi DSU and publishes one virtual Xbox controller through OpenJoystickDriver’s `GameControllerCompatible` profile. Astris can then try it through the regular controller list. Game rumble is passed back to the phone using NexusPad’s optional DSU rumble extension.

## Set up once

Use macOS 15 or later for Astris and Python 3.9 or later. Open Terminal in the extracted **NexusPad-Mac-Bridge** folder and run:

```sh
python3 macos_gamepad_bridge.py --install-ojd
open ~/Applications/OpenJoystickDriver.app
```

The installer downloads the pinned public GamepadBridge 1.1.1 disk image and extracts the original OpenJoystickDriver 0.6.0-alpha.1 disk image inside it. It checks both hashes, the original Apple signature and Team ID, the virtual HID entitlement, and Gatekeeper’s assessment before putting the driver in your Applications folder. It uses a private CLI link and leaves an existing app in place. GamepadBridge itself is used only as the source of the signed driver package. Normal macOS security settings stay enabled. [GamepadBridge release](https://github.com/aiwentongxue/GamepadBridge/releases/tag/v1.1.1)

In OpenJoystickDriver, use **Grant Access** if it asks for Accessibility or Input Monitoring. A physical Xbox USB driver extension is unnecessary for this virtual feed. Keep OpenJoystickDriver running during play. For an offline installation after downloading the disk image, pass `--install-ojd --broker-download /path/to/GamepadBridge-1.1.1.dmg`.

## Play

1. On the phone, select **NexusPad → Play → Wi-Fi DSU → Start & play**. For game rumble, enable **Settings → Feedback → DSU rumble** before entering gameplay.
2. In Terminal, replace the address with the phone’s IP. Use `--port` if you changed the phone’s UDP port.

   ```sh
   python3 macos_gamepad_bridge.py --host 192.168.1.105
   ```

3. In Astris, open **Player 1 → Input** and select the new **Xbox Wireless Controller** entry if it appears. Confirm the stick and face-button bindings. The buttons are routed by physical position, so the phone’s Nintendo A label is the Xbox B position.
4. For a second phone, start a second Terminal session with its own IP and select the other virtual controller for Player 2. Press **Ctrl+C** to stop a bridge and remove its virtual pad.

If the phone stops sending, the bridge centers the controller within 250 ms. Rumble requires both the macOS virtual controller to receive an effect and the phone’s DSU rumble setting to be on. When the phone accepts rumble commands, the bridge prints **Phone accepts game rumble**. Check **Diagnostics** for accepted DSU rumble commands on the phone after triggering an effect in the game. Use `--no-rumble` for input only. The bridge forwards stick axes and trigger pressure. Tilt steering works through the stick axis. The virtual Xbox profile carries no native motion.

Loopback tests used both a DSU fixture and a running Kotlin NexusPad server. With a simulated virtual-controller broker, the Kotlin server received a game rumble request at full strength followed by a stop. The public archive and embedded driver image matched their SHA-256 digests. macOS virtual-device creation, recognition in Astris and physical vibration still need a Mac and phone test.
