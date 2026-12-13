# Direct Bluetooth rumble with OpenJoystickDriver

OpenJoystickDriver classifies a connected NexusPad phone as **Generic HID**. This gives it button and stick input. In OpenJoystickDriver 0.8.0, the descriptor driver can also send rumble when a controller record supplies an output report. The NexusPad mod adds the Switch-compatible output reports while keeping the same HID input path.

## Install once

Use [OpenJoystickDriver 0.8.0](https://gitlab.com/xte/openjoystickdriver/OpenJoystickDriver/-/releases/0.8.0). In OpenJoystickDriver settings, install its `ojd` command-line tool. Keep the phone connected in **NexusPad Bluetooth** mode, open Terminal in the extracted folder, and run:

```sh
python3 macos_ojd_rumble.py --install
```

The script finds the phone by NexusPad’s HID descriptor, generates a Mac-local plist mod, then calls `ojd mod validate` and `ojd mod install`. It applies rumble only to the detected device’s vendor ID, product ID, exact Bluetooth product name and Classic Bluetooth transport. Other matches for this model keep Generic HID input. The script ends after installation. OpenJoystickDriver runs the mod during gameplay.

If detection cannot read the HID descriptor, supply your phone name exactly as shown in OpenJoystickDriver and the device IDs reported by `hidutil list`:

```sh
python3 macos_ojd_rumble.py --install --product "My phone name" --vid-pid 0075:0100
```

Restart OpenJoystickDriver and reconnect the phone. Keep the working **Automatic (Xbox Wireless Controller)** virtual gamepad kind or select **Xbox Wireless Controller**. In NexusPad, enable **Settings → Feedback → Bluetooth rumble**, then enter gameplay. On the Mac, first use **OpenJoystickDriver → Open Input Test → Test Rumble**, then run the same check with a game that vibrates. **Diagnostics → Bluetooth HID → Bluetooth rumble commands** tells you when the app has accepted a motor report. [OpenJoystickDriver’s input test guide](https://openjoystickdriver.net/docs/testing-a-controller/#rumble)

To return to the original profile, run `ojd mod remove nexuspad-bluetooth-rumble`, then reconnect the phone. If OpenJoystickDriver already has a custom controller record for your phone, its installer may report a conflict. The mod uses no force option.

The record was checked against the official 0.8.0 schema, and its wire reports were tested against NexusPad’s Kotlin Bluetooth codec. Installation, physical Bluetooth rumble and game-triggered rumble in Astris still need a Mac and phone test. [OpenJoystickDriver project](https://gitlab.com/xte/openjoystickdriver/OpenJoystickDriver)
