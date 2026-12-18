# Security & privacy

[Back to docs](../README.md) · [Русский](../ru/security.md)

Call Manager handles some of the most sensitive data on a phone — **call history, SMS and contacts** — and exposes it over the network. Please read this page before using it.

## Contents

- [Summary](#summary)
- [Threat model](#threat-model)
- [Known limitations](#known-limitations)
- [Permissions and why](#permissions-and-why)
- [Hardening checklist](#hardening-checklist)
- [Remote access done right](#remote-access-done-right)
- [Privacy](#privacy)
- [Reporting a vulnerability](#reporting-a-vulnerability)

## Summary

| Question | Answer |
|---|---|
| Where does my data go? | Nowhere. Everything stays on the phone; the dashboard is served by the phone itself. No cloud, no analytics, no third-party libraries |
| Who can see the dashboard? | Anyone who can reach port 8041 **and** knows the password (or anyone, if you disabled the password) |
| Is traffic encrypted? | **No.** Plain HTTP with Basic authentication |
| Is it audited? | **No.** It's a personal project |
| Is it for Google Play? | No. The permissions (SMS, call log, call control) are intended for sideloading on your own devices |

## Threat model

**What it is designed to resist:** a casual user on the same Wi-Fi who opens `http://<phone-ip>:8041` without the password.

**What it does *not* resist:**

- someone who can **sniff** the local network (HTTP and Basic auth are readable);
- someone who can guess or brute-force the password (no rate limiting; the default password is 8 random characters from a 31-symbol alphabet, but users often set weaker ones);
- someone with **physical access** to the unlocked phone (the password is shown on the main screen);
- malware on the phone or root access;
- anyone, when the password is disabled.

## Known limitations

| Topic | Reality | What to do |
|---|---|---|
| **No TLS** | The page, the password (Base64 in the `Authorization` header) and all data travel in clear text | Use trusted networks only, or put a VPN in between |
| **Password in plain text** | Stored unhashed in the app's private `SharedPreferences` and displayed on the main screen | Don't reuse a password you use elsewhere |
| **No brute-force protection** | Unlimited attempts | Use a long password; keep the port off the internet |
| **Basic auth on every request** | No sessions/tokens; browsers cache the credentials | Close the browser/profile on shared computers |
| **Password can be switched off** | The *Disable password* button removes authentication completely | Only do that on an isolated network |
| **Listens on all interfaces** | Wi-Fi, hotspot, USB tethering, VPN | Be careful with public Wi-Fi and with the phone's hotspot |
| **Cleartext allowed** | `usesCleartextTraffic="true"` in the manifest | Required by design (plain HTTP server) |
| **The API can act** | It can send SMS (which may cost money), delete contacts and change rules | Treat the password like a key to your SIM |
| **Debug signature** | `build.bat` produces a debug-signed APK | Sign with your own keystore for distribution — see [Releasing](releasing.md) |
| **Blocking mistakes** | A wrong rule can block calls you want (emergency numbers are exempt) | Test rules; check the *Actions* tab |
| **No call recording** | The app never records audio | — |

## Permissions and why

| Permission | Why it is needed |
|---|---|
| `READ_PHONE_STATE`, `READ_PHONE_NUMBERS` | Detect ringing / off-hook / idle; read the SIM slots and numbers shown in the journal |
| `READ_CALL_LOG` | Show the system call journal |
| `READ_CONTACTS`, `WRITE_CONTACTS` | Show names, list/add/delete contacts |
| `ANSWER_PHONE_CALLS` | Allow `TelecomManager.endCall()` to end a call at the limit or when blocked |
| `PROCESS_OUTGOING_CALLS` | Intercept outgoing calls on systems that still support it |
| `READ_SMS`, `SEND_SMS` | Show conversations; send SMS from the dashboard |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Serve the dashboard on the local network (the app makes **no outgoing** internet connections) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` | Keep the service alive and show the quiet status notification |
| `RECEIVE_BOOT_COMPLETED` | Start after reboot |
| `WAKE_LOCK`, `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM` (Android ≤ 12) | End limited calls precisely, even with the screen off |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Ask the user to exempt the app from battery optimisation |
| Role *Call screening* | Block calls before they start (granted by you in a system dialog) |

## Hardening checklist

1. **Keep the password on** and set a long, unique one (*General → New password*).
2. Use the dashboard only on **trusted Wi-Fi**; avoid hotels, cafés and shared guest networks.
3. **Never forward port 8041** on your router and never expose it to the internet.
4. Give the phone a fixed LAN address and, if you can, restrict access to port 8041 in your router/firewall to your own devices.
5. Stop the service (*Stop service* button) when you don't need the dashboard — blocking and limits then stop working too.
6. Don't paste screenshots of the dashboard publicly without blurring names, numbers, messages, IP addresses and the password.
7. Review the *Actions* tab and your rules regularly.
8. Keep the phone itself locked — the password is visible on the app's main screen.

## Remote access done right

If you need access outside your home network, **don't** open a port. Use a VPN that terminates on your own network or phone — for example **WireGuard** or **Tailscale** — and open `http://<phone-vpn-ip>:8041` through the tunnel. Traffic is then encrypted end to end and the port stays closed to the public internet.

## Privacy

- The app **does not send data anywhere**; it has no analytics, no crash reporters and no third-party code.
- It stores settings and rules locally; the call log, SMS and contacts are read live from Android and not copied (except messages you send from the dashboard, which are kept in a small local file so they can be displayed).
- Android backup is disabled (`allowBackup="false"`).
- Removing the app removes its data.
- When publishing a fork or screenshots, remember the dashboard can reveal other people's phone numbers and messages — respect their privacy and applicable law (call interception rules differ between countries; this app does not record audio).

## Reporting a vulnerability

Please do **not** open a public issue with exploit details. Use GitHub's *Security → Report a vulnerability* (private advisory) on this repository. This is a personal project, so expect a best-effort response.
