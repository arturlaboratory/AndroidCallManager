# Installation & build

[Back to docs](../README.md) · [Русский](../ru/installation.md)

Install the ready APK, or build it yourself on Windows, Linux or macOS.

## Contents

- [1. Install the ready APK](#1-install-the-ready-apk)
- [2. First-time setup on the phone](#2-first-time-setup-on-the-phone)
- [3. Open the dashboard](#3-open-the-dashboard)
- [4. Build from source](#4-build-from-source)
- [5. Vendor-specific tweaks](#5-vendor-specific-tweaks)
- [6. Update and uninstall](#6-update-and-uninstall)
- [7. Troubleshooting](#7-troubleshooting)

## 1. Install the ready APK

Requirements: **Android 10 (API 29) or newer**.

1. Download `CallManager-<version>.apk` from the [Releases](../../../../releases) page.
2. (Recommended) verify the checksum:
   - Windows: `certutil -hashfile CallManager-1.0.apk SHA256`
   - Linux / macOS: `sha256sum CallManager-1.0.apk`
3. Copy it to the phone, open it, and allow **Install unknown apps** for the app you opened it with (browser or file manager).
4. If Google Play Protect warns about an app from outside the store, that is expected for sideloaded APKs.

## 2. First-time setup on the phone

Open the app. It shows the service status, the dashboard address, the password and a permission checklist. Press the three buttons **in order**:

1. **Grant permissions** — allow all of: phone state, call log, contacts, answer phone calls, SMS (read/send), phone numbers (SIM), notifications. Each permission is explained in [Security](security.md#permissions-and-why).
2. **Set as call screening app** *(recommended)* — choose *Call Manager* in the system dialog. This is what lets the app block calls **before** they ring/dial.
3. **Disable battery optimisation** — confirm the system dialog so the service isn't killed.

After that the checklist should show ✔ for every line and a quiet notification *"Service is running"* with the address appears.

> **Android 13+ and sideloaded apps:** when an APK is installed from a file manager or browser, the system may treat it as *restricted* and refuse to show some permission dialogs (for example SMS or call log). If a permission cannot be granted: *Settings → Apps → Call Manager → ⋮ (top right) → **Allow restricted settings***, then grant the permissions again.

## 3. Open the dashboard

- **From another device on the same Wi-Fi:** open `http://<PHONE_IP>:8041` (the exact address is on the app's main screen and in the notification).
- **On the phone itself:** press **Open web interface** (opens `http://127.0.0.1:8041`).
- **Login:** any username. **Password:** shown on the main screen of the app (change it in the dashboard, *General* tab).

Tips:

- Give the phone a **static IP / DHCP reservation** in your router so the address doesn't change.
- If the page doesn't open, see [Troubleshooting](#7-troubleshooting).

## 4. Build from source

### 4.1 Windows — one click

1. Put the project in a **short path without spaces or non-Latin letters**, for example `C:\CallManager`.
2. Double-click **`build.bat`** (internet required).

On the first run it downloads into `.tools\` (about 1 GB, never committed):

| Tool | Version |
|---|---|
| JDK (Temurin) | 17 |
| Gradle | 8.7 |
| Android command-line tools | latest from Google |
| Android SDK | `platform-tools`, `platforms;android-34`, `build-tools;34.0.0` |

It then runs `gradle assembleDebug` and copies the result to **`CallManager.apk`** next to the script. Later runs reuse `.tools\` and take about a minute.

### 4.2 Android Studio

1. *File → Open* and select the project folder (Android Studio **Koala 2024.1.1 or newer**, JDK 17).
2. Let Gradle sync (it will install SDK 34 if needed).
3. Connect a phone with USB debugging and press **Run**, or *Build → Build APK(s)*. The APK lands in `app/build/outputs/apk/debug/`.

### 4.3 Command line (Linux / macOS / Windows)

The repository doesn't ship a Gradle wrapper, so install **JDK 17**, **Gradle 8.7** and the **Android SDK** (platform 34, build-tools 34.0.0), then:

```bash
export ANDROID_HOME=$HOME/Android/Sdk      # your SDK location
gradle --no-daemon assembleDebug
# result: app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Optional: generate a wrapper once with `gradle wrapper --gradle-version 8.7` and commit it.

### 4.4 Project facts

| | |
|---|---|
| Application ID / namespace | `com.callmgr.app` |
| `minSdk` / `targetSdk` / `compileSdk` | 29 / 34 / 34 |
| Version | `1.0` (`versionCode 1`) — edit in `app/build.gradle` |
| Dependencies | none (`android.useAndroidX=false`) |
| Build type used by `build.bat` | `debug` (signed with the debug key) |

## 5. Vendor-specific tweaks

Phone makers add aggressive background limits. If the service disappears after a while or limits don't fire with the screen off:

- **Xiaomi / MIUI / HyperOS:** *Security → Permissions → Autostart* → enable; *Battery → App battery saver → No restrictions*; lock the app in the recent-apps list.
- **Huawei / EMUI:** *Battery → App launch → Call Manager → Manage manually* (enable all three switches).
- **Samsung / One UI:** *Battery → Background usage limits* → remove the app from *Sleeping/Deep sleeping apps*; set *Unrestricted*.
- **OnePlus / Oppo / Realme (ColorOS, OxygenOS):** allow *Auto-launch*, *Background activity*, and set battery to *Don't optimise*.

The general rule from the original project notes: on MIUI, EMUI and One UI additionally allow **autostart** and **background work**.

## 6. Update and uninstall

- **Update:** install the new APK over the old one. Settings, rules and the journal of service actions are kept — but **only if the new APK is signed with the same key**. APKs built on different computers with the default debug key have different keys; in that case uninstall first (you will lose settings).
- **Uninstall:** remove the app normally. Rules and settings are stored only in the app's private storage and disappear with it. Don't forget to release the *call screening* role if you assigned it to another app afterwards.

## 7. Troubleshooting

| Symptom | What to check |
|---|---|
| The dashboard doesn't open | Phone and computer on the **same network** (guest Wi-Fi often isolates clients); correct IP from the main screen; the service is running; try `http://127.0.0.1:8041` on the phone itself |
| "Unauthorized" / password prompt loops | Use the password from the main screen of the app; the username can be anything |
| Calls are not ended at the limit | Grant *Answer phone calls*; disable battery optimisation; see [vendor tweaks](#5-vendor-specific-tweaks); allow exact alarms |
| Outgoing calls aren't blocked | Assign the **call screening** role (step 2) |
| Journal / SMS / contacts are empty | The corresponding permission is missing — the checklist on the main screen shows ✘ |
| Service stops after a reboot | Make sure you didn't press *Stop service*; allow autostart (see vendor tweaks) |
| `build.bat` fails | Check your internet connection; use a short ASCII path; delete the `.tools` folder and run again |
| `Cannot place a call` after blocking | By design: a rule or the global setting blocks that direction. Check *Rules* and *General* |

More questions: [FAQ](faq.md).
