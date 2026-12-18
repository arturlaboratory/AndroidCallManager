# Architecture

[Back to docs](../README.md) · [Русский](../ru/architecture.md)

How Call Manager is put together. The whole app is about 2 400 lines in 11 Java files plus one HTML file.

## Contents

- [Component map](#component-map)
- [Source files](#source-files)
- [Call flow](#call-flow)
- [Data storage](#data-storage)
- [The HTTP server](#the-http-server)
- [Android manifest: permissions and components](#android-manifest-permissions-and-components)
- [Design decisions](#design-decisions)

## Component map

```mermaid
flowchart TB
    subgraph UI["Phone UI"]
        MA["MainActivity<br/>status, permissions, buttons"]
    end
    subgraph Service["CallService (foreground)"]
        WS["WebServer :8041"]
        CM["CallMonitor"]
    end
    subgraph System["Android system"]
        TM["TelephonyManager<br/>PHONE_STATE / NEW_OUTGOING_CALL"]
        CS["ScreeningService<br/>(CallScreeningService)"]
        AL["AlarmManager"]
        PR["Providers: CallLog, SMS, Contacts, SIM"]
    end
    ST[("Store<br/>SharedPreferences + JSON files")]
    BR["BootReceiver"] -- "start after boot" --> Service
    MA -- "start / stop" --> Service
    TM --> CM
    CS --> ST
    CM --> ST
    CM -- "endCall()" --> TM
    AL -- "LimitReceiver" --> CM
    WS --> ST
    WS --> PR
    Browser["Browser"] -- "HTTP :8041" --> WS
```

## Source files

Package `com.callmgr.app`:

| File | Lines | Role |
|---|---:|---|
| `MainActivity` | 164 | The only screen: status text, permission/role/battery buttons, start/stop, open web UI |
| `CallService` | 136 | Foreground service. Posts the silent notification, starts `WebServer` and `CallMonitor`, finds the local IP, refreshes the notification every 30 s |
| `WebServer` | 326 | Hand-written HTTP/1.1 server on a `ServerSocket`, Basic auth, REST routes, serves `index.html` |
| `CallMonitor` | 259 | Listens to phone-state and outgoing-call broadcasts, applies decisions, runs the limit timer, wake lock and alarm, retries `endCall()` |
| `ScreeningService` | 28 | `CallScreeningService`: rejects/disallows calls before they start; remembers the outgoing number |
| `Store` | 389 | Settings, rules, decision logic (`decide`), service-event log, SMS sent from the UI, password |
| `CallLogReader` | 165 | Reads the call log, links service events to rows, lists/adds/deletes contacts |
| `SmsHelper` | 163 | Reads all SMS, builds threads, searches, sends SMS (multipart, per SIM) |
| `SimHelper` | 104 | Lists SIM cards (slot, carrier, number) via `SubscriptionManager` |
| `LimitReceiver` | 14 | Alarm receiver — a safety net that triggers the hang-up |
| `BootReceiver` | 17 | Restarts the service after boot if it was enabled |
| `assets/index.html` | 595 | The whole dashboard: HTML, CSS and JS in one file |

## Call flow

```mermaid
sequenceDiagram
    participant OS as Android
    participant SC as ScreeningService
    participant CM as CallMonitor
    participant ST as Store
    participant TM as TelecomManager
    OS->>SC: onScreenCall(details)
    SC->>ST: decide(number, direction)
    alt blocked
        SC-->>OS: disallow / reject call
        SC->>ST: addEvent("Blocked ...")
    else allowed
        SC-->>OS: allow
    end
    OS->>CM: PHONE_STATE = OFFHOOK
    CM->>ST: decide(number, direction)
    alt limit > 0
        CM->>CM: wake lock + 1 s ticker + exact alarm
        Note over CM: deadline reached
        CM->>TM: endCall() (retry every 2 s, max 8)
        CM->>ST: addEvent("Ended by limit ...")
    end
    OS->>CM: PHONE_STATE = IDLE
    CM->>CM: cancel timers, release wake lock
```

If the screening role is not held, `CallMonitor` does the blocking itself: on `RINGING` it decides and calls `endCall()`; on outgoing calls it cancels the `NEW_OUTGOING_CALL` broadcast.

## Data storage

Everything lives in the app's **private storage** (`allowBackup="false"`, so it is not included in Android backups):

| What | Where | Format |
|---|---|---|
| Settings, rules, password | `SharedPreferences` file `callmgr`, key `cfg` | JSON string (password in **plain text**) |
| Service enabled flag | `SharedPreferences` `callmgr`, key `enabled` | boolean |
| Service events (max **1000**) | `files/events.json` | JSON array |
| SMS sent from the dashboard (max **2000**) | `files/sms_out.json` | JSON array |

The call log, SMS inbox, contacts and SIM info are **read live** from Android's content providers — Call Manager keeps no copy.

`cfg` layout:

```json
{
  "global": { "inBlock": false, "outBlock": false, "inLimit": 0, "outLimit": 0, "outDialComp": 0 },
  "rules": [
    { "id": "uuid", "number": "+7900…", "name": "Label",
      "inMode": "inherit|allow|block", "outMode": "inherit|allow|block",
      "inLimit": null, "outLimit": 600 }
  ],
  "password": "…"
}
```

## The HTTP server

- Plain `ServerSocket` bound to **all interfaces**, port **8041**, one thread per connection from a cached pool.
- Parses the request line and headers by hand; request body limited to **1 MB** (`413` otherwise).
- Every response has `Cache-Control: no-store` and `Connection: close`.
- **Basic authentication** on every request including the page: the username is ignored, the password is compared in constant time with `MessageDigest.isEqual`. An empty stored password disables authentication.
- No TLS, no CORS headers, no sessions, no rate limiting.
- Endpoint list: [API](api.md).

## Android manifest: permissions and components

Permissions are explained in [Security](security.md#permissions-and-why). Components:

- `MainActivity` (launcher)
- `CallService` — foreground service, type `specialUse` (*"Local call management web server"*)
- `ScreeningService` — bound by the system with `BIND_SCREENING_SERVICE`
- `LimitReceiver` (not exported), `BootReceiver` (`BOOT_COMPLETED`)
- `usesCleartextTraffic="true"` (the dashboard is plain HTTP)

## Design decisions

- **No libraries:** keeps the APK tiny (~100 KB), avoids supply-chain risk and makes the code easy to audit.
- **Server on the phone** instead of a cloud relay: your call log and SMS never leave your network.
- **Three layers for timing** (ticker, wake lock, exact alarm): a single `Handler` timer drifts or freezes when the CPU sleeps.
- **Two blocking paths** (screening role + broadcast/`endCall`) because Android's rules differ between versions and vendors.
- **Events linked by call start time** (±20 s) so each journal row shows exactly what happened to *that* call.
