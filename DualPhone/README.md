# DualPhone

DualPhone est une seule application Android avec deux icônes indépendantes :
**Téléphone** et **Contacts**. Avec Sable Messages, la suite présente trois
rôles dans le launcher et deux APK. DualPhone utilise Android Telecom et le
Contacts Provider officiel, sans base parallèle pour l'historique ou le carnet
d'adresses.

## Installer la suite Sable

Installez les deux APK disponibles dans les **GitHub Releases** sous le même profil Android :

- `Sable-<version>.apk` — SMS et MMS (`app.sable`).
- `DualPhone-<version>.apk` — téléphone et contacts (`com.dualphone.app`).

Pour utiliser les deux applications ensemble :

1. Extrayez le ZIP puis installez les deux APK. Si Android le demande,
   autorisez temporairement l'application Fichiers à installer des applications.
2. Ouvrez DualPhone et acceptez sa demande système pour devenir l'application
   Téléphone par défaut. Android contrôle l'attribution de `ROLE_DIALER` ;
   DualPhone ne peut pas se définir comme application par défaut en silence.
3. Dans **Paramètres → Applications → Applications par défaut → Application
   SMS**, choisissez Sable.
4. Lancez Téléphone ou Contacts depuis les deux icônes du launcher. Certains
   fabricants proposent aussi un réglage Contacts par défaut ; Android ne
   fournit pas de rôle Contacts universel sur toutes les versions.

Le sélecteur de contacts de DualPhone renvoie le contact Android choisi à
l'application appelante. L'action SMS d'une fiche utilise l'intent standard
`smsto:` et ouvre Sable lorsque Sable est sélectionnée comme application SMS.
L'action « Ajouter aux contacts » de Sable est dirigée vers l'éditeur DualPhone
et préremplit le numéro ; l'enregistrement renvoie ensuite le contact à
l'application appelante.

## Limites Android et opérateur

Les appels, l'interface d'appel entrant, l'historique, le choix Dual SIM, le
filtrage d'appels, la messagerie vocale, le routage Bluetooth et les
notifications plein écran dépendent de la version Android, des permissions,
du fabricant, des SIM actives et de l'opérateur. Android reste maître des
appels d'urgence et du routage. Cette version ne fournit pas de boîte vocale
visuelle ; l'écran permet seulement d'appeler le numéro fourni par Android.
Les builds et tests unitaires ne certifient pas le fonctionnement sur chaque
téléphone.

Les contacts restent dans le Contacts Provider Android. Les contacts d'un
compte Google se synchronisent donc uniquement si ce compte est configuré et
si la synchronisation Android est activée. La modification d'une fiche met à
jour les champs gérés sans réécrire les autres données, les comptes
propriétaires ou les événements autres que l'anniversaire.
Les photos, noms et numéros proviennent de cette même fiche système dans
Téléphone, Contacts et Sable Messages. Les changements effectués par Contacts
sont propagés aux listes, à l'historique et aux conversations via les
observateurs Android ; aucune copie de contacts n'est synchronisée vers un
serveur Sable.

Dans Récents, les appels manqués sont rouges, les appels reçus verts et les
appels émis bleus, avec une flèche pour distinguer leur sens. Le journal se
rafraîchit au retour dans l'écran et à la fin d'un appel, et reste trié du plus
récent au plus ancien. Le compteur d'appels manqués est effacé quand l'appel
est consulté, si Android autorise l'écriture du journal. Sable affiche en rouge
les messages non lus de chaque conversation.

Le filtrage téléphonique utilise uniquement la liste locale de numéros bloqués
et l'option de blocage des inconnus si le rôle Android de filtrage est accordé.
Il n'y a pas de recherche de réputation en ligne ni de signalement transmis à
Google ou à un serveur DUALPHONE. L'écran Messagerie vocale appelle le numéro
fourni par Android pour chaque SIM ; il ne fournit pas de boîte vocale visuelle.

## Permissions

DualPhone déclare les permissions suivantes et demande l'accès au moment où
la fonction correspondante est utilisée :

- `READ_CONTACTS` et `WRITE_CONTACTS` pour rechercher et modifier les
  contacts ; `GET_ACCOUNTS` pour afficher les comptes de destination.
- `READ_CALL_LOG` et `WRITE_CALL_LOG` pour consulter et gérer l'historique ;
  `CALL_PHONE`, `READ_PHONE_STATE`, `READ_PHONE_NUMBERS` et
  `ANSWER_PHONE_CALLS` pour les fonctions téléphoniques et les abonnements.
- `POST_NOTIFICATIONS` et `USE_FULL_SCREEN_INTENT` pour les notifications
  d'appel, ainsi que `VIBRATE` pour le retour haptique pris en charge.
- `READ_SYNC_SETTINGS` et `READ_SYNC_STATS` pour afficher l'état de
  synchronisation des comptes, et les permissions Bluetooth requises pour le
  routage audio compatible.

Android peut restreindre les permissions sensibles d'appel et d'historique
tant que DualPhone ne possède pas le rôle système approprié. Le refus d'une
permission limite uniquement la fonction concernée.

## Compilation et tests

Depuis `DualPhone/android`, utilisez le wrapper Gradle fourni :

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleRelease
```

Le build release requiert `android/keystore/dualphone-release.jks` et
`android/keystore.properties`. Ces deux fichiers sont exclus du contrôle de
source. Conservez-les en lieu sûr : les
mises à jour doivent réutiliser la même clé et augmenter le `versionCode`.
Ne publiez ni le keystore ni son mot de passe. L'APK release signé est créé
dans `android/app/build/outputs/apk/release/app-release.apk` ; l'APK debug
dans `android/app/build/outputs/apk/debug/app-debug.apk`.

Les deux raccourcis Téléphone et Contacts appartiennent à ce seul APK : aucun
APK DualPhone séparé n'est produit pour chaque module.

## Périmètre de validation

Les tests unitaires valident la logique métier et les préférences sans
téléphone. Les appels réels, la réception d'appel, le routage Dual SIM, le
Bluetooth, la messagerie vocale opérateur, la synchronisation Google et le
choix de l'application par défaut selon le fabricant doivent être validés sur
les appareils et opérateurs visés.
