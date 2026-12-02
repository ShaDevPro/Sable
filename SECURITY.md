# Politique de sécurité — Sable

## Signaler une vulnérabilité

Si vous découvrez une faille de sécurité dans **Sable** (`app.sable`) ou **DualPhone** (`com.dualphone.app`) — par exemple liée au chiffrement local, au stockage des clés API, aux permissions Android, aux intents exportés ou au `ContentProvider` compagnon :

- **N'ouvrez pas d'Issue publique** contenant les détails d'exploitation.
- Utilisez l'onglet **Security → Advisories → Report a vulnerability** du dépôt GitHub (Signalement privé), ou contactez directement le mainteneur du dépôt.

## Périmètre et bonnes pratiques

- Ne publiez jamais vos propres fichiers `keystore.properties`, clés `.jks`, exports de sauvegarde ou clés API dans une issue ou PR.
- Les builds officiels publiés dans **GitHub Releases** sont signés avec les clés privées du mainteneur ; les contributeurs compilent leurs builds locaux avec le profil debug ou leur propre keystore.
