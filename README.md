<div align="center">

# Sable

**Privacy-first, local-first Android communication suite + free serverless backend — two native APKs (Messages, Phone, Contacts) and the API that powers their optional online features.**

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Android API](https://img.shields.io/badge/Android-API_26--36-3DDC84.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF.svg)](https://kotlinlang.org)
[![Backend](https://img.shields.io/badge/Backend-Free%20on%20Vercel%20Hobby-brightgreen.svg)](#sable-api--backend)
[![Localization](https://img.shields.io/badge/i18n-EN_%7C_FR_%7C_AR-informational.svg)](#localization)
[![CI](https://img.shields.io/badge/CI-GitHub_Actions-2088FF.svg)](.github/workflows/android-ci.yml)

</div>

---

## Overview

**Sable** replaces the stock messaging, dialer, and contacts experience on Android without cloud lock-in, ads, or telemetry. This single repository contains **both**:

1. **The client apps** — two independent native Android APKs that synchronize directly through official Android system providers and a local companion bridge.
2. **The backend** — a free, stateless set of Vercel serverless functions (in [`backend/`](backend/)) that serve only the features a user explicitly opts into.

| Part | Description | Location |
| --- | --- | --- |
| **Sable** (Messages) | SMS & MMS client — `app.sable`, `1.0.49` (`versionCode 50`) | [android/](android/) |
| **DualPhone** (Phone & Contacts) | Dialer & contacts client — `com.dualphone.app`, `1.0.43` (`versionCode 44`) | [DualPhone/android/](DualPhone/android/) |
| **Sable API** | Free serverless backend — app updates + optional Cloud AI / TTS | [backend/](backend/) |

> **System-native design:** Contacts, avatars, and call history live directly in Android's official `ContactsProvider` and `CallLog`—no shadow databases, no remote account sync required.

> **Official website:** [sable-website-seven.vercel.app](https://sable-website-seven.vercel.app) — the marketing site is deployed from its own Vercel project and is **not** part of this repository.

---

## Download & Try the Releases

No build required — install the latest signed APKs and try the suite:

| App | Package | Stable download |
| --- | --- | --- |
| **Sable** (Messages / SMS / MMS) | `app.sable` | [Sable.apk](https://sable-back.vercel.app/apk/Sable.apk) |
| **DualPhone** (Phone & Contacts) | `com.dualphone.app` | [DualPhone.apk](https://sable-back.vercel.app/apk/DualPhone.apk) |

- Versioned archives are attached to this repository's **GitHub Releases** (`Sable-<version>.apk` / `DualPhone-<version>.apk`).
- The apps self-check for updates on launch, defer a version for 24h, then download and verify the APK's **SHA-256 checksum** before opening Android's installer.
- After installing, grant `ROLE_DIALER` + `ROLE_CALL_SCREENING` to DualPhone and `ROLE_SMS` to Sable.

---

## Architecture

```mermaid
flowchart TB
    subgraph Client["Android clients (local-first)"]
        Sable["Sable Messages (app.sable)"]
        DualPhone["DualPhone (com.dualphone.app)"]
        Bridge["CompanionBridge (Local ContentProvider)"]
        Sable <-->|"Shared SIM prefs, theme/locale & block lists"| Bridge
        DualPhone <-->|"Shared SIM prefs, theme/locale & block lists"| Bridge
    end

    subgraph System["Android system providers"]
        Contacts["ContactsProvider"]
        Telecom["Telecom & CallLog"]
        Sms["Telephony Provider & SmsManager"]
    end

    Sable -->|"smsto: & avatars/names"| Contacts
    DualPhone <-->|"Read/Edit/vCard/Groups"| Contacts
    DualPhone <-->|"Calls, Dialer & Screening"| Telecom
    Sable <-->|"SMS/MMS Send & Sync"| Sms

    subgraph Backend["Sable API — Vercel Hobby (free)"]
        API["/api/** serverless functions"]
    end

    Sable -.->|"opt-in: updates, Cloud AI, TTS"| API
    DualPhone -.->|"opt-in: updates"| API
```

---

## Key Features

### Sable — SMS & MMS (`app.sable`)
- **Full Default SMS Role (`ROLE_SMS`)**: `SMS_DELIVER`, `WAP_PUSH_DELIVER`, `SENDTO`, `RESPOND_VIA_MESSAGE`, inbox import, and `ContentObserver` synchronization.
- **Reliable Messaging**: Multi-part SMS, MMS send/receive with compression, configurable **undo-send window**, scheduled messages, dual-SIM selection, delivery reports, and **transient failure grace handling** to avoid premature failure alerts during carrier/IMS retries.
- **Clean Thread UX**: Slim sender badges (`You` / contact name, i18n-aware), RTL-safe typography (`Inter` + `IBM Plex Sans Arabic`), swipe actions, red unread badges, OTP highlight + one-tap copy, link safety / opt-in OpenGraph previews, location sharing, and glanceable home widget.
- **Privacy & Organization**: Smart categories (`Personal`, `Transactions`, `OTP`, `Promotions`, `Alerts`), custom labels, filtering rules, shared block/spam list, full-text search (FTS), **Private Space** (biometric lock + encrypted message bodies + `FLAG_SECURE`), and encrypted file backups.
- **Optional BYOK AI Assistant**: Opt-in draft rewriting, smart replies, summarization, translation, and security checks supporting OpenAI, Google Gemini, Anthropic, Mistral, OpenRouter, and NVIDIA NIM—keys are stored locally in Android Keystore, OTPs are redacted, private/spam/OTP threads are excluded, and nothing is ever sent automatically.

### DualPhone — Phone & Contacts (`com.dualphone.app`)
- **Dual Launcher Architecture**: Dedicated **Phone** (`ROLE_DIALER`) and **Contacts** launcher shortcuts inside a single APK.
- **Dual-SIM Smart Dialer**: Per-contact SIM memory synced with Sable, device-default fallback, instant emergency bypass (`911`/`112`), T9/dialpad search, and offline caller identification (contacts, telemarketing-prefix classification, STIR/SHAKEN, open directories).
- **Adaptive In-Call Screen**: Real-time background luminance analysis on contact photos to adapt text contrast, unmistakable active-state toggles (Mute, Speaker, Hold, Keypad, Earpiece/Bluetooth/Wired chips), API 34+ `CallEndpoint` routing, and multi-call swap/merge support.
- **Call Screening (`ROLE_CALL_SCREENING`)**: Local blocklist, allowlist, unknown-caller blocking, silent hours window, and blocked-call log synced with Sable.
- **Full Contacts Suite**: Create/edit contacts, cropped profile photos saved to Android Contacts, birthday reminders, groups, Google/SIM/device account filtering, duplicate merging, trash/undo recovery, and `.vcf` vCard import/export + QR contact cards.

---

## Sable API — Backend

The backend lives in [`backend/`](backend/) and is **completely free to use**. The public instance runs on a **Vercel Hobby (free) plan** with the **Upstash Redis free tier** for rate limiting.

- **Base URL:** `https://sable-back.vercel.app`
- **Cost to you:** zero — no accounts, no keys, no billing. Fair-use per-IP / per-device rate limits keep it sustainable.
- You can **self-host for free** on your own Vercel account (see [Deploying the backend](#deploying-the-backend)).

Everything is **stateless**: contacts, messages, call logs, and user API keys stay on the phone. The backend never persists prompts, phone numbers, or identifiers.

### Endpoints

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET` | `/api/app-update?app=sable\|dualphone` | Version + `SHA-256` + APK `downloadUrl`. |
| `POST` | `/api/ai/chat` | Optional Cloud AI completion (NVIDIA NIM). |
| `POST` | `/api/ai/agent` | Stateless tool-calling bridge (server never executes tools). |
| `POST` | `/api/ai/voice/tts` | Optional Cloud text-to-speech (Cartesia, WAV). |

Cloud AI must be enabled inside the app before those endpoints are called.

### Note on TruecallerJS

Online caller identification previously relied on **[TruecallerJS](https://github.com/sumithemmadi/truecallerjs)**, which is a **discontinued, unmaintained upstream project**. As a result its integration is **hidden and disabled** in the apps, the caller-ID endpoints have been **removed from the backend**, and **its sources are intentionally not part of this repository** — they are excluded by [`.gitignore`](.gitignore) and must never be committed.

Caller identification now runs **entirely on-device**: native contacts, telemarketing-prefix classification, carrier **STIR/SHAKEN**, and key-less open directories (OpenStreetMap / Wikidata). This project is **not** affiliated with Truecaller.

### Deploying the backend

Import this repository into Vercel with the **Root Directory set to `backend/`**, then configure:

| Variable | Required | Purpose |
| --- | --- | --- |
| `CALLER_ID_CHALLENGE_SECRET` | ✅ | Random secret ≥ 32 chars, used to hash rate-limit identifiers before they become Redis keys. |
| `UPSTASH_REDIS_REST_URL` / `UPSTASH_REDIS_REST_TOKEN` | ✅ | Upstash Redis for rate limiting. |
| `NVIDIA_NIM_API_KEY` | Cloud AI | Server-only NVIDIA NIM key. |
| `CARTESIA_API_KEY` | Cloud TTS | Server-only Cartesia key. |
| `CARTESIA_TTS_MODEL` / `CARTESIA_TTS_VOICE` | Optional | Override the default TTS model/voice. |

Never commit secret values. See [`backend/`](backend/) for the full implementation.

---

## Repository Layout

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
│   ├── public/apk/             # Release APK assets served by the backend
│   ├── package.json
│   └── vercel.json
├── CONTRIBUTING.md
├── SECURITY.md
├── LICENSE                     # Apache License 2.0 (apps + backend)
└── NOTICE
```

*(Local web prototypes, the standalone marketing website, keystores, backups, and build outputs are excluded via [`.gitignore`](.gitignore); the release `.apk` files under `backend/public/apk/` are kept because the backend serves them.)*

---

## Building from Source

### Prerequisites
- **JDK 17** (Eclipse Temurin / OpenJDK 17)
- **Android SDK** (`compileSdk 36`, `minSdk 26`, `targetSdk 36`)
- **Node ≥ 18** (for the backend)
- Both Android projects ship their own Gradle Wrapper (`Gradle 8.14.3`).

### Android apps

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

### Backend

```bash
cd backend
npm install
npm run check:api   # Type-check the Vercel API functions
```

---

## Release Signing & Distribution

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

## Installation & Android Platform Notes

1. Install both APKs (`Sable` and `DualPhone`) under the same Android user profile.
2. Open **DualPhone** and grant the default Phone (`ROLE_DIALER`) and Call Screening (`ROLE_CALL_SCREENING`) roles when prompted.
3. Open **Sable** and grant the default SMS (`ROLE_SMS`) role.

> **Emergency Calls Note:** By Android platform design (`android.telecom.InCallService`), the preloaded system dialer is always used by the OS to display the emergency call UI (`112`, `911`, etc.), even when a third-party app holds `ROLE_DIALER`.

---

## Localization

Both applications ship complete localization across three languages:
- **English** (`values/strings.xml`)
- **French** (`values-fr/strings.xml`)
- **Arabic** (`values-ar/strings.xml`, with full RTL support)

---

## Project Origin

This project initially began with **Grok**—a heritage still visible in the early workspace layout and package structure (`app.sable` and `com.dualphone.app`)—before evolving through extensive native Android engineering into the two-APK **Sable** communication suite and its backend maintained in this repository.

---

## Contributing, Security & License

- Contributions are warmly welcome! Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a Pull Request.
- Please report security vulnerabilities privately as described in [SECURITY.md](SECURITY.md).
- **Licensing:**
  - Applications and backend are distributed under the **Apache License 2.0** — see [LICENSE](LICENSE) and [NOTICE](NOTICE).
  - No third-party caller-identification library is bundled: **TruecallerJS is a discontinued project and is deliberately excluded** from this repository (see the [note above](#note-on-truecallerjs)).

Copyright © 2026 **S.H.A dev**.
