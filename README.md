<div align="center">

# 📞 Call Manager

**Take control of your phone's calls from any browser — block numbers, cap call length, read SMS and manage contacts from a clean web dashboard that runs *on the phone itself*.**

Android 10+ · Pure Java · **zero third-party libraries** · built-in HTTP server · no cloud, no account

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Dependencies](https://img.shields.io/badge/dependencies-0-brightgreen)
![Cloud](https://img.shields.io/badge/cloud-none-blue)
![License](https://img.shields.io/badge/license-MIT-green)

**English** · [Русский](README.ru.md) · [Documentation](docs/README.md)

</div>

---

## ✨ What is it?

Call Manager is a small Android app that turns your phone into a **private call-control server**. Install it, grant a few permissions, and open `http://<phone-ip>:8041` from your laptop or from the phone itself. Everything stays on your device and your local network — there is **no cloud, no registration, no analytics**.

It was built for very practical situations:

- 👵 *"My parent talks to scammers (or just talks for hours) — I want every call to end by itself after N minutes."*
- 🚫 *"I want to block incoming/outgoing calls for some numbers — or for everyone."*
- 🧾 *"I need a searchable call journal with SIM, region and duration — and to read and send SMS from a keyboard instead of a phone screen."*

<div align="center">
<img src="docs/screenshots/01-web-call-log.jpg" alt="Call log in the web dashboard" width="100%">
<br><sub>The call log: filters by type, SIM and duration, plus a column showing what the service did to each call. (Personal data blurred.)</sub>
</div>

## 🚀 Highlights

| | |
|---|---|
| ⏱️ **Call length limits** | Separate maximum duration for **incoming** and **outgoing** calls — globally or per number. The call is ended on time, even with the screen off |
| 🛑 **Block before it starts** | With the *call screening* role, forbidden calls are rejected **before ringing**; outgoing ones are never dialled |
| 🎯 **Per-number rules** | Allow / block / inherit for each direction, own limit per direction. Rules **override** the global settings (including "allow" and "no limit") |
| 📒 **Full call journal** | Date, type, number, contact name, duration, SIM, region, and *what the service did*. Search, filters, sorting |
| 💬 **SMS in your browser** | Conversations, text search, read and **send** SMS (choose the SIM, pick the recipient from contacts) |
| 👥 **Contacts** | Browse, search, add and delete contacts; one-click **SMS** and **Rule** buttons |
| 🧭 **Dial compensation** | Android doesn't tell apps when the other side answered, so an optional "+N seconds" makes the limit apply to the *conversation*, not the dialing |
| 🔐 **Password protected** | A random password is generated at first start; change or disable it in the UI |
| 🔋 **Reliable** | Foreground service, wake lock during limited calls, an exact alarm as a safety net, restart after reboot |
| 🚑 **Emergency-safe** | Emergency numbers (112 etc.) are **never** blocked or interrupted |
| 📱 **Mobile-friendly UI** | The dashboard turns tables into cards on a phone browser |
| 🪶 **Tiny** | ~100 KB APK, no libraries — a hand-written HTTP server and a single-file web UI |

## 🖼️ Screenshots

All personal data (names, phone numbers, SMS, IP addresses, passwords, notifications) is blurred.

### Web dashboard

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/02-web-sms.jpg" alt="SMS"><br><sub><b>SMS</b> — conversations, search, send from the browser</sub></td>
    <td width="50%"><img src="docs/screenshots/03-web-contacts.jpg" alt="Contacts"><br><sub><b>Contacts</b> — search, add, delete, quick SMS / rule</sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/04-web-rules.jpg" alt="Rules"><br><sub><b>Rules</b> — per number: block/allow and limits per direction</sub></td>
    <td><img src="docs/screenshots/05-web-general.jpg" alt="General settings"><br><sub><b>General</b> — global limits, dial compensation, password</sub></td>
  </tr>
  <tr>
    <td colspan="2"><img src="docs/screenshots/06-web-service-actions.jpg" alt="Service actions"><br><sub><b>Service actions</b> — a log of every call the app ended or blocked, and why</sub></td>
  </tr>
</table>

### On the phone

<table>
  <tr>
    <td width="50%" align="center"><img src="docs/screenshots/07-android-main.jpg" alt="Main screen" width="300"><br><sub>Main screen: status, address, permission checklist, setup buttons</sub></td>
    <td width="50%" align="center"><img src="docs/screenshots/08-android-notification.jpg" alt="Notification" width="300"><br><sub>A quiet persistent notification with the dashboard address</sub></td>
  </tr>
</table>

## ⚡ Quick start

### Path A — Install the ready APK (2 minutes)

1. Open [**Releases**](../../releases) and download `CallManager-<version>.apk` (compare the SHA-256 with the one in the release notes).
2. Install it (allow *Install unknown apps* for your browser / file manager).
3. Open the app and press the buttons in order:
   1. **Grant permissions** — allow everything (phone, call log, contacts, SMS, notifications).
   2. **Set as call screening app** — pick *Call Manager* (this enables blocking before the call starts).
   3. **Disable battery optimisation** — so the system doesn't kill the service.
4. A quiet notification *"Service is running"* appears with the address. Open it in a browser on a device **in the same Wi-Fi**: `http://<PHONE_IP>:8041`
5. Username: anything. Password: shown on the app's main screen.

> ⚠️ **Read this once:** the dashboard exposes your call log, SMS and contacts over **plain HTTP** on your local network. Use it only on networks you trust, keep the password enabled, and see [Security](docs/en/security.md).

### Path B — Build it yourself on Windows (automatic)

1. Unpack / clone the project into a **short path without spaces or Cyrillic**, e.g. `C:\CallManager`.
2. Run **`build.bat`**. On the first run it downloads JDK 17, Gradle 8.7 and the Android SDK (~1 GB) into `.tools\` — you install nothing by hand.
3. Your APK is `CallManager.apk` in the same folder.

### Path C — Android Studio / Gradle

Open the folder in Android Studio (Koala 2024.1.1 or newer) and run the `app` configuration, or use Gradle 8.7 + JDK 17 + Android SDK 34 from the command line. Details and Linux/macOS instructions: [Installation & build](docs/en/installation.md).

## 🧠 How it works

```mermaid
flowchart LR
    subgraph Phone["📱 Android phone"]
        S["CallService<br/>(foreground service)"]
        W["WebServer :8041<br/>REST API + web UI"]
        M["CallMonitor<br/>limits, retries,<br/>wake lock + alarm"]
        SC["ScreeningService<br/>blocks before the call"]
        ST["Store<br/>rules, settings, events"]
        P["Android providers<br/>call log · SMS · contacts · SIM"]
        S --> W
        S --> M
        SC --> ST
        M --> ST
        W --> ST
        W --> P
    end
    B["💻 Browser on your LAN"] -- "HTTP + Basic auth" --> W
```

More in [Architecture](docs/en/architecture.md) and [Rules & limits](docs/en/rules-and-limits.md).

## 📚 Documentation

Every document exists in English and Russian.

| Topic | English | Русский |
|---|---|---|
| Everything the app can do | [Features](docs/en/features.md) | [Возможности](docs/ru/features.md) |
| Build, install, set up, vendor quirks | [Installation & build](docs/en/installation.md) | [Установка и сборка](docs/ru/installation.md) |
| A tour of every dashboard tab | [Web interface](docs/en/web-interface.md) | [Веб-интерфейс](docs/ru/web-interface.md) |
| How decisions and limits are made | [Rules & limits](docs/en/rules-and-limits.md) | [Правила и лимиты](docs/ru/rules-and-limits.md) |
| Components, data, flow | [Architecture](docs/en/architecture.md) | [Архитектура](docs/ru/architecture.md) |
| REST API reference with curl examples | [API](docs/en/api.md) | [API](docs/ru/api.md) |
| Threat model and hardening | [Security](docs/en/security.md) | [Безопасность](docs/ru/security.md) |
| Troubleshooting & questions | [FAQ](docs/en/faq.md) | [FAQ](docs/ru/faq.md) |
| Publishing the APK | [Releasing](docs/en/releasing.md) | [Публикация APK](docs/ru/releasing.md) |

## 🧰 Tech stack

- **Language:** Java 17, no Kotlin, no AndroidX, **no third-party dependencies**
- **Android:** `minSdk 29` (Android 10), `targetSdk 34`, package `com.callmgr.app`
- **Server:** a minimal hand-written HTTP/1.1 server on `ServerSocket` (port **8041**), JSON via `org.json`
- **UI:** one self-contained `index.html` (vanilla JS, no CDN, works offline on the LAN)
- **System APIs:** `CallScreeningService`, `TelecomManager`, `TelephonyManager`, `AlarmManager`, `SmsManager`, `ContentResolver` (call log / SMS / contacts), `SubscriptionManager`
- **Build:** Gradle 8.7, Android Gradle Plugin 8.5.2

## 🔒 Security & honesty

- The dashboard speaks **plain HTTP** with **Basic authentication** — there is no TLS. Anyone who can reach the port *and* knows the password can read your call log, SMS and contacts, send SMS and change rules.
- A random 8-character password is generated at first start and stored **in plain text** in the app's private storage. You can set your own, or **disable** it (the UI warns you).
- There is no brute-force protection or rate limiting.
- The app needs very sensitive permissions (SMS, call log, contacts, call control). It is meant for **sideloading on your own devices**, not for Google Play.
- The release build is signed with the **debug key**; for your own distribution create a keystore.
- This is a personal project, **not audited**. Don't expose port 8041 to the internet; if you need remote access, use a VPN such as WireGuard.

Full details and a hardening checklist: [Security](docs/en/security.md).

## 🗺️ Roadmap

- [ ] Optional HTTPS (self-signed certificate / pinned fingerprint)
- [ ] Brute-force protection and a session token instead of Basic auth on every request
- [ ] Hash the stored password
- [ ] English UI (the app and dashboard are currently Russian-only)
- [ ] Gradle wrapper, unit tests and CI
- [ ] Export the journal (CSV)
- [ ] Time-of-day schedules for rules ("quiet hours")

## 🤝 Contributing

Issues and pull requests are welcome. Please **never** post real phone numbers, SMS, call logs or screenshots with personal data in issues — blur them first.

## 📄 License

[MIT](LICENSE)
