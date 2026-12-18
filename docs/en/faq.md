# FAQ

[Back to docs](../README.md) · [Русский](../ru/faq.md)

## General

**What is Call Manager?**
An Android app that runs a small web server on your phone. From a browser you can see the call journal, read and send SMS, manage contacts, block calls and limit call duration.

**Does it need internet or an account?**
No. It works on your local network. There is no cloud and no registration.

**Which Android versions are supported?**
Android 10 (API 29) and newer.

**Is there an iPhone version?**
No. iOS doesn't allow this kind of call control.

**Is the interface available in English?**
Not yet — the app and the dashboard are in Russian. See the roadmap in the README.

**Does it record calls?**
No. It never accesses call audio.

## Calls and limits

**Why does the outgoing limit end the call earlier than I expected?**
Android doesn't tell apps when the other side answers, so the timer starts at dialling and includes the ringing time. Set **Dial compensation** (*General* tab) — e.g. 20 s. See [Rules & limits](rules-and-limits.md#dial-compensation).

**Can I allow only certain numbers to call me?**
Yes: tick *Block all incoming* in *General*, then add a rule with incoming = *allow* for every permitted number.

**Can one number be exempt from the global limit?**
Yes: create a rule and set the limit to `0 min 0 s` (no limit).

**Are emergency numbers affected?**
Never. Emergency numbers (112 etc.) are never blocked or interrupted.

**What does "call screening app" do and do I need it?**
It's an Android role that lets the app answer *"allow this call?"* before the call starts. Without it, incoming calls are ended right after they begin ringing and some outgoing rules may not work. It is strongly recommended.

**Why was a call ended a few seconds after the limit?**
The app checks every second and retries every 2 s if the system refuses the first `endCall()`. Vendor battery savers can delay it — see [vendor tweaks](installation.md#5-vendor-specific-tweaks).

**How are numbers matched?**
By the last 10 digits (at least 7), ignoring `+`, spaces and dashes.

## Dashboard

**I can't open `http://<ip>:8041`.**
Make sure the phone and computer are on the same network (not an isolated guest Wi-Fi), the service is running (notification visible), and the IP is the one shown in the app. More in [Troubleshooting](installation.md#7-troubleshooting).

**What are the login and password?**
Login: anything. Password: on the app's main screen. You can change or disable it in *General*.

**I forgot the password.**
It's displayed on the app's main screen. If you've lost access to the phone's screen, reinstall the app (this resets settings).

**Can I use it away from home?**
Not directly — don't forward the port. Use a VPN (WireGuard, Tailscale). See [Security](security.md#remote-access-done-right).

**Why don't SMS sent from the dashboard show up in my messaging app?**
Only the default SMS app may write to the system SMS database. Call Manager shows the messages it sent in its own conversation view, but the stock app may not list them. The SMS is nevertheless really sent.

**Can the dashboard send SMS from a specific SIM?**
Yes — pick the SIM in the selector under the message box.

## Permissions and installation

**A permission dialog doesn't appear (Android 13+).**
For sideloaded APKs the system may mark the app as *restricted*. Open *Settings → Apps → Call Manager → ⋮ → Allow restricted settings* and grant the permissions again.

**Why so many permissions?**
Each one is used for a specific feature — see the [table](security.md#permissions-and-why).

**The service stops after a while.**
Disable battery optimisation and enable *autostart / background activity* for your phone brand — see [vendor tweaks](installation.md#5-vendor-specific-tweaks).

**Why is the APK "debug"-signed?**
`build.bat` uses the standard debug configuration. For distribution, create your own keystore. Updates only install over an APK signed with the same key — see [Releasing](releasing.md).

## Development

**How do I build it?**
Run `build.bat` on Windows or open the project in Android Studio — see [Installation & build](installation.md#4-build-from-source).

**Can I add an endpoint?**
Add a route in `WebServer.route()` and, if needed, logic in `Store`/helpers. The API is plain JSON — see [Architecture](architecture.md).

**Where is the web UI?**
`app/src/main/assets/index.html` — a single file; it is served as-is by the app.
