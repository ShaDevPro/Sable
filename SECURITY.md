# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy vulnerability in **Sable** (`app.sable`) or **DualPhone** (`com.dualphone.app`)—such as issues involving local encryption, Keystore API key storage, exported components/intents, Android permissions, or the companion `ContentProvider`:

- **Do not open a public GitHub Issue** with exploit details.
- Report the issue privately via GitHub's **Security → Advisories → Report a vulnerability** workflow (Private Vulnerability Reporting), or contact the repository maintainer directly.

## Security & Signing Scope

- Official release APKs distributed via **GitHub Releases** are signed exclusively with the maintainer's private release keys.
- Contributor builds use the debug signing config or your own local keystore (`keystore.properties` and `*.jks` files are excluded from Git).
- Never attach private backups, `keystore.properties`, API keys, or unredacted device logs to public issues or Pull Requests.
