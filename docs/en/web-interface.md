# Web interface

[Back to docs](../README.md) · [Русский](../ru/web-interface.md)

A tour of the dashboard served at `http://<phone-ip>:8041`. It is one self-contained page (vanilla JavaScript, no external requests) with six tabs. Personal data on the screenshots is blurred.

## Contents

- [Header and login](#header-and-login)
- [Calls](#calls)
- [SMS](#sms)
- [Contacts](#contacts)
- [Rules](#rules)
- [General](#general)
- [Actions](#actions)
- [On a phone browser](#on-a-phone-browser)

## Header and login

The browser asks for a username and password (HTTP Basic). The **username can be anything**; the **password** is shown on the app's main screen. The header shows **● service is running** while the API answers, followed by warnings for anything missing (call log, call ending, phone state, contacts, SMS, sending SMS, or the screening role); if the device can't be reached it says *no connection to the device*.

## Calls

![Call log](../screenshots/01-web-call-log.jpg)

The system call log with everything the app knows about each call.

- **Filters (top row):** type, SIM, duration, sort order, search by number / name. **Refresh** reloads; *Load more* / *Load all* page through history (300 per page, up to 50 000 in total).
- **Counter:** *"Shown 232 of 499"* — how many rows match the filters out of the loaded ones.
- **Columns:** date & time · type · number · contact · duration · SIM · region · **service action** (orange text such as *"Ended by limit 9m 0s (general settings)"*).
- **Row buttons:** **+ rule** (jump to *Rules* with the number prefilled) and **SMS** (open the conversation).

## SMS

![SMS](../screenshots/02-web-sms.jpg)

- **Left:** conversation list with unread badges, last message and date; a search box that searches message text and numbers; **New** to start a conversation (pick a contact or type a number).
- **Right:** the conversation as bubbles with time and SIM.
- **Bottom:** SIM selector (*default SIM* or a specific one), message box and **Send**. A reminder explains that messages sent here appear in this conversation, but the stock SMS app may not store them.

## Contacts

![Contacts](../screenshots/03-web-contacts.jpg)

- Search by name or number; the counter shows *Contacts: N of M*.
- Each card has the name, the number and buttons **SMS**, **Rule** and **Delete contact** (with a confirmation).
- **+ Add** creates a new contact (name + number) in the phone's contacts.

## Rules

![Rules](../screenshots/04-web-rules.jpg)

- **New rule:** number (type it or *Choose from contacts*), optional name, and two panels — **Incoming from this number** and **Outgoing to this number**. In each: *mode* (as in general / allow / block) and *maximum duration* (minutes + seconds; empty = inherit, `0 / 0` = no limit).
- **Rule list:** number, contact, summary for incoming and outgoing (e.g. *"forbidden"*, *"as in general, limit: 30 s"*), **Edit** and **Delete**.
- Numbers are compared by the last 10 digits. See [Rules & limits](rules-and-limits.md).

## General

![General](../screenshots/05-web-general.jpg)

Defaults for all calls (rules override them):

- **Incoming calls:** *Block all* and *Maximum duration* (min / sec).
- **Outgoing calls:** *Block all*, *Maximum duration*, and **Dial compensation (sec)** with an explanation.
- **Web interface access:** *New password* (empty = don't change) and **Disable password** (with a confirmation that warns everyone on the network will be able to open the dashboard).
- A note: *empty duration or 0 = no limit; emergency numbers are never blocked or interrupted.*

Press **Save** to apply.

## Actions

![Service actions](../screenshots/06-web-service-actions.jpg)

A journal of everything the service did: time, direction, number, contact and the action with the reason (*general settings* or *rule: …*). **Refresh** reloads it; **Clear** deletes all entries after a confirmation. The last 1000 events are kept.

## On a phone browser

The dashboard is responsive: tables become cards (each value gets a small label), and the tab bar scrolls horizontally. The theme follows the browser's light/dark preference. On the phone itself you can open it with **Open web interface** in the app.

For the REST API behind every button, see [API](api.md).
