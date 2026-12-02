# DualPhone

**DualPhone** is a single Android APK (`com.dualphone.app`, currently `1.0.36` / `versionCode 37`) that exposes two independent launcher shortcuts: **Phone** and **Contacts**. Together with **Sable Messages** (`app.sable`), the Sable suite provides three launcher roles across two APKs.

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

- **Contact Picker**: Returns the selected Android contact directly to any requesting app.
- **SMS Handoff**: Contact SMS actions use standard `smsto:` intents, opening Sable when Sable is the default SMS app.
- **Add to Contacts**: Sable's "Add to contacts" action launches DualPhone's contact editor prefilled with the phone number.
- **Companion Sync**: Shared SIM preferences per contact, blocklists/allowlists, screening rules, and appearance (theme + language) sync locally with Sable via `CompanionBridge`.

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

Licensed under the [Apache License 2.0](../LICENSE).
