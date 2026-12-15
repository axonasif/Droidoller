# Wi-Fi DSU guide

## Start the server on Android

1. Put the phone and computer on the same local network. A phone hotspot can also work. The connection can run without internet access.
2. In Droidoller, open **Play**, select **Wi-Fi DSU** and choose a profile. **Standard gamepad** is a good starting point. Use **Local connection → Start server** to copy the address first, or tap **Start & play** to start the server and enter gameplay together. On Android 17, allow **Nearby devices** if asked.
3. Copy the address under **Local connection**, or tap the address at the top of the gameplay screen. For `192.168.1.105:26760`, enter `192.168.1.105` as the host and `26760` as the port in the computer’s DSU client. Use **slot 0** if the client asks. Use the actual address and port shown on your phone.
4. Open the client and check for **1 subscribed** on the phone. **Listening** means Droidoller is waiting for a client. Tap **Play** if you started the server from the connection panel, then move a stick and verify it registers in the client’s controller settings.
5. Use **Exit** to leave gameplay. To end the Wi-Fi connection, tap **Stop server** under **Local connection** or **Settings → Network**.

The Android phone is the DSU server. The computer is the client, whether it runs an emulator directly, the optional Mac bridge, or the Python diagnostic tool. Each phone uses its own IP address. Two phones can both use UDP port **26760** and **slot 0**.

## Set up a client

Use a client that reads full DSU gamepad input for buttons, sticks and triggers. A Cemuhook option under motion settings may provide only accelerometer and gyro data. See [Astris on macOS](macos.md#astris-over-wi-fi-dsu), [Dolphin, Cemu and Ryujinx](other-hosts.md), and the [optional Wi-Fi virtual controller bridge](../tools/README-macos-bridge.md).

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

## DSU diagnostic client

```sh
python3 tools/dsu_client.py --host 192.168.1.105 --port 26760 --slot 0 --duration 10
python3 tools/dsu_client.py --host 192.168.1.105 --port 26760 --slot 0 --duration 4 --json
```

Python 3.10 or later suffices. The client requests the DSU version, discovers ports, renews its subscription, verifies CRC32, and decodes button positions, sticks, pressure, triggers, motion and controller counters. Its report includes packet frequency, inter-arrival standard deviation, maximum interval, forward counter gaps, duplicates and reordered packets. These measurements describe UDP arrival timing. Touchscreen-to-game latency requires a separate measurement across the phone, emulator and display.

To exercise the same server on the JVM, start `./gradlew :core:serveFixture --args="26760 125"` and run the client against `127.0.0.1` in another terminal. The fixture server stays up for 20 seconds once ready.
