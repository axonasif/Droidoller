# Controller guide

Choose and customize profiles, then tune how the controller responds while you play.

## Controller profiles

| Preset | Layout |
| --- | --- |
| Standard gamepad | Independent left and right sticks, D-pad, Nintendo face buttons, shoulders, triggers, plus/minus, stick clicks, Home and Capture |
| Conventional racing | Upper-right steering, lower-right throttle and brake, drift/item on the left, rear-view and pause in the middle |
| Combined racing | Two right-side sticks that each steer and control throttle, with drift and item accessible to the left thumb |
| Tilt steering | Phone tilt for steering, lower-right touch throttle and brake, and the same racing buttons |

[Combined racing layout preview](combined-racing-preview.png)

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

### First-play control guide

Select any control and enter optional text in **Settings → Selected control → What this control does**. For example, leave the visible label as **L** and write “Trail a shell behind the kart for defense.” Guides highlight one annotated control at a time on the actual layout. The guide appears above the controller, and the controls remain active.

Profiles with descriptions open the guide the first time you play them. Choose **Done** or **Skip** to dismiss it. Open **Guide** in the gameplay header to see it again. You can turn off **Show control guide on first play** under the editor’s **Settings → Layout**. Descriptions are included in profile exports, and an imported profile starts with its own guide history.

### Stick pickup

A fixed stick accepts a touch just outside its ring and responds from its drawn center as soon as your thumb lands. Enable **Floating origin** in the selected stick’s settings to start from a neutral position wherever your thumb lands nearby. The floating area extends up to 2.5 stick radii. Direct touches on adjacent buttons and the D-pad still work. Once your thumb grabs a stick, it keeps it until lift, even if it travels across another control. **Movement range** adjusts how far you move your thumb to reach full input.

### Layout tools

In **Settings → Layout**, **Snap to grid** aligns centers on a square grid. Set **Spacing** to 8, 12, 16, 24 or 32 dp. A guide and, with touch haptics enabled, a tick indicate each new grid position. Pinch a selected control to resize it directly on the canvas. Use **Mirror** to move the layout to the other hand. Add buttons, sticks or D-pads, and duplicate them for alternate touch positions. Where controls overlap, the last drawn visible control owns a direct touch. The editor can show and select hidden controls. Use **Save** to apply changes to gameplay. Import and export use versioned JSON through Android’s file picker. Imports are limited to 256 KiB and 48 controls. Droidoller creates a new profile ID on import.

### Button gestures

Open the layout editor and choose **Settings → Layout → Button gestures**. With **Hold and swipe**, hold a regular button such as **A**, then slide onto **B** or **R** without lifting your thumb. A stays held and the second button follows your thumb. With **Roll between face buttons**, slide from A to B to switch which button is held. Place the face buttons close together to get a brief overlap. A wider gap releases both buttons until your thumb reaches the next one. Shoulders, macros and tap-to-hold buttons use a direct press in Roll mode. **Direct press** keeps the initial control held until lift. In every mode, lifting your thumb leaves inputs from other fingers active.

### Tap to hold

Select a touchscreen button in **Edit layout**, then open **Settings → Selected control → Button actions** and turn on **Tap to hold**. For example, map it to **L** to trail an item in Mario Kart while both thumbs handle other controls. Tap it again to release. Its pressed highlight stays lit while the output is held.

You can add a regular **L** elsewhere on the layout. Pressing that duplicate ends the hold and sends a fresh **L** press after a brief release, so the game can detect both events. Use a direct touch or an assigned volume key to activate a tap-to-hold button. Held outputs clear when the app loses focus or gameplay ends.

### Game rumble

Game rumble and touch haptics are on by default. New installs use **50%** touch intensity and **100%** game rumble. Under **Settings → Controller**, use the separate touch and game rumble controls to tune them. **Bluetooth rumble** or **DSU rumble** appears according to the connection selected on Play. Use **Test vibration** to check the phone motor. The Wi-Fi bridge supports the optional DSU motor extension. Direct DSU game rumble from Astris remains unverified. If a DSU client checked motor support before you enabled rumble, reconnect it.

In **Settings → Controller → Game rumble → Rumble playback**, **Immersive** is the default. It preserves brief peaks, combines both Bluetooth motors and frequency bands, and uses the same vibration envelope for DSU’s scalar motor signal. **Direct** uses the strongest incoming motor level and the earlier Droidoller envelope. Older settings adopt **Immersive** on upgrade. Choose **Direct** to keep the earlier behavior.

