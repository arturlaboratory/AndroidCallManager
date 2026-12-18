# Releasing: publishing the APK

[Back to docs](../README.md) · [Русский](../ru/releasing.md)

Do **not** commit APK files to git — use **GitHub Releases**. (`*.apk` is already in `.gitignore`.)

## 1. Build

On Windows run `build.bat`; the result is `CallManager.apk`. With Gradle: `gradle assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`. See [Installation & build](installation.md#4-build-from-source).

Before a new version bump `versionCode` and `versionName` in `app/build.gradle`.

## 2. Signing

`build.bat` builds the **debug** variant, which is signed with Android's debug key. That is fine for testing and personal use. For a distributed release, sign with your own key:

```bash
keytool -genkeypair -v -keystore callmanager-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias callmanager
```

Then add a `signingConfigs.release` block to `app/build.gradle` (read the passwords from an untracked `keystore.properties`) and run `gradle assembleRelease`. **Never commit the keystore** (`*.jks`, `*.keystore`, `keystore.properties` are in `.gitignore`) and **back it up**: if you lose it, users have to uninstall the old app before installing a new build.

> Android installs an update only if it is signed with the same key as the installed app.

## 3. Checksum

```bash
sha256sum CallManager-1.0.apk          # Linux / macOS
certutil -hashfile CallManager-1.0.apk SHA256   # Windows
```

Put the SHA-256 into the release notes so people can verify the download.

## 4. Create the release

1. GitHub → **Releases → Draft a new release**.
2. Tag `v1.0`, title `Call Manager 1.0`.
3. Rename the file to `CallManager-1.0.apk` and attach it.
4. Paste the notes (see the template below) and publish.

With the GitHub CLI:

```bash
gh release create v1.0 CallManager-1.0.apk --title "Call Manager 1.0" --notes-file RELEASE_NOTES.md
```

## 5. Release notes template

```markdown
## Call Manager 1.0

Web-controlled call manager for Android 10+: block calls, limit call length,
read/send SMS and manage contacts from a browser on your network.

### Install
1. Download CallManager-1.0.apk and install it (allow unknown sources).
2. Open the app → 1. Grant permissions → 2. Set as call screening app → 3. Disable battery optimisation.
3. Open http://<phone-ip>:8041 from a device on the same Wi-Fi. Password: on the app's main screen.

### Important
- Plain HTTP + password. Use only on networks you trust; never expose the port to the internet.
- The APK is signed with a debug key.
- The app and dashboard are in Russian.

SHA-256: `PUT_HASH_HERE`
```
