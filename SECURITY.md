# Security Policy

## Privacy & Security Architecture
Icy is designed to keep user data under explicit user control:
- **`OFFLINE` Mode Isolation:** When `RouterMode.OFFLINE` is active, both the Android app and the preview proxy server (`server.mjs` returns `HTTP 403`) strictly block cloud AI, web research, and vision calls.
- **No Bundled Keys or Weights:** Zero hardcoded API keys, zero model weights bundled inside the APK, and zero API key input fields in the browser preview UI.
- **Encrypted Key Storage:** Optional Android BYOM keys are encrypted exclusively via hardware-backed **Android Keystore (`AES-256-GCM`)** — never stored in plaintext in Room or DataStore.
- **Action Risk Gates:** Sensitive operations require explicit user confirmation (`L3`/`L4`), optional `BiometricGate`, time-limited permission leases (`15m`/`60m`), and an instant **Emergency Kill Switch**.
- **Safe Model Import:** On-device model imports enforce extension allowlisting (`.task`, `.litertlm`, `.bin`), path-traversal rejection, and a 6 GB size cap.

## Reporting a Vulnerability
Please **do not** open a public issue containing credentials, exploit payloads, or sensitive user data.

Instead, use **GitHub Security Advisories** (**Security → Report a vulnerability**) or reach out privately to the repository maintainer with:
1. A concise description of the issue and affected component (`JarvisAndroid/`, `server.mjs`, or CI).
2. Steps to reproduce.
3. Expected vs. actual behavior.

## Supported Versions
| Version | Supported |
| :--- | :---: |
| `0.4.x` (`main`) | ✅ |
| `< 0.4.0` | ❌ |
