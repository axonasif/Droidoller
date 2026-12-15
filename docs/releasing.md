# Releasing Droidoller

Update `versionName` and increment `versionCode` in `app/build.gradle.kts`. Update the About screen in `app/src/main/kotlin/dev/droidoller/Settings.kt`, then merge the changes into `main`. Tag the exact commit you want to publish, using `v` followed by `versionName`.

```sh
git tag v1.4.5
git push origin refs/tags/v1.4.5
```

The Android workflow validates the wrapper, runs tests and lint, and builds the APKs. Its release job signs the optimized APK, checks the APK version and signing certificate, and publishes the APK and SHA-256 checksum. Android uses the signing certificate to determine which APKs can upgrade an installation.

## GitHub Actions signing

Open the repository’s **Settings → Environments → android-release**. Add these as environment secrets. The GitHub API token used to manage the repository is separate from the APK signing key.

| Secret | Value |
| --- | --- |
| `DROIDOLLER_RELEASE_KEYSTORE` | Base64 of the Droidoller PKCS#12 signing keystore containing `droidoller-release` |
| `DROIDOLLER_RELEASE_PASSWORD` | Keystore password |

On a Mac, run `openssl base64 -A -in /path/to/release.p12 | pbcopy`, then paste into GitHub’s `DROIDOLLER_RELEASE_KEYSTORE` field. Copy the original binary `.p12` file this way once. Paste its password into the separate password field.

Limit the environment’s deployments to version tags and, if you use the signing check below, `main`. Back up the key and password separately in secure storage. The certificate fingerprint in `tools/sign_release_apk.sh` is public and identifies the Droidoller signing certificate introduced with version 1.4.4. Forks can use the debug APK workflow and can configure their own signing certificate for their own releases.

To check the configuration before creating a release, open **Actions → Android → Run workflow**, select `main`, and enter the current version tag under **verify_release_version**. The workflow builds and signs the optimized APK and verifies the pinned certificate. A successful check leaves GitHub Releases untouched. Pushing the matching version tag runs the checks and publishes the APK and checksum automatically.

For local signing with the same key and JDK 21, set `ANDROID_HOME` to the Android SDK and run the Gradle release task followed by the signing script.

```sh
./gradlew :app:assembleRelease
bash tools/sign_release_apk.sh v1.4.5 app/build/outputs/apk/release/app-release-unsigned.apk \
  /path/to/output /path/to/keystore.p12 /path/to/password-file
```
