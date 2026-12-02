# Contribuer à Sable

Merci pour votre intérêt pour **Sable** (`Sable Messages` + `DualPhone`) ! Toutes les contributions (correctifs, améliorations UI/UX, traductions, tests, documentation) sont les bienvenues.

---

## 1. Workflow GitHub

1. **Forkez** le dépôt et créez une branche claire depuis `main` (`fix/...`, `feat/...`, `i18n/...`, `docs/...`).
2. Limitez chaque Pull Request à un objectif précis afin de faciliter la relecture.
3. Avant d'ouvrir une PR, vérifiez que les tests et builds debug passent localement pour la ou les apps modifiées :

```bash
# Sable (SMS / MMS)
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug

# DualPhone (Téléphone & Contacts)
cd DualPhone/android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Sur Windows PowerShell, utilisez `.\gradlew.bat`.

---

## 2. Règles techniques & qualité

- **Langage & UI** : Kotlin, Jetpack Compose, Material 3 (`minSdk = 26`, `targetSdk = 36`, `Java 17`).
- **Respect de la vie privée** :
  - Aucun tracker, SDK analytique ou appel réseau caché.
  - Ne jamais collecter ni transmettre les contacts, SMS, journaux d'appels ou clés utilisateur vers un serveur tiers sans action explicite de l'utilisateur.
- **Internationalisation (i18n)** :
  - Tout texte visible doit être placé dans les ressources XML :
    - `res/values/strings.xml` (EN)
    - `res/values-fr/strings.xml` (FR)
    - `res/values-ar/strings.xml` (AR, avec support RTL)
- **Tests unitaires** :
  - Ajoutez ou mettez à jour les tests unitaires JUnit pour toute nouvelle logique métier (`domain`, `telephony`, `ViewModels`, parseurs).

---

## 3. Ce qu'il ne faut jamais commiter

- Aucun fichier `keystore.properties`, `local.properties`, `.jks`, `.keystore`, `.p12`, `.pem`, `.env`.
- Aucun APK compilé (`*.apk`, `*.aab`), fichier de build (`build/`, `.gradle/`) ni capture/donnée personnelle.
- Ne modifiez pas `versionCode` / `versionName` pour une PR fonctionnelle sauf demande explicite de release.

---

## 4. Licence des contributions

Ce projet est publié sous licence **Apache License 2.0** ([LICENSE](LICENSE)). En soumettant une Pull Request, vous acceptez que votre contribution soit distribuée sous les termes de la section 5 de l'Apache License 2.0.