Compare **Nonzero rumble reports** under **Diagnostics → Bluetooth HID** before and after reproducing a missing effect. Use the corresponding DSU counter for the Wi-Fi bridge. When the count stays flat, no active motor command reached Droidoller during that interval. **Last nonzero level** shows the strongest band in the latest positive input on a 0–255 scale. Both playback modes require the host to send the effect.

### Volume buttons and touch haptics

In **Edit layout**, select a button and open **Settings → Selected control → Button actions → Volume key**. Assign Volume up, Volume down, or both in that profile. The button shows the assignment under its label. If a key is shared, its button settings show how many other controls it activates. An unassigned key adjusts system volume. Existing app-wide mappings are moved to matching regular buttons in saved profiles or to hidden key-only buttons when there is room.

Droidoller keeps brief taps visible for 35 ms and separates rapid presses of the same logical button with a 17 ms release. Independent sources that hold a button keep it active until they release it. For touch feedback, higher **Haptic intensity** increases pulse duration and, on supported phones, amplitude.

The four face positions have distinct pulses. Shoulders feel like a firmer bumper, triggers build in strength, and the D-pad uses a short step. Compare them under **Settings → Controller → Test touch haptics**. To choose a different signature or silence one control, select the button or D-pad in **Edit layout**, then open **Settings → Selected control → Haptic feel**. Use **Test** on the editor canvas to try the result. Phones without amplitude control use pulse timing to distinguish the patterns.

### Stick feedback

The center flash is on by default. Open **Settings → Controller → Haptics and appearance → Stick feedback** to enable stick haptics and choose individual cues. You can choose a soft click, mechanical click or firm bump and tune its intensity separately from button haptics.

- **Floating pickup** taps when a floating stick captures your thumb.
- **Return to center** clicks once after moving clearly away and coming back into the deadzone.
- **Full analog output** bumps at the edge of the mapped range, then re-arms after you back off.
- **Straight steering in combined mode** ticks when the active stick centers its horizontal axis while you keep applying throttle or brake.
- **Visual center flash** briefly lights the stick’s center and also works with vibration disabled.

Touch haptics must be on for the motor cues. During active game rumble, the phone motor gives priority to the game. The visual center flash still works.

### Gameplay header and input timing

Tap the profile name to switch profiles without leaving gameplay. **Edit** opens the current layout and returns to gameplay when you save or back out. **Guide** is available when the profile has descriptions.

Enable **Show touch-to-send timing** in **Settings → Network** for an optional header readout. It refreshes once per second. The measurement runs from the Android touch timestamp to the UDP socket accepting the first packet or Android accepting a Bluetooth HID input report. This measures time on the phone. Network transit, emulator processing and display latency are outside the measurement. A dash means there’s no recent successful sample.

### Button macros

Open **Edit layout**, tap a touchscreen button, and go to **Settings → Selected control**. Turn on **Button macro** in **Button actions**. Its DSU mapping becomes the first output. For **R → A** with Nintendo labels, set **First output** to **R** and **Final output** to **A**, then save the profile.

![The profile editor with R as the first macro output and A as the final output](button-macro.png)

A quick tap plays the entire sequence, including a short tap of the final button. A held touch plays the earlier taps and keeps the final output held until you lift your finger. You can add up to seven follow-up outputs and set the tap length for the sequence. Consecutive steps are separated by a 40 ms release so repeated inputs can register separately. Pressing the same on-screen control again while its sequence is running restarts that sequence. Other touchscreen controls keep their own contributions if they map to the same logical button.

Macros save with the profile and are included in its JSON export. Leaving gameplay or cancelling input clears pending sequences and releases held outputs.

### Motion and tilt calibration

Open **Settings → Controller**. Choose **Disabled**, **Native DSU**, **Tilt steering**, or **Native and tilt**. Tilt steering uses the rotation vector or fused gravity sensor to measure rotation relative to gravity in screen coordinates. Hold the phone reasonably upright. Choose **Start calibration**, hold your comfortable neutral position, then choose **Save neutral**. The game toolbar also offers **Calibrate tilt** when tilt is enabled. **Reset neutral** restores the default upright reference.

Adjust the tilt axis, angular range, gain, deadzone, smoothing and inversion for the selected profile. Native DSU motion uses the accelerometer in g and gyroscope in degrees per second. The app remaps Android coordinates into the current landscape orientation before serializing DSU motion. Flat, face-up neutral corresponds to DSU acceleration `(0, -1, 0)`. The accelerometer timestamp uses Android’s monotonic sensor clock and only advances on new accelerometer samples.
