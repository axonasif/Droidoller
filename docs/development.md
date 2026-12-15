# Develop and build Droidoller

Droidoller uses native Kotlin, Jetpack Compose Material 3, and a native AMOLED-black touchscreen gamepad. It runs on Android 8.0 and later, compiles against Android 17.2, and targets Android 17 behavior. Android 17 asks for Nearby devices access for local UDP.

## Build and test

Use JDK 21 and an up-to-date Android Studio with stable SDK Platform **37.2** and Build Tools **37.0.0**. Open the repository as an Android Studio project, or run the wrapper from the project root.

```sh
sdkmanager "platforms;android-37.2" "build-tools;37.0.0" "platform-tools"
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is under `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions validates the wrapper, runs tests and lint, and uploads the debug APK. A version tag such as `v1.4.5` also builds the optimized APK. With signing configured, the workflow publishes the signed APK and SHA-256 checksum under GitHub Releases. [Maintainer release instructions](releasing.md)

## Protocol and architecture

The `core` module implements the DSUC/DSUS codec and validates magic, version, declared lengths, CRC32, slot IDs and known message payloads. It answers version and slot queries and accepts subscriptions by slot, virtual MAC, or all slots. The virtual MAC is generated at install, persisted and independent of the hardware MAC. The slot reports battery status, model, and the conventional DSU wireless connection code.

One UDP worker owns its selector and buffers. It uses a monotonic deadline and skips missed periods to avoid catch-up bursts. Each pointer event publishes one immutable controller snapshot from the Android input thread. The server serializes a controller frame once per tick and gives each subscriber the same packet number. Renewing a subscription or rebinding the socket within the same server instance preserves packet sequencing. The server tracks up to 16 streams, expires subscriptions after five seconds and limits new requests per second. It sends a neutral snapshot before shutting down when the network permits.

The `app` module hosts Compose screens, the native pointer surface and Android sensors. Each pointer holds its control until release or cancellation, even if the surface changes size. A touch that starts just outside an unoccupied stick can grab it immediately. Profiles with Swipe buttons enabled allow a finger to press a secondary button while holding its original one. Duplicate mappings aggregate by source, and physical axis mapping is tested independently of Android. Profiles use versioned JSON persisted through SharedPreferences. Bluetooth uses the same input snapshot and a separate 60 Hz HID worker. A missing stop report expires after 250 ms, and leaving gameplay or disconnecting clears the motor and controller state. [Protocol and license notes](references.md)

See the [verification notes](verification.md) and [license and protocol references](references.md).
