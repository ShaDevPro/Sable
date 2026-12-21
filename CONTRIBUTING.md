# Contributing to Sable

Thank you for your interest in contributing to **Sable** (`Sable Messages` + `DualPhone`)! Bug fixes, UI/UX refinements, translations, unit tests, and documentation improvements are all welcome.

---

## 1. Pull Request Workflow

1. **Fork** the repository and create a focused branch from `main` (e.g., `fix/...`, `feat/...`, `i18n/...`, `docs/...`).
2. Keep each Pull Request scoped to a single logical change with a clear description.
3. Run the unit tests and debug builds locally for every app you touch before opening a PR:

```bash
# Sable (SMS / MMS)
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug

# DualPhone (Phone & Contacts)
cd DualPhone/android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows PowerShell, replace `./gradlew` with `.\gradlew.bat`.

GitHub Actions (`.github/workflows/android-ci.yml`) automatically runs both test and debug build suites on every push and Pull Request.

---

## 2. Engineering & Privacy Guidelines

- **Stack**: Kotlin, Jetpack Compose, Material 3 (`minSdk = 26`, `targetSdk = 36`, `Java 17`).
- **Local-first privacy**:
  - Never add analytics, crash-reporting trackers, or ad SDKs.
  - Never upload contacts, SMS messages, or call logs to any server unless explicitly initiated by the user in an opt-in feature (such as the opt-in Cloud AI assistant or opt-in link preview).
- **Internationalization (i18n)**:
  - Place all user-facing strings in XML resources across all three supported locales:
    - `res/values/strings.xml` (English)
    - `res/values-fr/strings.xml` (French)
    - `res/values-ar/strings.xml` (Arabic, RTL-compatible)
- **Unit tests**:
  - Add or update JUnit tests for domain logic, parsing, filtering, and telephony state transitions.

---

## 3. Never Commit Sensitive or Generated Files

Do not include any of the following in commits or Pull Requests:
- `keystore.properties`, `local.properties`, `*.jks`, `*.keystore`, `*.p12`, `*.pem`, `*.env`
- Compiled binaries (`*.apk`, `*.aab`), Gradle caches, or `build/` directories
- Personal backups, screenshots containing private numbers/messages, or API keys
- Unrequested `versionCode` / `versionName` bumps in feature or bug-fix PRs

---

## 4. License Agreement

This repository is licensed under the **Sable Source-Available License 1.0** ([LICENSE](LICENSE)). It is free for personal, educational and other non-commercial use; **commercial use, monetisation and publication on any app store are not permitted** (they are reserved to the author). By submitting a Pull Request, you agree to Section 6 of that license: you grant the author a perpetual license to use, modify, distribute and commercialise your contribution as part of the project, while you keep ownership of your contribution.
