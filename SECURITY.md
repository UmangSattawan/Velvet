# Security Policy

## Supported Versions

Security fixes are applied to the active release branch of **Velvet**:

| Version | Supported |
| --- | --- |
| `1.0.x` | Supported |
| `< 1.0` | Not supported |

## Security Architecture

- **Encrypted Session Storage:** Google/YouTube Music session data is encrypted at rest on the device using AES-GCM backed by Android Keystore (`SessionVault`), and is deleted completely on sign-out.
- **No Credential Capture:** Sign-in runs inside Google's official authentication page; Velvet never requests or stores your Google password.
- **Minimal Network Footprint:** Velvet communicates directly with YouTube Music endpoints with zero third-party analytics or telemetry SDKs.

## Reporting a Vulnerability

If you discover a security vulnerability in Velvet, please report it responsibly without disclosing exploit details publicly:

1. Open a **Private Security Advisory** on GitHub (if enabled on the repository), or contact the maintainer directly via [Telegram](https://t.me/+HaMHRr8n1844NmY1).
2. Include the Velvet app version, Android version/device model, steps to reproduce, and potential impact.
3. Never attach personal session cookies, `visitorData`, `dataSyncId`, or account credentials to public issues or reports.
