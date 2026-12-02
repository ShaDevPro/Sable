# Sable

Suite de communication Android locale et respectueuse de la vie privée, composée de **deux APK** complémentaires offrant **trois icônes** dans le lanceur : **Messages**, **Téléphone** et **Contacts**.

> **Licence :** [Apache License 2.0](LICENSE) · **Contributions bienvenues :** [CONTRIBUTING.md](CONTRIBUTING.md)

---

## Les deux applications

| Application | Rôle(s) launcher | Package | Version actuelle | Dossier |
| --- | --- | --- | --- | --- |
| **Sable (Messages)** | Messages (SMS / MMS) | `app.sable` | `1.0.42` (`versionCode 43`) | [android/](android/) |
| **DualPhone** | Téléphone & Contacts | `com.dualphone.app` | `1.0.36` (`versionCode 37`) | [DualPhone/android/](DualPhone/android/) |

### Intégration entre Sable et DualPhone

- **Données système officielles** : contacts, photos et numéros proviennent du `ContactsProvider` Android ; l'historique d'appels et l'écran d'appel passent par `Telecom` et `CallLog`.
- **Pont compagnon (`CompanionBridge`)** : synchronisation locale entre les deux applications pour la SIM préférée par contact, l'apparence partagée (thème/langue FR, EN, AR) et les listes/règles de blocage.
- **Zéro télémétrie** : aucun SDK publicitaire ou analytique. L'assistance IA dans Sable est optionnelle (clé API utilisateur chiffrée via Android Keystore, conversations privées/OTP/spam exclues).

---

## Prérequis de compilation

- **JDK 17** (Temurin / OpenJDK 17)
- **Android SDK** (`compileSdk 36`, `minSdk 26`, `targetSdk 36`)
- Les wrappers Gradle (`gradle-8.14.3`) sont inclus dans chaque projet Android.

---

## Compiler et tester

### 1. Sable (SMS / MMS)

```powershell
# Windows (PowerShell)
cd android
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

```bash
# Linux / macOS
cd android
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

### 2. DualPhone (Téléphone & Contacts)

```powershell
# Windows (PowerShell)
cd DualPhone\android
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

```bash
# Linux / macOS
cd DualPhone/android
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

---

## Signature des releases (mainteneurs)

Les fichiers `keystore.properties` et `*.jks` ne sont **jamais** inclus dans ce dépôt Git.

1. Copiez [android/keystore.properties.example](android/keystore.properties.example) vers `android/keystore.properties` (et de même dans [DualPhone/android/](DualPhone/android/keystore.properties.example)).
2. Renseignez le chemin de votre keystore local et vos mots de passe.
3. Générez l'APK release signé :
   ```bash
   ./gradlew :app:assembleRelease
   ```

Les binaires finaux signés destinés aux utilisateurs doivent être publiés dans les **GitHub Releases**, pas commités dans Git.

---

## Installation sur appareil

1. Téléchargez les deux APK depuis **GitHub Releases** (`Sable-<version>.apk` et `DualPhone-<version>.apk`) sous le même profil Android.
2. Ouvrez **DualPhone** et accordez le rôle système **Téléphone par défaut** (`ROLE_DIALER`).
3. Définissez **Sable** comme application **SMS par défaut** (`ROLE_SMS`).

*(Note Android : pour les numéros d'urgence comme `112` ou `911`, Android impose toujours l'interface du composeur système préinstallé, même lorsqu'une application tierce détient `ROLE_DIALER`.)*

---

## Origine du projet

Ce projet a initialement débuté avec **Grok** (ce qui se reflète dans l'organisation initiale des modules et le nommage des packages `app.sable` et `com.dualphone.app`), puis a été poursuivi, enrichi et fiabilisé pour former la suite Android native **Sable** à deux APK.

---

## Documentation et sécurité

- [Guide de contribution](CONTRIBUTING.md)
- [Politique de sécurité](SECURITY.md)
- [Notes techniques Sable (SMS)](android/README.md)
- [Notes techniques DualPhone](DualPhone/README.md)
- [Licence Apache 2.0](LICENSE) · [NOTICE](NOTICE)
