# NexusPad Mac gamepad bridge

The Mac bridge is a DSU client. It reads input from NexusPad’s Wi-Fi server on Android and publishes a virtual Xbox controller for Mac games. It can pass game rumble back to the phone using NexusPad’s optional DSU rumble extension. If your emulator already accepts full DSU input, you can [connect it directly to the phone](../docs/macos.md#astris-over-wi-fi-dsu).

## Set up once

Use macOS 15 or later for Astris. The bridge requires Python 3.9 or later. From [the NexusPad repository](https://github.com/github-activity/NexusPad), choose **Code → Download ZIP**, extract it, and open Terminal in that folder. The commands below assume you are in the repository root, where the `tools` folder is visible. If you have a standalone bridge archive, open its extracted folder and omit `tools/` from the Python commands.

```sh
python3 tools/macos_gamepad_bridge.py --install-ojd
open ~/Applications/OpenJoystickDriver.app
```

The installer downloads the pinned public GamepadBridge 1.1.1 disk image and verifies the bundled OpenJoystickDriver 0.6.0-alpha.1 before placing it in `~/Applications`. It checks both disk-image hashes, the Apple signature, the virtual HID entitlement, and Gatekeeper’s assessment. The helper verifies any existing copy in that location. If you already have a working compatible broker and want to select its command directly, use `--ojd-cli /path/to/ojd` when starting the bridge. [GamepadBridge release](https://github.com/aiwentongxue/GamepadBridge/releases/tag/v1.1.1)

In OpenJoystickDriver, use **Grant Access** if it asks for Accessibility or Input Monitoring. A physical Xbox USB driver extension is unnecessary for this virtual feed. Keep OpenJoystickDriver running during play. For an offline installation after downloading the disk image, pass `--install-ojd --broker-download /path/to/GamepadBridge-1.1.1.dmg`.

## Play

1. **On Android**, select **Play → Wi-Fi DSU**. For game rumble, enable **Settings → Feedback → DSU rumble**. Return to **Play** and tap **Start & play**. The phone’s address is at the top of the gameplay screen and under **Local connection** on the Play tab.
2. **On the Mac**, run the command in Terminal and replace the sample address with the phone’s IP. Add `--port` if you changed the phone’s UDP port. If macOS requests **Local Network** access, allow it for the terminal app.

   ```sh
   python3 tools/macos_gamepad_bridge.py --host 192.168.1.105
   ```

3. In Astris, open **Settings → Input → Player 1**. Choose **Controller** as the input, then select **Xbox Wireless Controller** in the controller picker when it appears. Confirm the stick and face-button bindings. The buttons follow physical position, so the phone’s Nintendo A label corresponds to Xbox B.
4. For a second phone, start a second Terminal session with its own IP and select the other virtual controller for Player 2. Press **Ctrl+C** to stop a bridge and remove its virtual pad.

If the phone stops sending, the bridge centers the controller within 250 ms. Rumble requires both the macOS virtual controller to receive an effect and the phone’s DSU rumble setting to be on. When the phone accepts rumble commands, the bridge prints **Phone accepts game rumble**. Check **Diagnostics** for accepted DSU rumble commands on the phone after triggering an effect in the game. Use `--no-rumble` for input only. The bridge forwards stick axes and trigger pressure. Tilt steering works through the stick axis. The virtual Xbox profile carries no native motion.

Loopback tests used both a DSU fixture and a running Kotlin NexusPad server. With a simulated virtual-controller broker, the Kotlin server received a game rumble request at full strength followed by a stop. The public archive and embedded driver image matched their SHA-256 digests. macOS virtual-device creation, recognition in Astris and physical vibration still need a Mac and phone test.
