# Sable

Android SMS/MMS app built with Kotlin and Jetpack Compose (`minSdk 26`, `targetSdk 36`).
Sable (`app.sable`, currently `1.0.50` / `versionCode 51`) handles the **Messages** role in the three-icon Sable + DualPhone suite.

## Build & Test

From `android/`:

```powershell
# Windows
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

```bash
# Linux / macOS
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

To build a signed release APK, copy `keystore.properties.example` to `keystore.properties`, point it to your local release keystore (kept outside Git), and run:

```bash
./gradlew :app:assembleRelease
```

## Install

Sideload the APK, then grant the default SMS role (`ROLE_SMS`). Sable imports messages from the Android Telephony Provider and sends through `SmsManager`.

## Features

- **System role** — default SMS app (`ROLE_SMS`) with `SMS_DELIVER`,
  `WAP_PUSH_DELIVER`, `SENDTO` and `RESPOND_VIA_MESSAGE`; inbox import from the
  Android Telephony Provider and always-on `ContentObserver` sync.
- **Sending** — multi-part/segmented SMS (UCS-2 aware segment counter), MMS
  send/download, group MMS, delivery reports, configurable undo window with an
  inline "Undo send" banner, scheduled sends (1 min / 1 h / tomorrow 9:00 /
  custom date-time) with a *Scheduled* screen, individual broadcast (one SMS per
  recipient), default SIM + per-conversation SIM.
- **Conversations** — archive, pin, mute, snooze, spam/not-spam, star,
  quote-reply, remind-me, drafts, select-all, swipe actions (configurable),
  floating system bubbles, per-contact notification channels, red unread
  counters, inline reply and one-tap OTP copy, opt-in short-link expansion,
  link previews, location sharing.
- **Organisation** — categories (Personal / Transactions / Codes / Promotions /
  Alerts / Hidden), automatic category rules, labels, reusable templates with
  `{name} {first} {time} {date}` variables, and full-text search (FTS).
- **Privacy** — private/hidden space (salted-hash password, encrypted message
  bodies), whole-app biometric/device-credential lock, hidden-code previews,
  OTP auto-delete after *N* days.
- **Filtering** — blacklist / whitelist / contacts-only / block-unknown
  policies, silent-hours window, 6-digit PIN lock on the filtering settings,
  rejected-messages and rejected-calls logs, spam list synchronized with
  DualPhone through the CompanionBridge.
- **Tools** — storage cleanup (old OTPs, attachments > 1 MB, duplicates),
  backup/restore as JSON **or** SMS Backup XML with optional passphrase
  encryption (PBKDF2 + AES) and scheduled automatic backup.
- **Opt-in Cloud AI (BYOK)** — OpenAI, Google Gemini, Anthropic, Mistral,
  OpenRouter and NVIDIA NIM; key stored encrypted on device; model list
  refresh/filter/test, manual model ID, custom endpoint URL (Ollama / LM Studio
  / private proxy); actions for reply, improve, shorten, translate, summarize
  and custom instructions; five tones; AI smart replies; and a scam/phishing
  check. Private, spam and OTP conversations are excluded and verification
  codes are redacted. **AI outputs only update the draft and never auto-send.**
- **Assistant & widget** — hands-free voice assistant (tap-to-talk) with
  confirmation prompts before acting, an action journal and a kill switch;
  home-screen widget with time, live weather and the week.
- **Updates** — backend version check with SHA-256 verification before Android's
  installer.
- **i18n** — French / English / Arabic with full RTL, plus an Eastern-Arabic
  digits option.

Conversation avatars and contact names are read from the Android Contacts Provider used by DualPhone.

## Inter-App Integration

Sable and DualPhone are two separate APKs that cooperate through a
**signature-protected local bridge** — no account, no server:

- **Shared signing identity** — both APKs ship under the *same signing key*. Sable
  declares the `signature`-level permission `app.sable.permission.COMPANION`, which
  DualPhone requests; only same-signed builds can use the bridge.
- **Companion provider** — Sable exports `content://app.sable.companion`
  (`.data.CompanionProvider`, `exported`, guarded by that permission). It is a
  **`call()`-only** provider — `query`/`insert`/`update`/`delete` are no-ops — that
  shares **theme + language**, **per-contact SIM**, the **block / allow lists** and
  **block policy** (mode + silent hours), serves **caller hints** resolved from SMS
  context, and lets DualPhone's assistant run Sable's **SMS tools**. Every write calls
  `notifyChange()` for live refresh.
- **Delegated dialing** — Sable's assistant can hand a number to DualPhone through the
  `com.dualphone.app.action.PLACE_CALL` broadcast (same signature permission), and
  DualPhone — the Telecom account holder — places the call directly.
- **System-level hand-offs** — contact names and avatars come from the shared Android
  `ContactsProvider`, and SMS actions use standard `smsto:` intents.

## Not in this build

RCS, Messages for Web, or automatic cross-device cloud sync. Link unfurling is opt-in and runs locally via HEAD/GET only.

## License

Licensed under the [Sable Source-Available License 1.0](../LICENSE) — personal and non-commercial use only; commercial use, monetisation and app-store distribution are reserved to the author.
