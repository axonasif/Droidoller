# Direct Bluetooth rumble with OpenJoystickDriver

OpenJoystickDriver classifies a connected Droidoller phone as **Generic HID**. This gives it button and stick input. In OpenJoystickDriver 0.8.0, the descriptor driver can also send rumble when a controller record supplies an output report. The Droidoller mod adds the Switch-compatible output reports while keeping the same HID input path.

## Install once

First [pair the phone and verify button input in OpenJoystickDriver](../docs/macos.md#bluetooth-with-openjoystickdriver). This mod targets OpenJoystickDriver 0.8.0. In OpenJoystickDriver’s settings, install its `ojd` command-line tool. In Terminal you can run `command -v ojd` to confirm it is available. Keep the phone connected in **Droidoller Bluetooth** mode. Download the Droidoller repository via **Code → Download ZIP**, extract it, and open Terminal in the repository root.

If you installed an earlier rumble mod for the same phone, use `ojd mod list` to find its name and `ojd mod remove` with that name before installing this one.

```sh
python3 tools/macos_ojd_rumble.py --install
```

For a standalone mod archive, open the extracted folder and omit `tools/` from the commands. The script finds the phone by Droidoller’s HID descriptor and installs a mod matched to that phone’s Bluetooth identity. OpenJoystickDriver runs the mod during gameplay, so you can close Terminal after installation.

If detection cannot read the HID descriptor, supply your phone name exactly as shown in OpenJoystickDriver and the device IDs reported by `hidutil list`:

```sh
python3 tools/macos_ojd_rumble.py --install --product "My phone name" --vid-pid 0075:0100
```

Use the IDs shown for your phone. If an earlier attempt already generated the output folder, use a different name via `--output` for another attempt. If `ojd` is installed outside your shell’s path, pass its location with `--ojd-cli /path/to/ojd`.

Restart OpenJoystickDriver and reconnect the phone. Keep the working **Automatic (Xbox Wireless Controller)** virtual gamepad kind or select **Xbox Wireless Controller**. In Droidoller, check **Settings → Feedback → Game rumble → Bluetooth rumble**, then enter gameplay. On the Mac, first use **OpenJoystickDriver → Open Input Test → Test Rumble**, then enable **Rumble** in the game or emulator and try an in-game effect. **Diagnostics → Bluetooth HID → Nonzero rumble reports** counts active motor reports reaching the phone. [OpenJoystickDriver’s input test guide](https://openjoystickdriver.net/docs/testing-a-controller/#rumble)

To return to the original profile, run `ojd mod remove droidoller-bluetooth-rumble`, then reconnect the phone. If OpenJoystickDriver already has a custom controller record for your phone, its installer may report a conflict. The mod uses no force option.

The record was checked against the official 0.8.0 schema, and its wire reports were tested against Droidoller’s Kotlin Bluetooth codec. A Droidoller user reported working input and rumble in Astris through OpenJoystickDriver. [OpenJoystickDriver project](https://gitlab.com/xte/openjoystickdriver/OpenJoystickDriver)
