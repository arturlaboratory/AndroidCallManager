# Rules & limits

[Back to docs](../README.md) · [Русский](../ru/rules-and-limits.md)

How Call Manager decides whether to block a call and how long it may last.

## Contents

- [The decision algorithm](#the-decision-algorithm)
- [Inheritance rules](#inheritance-rules)
- [Number matching](#number-matching)
- [Dial compensation](#dial-compensation)
- [How the limit is enforced](#how-the-limit-is-enforced)
- [Where blocking happens](#where-blocking-happens)
- [Worked examples](#worked-examples)
- [Limits of Android](#limits-of-android)

## The decision algorithm

For every call the app computes a *decision* `(block, limit)`:

```text
1. If the number is an emergency number            -> allow, no limit. STOP.
2. Start from the GLOBAL settings for this direction:
       block = inBlock / outBlock
       limit = inLimit / outLimit        (0 = no limit)
3. If a RULE matches the number:
       mode  = rule.inMode / rule.outMode
       if mode == "block"  -> block = true
       if mode == "allow"  -> block = false
       if rule limit is set (not empty) -> limit = rule limit   (0 = no limit)
4. For OUTGOING calls with limit > 0:
       limit = limit + dial compensation
5. block == true  -> end / reject the call
   limit > 0      -> schedule an automatic hang-up after `limit` seconds
```

The *reason* shown in the journal is *"general settings"* or *"rule: <name or number>"*.

## Inheritance rules

| Field in a rule | Empty / "as in general" | Set value |
|---|---|---|
| **Mode** | take the global block flag | `allow` forces *not blocked*; `block` forces *blocked* |
| **Max duration** | take the global limit | `0 min 0 s` = **no limit**, even if a global limit exists; otherwise the rule's limit |

So you can say "block everything except my family" (global *block all* + rules with *allow*), or "limit everybody to 10 minutes except Mom — no limit".

## Number matching

Numbers are compared by their **last 10 digits**, and only if both have at least 7 digits; shorter numbers must match exactly. Formatting (`+7`, `8`, spaces, dashes) is ignored. A rule needs a number with at least 3 digits.

## Dial compensation

When you *place* a call, Android reports the "off-hook" state at the **start of dialling** — it does **not** tell apps when the other party answers. So an outgoing limit of 5 minutes includes the ringing time.

Set **Dial compensation** (0–600 s, *General* tab) to add a fixed number of seconds to every outgoing limit — global **and** per-rule. With a 20 s compensation, a 5-minute limit ends the call 5 min 20 s after dialling, which is roughly 5 minutes of actual conversation.

For **incoming** calls the timer starts when you answer, so no compensation is needed.

## How the limit is enforced

When the phone goes off-hook and the decision has `limit > 0`:

1. A **partial wake lock** is held for `limit + 2 minutes` so the CPU can't sleep.
2. A **timer** checks once a second against the monotonic clock (`elapsedRealtime`), which keeps running during sleep.
3. An **exact alarm** (`setExactAndAllowWhileIdle`) is scheduled for the same moment as a safety net; it wakes the device if the timer lagged.
4. At the deadline the app calls `TelecomManager.endCall()` and writes an event. If the call is still alive it **retries every 2 s, up to 8 times**.
5. When the phone returns to idle everything is cancelled and the wake lock is released.

Calls on a second line while another call is active are ignored.

## Where blocking happens

| Situation | Mechanism | Result |
|---|---|---|
| Incoming, screening role granted | `CallScreeningService` | Rejected **before ringing**, with no notification (the attempt may still appear in the system call log) |
| Incoming, no role | `PHONE_STATE` receiver → `endCall()` | Ends the call right after ringing starts (the number must be known; the app waits up to 1.5 s for it) |
| Outgoing, screening role granted | `CallScreeningService` | The call is not placed |
| Outgoing, no role | `NEW_OUTGOING_CALL` broadcast → cancel; fallback `endCall()` after off-hook | Works only on systems that still deliver the broadcast; otherwise the call is ended once it starts |

> The *call screening* role is **strongly recommended**. Without it some outgoing rules may not work, and blocked incoming calls may ring for a moment.

Every block and hang-up creates an event visible in the *Actions* tab and in the matching journal row. Duplicate events within 5 seconds are merged.

## Worked examples

**1. Everyone: max 15 min incoming, 6 min outgoing; one number blocked**

- *General:* incoming limit 15 min, outgoing limit 6 min.
- *Rule* for `+7 900 111-22-33`: incoming = *block*.

**2. "Quiet by default, only whitelisted numbers can call me"**

- *General:* tick *Block all incoming*.
- *Rule* for each allowed number: incoming = *allow*.

**3. A relative who talks for hours**

- *Rule* for their number: incoming limit `10 min`, outgoing limit `10 min`, dial compensation `20 s`.

**4. Exempt one number from the global limit**

- *General:* incoming limit 15 min.
- *Rule* for Mom: incoming limit `0 min 0 s` (no limit).

## Limits of Android

- No notification when the callee answers an outgoing call → dial compensation.
- `PROCESS_OUTGOING_CALLS` / `NEW_OUTGOING_CALL` are deprecated; on recent Android versions the call-screening role is the reliable path.
- Vendor ROMs (MIUI, EMUI, One UI, ColorOS…) may kill background services: enable *autostart* and *background activity* for the app and disable battery optimisation.
- `endCall()` needs the *Answer phone calls* permission.
