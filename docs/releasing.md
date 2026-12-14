# Releasing Droidoller

Update `versionName` and increment `versionCode` in `app/build.gradle.kts`. Update the About screen in `app/src/main/kotlin/dev/droidoller/Settings.kt`, then merge the changes into `main`. Tag the exact commit you want to publish, using `v` followed by `versionName`.

```sh
git tag v1.4.4
git push origin refs/tags/v1.4.4
```

The Android workflow validates the wrapper, runs tests and lint, and builds the APKs. Its release job signs the optimized APK, checks the APK version and signing certificate, and publishes the APK and SHA-256 checksum. Android uses the signing certificate to determine which APKs can upgrade an installation.

## GitHub Actions signing

The `android-release` environment uses two encrypted secrets.

| Secret | Value |
| --- | --- |
| `DROIDOLLER_RELEASE_KEYSTORE` | Base64 of the Droidoller PKCS#12 signing keystore containing `droidoller-release` |
| `DROIDOLLER_RELEASE_PASSWORD` | Keystore password |

Limit the environment’s deployments to version tags. Back up the key and password separately in secure storage. The certificate fingerprint in `tools/sign_release_apk.sh` is public and identifies the Droidoller signing certificate introduced with version 1.4.4. Forks can use the debug APK workflow and can configure their own signing certificate for their own releases.

For local signing with the same key and JDK 21, set `ANDROID_HOME` to the Android SDK and run the Gradle release task followed by the signing script.

```sh
./gradlew :app:assembleRelease
bash tools/sign_release_apk.sh v1.4.4 app/build/outputs/apk/release/app-release-unsigned.apk \
  /path/to/output /path/to/keystore.p12 /path/to/password-file
```
