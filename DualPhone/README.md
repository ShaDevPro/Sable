# DualPhone

**DualPhone** is a single Android APK (`com.dualphone.app`, currently `1.0.44` / `versionCode 45`) that exposes two independent launcher shortcuts: **Phone** and **Contacts**. Together with **Sable Messages** (`app.sable`), the Sable suite provides three launcher roles across two APKs.

DualPhone relies directly on Android's official **Telecom** framework and **ContactsProvider**—without maintaining a duplicate database for call logs or contacts.

## Installing the Sable Suite

Install both APKs from **GitHub Releases** under the same Android user profile:

- `Sable-<version>.apk` — SMS and MMS (`app.sable`)
- `DualPhone-<version>.apk` — Phone and Contacts (`com.dualphone.app`)

Setup steps:
1. Install both APKs (allow temporary unknown-app installation if prompted by Android).
2. Open **DualPhone** and accept the system prompt to set it as your default Phone app (`ROLE_DIALER`).
3. Set **Sable** as your default SMS app under **Settings → Apps → Default apps → SMS app**.
4. Launch **Phone** or **Contacts** from their respective launcher icons.

## Inter-App Integration

DualPhone and Sable Messages are two separate APKs that cooperate through a
**signature-protected local bridge** — no account, no server, no telemetry:

- **Shared signing identity** — both APKs ship under the *same signing key*, which is
  what unlocks the link. `app.sable` declares the `signature`-level permission
  `app.sable.permission.COMPANION`; DualPhone requests it, so only same-signed builds
  can talk to each other.
- **Companion bridge (Sable → DualPhone)** — DualPhone reads and writes Sable's
  exported `content://app.sable.companion` provider via `ContentResolver.call()`:
  - **Appearance** — theme + app language (EN/FR/AR), synced both ways.
  - **Per-contact SIM** — the preferred SIM for a given contact.
  - **Shared block / allow lists** and the **block policy** (mode + silent hours),
    kept identical to Sable's own SMS filtering.
  - **Caller hints** — Sable resolves an unknown number from its SMS context
    (thread / mention) to feed DualPhone's on-device caller ID.
  - **Agent tools** — when DualPhone's assistant needs to send, read or search SMS,
    it runs Sable's tools through the provider (the confirmation stays on DualPhone).

  The provider is **`call()`-only** — `query`, `insert`, `update` and `delete` are
  intentionally no-ops — and every write fires `notifyChange()` for live refresh.
- **Delegated dialing (DualPhone → Sable)** — Sable's assistant can hand a number to
  DualPhone through the `com.dualphone.app.action.PLACE_CALL` broadcast (guarded by the
  same signature permission). DualPhone — the holder of the Telecom accounts — places
  the call directly, with no system “Call with” chooser.
- **System-level hand-offs** — Android contact picker, SMS actions via standard
  `smsto:` intents (opening Sable), and “Add to contacts” opening DualPhone's editor
  prefilled with the number.

## Features

- **Dialer** — full keypad with T9 name/number search, dial suggestions,
  save-number/create-contact, clipboard paste, configurable speed-dial slots,
  a per-call SIM picker sheet (with a single-SIM "no choice" state),
  per-contact SIM preference remembered and synced with Sable, device-default
  fallback, and instant emergency bypass.
- **In-call screen** — Answer / Decline / Hang up, Mute, Speaker / Earpiece /
  Bluetooth / Headset routing, Hold / Resume, Swap and Add call; multi-call
  handling (call waiting, *answer & end current call*), complete call-state
  labels, **API 34+ `CallEndpoint` routing**, and luminance-adaptive text on
  contact photos.
- **Recents** — filters (All / Incoming / Outgoing / Missed / Rejected),
  call-type classification (including blocked, voicemail, answered elsewhere),
  per-entry details, multi-select delete from the system call log, call-back,
  and an unread missed-calls badge.
- **Contacts** — given/middle/family/nickname, company, job title, multiple
  typed phone numbers with a primary, emails, postal address, website, notes,
  **birthday**, relationship, photo and custom ringtone; favorites with manual
  ordering; groups (create/rename/delete); account filtering (Google / SIM /
  device / other); **duplicate merging**; a **recently-deleted (trash)**
  recovery view; **vCard import/export**; **contact QR codes**; per-contact
  history; and links to WhatsApp / Viber / Telegram / Signal for linked apps.
