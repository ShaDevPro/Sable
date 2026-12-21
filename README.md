<div align="center">

**One, two, three — viva l'Algérie** 🇩🇿

<img src="assets/sable-icon.svg" alt="Sable" width="76" height="76" />

# Sable

### Privacy-first, local-first Android messaging & calling suite — Messages, Phone & Contacts

**Two native APKs · one free serverless backend · zero ads, zero telemetry, zero cloud lock-in.**  
*Your conversations stay on your device — the way messaging was meant to be.*

[![License](https://img.shields.io/badge/License-Source--Available_Non--Commercial-orange.svg)](LICENSE)
[![Android API](https://img.shields.io/badge/Android-API_26--36-3DDC84.svg?logo=android)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF.svg?logo=kotlin)](https://kotlinlang.org)
[![Backend](https://img.shields.io/badge/Backend-Free_on_Vercel_Hobby-brightgreen.svg?logo=vercel)](#-sable-api--backend)
[![Localization](https://img.shields.io/badge/i18n-EN_%7C_FR_%7C_AR-informational.svg)](#-localization)
[![Privacy](https://img.shields.io/badge/Privacy-No_ads_%C2%B7_No_telemetry-16a34a.svg)](https://github.com/ShaDevPro/Sable)
[![Website](https://img.shields.io/badge/Website-Live_site-000000.svg?logo=vercel)](https://sable-website-seven.vercel.app)
[![Releases](https://img.shields.io/badge/Releases-Signed_APKs-important.svg?logo=github)](https://github.com/ShaDevPro/Sable/releases)
[![CI](https://img.shields.io/badge/CI-GitHub_Actions-2088FF.svg?logo=githubactions)](.github/workflows/android-ci.yml)

<img src="assets/sable-hero.png" alt="Aperçu de Sable : liste des conversations, recherche et double SIM prête" width="560" />

</div>

---

## 📖 Overview

> [!NOTE]
> **Local-first, by design.** Your messages, contacts, call history and attachments live in Android's own system providers, on your device. There is no Sable account, no cloud inbox and no quiet upload — ever.

**Sable** replaces the stock messaging, dialer, and contacts experience on Android without cloud lock-in, ads, or telemetry. This single repository contains **three apps across two APKs**, plus one backend:

1. **The client apps** — two independent native Android APKs that together expose **three launcher apps** (Messages, Phone, Contacts) synchronizing directly through official Android system providers and a local companion bridge.
2. **The backend** — a free, stateless set of Vercel serverless functions (in [`backend/`](backend/)) that serve only the features a user explicitly opts into.

| App | Role | Package & version | Full docs |
| --- | --- | --- | --- |
| **Sable — Messages** | Default SMS & MMS app (`ROLE_SMS`) | `app.sable`, `1.0.50` (`versionCode 51`) | [android/README.md](android/README.md) |
| **DualPhone — Phone** | Default dialer (`ROLE_DIALER`) | `com.dualphone.app`, `1.0.44` (`versionCode 45`) | [DualPhone/README.md](DualPhone/README.md) |
| **DualPhone — Contacts** | Contacts app (shares the DualPhone APK) | `com.dualphone.app` | [DualPhone/README.md](DualPhone/README.md) |
| **Sable API** | Free serverless backend — app updates + optional Cloud AI / TTS | [`backend/`](backend/) | [backend/](backend/) |

Each app's complete feature inventory lives in its own README, linked above; this central file is the umbrella for the whole suite.

> The `versionName` / `versionCode` values above are those **declared in the source** (`android/app/build.gradle.kts`, `DualPhone/android/app/build.gradle.kts`) and match the build numbers advertised by the backend's update metadata — i.e. the **latest published signed APKs**. See [Releases](https://github.com/ShaDevPro/Sable/releases) for publication dates and assets.

> [!NOTE]
> **System-native design:** Contacts, avatars, and call history live directly in Android's official `ContactsProvider` and `CallLog` — no shadow databases, no remote account sync required.

> [!TIP]
> **Official website:** [sable-website-seven.vercel.app](https://sable-website-seven.vercel.app) — the marketing site is deployed from its own Vercel project and is **not** part of this repository.

---

## 📥 Download & Try the Releases

No build required — install the latest signed APKs and try the suite:

| App | Package | Stable download |
| --- | --- | --- |
| **Sable** (Messages / SMS / MMS) | `app.sable` | [Sable.apk](https://sable-back.vercel.app/apk/Sable.apk) |
| **DualPhone** (Phone & Contacts) | `com.dualphone.app` | [DualPhone.apk](https://sable-back.vercel.app/apk/DualPhone.apk) |

- Versioned archives are attached to this repository's **GitHub Releases** (`Sable-<version>.apk` / `DualPhone-<version>.apk`).
- The apps self-check for updates on launch, defer a version for 24h, then download and verify the APK's **SHA-256 checksum** before opening Android's installer.
- After installing, grant `ROLE_DIALER` + `ROLE_CALL_SCREENING` to DualPhone and `ROLE_SMS` to Sable.

---

## 🏗️ Architecture

```mermaid
flowchart TB
    subgraph Client["📱 Android clients — local-first · both APKs share one signing key"]
        Sable["💬 Sable Messages (app.sable)"]
        DualPhone["☎️ DualPhone (com.dualphone.app)"]
        Bridge["🔒 CompanionProvider<br/>content://app.sable.companion<br/>app.sable.permission.COMPANION (signature)"]
        Sable --- Bridge
        DualPhone <-->|"ContentResolver.call()"| Bridge
        Sable -->|"PLACE_CALL broadcast — delegated dial"| DualPhone
    end

    subgraph System["🤖 Android system providers"]
        Contacts["👥 ContactsProvider"]
        Telecom["📞 Telecom & CallLog"]
        Sms["✉️ Telephony Provider & SmsManager"]
    end

    Sable -->|"read names & avatars"| Contacts
    DualPhone <-->|"read · edit · vCard · groups"| Contacts
    DualPhone <-->|"calls · dialer · screening"| Telecom
    Sable <-->|"SMS/MMS send & sync"| Sms

    subgraph Backend["☁️ Sable API — Vercel Hobby (free)"]
        API["⚡ /api/** serverless functions"]
    end

    Sable -.->|"opt-in: updates · Cloud AI · TTS"| API
    DualPhone -.->|"opt-in: updates"| API
```

### 🔗 How the two APKs are linked

The suite is **two independently installed APKs that cooperate**, not one app split
in two. Everything below is audited from the shipped manifests and sources.

**1. A shared signing identity (the trust root).** Both APKs are published under the
**same signing key**. `app.sable` declares a **`signature`-level permission**,
`app.sable.permission.COMPANION`, and `com.dualphone.app` requests it in its manifest.
Android therefore grants the link **only to same-signed builds** — a repackaged or
third-party APK cannot open the bridge even though the provider is `exported`.

**2. Sable → DualPhone: the `CompanionProvider` contract.** Sable exports the
`app.sable.companion` authority (`.data.CompanionProvider`, `exported="true"`, guarded
by the signature permission above). It is a **`call()`-only** provider — `query`,
`insert`, `update` and `delete` are intentionally no-ops. The full, audited contract:

| URI path | `call()` methods | Shared payload |
| --- | --- | --- |
| `…/appearance` | `get_appearance` · `set_appearance` | Theme + app language (EN/FR/AR), synced **both ways** |
| `…/contact-sims` | `get_contact_sim` · `set_contact_sim` | Per-contact preferred SIM (`contact_id` → `subscription_id`) |
| `…/blocked` | `get_shared_blocks` · `set_shared_block` · `seed_shared_blocks` | Shared **block list** |
| `…/allowed` | `get_shared_allowed` · `set_shared_allowed` · `seed_shared_allowed` | Shared **allow list** |
| `…/block-policy` | `get_block_policy` · `set_block_policy` | Mode (`BLACKLIST`/`WHITELIST`/`CONTACTS_ONLY`/`BLOCK_UNKNOWN`) + **silent-hours** window |
| `…/caller` | `get_caller_info` | Caller hint resolved from SMS context (thread / mention) → name, category, spam flag, clue source |
| `…/agent` | `run_agent_tool` | DualPhone's assistant runs Sable's **SMS tools** (send / read / search), with a 20 s timeout |

Every write fires `notifyChange()`, so the other app refreshes live. `get_caller_info`
deliberately skips private and group threads, and the agent tools keep the
confirmation step on the DualPhone side.

**3. DualPhone → Sable: delegated dialing.** The reverse direction is a broadcast.
DualPhone exposes `SableCallReceiver` (`com.dualphone.app.action.PLACE_CALL`, extra
`number`), itself protected by the **same** signature permission. When Sable's
assistant locates a number (for example from the web) and the user consents,
**DualPhone — the holder of the Telecom accounts — places the call** with an explicit
handle, avoiding the system “Call with” chooser. Both apps also declare package
visibility (`<queries>`) for `app.sable` / `com.dualphone.app` and the companion
provider authority, as required on Android 11+.

**Also shared, through Android's own providers — not the bridge:** contacts, names and
avatars come from the platform `ContactsProvider` (DualPhone owns editing, vCard and
groups; Sable reads names and avatars), call history lives in `CallLog` / Telecom on
DualPhone, and messaging in the Telephony Provider on Sable. Each app still keeps its
**own private local database** — no data is mirrored between them.

---

## 🌟 Key Features

Every item below maps to code shipped in the two APKs (UI strings, manifests,
and platform services). This is the **implemented feature inventory** — actual
availability and behaviour may vary by Android version, device manufacturer,
carrier and granted permissions.

### 💬 Sable — Messages, SMS & MMS (`app.sable`, default SMS app)

- **Default SMS role & system integration** — `ROLE_SMS` with `SMS_DELIVER`,
  `WAP_PUSH_DELIVER`, `SENDTO`, `RESPOND_VIA_MESSAGE` (reply from the Android
  notification shade), MMS WAP-push handling, an always-on `ContentObserver`
  sync, and an **import from this phone** that recovers SMS/MMS already stored
  in the system provider.
- **Reliable sending** — multi-part (segmented) SMS, MMS send/receive with
  compression, group MMS, a live **segment counter** (Arabe/UCS-2 aware, e.g.
  « 70 caractères restants »), delivery reports, a default SIM plus a **per-conversation
  SIM** override, resend, cancel-send, and transient-failure grace handling so
  carrier/IMS retries do not produce premature failure alerts.
- **Send control** — configurable **undo-send window** with an inline *Sending
  soon… / Undo send* banner, **scheduled messages** (in 1 min, in 1 h, tomorrow
  9:00, or a custom date & time) with a *Scheduled* screen to view/delay/reschedule,
  and an **individual broadcast** mode that sends a separate SMS to each
  recipient.
- **Conversation UX** — pin, mute, archive, snooze, spam / not-spam, star
  messages, quote-reply, *Remind me*, drafts, select-all, multi-select actions,
  configurable **left/right swipe actions**, floating **system bubbles**, slim
  i18n sender badges, red unread badges, contact avatars, OTP highlight with
  one-tap copy, opt-in link/short-URL expansion, OpenGraph link previews, and
  location sharing.
- **Organisation** — smart categories (**Personal, Transactions, Codes/OTP,
  Promotions, Alerts, Hidden**), custom **labels**, **auto category rules**
  (match on body/sender), reusable **message templates** with variables
  (`{name}`, `{first}`, `{time}`, `{date}`), full-text message search (FTS),
  and per-contact notification channels (custom sound, vibration, DND bypass).
- **Privacy & app lock** — a **Private / Hidden space** protected by a
  salted-hash password (encrypted message bodies, hide/unhide, unhide-all),
  a **biometric / device-credential app lock** on the whole app, hidden-code
  previews, and **auto-delete of OTP messages** after *N* days.
- **Filtering & spam** — blacklist / whitelist / **contacts-only** / block-unknown
  policies, a **silent-hours** window, a **6-digit PIN lock** guarding the
  filtering settings, a rejected-messages log, and a rejected-calls log.
- **Storage cleaner** — one-tap cleanup of old OTPs, attachments over 1 MB, and
  duplicate messages.
- **Backup & restore** — **JSON** export *and* **SMS Backup XML** export,
  optional **passphrase encryption** (PBKDF2 + AES), **scheduled automatic
  backup**, JSON/XML import, and restore merging with duplicate detection.
- **Opt-in Cloud AI** — a single **on/off switch**, off by default. When enabled,
  AI writing actions run through the official **Sable backend** (free), which
  holds the model key **server-side** — **no provider key is ever stored on your
  device**. Actions: *suggest a reply, improve, shorten, translate, summarize,
  custom instruction*, plus **AI smart replies** and a **scam / phishing check**.
  Five **tones** (natural, professional, friendly, concise, polite), a draft
  preview with replace/append/regenerate, and a strict rule: the result only
  updates the draft and **nothing is ever sent automatically**. Private, spam,
  and OTP threads are excluded and codes are redacted before any request.
- **Hands-free voice assistant** — launched from the home-screen widget (*tap to
  talk*) or in-app, with listening / thinking / speaking states, and explicit
  **confirmation prompts before acting** (send an SMS, block a number, consult
  credit via USSD). Includes a personal Cartesia key option, an **action
  journal**, and a kill switch. (Arabic text-to-speech is not supported by the
  engine and is surfaced honestly as text.)
- **Reminders from your SMS** — automatic detection of appointments and
  deadlines in incoming messages, surfaced as reminders with notifications at
  their due time.
- **Home-screen widget** — time, live **weather** and your week at a glance,
  using GPS or a chosen city with saved places, plus the tap-to-talk assistant.
- **Settings** — language (EN/FR/AR), theme (system/light/dark), **Eastern
  Arabic digits**, undo window, delivery reports, MMS download (always / Wi-Fi /
  manual), roaming downloads, hide OTP in previews, OTP auto-delete days,
  short-link expansion, system bubbles, per-contact channels, and swipe actions.
- **Self-update** — checks the backend, defers a version for 24h, downloads the
  APK and **verifies its SHA-256** before handing it to Android's installer.

### ☎️ DualPhone — Phone & Contacts (`com.dualphone.app`, default dialer)

- **Two launchers, one APK** — a **Phone** entry (`ROLE_DIALER`) and a separate
  **Contacts** entry, sharing one install and the Android data.
- **Smart dialer** — full keypad with **T9 name/number search**, dial
  suggestions, number save/save-as-contact, clipboard paste, configurable
  **speed-dial slots**, a per-call **SIM picker sheet** (with a “single SIM — no
  choice” state), **per-contact SIM preference** remembered and synced with
  Sable, device-default fallback, and instant emergency bypass.
- **Adaptive in-call screen** — Answer / Decline / Hang up, Mute, Speaker /
  Earpiece / Bluetooth / Headset routing, Hold / Resume, Swap, and *Add call*;
  multi-call handling (call waiting, *answer & end current call*), a full set of
  call states (dialing, connecting, on hold, forwarded, recipient busy, private
  number…), **API 34+ `CallEndpoint` routing**, and real-time luminance analysis
  on contact photos to keep text legible.
- **Recents** — filters (All / Incoming / Outgoing / Missed / Rejected),
  call-type classification (including *blocked*, *voicemail* and *answered
  elsewhere*), per-entry details, multi-select delete from the system call log,
  call-back, and an unread missed-calls badge.
- **Full contacts suite** — create/edit with given/middle/family/nickname,
  company & job title, multiple typed phone numbers (mobile/home/work/main/other
  with a primary), emails, postal address, website, notes, **birthday**,
  relationship, photo, and a **custom ringtone**; **favorites** with manual
  ordering; **groups** (create/rename/delete); account filtering (Google / SIM /
  device / other); **duplicate merging**; a **recently-deleted (trash)** recovery
  view; **vCard import/export**; **contact QR codes**; per-contact history; and
  deep links to **WhatsApp / Viber / Telegram / Signal** for linked apps.
- **Global search** — one field across contacts, calls and favorites.
- **Call screening** (`ROLE_CALL_SCREENING`) — blacklist / whitelist / policy
  modes, *block unknown*, **block suspicious** (spam-score threshold), a
  **silent-hours** window, a **6-digit PIN lock** on the settings, and a
  **blocked-calls log**. Emergency numbers are never blocked.
- **On-device caller ID** — contacts first → Sable bridge (known sender, SMS
  signature, shared spam flag, verified) → carrier **CNAP + STIR/SHAKEN** badges
  → local user labels → offline **prefix classification** (French telemarketing
  ranges, US toll-free, Moroccan special ranges) → optional open directories
  (**OpenStreetMap / Wikidata**). Online caller lookup ships **disabled**.
- **Call notes** — an after-call prompt to write (or **dictate by voice**) a note,
  and a per-number notes section in the contact card.
- **Call-back reminders** — schedule *in 1 h / tomorrow 9:00 / custom* with a
  one-tap call action from the notification.
- **Credit badge** — save the USSD balance code per operator once, then tap the
  header badge to consult the balance for a chosen SIM, capturing the operator’s
  USSD reply on screen (with a fallback to the system dialog and an explicit
  hint for operators that reply by SMS, e.g. Mobilis).
- **Carrier services** — per-SIM **call waiting**, **call forwarding**
  (always / busy / unanswered / unreachable, with reset), **caller-ID show/hide**,
  **voicemail number**, and **SIM lock**, driven through the network.
- **Voicemail** — dial the carrier voicemail number Android exposes per SIM.
- **Missed-calls AI summary** — the built-in assistant gathers recent missed
  calls and writes a short summary (regenerate / retry).
- **Voice assistant & widget** — the same Sable AI agent from the home-screen
  widget: place a call, check credit, block a number, send an SMS through Sable,
  or look up a business — with the same confirmation-before-acting model,
  action journal and kill switch. Widget shows time, weather and the week.
- **Quick replies** — editable canned messages offered when you decline a call,
  restorable to defaults.
- **Encrypted backup & restore** — selectable sections (**preferences, local
  lists & caller data, contacts, call log**) written to an optional
  password-encrypted JSON (PBKDF2 + AES-GCM), with merge/restore and
  per-section error reporting. vCard import/export stays available for
  interoperability.
- **Device diagnostics** — a truthful capability report: dialer role, screening,
  SIMs, contacts read/write, Google sync, voicemail number, visual voicemail and
  call recording availability, and system block list.
- **Settings & info** — language (EN/FR/AR with RTL), theme, name order & sort,
  keypad haptics, vibrate on answer / hangup, default-dialer status, permission
  overview, accounts & sync, plus Privacy, Terms, Help and Share (QR +
  download link).
- **Self-update** — same backend check, download and **SHA-256 verification**
  before the installer.

---

## ☁️ Sable API — Backend

The backend lives in [`backend/`](backend/) and is **free to use**. The public instance runs on a **Vercel Hobby (free) plan** with the **Upstash Redis free tier** for rate limiting — free **today**, but subject to those providers' quotas and fair-use limits, and it may be throttled or unavailable if those tiers change.

- **Base URL:** `https://sable-back.vercel.app`
- **Cost to you:** zero — no accounts, no keys, no billing (within the free tiers above). Fair-use per-IP / per-device rate limits keep it sustainable.
- You can **self-host for free** on your own Vercel account (see [Deploying the backend](#-deploying-the-backend)).

Everything is **stateless**: contacts, messages and call logs stay on the phone. The backend **never persists messages, contacts, call logs, AI prompts or conversation history**. To prevent abuse it stores only **pseudonymised rate-limit keys** — HMAC-SHA256 fingerprints of IP / device identifiers, **never the raw values** — in Upstash Redis, with short sliding windows (minutes to one day).

### 🔌 Endpoints

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET` | `/api/app-update?app=sable\|dualphone` | Version + `SHA-256` + APK `downloadUrl`. |
| `POST` | `/api/ai/chat` | Optional Cloud AI completion (NVIDIA NIM). |
| `POST` | `/api/ai/agent` | Stateless tool-calling bridge (server never executes tools). |
| `POST` | `/api/ai/voice/tts` | Optional Cloud text-to-speech (Cartesia, WAV). |

Two **separate** opt-ins gate these endpoints — nothing leaves the device until the relevant switch is on **and** you take an action:

- **Cloud AI** (off by default) — the writing actions above, via `/api/ai/chat`.
- **Assistant** (on by default, its own switch) — the agent brain (`/api/ai/agent`) and cloud voice / TTS (`/api/ai/voice/tts`).

Details:

- **Chat / agent model:** `nvidia/nemotron-3.5-super-vl-120b-a12b` (primary), with `nvidia/nemotron-3-ultra-550b-a55b` as fallback — NVIDIA NIM, called with a **server-side key**.
- **Cloud voice:** Cartesia (`sonic-latest`, backend-pinned API version).
- **If the backend is unavailable:** AI actions fail gracefully with an error — no draft is modified and nothing is sent.
- **Retention:** Sable persists no prompts, transcripts or audio; any retention by the upstream model providers themselves is governed by their own policies.

### 📝 Note on TruecallerJS

Online caller identification previously relied on **[TruecallerJS](https://github.com/sumithemmadi/truecallerjs)**, which is a **discontinued, unmaintained upstream project**. As a result its integration is **hidden and disabled** in the apps, the caller-ID endpoints have been **removed from the backend**, and **its sources are intentionally not part of this repository** — they are excluded by [`.gitignore`](.gitignore) and must never be committed.

Caller identification now runs **entirely on-device**: native contacts, telemarketing-prefix classification, carrier **STIR/SHAKEN**, and key-less open directories (OpenStreetMap / Wikidata). This project is **not** affiliated with Truecaller.

### 🚀 Deploying the backend

Import this repository into Vercel with the **Root Directory set to `backend/`**, then configure:

| Variable | Required | Purpose |
| --- | --- | --- |
| `CALLER_ID_CHALLENGE_SECRET` | ✅ | Random secret ≥ 32 chars. HMAC secret used to fingerprint **all** rate-limit identifiers (IP / device) before they become Redis keys — **not** caller-ID-specific (the name is legacy, kept for backward compatibility). |
| `UPSTASH_REDIS_REST_URL` / `UPSTASH_REDIS_REST_TOKEN` | ✅ | Upstash Redis for rate limiting. |
| `NVIDIA_NIM_API_KEY` | Cloud AI | Server-only NVIDIA NIM key. |
| `CARTESIA_API_KEY` | Cloud TTS | Server-only Cartesia key. |
| `CARTESIA_TTS_MODEL` / `CARTESIA_TTS_VOICE` | Optional | Override the default TTS model/voice. |

Never commit secret values. See [`backend/`](backend/) for the full implementation.

---

## 🗂️ Repository Layout

```text
.
├── .github/                    # Issue/PR templates + Android CI
├── android/                    # Sable (SMS/MMS) Android project
│   ├── app/
│   ├── keystore.properties.example
│   └── README.md
├── DualPhone/
│   └── android/                # DualPhone (Phone & Contacts) Android project
│       ├── app/
│       ├── keystore.properties.example
│       └── README.md
├── backend/                    # Sable API — Vercel serverless functions (free)
│   ├── api/                    # app-update + ai endpoints
│   ├── package.json
│   └── vercel.json
├── CONTRIBUTING.md
├── SECURITY.md
├── LICENSE                     # Sable Source-Available License 1.0 (non-commercial)
└── NOTICE
```

*(Local web prototypes, the standalone marketing website, keystores, backups, build outputs and the release `.apk` binaries are excluded via [`.gitignore`](.gitignore) — the signed APKs are distributed through [GitHub Releases](https://github.com/ShaDevPro/Sable/releases) and the backend's static assets.)*

---

## 🛠️ Building from Source

### 📋 Prerequisites
- **JDK 17** (Eclipse Temurin / OpenJDK 17)
- **Android SDK** (`compileSdk 36`, `minSdk 26`, `targetSdk 36`)
- **Node ≥ 18** (for the backend)
- Both Android projects ship their own Gradle Wrapper (`Gradle 8.14.3`).

### 🤖 Android apps

**Sable (SMS/MMS):**
```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

**DualPhone (Phone & Contacts):**
```bash
cd DualPhone/android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.

### ☁️ Backend

```bash
cd backend
npm install
npm run check:api   # Type-check the Vercel API functions
```

---

## 🔐 Release Signing & Distribution

Signing credentials (`keystore.properties`, `*.jks`) are **never** committed to version control.

1. Copy [`android/keystore.properties.example`](android/keystore.properties.example) to `android/keystore.properties` (and [`DualPhone/android/keystore.properties.example`](DualPhone/android/keystore.properties.example) to `DualPhone/android/keystore.properties`).
2. Fill in your local keystore path, alias, and passwords.
3. Build signed release APKs:
   ```bash
   ./gradlew :app:assembleRelease
   ```

Official signed builds are distributed through two channels:
1. **GitHub Releases** of this repository (`Sable-<version>.apk` / `DualPhone-<version>.apk`).
2. The **backend** update endpoint — stable downloads at `https://sable-back.vercel.app/apk/Sable.apk` and `https://sable-back.vercel.app/apk/DualPhone.apk`, with a published SHA-256 checksum per release.

---

## 📱 Installation & Android Platform Notes

1. Install both APKs (`Sable` and `DualPhone`) under the same Android user profile.
2. Open **DualPhone** and grant the default Phone (`ROLE_DIALER`) and Call Screening (`ROLE_CALL_SCREENING`) roles when prompted.
3. Open **Sable** and grant the default SMS (`ROLE_SMS`) role.

> [!IMPORTANT]
> **Emergency calls go through the system dialer.** By Android platform design (`android.telecom.InCallService`), the preloaded system dialer always renders the emergency call UI (`112`, `911`, …), even when a third-party app holds `ROLE_DIALER`.

---

## 🌍 Localization

Both applications ship complete localization across three languages:
- **English** (`values/strings.xml`)
- **French** (`values-fr/strings.xml`)
- **Arabic** (`values-ar/strings.xml`, with full RTL support)

---

## 🧭 Project Origin

This project initially began with **Grok**—a heritage still visible in the early workspace layout and package structure (`app.sable` and `com.dualphone.app`)—before evolving through extensive native Android engineering into the two-APK **Sable** communication suite and its backend maintained in this repository.

---

## 🧪 Audit, Known Limitations & Roadmap

> [!IMPORTANT]
> **Shared on purpose.** Sable is a single-maintainer project in daily personal use. It works and is stable in practice — but *"it works for me"* is not the same as *"proven for everyone"*. An external technical review of the sources flagged the areas below, and we publish them openly so contributors can help **verify and improve** them. Security-sensitive findings are handled privately — see [SECURITY.md](SECURITY.md).

**Status is deliberately split into three levels:**

| Level | Meaning |
| --- | --- |
| ✅ **Verified** | Exercised and confirmed on real devices and/or by tests. |
| 🟡 **Implemented, not exhaustively tested** | Shipped in the APKs and used in practice, but not proven across every device, carrier and Android version. |
| 🔴 **Open work** | Known gap or technical debt — **open to contribution**. |

### 🔴 Open work — contributions welcome

- **Enforce Lint.** `abortOnError` / `checkReleaseBuilds` are disabled in both Gradle modules. CI now runs Android Lint and detekt **in report-only mode** (`continue-on-error`, reports uploaded as artifacts, see [`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)) — the findings are visible but not yet blocking. Re-enable blocking lint and make the pipeline fail on regressions.
- **Break up the giant files.** `android/.../ui/Screens.kt` (~6.3k lines), plus `Messaging.kt`, `SettingsScreens.kt`, `ContactScreens.kt`, `PhoneScreens.kt` and `ViewModels.kt` (roughly 1k–2.1k lines each), make changes risky and regressions hard to isolate. Split them by feature/responsibility — without rewriting the apps.
- **Strengthen the two-APK bridge.** The companion `ContentProvider` handles external `call()` requests synchronously (with a fixed timeout ceiling). Longer operations should move to an asynchronous IPC design, and the hard scenarios need on-device coverage: uninstalling one APK, updating only one APK, version mismatch, revoked permissions, device reboot, simultaneous calls, and process death mid-operation.
- **Backup & restore completeness.** The XML export focuses on messages, and the JSON export skips messages whose body lives only in an encrypted field. Make the guarantees explicit, and add restore tests so a backup can never silently be partial.
- **Test coverage.** Unit tests exist for both apps; what is missing is integration tests (including inter-APK), real SMS/MMS scenarios, role-after-install/update checks, permission revocation, and backup/restore. Release builds and signed-APK verification are also not yet in CI.
- **Harmonise the two Gradle builds.** `android/` and `DualPhone/android/` diverge in dependency versions and build rules — align them.
- **Keep the documentation honest.** Docs have occasionally run ahead of the code. When a feature ships or changes, update the affected READMEs in the same Pull Request.

### 🟡 Implemented, not exhaustively tested

- SMS/MMS transport, Dual-SIM routing, Telecom / dialer and `CallScreeningService`, the companion bridge, the Room databases, backups, and the opt-in Cloud AI / voice assistant — all shipped and in daily use, but **not validated against every OEM skin, carrier and Android version**.

### 📱 Compatibility Matrix

> [!WARNING]
> **Not filled in yet — deliberately.** The rows below are **placeholders**. They are only to be completed with **real, reproduced results** on physical devices, never inferred. Contributors who have tested a given environment are very welcome to open a PR adding their result.

| Environment | Status |
| --- | --- |
| Android 8 – 10 (API 26–29) | To be documented |
| Android 11 – 13 (API 30–33) | To be documented |
| Android 14 – 16 (API 34–36) | To be documented |
| Samsung One UI | To be tested / documented |
| Xiaomi HyperOS / MIUI | To be tested / documented |
| Oppo / OnePlus ColorOS | To be tested / documented |
| Google Pixel (stock Android) | To be tested / documented |
| Dual-SIM (per manufacturer) | To be documented |

### ✅ Verified on

> [!WARNING]
> **Not filled in yet.** List only environments where the suite was **actually exercised end-to-end** (install, default roles, send/receive SMS & MMS, calls, contacts, companion bridge). Day-to-day personal use is **not** by itself a "Verified" entry for a whole Android version.

| Device / model | Android version | Verified scope | Date |
| --- | --- | --- | --- |
| *(to be documented)* | *(to be documented)* | *(to be documented)* | *(to be documented)* |

> [!NOTE]
> **Found a security issue?** Please **do not** open a public issue with exploit details — report it privately as described in [SECURITY.md](SECURITY.md).

---

## 🤝 Contributing, Security & License

- Contributions are warmly welcome! Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a Pull Request.
- Please report security vulnerabilities privately as described in [SECURITY.md](SECURITY.md).
- **Licensing:**
  - Applications and backend are released under the **Sable Source-Available License 1.0** — free for personal, educational and other non-commercial use and for contributions; **commercial use, monetisation and distribution through any app store are prohibited** and reserved to the author. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
  - No third-party caller-identification library is bundled: **TruecallerJS is a discontinued project and is deliberately excluded** from this repository (see the [note above](#-note-on-truecallerjs)).

---

<div align="center">

**<img src="assets/sable-icon.svg" alt="Sable" width="22" height="22" /> Sable** — *messaging that stays yours.*

Crafted with care by **[ShaDevPro](https://github.com/ShaDevPro)**.

**Designed and engineered with sovereign rigor by ShaDevPro** 🇩🇿

</div>

---

## 📬 Contact

<div align="center">

📧 **Email:** [s.h.a.dev.pro@gmail.com](mailto:s.h.a.dev.pro@gmail.com)

💬 **WhatsApp:** [+213 540 517 176](https://wa.me/213540517176)

</div>

Copyright © 2026 **S.H.A dev** — all rights reserved.
