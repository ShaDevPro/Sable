# Sable

Android SMS/MMS app built with Kotlin and Jetpack Compose (`minSdk 26`, `targetSdk 36`).
Sable (`app.sable`, currently `1.0.42`) handles the **Messages** role in the three-icon Sable + DualPhone suite.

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

Default SMS role (`SMS_DELIVER`, `WAP_PUSH_DELIVER`, `SENDTO`, `RESPOND_VIA_MESSAGE`), inbox import and `ContentObserver` sync, SMS send with undo window and transient-error recovery, scheduled send, MMS send/download, groups, dual SIM, delivery reports, notifications with inline reply and OTP copy, archive/pin/mute/unread/snooze, red unread counters, categories, private space (biometric lock + encrypted bodies + `FLAG_SECURE`), segment counter, templates, labels, rules, block/spam synchronized with DualPhone, FTS search, file backup with optional passphrase encryption, storage cleanup, app widget, and FR/EN/AR localization.

Optional cloud writing assistance supports OpenAI, Google Gemini, Anthropic, Mistral, OpenRouter, and NVIDIA NIM. Users supply their own API key (encrypted locally in Android Keystore-backed storage). Private, spam, and OTP conversations are excluded from AI context, and verification codes are omitted. AI outputs only update the draft and never auto-send.

Conversation avatars and contact names are read from the Android Contacts Provider used by DualPhone.

## Not in this build

RCS, Messages for Web, or automatic cross-device cloud sync. Link unfurling is opt-in and runs locally via HEAD/GET only.

## License

Licensed under the [Apache License 2.0](../LICENSE).
