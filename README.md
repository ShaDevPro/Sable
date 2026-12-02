<div align="center">

# Sable

**Privacy-first, local-first Android communication suite — two native APKs, three launcher experiences: Messages, Phone, and Contacts.**

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Android API](https://img.shields.io/badge/Android-API_26--36-3DDC84.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF.svg)](https://kotlinlang.org)
[![Localization](https://img.shields.io/badge/i18n-EN_%7C_FR_%7C_AR-informational.svg)](#localization)
[![CI](https://img.shields.io/badge/CI-GitHub_Actions-2088FF.svg)](.github/workflows/android-ci.yml)

</div>

---

## Overview

**Sable** replaces the stock messaging, dialer, and contacts experience on Android without cloud lock-in, ads, or telemetry. The suite is delivered as **two independent Android APKs** that synchronize directly through official Android system providers and a local companion bridge:

| App | Launcher Icon(s) | Package ID | Current Version | Module |
| --- | --- | --- | --- | --- |
| **Sable** | Messages | `app.sable` | `1.0.42` (`versionCode 43`) | [android/](android/) |
| **DualPhone** | Phone & Contacts | `com.dualphone.app` | `1.0.36` (`versionCode 37`) | [DualPhone/android/](DualPhone/android/) |

> **System-native design:** Contacts, avatars, and call history live directly in Android's official `ContactsProvider` and `CallLog`—no shadow databases, no remote account sync required.

---

## Architecture & Inter-App Integration

```mermaid
flowchart LR
    Sable["Sable Messages (app.sable)"]
    DualPhone["DualPhone (com.dualphone.app)"]
    Bridge["CompanionBridge (Local ContentProvider)"]
    Contacts["Android ContactsProvider"]
    Telecom["Android Telecom & CallLog"]
    Sms["Telephony Provider & SmsManager"]

    Sable <-->|"Shared SIM prefs, theme/locale & block lists"| Bridge
    DualPhone <-->|"Shared SIM prefs, theme/locale & block lists"| Bridge
    Sable -->|"smsto: & Contact avatars/names"| Contacts
    DualPhone <-->|"Read/Edit/vCard/Groups"| Contacts
    DualPhone <-->|"Calls, Dialer & Screening"| Telecom
    Sable <-->|"SMS/MMS Send & Sync"| Sms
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
- **Dual-SIM Smart Dialer**: Per-contact SIM memory synced with Sable, device-default fallback, instant emergency bypass (`911`/`112`), T9/dialpad search, and live caller ID lookup.
- **Adaptive In-Call Screen**: Real-time background luminance analysis on contact photos to adapt text contrast, unmistakable active-state toggles (Mute, Speaker, Hold, Keypad, Earpiece/Bluetooth/Wired chips), API 34+ `CallEndpoint` routing, and multi-call swap/merge support.
- **Call Screening (`ROLE_CALL_SCREENING`)**: Local blocklist, allowlist, unknown-caller blocking, silent hours window, and blocked-call log synced with Sable.
- **Full Contacts Suite**: Create/edit contacts, cropped profile photos saved to Android Contacts, birthday reminders, groups, Google/SIM/device account filtering, duplicate merging, trash/undo recovery, and `.vcf` vCard import/export + QR contact cards.

---

## Project Origin

This project initially began with **Grok**—a heritage still visible in the early workspace layout and package structure (`app.sable` and `com.dualphone.app`)—before evolving through extensive native Android engineering into the two-APK **Sable** communication suite maintained in this repository.

---

## Repository Layout

```text
.
├── .github/
│   ├── ISSUE_TEMPLATE/         # Bug & feature request templates
│   ├── workflows/android-ci.yml# GitHub Actions CI for both APKs
│   └── PULL_REQUEST_TEMPLATE.md
├── android/                    # Sable (SMS/MMS) Android project
│   ├── app/
│   ├── keystore.properties.example
│   └── README.md
├── DualPhone/
│   ├── android/                # DualPhone (Phone & Contacts) Android project
│   │   ├── app/
│   │   ├── keystore.properties.example
│   │   └── README.md
├── CONTRIBUTING.md
├── SECURITY.md
├── LICENSE                     # Apache License 2.0
└── NOTICE
```

*(Local web prototypes, keystores, build outputs, backups, and prebuilt `.apk` binaries are intentionally excluded via [`.gitignore`](.gitignore).)*

---

## Building from Source

### Prerequisites
- **JDK 17** (Eclipse Temurin / OpenJDK 17)
- **Android SDK** (`compileSdk 36`, `minSdk 26`, `targetSdk 36`)
- Both projects ship their own Gradle Wrapper (`Gradle 8.14.3`).

### Run Unit Tests & Debug Builds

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

---

## Release Signing & Distribution

Signing credentials (`keystore.properties`, `*.jks`) are **never** committed to version control.

1. Copy [`android/keystore.properties.example`](android/keystore.properties.example) to `android/keystore.properties` (and [`DualPhone/android/keystore.properties.example`](DualPhone/android/keystore.properties.example) to `DualPhone/android/keystore.properties`).
2. Fill in your local keystore path, alias, and passwords.
3. Build signed release APKs:
   ```bash
   ./gradlew :app:assembleRelease
   ```

Official signed builds are distributed through **GitHub Releases** (`Sable-<version>.apk` and `DualPhone-<version>.apk`).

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

## Contributing, Security & License

- Contributions are warmly welcome! Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a Pull Request.
- Please report security vulnerabilities privately as described in [SECURITY.md](SECURITY.md).
- Distributed under the **Apache License 2.0** — see [LICENSE](LICENSE) and [NOTICE](NOTICE).

Copyright © 2026 **S.H.A dev**.
