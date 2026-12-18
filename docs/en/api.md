# REST API

[Back to docs](../README.md) · [Русский](../ru/api.md)

The dashboard is a thin client over a REST API served by the app on **port 8041**. You can use it directly from scripts, Home Assistant, cron jobs, etc.

> ⚠️ The API gives access to your call log, SMS and contacts and can send SMS. Read [Security](security.md) before exposing it beyond a trusted network.

## Contents

- [Basics](#basics)
- [Endpoints](#endpoints)
- [Object shapes](#object-shapes)
- [Examples (curl)](#examples-curl)
- [Errors](#errors)

## Basics

- **Base URL:** `http://<phone-ip>:8041`
- **Auth:** HTTP **Basic**. Username: anything. Password: the one on the app's main screen. If the password is disabled in *General*, no authentication is required.
- **Format:** JSON (`application/json; charset=utf-8`) for requests and responses. Request bodies are limited to **1 MB**.
- **Caching:** every response has `Cache-Control: no-store`.
- Timestamps (`date`, `t`) are **milliseconds since the Unix epoch**. Durations are in **seconds**.
- Missing runtime permissions don't cause errors for reads — the corresponding list is simply empty.

## Endpoints

| Method | Path | Description |
|---|---|---|
| `GET` | `/` , `/index.html` | The web dashboard |
| `GET` | `/api/status` | Service status, local IP/port, permission flags, screening-role flag |
| `GET` | `/api/calls?limit=&offset=` | System call log, newest first. `limit` ≤ 2000 (default 300), `offset` ≥ 0 |
| `GET` | `/api/contacts` | Contacts grouped by person |
| `POST` | `/api/contacts` | Add a contact. Body: `{"name","number"}` |
| `DELETE` | `/api/contacts/{id}` | Delete a contact by id |
| `GET` | `/api/sims` | Installed SIM cards |
| `GET` | `/api/config` | Global settings and rules (the password is **not** included) |
| `PUT` | `/api/global` | Update global settings and/or the password |
| `POST` | `/api/rules` | Create or update a rule (matched by `id` or by number) |
| `DELETE` | `/api/rules/{id}` | Delete a rule |
| `GET` | `/api/events` | Service actions log, newest first (max 1000) |
| `POST` | `/api/events/clear` | Clear the actions log |
| `GET` | `/api/sms/threads` | SMS conversations |
| `GET` | `/api/sms?number=&q=&limit=` | Messages of one conversation (`number`) or a text search (`q`). `limit` ≤ 5000 |
| `POST` | `/api/sms/send` | Send an SMS. Body: `{"number","body","subId"}` |

Anything else returns `404 {"error":"not found"}`.

## Object shapes

### `GET /api/status`

```json
{
  "running": true,
  "ip": "192.168.1.50",
  "port": 8041,
  "perms": {
    "callLog": true, "contacts": true, "phoneState": true, "endCall": true,
    "sms": true, "sendSms": true, "writeContacts": true
  },
  "screeningRole": true
}
```

### Call (`/api/calls`)

```json
{
  "id": 1234,
  "number": "+79001112233",
  "type": 2,
  "date": 1765900000000,
  "duration": 62,
  "name": "Contact name",
  "geo": "Russia",
  "simSlot": 2,
  "sim": "SIM 2 · Operator",
  "action": "Ended by limit 9m 0s (general settings)"
}
```

`type`: `1` incoming · `2` outgoing · `3` missed · `4` voicemail · `5` rejected · `6` blocked · `7` answered on another device. `action` is empty if the service did nothing. The action text is produced in **Russian** by the app (e.g. `Сброшен по лимиту 9м 0с (общие настройки)`); the English strings in these examples are translations.

### Contact (`/api/contacts`)

```json
{ "id": 77, "name": "Contact name", "numbers": ["+79001112233", "89001112233"] }
```

### SIM (`/api/sims`)

```json
{ "slot": 1, "subId": 3, "name": "Operator", "number": "", "label": "SIM 1 · Operator" }
```

Pass `subId` to `/api/sms/send` to choose the SIM (`0` = default).

### Config (`/api/config`)

```json
{
  "global": { "inBlock": false, "outBlock": false, "inLimit": 900, "outLimit": 360, "outDialComp": 0 },
  "rules": [
    { "id": "2f0c…", "number": "+79001112233", "name": "Label",
      "inMode": "block", "outMode": "inherit", "inLimit": null, "outLimit": 5 }
  ],
  "hasPassword": true
}
```

Limits are in **seconds**; `null` = inherit, `0` = no limit. Modes: `inherit`, `allow`, `block`.

### `PUT /api/global`

Send any subset of:

```json
{ "inBlock": true, "outBlock": false, "inLimit": 900, "outLimit": 360,
  "outDialComp": 20, "password": "new-password" }
```

- `outDialComp` is clamped to 0–600; limits can't be negative.
- `"password": ""` **disables authentication** — avoid on untrusted networks.
- The response is the new `/api/config`.

### `POST /api/rules`

```json
{ "id": "", "number": "+79001112233", "name": "Label",
  "inMode": "block", "outMode": "inherit", "inLimit": "", "outLimit": 300 }
```

The number needs ≥ 3 digits. If `id` is empty, an existing rule with the same number (last 10 digits) is updated, otherwise a new one is created. Returns the stored rule.

### SMS thread (`/api/sms/threads`)

```json
{ "number": "+79001112233", "last": "Last message text", "date": 1765900000000,
  "type": 1, "count": 12, "unread": 2 }
```

### SMS message (`/api/sms`)

```json
{ "id": 501, "number": "+79001112233", "key": "9001112233", "body": "Text",
  "date": 1765900000000, "type": 1, "read": 1, "simSlot": 1, "sim": "SIM 1 · Operator", "app": false }
```

`type`: `1` received · `2` sent. `app: true` marks messages sent through the dashboard and stored by Call Manager itself (negative ids).

### Event (`/api/events`)

```json
{ "t": 1765900000000, "number": "+79001112233", "dir": "in",
  "action": "Blocked incoming (rule: Label)", "cs": 1765899990000 }
```

`dir`: `in` or `out`; `cs` is the call start time used to link the event to a journal row.

## Examples (curl)

```bash
PHONE=http://192.168.1.50:8041
AUTH="-u any:YOURPASSWORD"

# status
curl $AUTH $PHONE/api/status

# last 20 calls
curl $AUTH "$PHONE/api/calls?limit=20"

# set global limits: incoming 15 min, outgoing 6 min, 20 s dial compensation
curl $AUTH -X PUT $PHONE/api/global \
     -H 'Content-Type: application/json' \
     -d '{"inLimit":900,"outLimit":360,"outDialComp":20}'

# block incoming calls from one number
curl $AUTH -X POST $PHONE/api/rules \
     -H 'Content-Type: application/json' \
     -d '{"number":"+79001112233","name":"Spam","inMode":"block"}'

# send an SMS from the default SIM
curl $AUTH -X POST $PHONE/api/sms/send \
     -H 'Content-Type: application/json' \
     -d '{"number":"+79001112233","body":"Hello from curl","subId":0}'

# search SMS text
curl $AUTH "$PHONE/api/sms?q=code&limit=50"
```

Python:

```python
import requests
s = requests.Session(); s.auth = ("any", "YOURPASSWORD")
base = "http://192.168.1.50:8041"
print(s.get(f"{base}/api/calls", params={"limit": 5}).json())
```

## Errors

| Status | Meaning |
|---|---|
| `200` | OK |
| `400` | Bad input — body `{"error": "…"}` (e.g. invalid number, missing contacts permission, empty contact name) |
| `401` | Missing/incorrect password (`WWW-Authenticate: Basic realm="Call Manager"`) |
| `404` | Unknown path |
| `413` | Request body larger than 1 MB |
| `500` | Unexpected error — body `{"error": "…"}` |