- **Global search** — one field across contacts, calls and favorites.
- **Call screening** (`ROLE_CALL_SCREENING`) — blacklist / whitelist / policy
  modes, *block unknown*, **block suspicious** (spam-score threshold),
  silent-hours window, a 6-digit PIN lock on the settings, and a blocked-calls
  log. Emergency numbers are never blocked.
- **On-device caller ID** — contacts → Sable bridge (known sender, SMS
  signature, shared spam flag, verified) → carrier CNAP + **STIR/SHAKEN** badges
  → local user labels → offline prefix classification (French telemarketing,
  US toll-free, Moroccan special ranges) → optional OpenStreetMap / Wikidata
  directories. Online caller lookup ships **disabled**.
- **Call notes & reminders** — an after-call prompt to write or **dictate** a
  note (per-number notes list), and call-back reminders (1 h / tomorrow 9:00 /
  custom) with a one-tap call action.
- **Credit badge** — save each operator's USSD balance code once, then consult
  the balance for a chosen SIM with the operator reply captured on screen
  (system-dialog fallback, with a SMS-reply hint for operators like Mobilis).
- **Carrier services** — per-SIM call waiting, call forwarding (always / busy /
  unanswered / unreachable, with reset), caller-ID show/hide, voicemail number
  and SIM lock.
- **Voicemail** — dial the carrier voicemail number Android exposes per SIM
  (visual voicemail is not included).
- **Assistant & widget** — the shared Sable AI voice assistant and the
  time/weather/week home-screen widget, plus a **missed-calls AI summary**.
- **Quick replies** — editable canned messages offered when you decline a call.
- **Encrypted backup** — selectable sections (preferences, local lists & caller
  data, contacts, call log) written to an optional password-encrypted JSON
  (PBKDF2 + AES-GCM) with merge/restore.
- **Diagnostics** — a truthful capability report (dialer role, screening, SIMs,
  contacts read/write, Google sync, voicemail, recording, block list).
- **Updates** — backend version check with SHA-256 verification before the
  installer.

## Android & Carrier Boundaries

- Calls, incoming-call screens, call history, Dual-SIM selection, call screening, Bluetooth audio routing, and full-screen notifications depend on the Android version, granted permissions, OEM behavior, active SIMs, and carrier support.
- By Android OS security policy (`android.telecom.InCallService`), the preloaded system dialer is always used by the platform for emergency calls (`112`, `911`, etc.).
- Voicemail calls the carrier-provided voicemail number per SIM; visual voicemail is not included.
- Call screening runs strictly on-device (local blocklist/allowlist and optional unknown-caller rules)—no remote caller-ID or reputation server is contacted.

## Permissions

DualPhone requests permissions contextually when the corresponding feature is used:
- `READ_CONTACTS`, `WRITE_CONTACTS`, `GET_ACCOUNTS` — contacts lookup, editing, and account filtering
- `READ_CALL_LOG`, `WRITE_CALL_LOG` — recents history and management
- `CALL_PHONE`, `READ_PHONE_STATE`, `READ_PHONE_NUMBERS`, `ANSWER_PHONE_CALLS` — placing/answering calls and Dual-SIM routing
- `POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`, `VIBRATE` — incoming/ongoing call notifications and haptics
- `READ_SYNC_SETTINGS`, `READ_SYNC_STATS`, Bluetooth permissions — account sync indicators and compatible Bluetooth audio routing

## Build & Test

From `DualPhone/android/`:

```bash
# Linux / macOS
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

```powershell
# Windows PowerShell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

To create a signed release APK, copy `keystore.properties.example` to `keystore.properties`, configure your local `.jks` keystore (excluded from Git), and run:

```bash
./gradlew :app:assembleRelease
```

Both **Phone** and **Contacts** launcher icons are packaged inside this single APK (`android/app/build/outputs/apk/release/app-release.apk`).

## License

Licensed under the [Sable Source-Available License 1.0](../LICENSE) — personal and non-commercial use only; commercial use, monetisation and app-store distribution are reserved to the author.
