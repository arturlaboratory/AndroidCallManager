# Features

[Back to docs](../README.md) · [Русский](../ru/features.md)

Everything Call Manager can do. All items were checked against the source code.

## Contents

- [Overview](#overview)
- [Call control](#call-control)
- [Call journal](#call-journal)
- [SMS](#sms)
- [Contacts](#contacts)
- [Rules](#rules)
- [Global settings](#global-settings)
- [Service actions log](#service-actions-log)
- [Phone-side screen](#phone-side-screen)
- [Reliability](#reliability)
- [What it does not do](#what-it-does-not-do)

## Overview

The app runs a **foreground service** with two jobs:

1. a **call monitor** that watches the phone state, applies your blocking rules and call-length limits;
2. a small **web server on port 8041** that serves the dashboard and a REST API for reading the call log, SMS and contacts and for editing rules.

All data stays on the phone. There is no cloud, no account and no analytics.

## Call control

| Feature | Details |
|---|---|
| **Block incoming calls** | Globally, or for chosen numbers. With the *call screening* role the call is rejected **before it rings** and does not appear as a notification. Without the role, the call is ended right after it starts ringing |
| **Block outgoing calls** | Globally or per number. With the screening role the call is never dialled; additionally the app cancels the outgoing-call broadcast |
| **Maximum call duration** | Separate limits for incoming and outgoing calls, globally or per number. When the limit is reached the call is ended automatically |
| **Dial compensation** | For *outgoing* calls Android doesn't report the moment the other side answers, so the timer starts at dialling. An optional extra (0–600 s) is added to every outgoing limit so that the limit refers to the conversation itself |
| **Emergency numbers** | Numbers recognised by the system as emergency (e.g. 112) are never blocked or interrupted |
| **Number matching** | Numbers are compared by their **last 10 digits** (at least 7), so `+7 900 …`, `8 900 …` and `900 …` are the same number |
| **Precise timing** | Per-second timer on the monotonic clock, a partial wake lock for the call duration, and an exact alarm as a safety net — the call is ended on time even with the screen off |
| **Retries** | If ending the call fails, the app retries every 2 s (up to 8 times) |

How a decision is made: see [Rules & limits](rules-and-limits.md).

## Call journal

The *Calls* tab shows the **whole system call log**, not just calls handled by the app.

- Columns: date and time, type, number, contact, duration, SIM, region, *service action*.
- Types: incoming, outgoing, missed, voicemail, rejected, blocked, answered on another device.
- **Filters:** type (all / incoming / outgoing / missed / rejected & blocked / ended by the service), SIM card, duration bucket (no talk, under 30 s, 30 s–1 min, 1–5, 5–15, over 15 min), free-text search by number or name.
- **Sorting:** newest, oldest, duration ascending/descending, by name/number.
- **Paging:** *Load more* (300 at a time) and *Load all* (up to 50 000 records).
- **SIM:** shows which SIM slot each call used (and operator name where the system provides it).
- **Region:** the geocoded location the system stores for the number (e.g. the country or region).
- **Service action:** when the app blocked or ended a call, the reason appears in the row (*"Ended by limit 9m 0s (general settings)"*, *"Blocked incoming (rule: …)"*). Actions are linked to journal rows by call start time.
- Each row has **+ rule** (creates a rule for that number) and **SMS** (opens the conversation).

## SMS

- Conversation list with unread counters, last message and date.
- Full-text search over message bodies and numbers.
- Reading a conversation: bubbles with time, SIM and direction.
- **Sending:** choose the SIM (or the default one), type the text, send. Long messages are split automatically (multipart). *New* lets you pick a recipient from your contacts.
- **Limitation:** Android only allows the *default SMS app* to write to the system SMS database. Messages sent from the dashboard are stored by Call Manager itself and shown in the conversation, but the stock SMS app may not list them.

## Contacts

- List with search by name or number; cards on mobile.
- **Add** a contact (name + number) and **delete** a contact.
- Quick buttons: **SMS** (open/compose a conversation) and **Rule** (prefill a rule for that number).
- Requires the *Modify contacts* permission for add/delete.

## Rules

A rule applies to **one number** (optionally with a label). For each direction (incoming from this number / outgoing to this number) you choose:

- **Mode:** *as in general settings* · *allow* · *block*;
- **Maximum duration:** empty = inherit the general limit; `0 min 0 s` = **no limit** (overrides a global limit); any other value = this number's own limit.

Rules always win over the global settings. See [Rules & limits](rules-and-limits.md) for the exact algorithm and examples.

## Global settings

The *General* tab holds defaults for **all** calls:

- block all incoming / block all outgoing;
- maximum duration of incoming calls and of outgoing calls (minutes + seconds);
- dial compensation (seconds);
- web-interface password: set a new one or **disable** it (the UI warns that anyone on the network will then have access).

## Service actions log

The *Actions* tab lists every call the app ended or blocked — time, direction, number, contact and the action with the reason. Up to the last **1000** events are kept; the **Clear** button wipes the list.

## Phone-side screen

The app's own screen is intentionally simple:

- service status, dashboard address and the current password;
- a permission checklist (✔/✘) for phone state, call log, contacts, call ending, outgoing-call interception, SIM numbers, SMS read/send, contacts edit and the screening role;
- buttons: **1. Grant permissions**, **2. Set as call screening app**, **3. Disable battery optimisation**, **Stop / Start service**, **Open web interface** (opens `http://127.0.0.1:8041` on the phone).

A quiet, persistent notification shows *"Service is running"* with the dashboard address.

## Reliability

- Foreground service (`specialUse`) so the system doesn't kill it; the notification is silent and has no badge.
- Starts automatically after boot (if the service wasn't stopped manually).
- Wake lock only while a limited call is active; released afterwards.
- Works with the screen off and in Doze thanks to the exact alarm (`USE_EXACT_ALARM`).
- Second-line calls during an active call are ignored so the state of the current call isn't broken.
- The web UI adapts to phones (tables become cards, tabs scroll horizontally).

## What it does not do

- **No call recording** and no access to call audio.
- No internet/cloud features, no remote access out of the box (use a VPN if you need it).
- No iOS version.
- No English interface yet — the app and dashboard are in Russian.
- It cannot know when the other side *answers* an outgoing call (Android limitation) — hence dial compensation.
