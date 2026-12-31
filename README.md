<div align="center">
  <img src="docs/assets/icy-banner.jpg" alt="Icy — Offline-First Privacy-First Android AI Assistant" width="100%" />

  <h1>Icy</h1>
  <p><strong>An offline-first, privacy-by-design personal AI assistant for Android — with on-device LiteRT-LM / MediaPipe inference, Room v3 FTS4 memory, strict L0–L4 action risk gates, and native bilingual EN/FA (RTL) support.</strong></p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android%208.0%2B%20(SDK%2026–35)-00E5FF?style=flat-square&logo=android&logoColor=040812&labelColor=081120" alt="Platform Android" />
    <img src="https://img.shields.io/badge/Kotlin-Compose%20%2B%20Hilt-8BEEFF?style=flat-square&logo=kotlin&logoColor=040812&labelColor=081120" alt="Kotlin Compose" />
    <img src="https://img.shields.io/badge/Offline%20LLM-LiteRT--LM%20%2F%20MediaPipe-34D399?style=flat-square&labelColor=081120" alt="Offline LLM" />
    <img src="https://img.shields.io/badge/Version-0.4.1-00E5FF?style=flat-square&labelColor=081120" alt="Version 0.4.1" />
    <img src="https://img.shields.io/badge/License-MIT-FBBF24?style=flat-square&labelColor=081120" alt="MIT License" />
  </p>

  <p>
    <a href="#-quick-start">Quick Start</a> •
    <a href="#-why-icy">Why Icy?</a> •
    <a href="#-offline-models-zero-weights-in-apk">Offline Models</a> •
    <a href="#-architecture">Architecture</a> •
    <a href="#-roadmap">Roadmap</a> •
    <a href="#-معرفی-فارسی">نسخه فارسی</a>
  </p>
</div>

---

## Why Icy?

Most mobile AI apps force a trade-off: **cloud-only assistants** send every note to remote servers, while **local-only LLM wrappers** lack real personal memory, task planning, safety approvals, or native OS integrations.

**Icy** (`com.icy.assistant`) bridges both worlds cleanly without bloating your APK:

| Capability | Cloud-Only Assistants | Local LLM Wrappers | **Icy** |
| :--- | :---: | :---: | :---: |
| **On-device offline LLM** (`.task` / `.litertlm` / `.bin`) | ❌ | ✅ | ✅ **Optional, 0 MB bundled** |
| **Zero-leak `OFFLINE` isolation mode** | ❌ | ⚠️ Partial | ✅ **Hard router + HTTP 403 block** |
| **Action risk gates (`L0–L4`) + BiometricGate + Kill Switch** | ❌ | ❌ | ✅ **Built-in** |
| **4-layer local memory** (Room v3 FTS4 + BM25 + TTL/conflict checks) | ⚠️ Cloud | ❌ | ✅ **Consent-gated** |
| **Optional cloud failover** (Gemini Interactions API, `store: false`) | ✅ | ❌ | ✅ **BYOM / Proxy** |
| **Full RTL Persian + LTR English UI & digit normalization** | ⚠️ Partial | ❌ | ✅ **152/152 EN/FA keys** |

---

## Screenshots

<table>
  <tr>
    <td align="center" width="66%">
      <img src="docs/assets/icy-desktop-en.png" alt="Icy Desktop English Bento HUD" width="100%" /><br />
      <sub><strong>Desktop Bento HUD (EN / LTR)</strong> — Radial Arc Core, Smart Daily Brief &amp; 3×2 Launchpad</sub>
    </td>
    <td align="center" width="34%">
      <img src="docs/assets/icy-mobile-fa-offline.png" alt="Icy Mobile Persian Offline Model Panel" width="100%" /><br />
      <sub><strong>Offline Model Manager (FA / RTL)</strong> — Compact profiles &amp; local-only validation</sub>
    </td>
  </tr>
</table>

<sub>*Shown above: the lightweight browser preview (`public/index.html` + `server.mjs`) mirroring the native Jetpack Compose modules inside `JarvisAndroid/`.*</sub>

---

## Key Features

- **Electric Cyan Radial Arc HUD** — Deep OLED (`#040812`) interface with a custom Jetpack Compose `Canvas` HUD (`JarvisRadialHud.kt`) driven by real `AudioRecord` 16 kHz PCM RMS amplitude.
- **Optional On-Device LLM (`LiteRT-LM / MediaPipe 0.10.35`)** — Zero weights bundled inside the APK. Users import `.task`, `.litertlm`, or `.bin` files via Android Storage Access Framework (`OpenDocument`) with RAM, storage, thermal, and 6 GB safety guards.
- **Strict Hybrid Failover Router (`OFFLINE` / `AUTO` / `ONLINE`)** — Hard-blocks every cloud call in `OFFLINE` mode; supports optional Gemini (`gemini-helium`) via server-side proxy or Android Keystore (`AES-256-GCM`) encrypted BYOM key with `store: false`.
- **4-Layer Memory Vault (Room v3 + `@Fts4` + BM25)** — Includes `MIGRATION_1_2` FTS4 sync triggers, `MIGRATION_2_3` TTL expiration (`expires_at_epoch_ms`), Persian/English digit normalization, duplicate & conflict detection, local compaction, and per-item `consentGranted` enforcement.
- **Agent Task Pipeline with `L0–L4` Risk Gates** — Multi-step planner pauses automatically at `L3` (publishing/scheduling) and `L4` (destructive/payment actions), gated behind `BiometricGate`, time-limited `15m`/`60m` consent leases, and an **Emergency Kill Switch**.
- **Persona, TTS Speed & Quiet Hours** — Switch between `CONCISE`, `FRIENDLY`, and `ANALYTICAL` tones, adjust speech speed (`0.85x`–`1.3x`), and automatically mute auto-spoken replies during configurable Quiet Hours.
- **Publish Scheduler & Calendar** — Soft-archive content workflow with immutable history and automatic `-30 min` linked calendar reminders (`AlarmManager` + `BootRescheduleReceiver`).
- **Safe APK Size Engineering** — R8 minification, `isShrinkResources = true`, `localeFilters = ["en", "fa"]`, packaging resource excludes, and automated Debug vs. Release APK size reporting in GitHub Actions.

---

## Offline Models (Zero Weights in APK)

Import any supported MediaPipe / LiteRT-LM model on-device via **Settings → Offline Model (LiteRT / MediaPipe)**. Recommended compact profiles:

| Profile | Approx. Size | Min RAM | Format | Best For |
| :--- | ---: | ---: | :---: | :--- |
| **Gemma 3 1B (INT4)** | ~550 MB | 4 GB | `.task` | Fastest responses & entry/mid-range phones |
| **Qwen 2.5 1.5B (INT4)** | ~950 MB | 6 GB | `.task` | Balanced reasoning & multilingual/Persian tasks |
| **Gemma 3n E2B (LiteRT)** | ~1,450 MB | 8 GB | `.litertlm` | Highest local quality on flagship/modern devices |

> **Security note:** In the browser preview, selecting a model file validates extension and size **strictly locally** — weights are never uploaded to any server.

---

## Architecture

```mermaid
flowchart LR
  UI["app (Jetpack Compose · 7 routes)"] --> ORCH["core-domain (Orchestrator · Planner · Policy)"]
  ORCH --> MEM["core-database (Room v3 · FTS4 · BM25)"]
  ORCH --> MODEL["core-model (Contracts & Risk Levels)"]
  ORCH --> ROUTER{"Failover Router\nOFFLINE / AUTO / ONLINE"}
  ROUTER -->|On-Device| LOCAL["LocalOnDeviceModelProvider\n(MediaPipe / LiteRT-LM)"]
  ROUTER -->|Consented Cloud| CLOUD["GeminiLanguageModelProvider\n(Keystore AES-256-GCM / Proxy)"]
  UI --> SEC["BiometricGate · ConsentLeases · Kill Switch"]
```

```text
├── .github/
│   ├── workflows/android-ci.yml   # JDK 17 + Gradle 8.10.2: tests, Debug/Release APK, size report, optional signing
│   ├── ISSUE_TEMPLATE/            # Bug report & feature request templates
│   └── PULL_REQUEST_TEMPLATE.md
├── docs/assets/                   # README banner & verified preview screenshots
├── server.mjs                     # Lightweight preview server & server-side Gemini proxy (/api/*)
├── public/index.html              # Interactive EN/FA web preview mirroring Android modules
├── .env.example                   # Env var placeholders (NO real secrets)
├── LICENSE                        # MIT License
├── CONTRIBUTING.md                # Contributor guide
├── SECURITY.md                    # Privacy & vulnerability disclosure policy
└── JarvisAndroid/                 # Native Android project (55 Kotlin files, applicationId: com.icy.assistant)
    ├── app/                       # Compose UI, MediaPipe provider, VoiceForegroundService, Widget, QS Tile
    ├── core-model/                # Pure Kotlin models, enums & contracts
    ├── core-domain/               # Pure Kotlin engines + 30 JUnit @Test unit tests
    ├── core-database/             # Room v3 schema, migrations & FTS4 triggers
    └── spikes/                    # Isolated on-device LLM & voice eval spikes
```

---

## Quick Start

### 1. Run the Live Web Preview (Node.js 20+)

```bash
npm install
# Optional: set GEMINI_API_KEY in your environment for cloud AUTO/ONLINE routes
export GEMINI_API_KEY="your-key-here"
npm start
# Open http://localhost:3000
```

> Never put real API keys in client code or Git. The web preview has **zero** API key input UI and uses `/api/*` server-side routes exclusively.

### 2. Build the Native Android App

1. Open `JarvisAndroid/` in **Android Studio** (JDK 17 + Android SDK 35).
2. Run Gradle sync and execute pure Kotlin domain tests:
   ```bash
   cd JarvisAndroid
   ./gradlew :core-domain:test
   ./gradlew :app:assembleDebug
   ```
3. *(Optional)* To sign local Release builds:
   ```bash
   cp JarvisAndroid/keystore.properties.example JarvisAndroid/keystore.properties
   # Fill in your local keystore path & passwords (file is gitignored)
   ```
4. *(Optional)* To enable signed Release APKs in **GitHub Actions**, add these four secrets under **Repository → Settings → Secrets and variables → Actions**:
   - `ICY_KEYSTORE_BASE64`
   - `ICY_KEYSTORE_PASSWORD`
   - `ICY_KEY_ALIAS`
   - `ICY_KEY_PASSWORD`

   Without those secrets, CI still succeeds and uploads an **unsigned** Release APK alongside the Debug vs. Release size comparison summary.

   Losing or changing the signing key breaks future update installs (signature mismatch → Android refuses to update). Keep the keystore backed up outside the repo; secrets in CI are the only store.

---

## Honest Verification Status

Transparency matters:
- **Verified in this environment:** Node/preview server syntax, inline script checks, pure JS offline-model unit tests, Kotlin brace/paren/import balance across all **55** Kotlin files, **152/152** EN/FA `strings.xml` key parity, secret-leak scan, and live browser UI screenshots (`0` console errors/warnings).
- **Verified via GitHub Actions / Android Studio (not in the web sandbox):** Full Gradle compilation (`:core-domain:test` with **30** JUnit `@Test`s, `:app:assembleDebug`, `:app:assembleRelease`), Room `MigrationTestHelper` (`MIGRATION_1_2`, `MIGRATION_2_3`), and physical-device benchmarks (see `DEVICE_VALIDATION_PLAN.md`).

---

## Roadmap

- [x] Native Kotlin/Compose 7-route architecture (`v0.4.0`, `com.icy.assistant`)
- [x] Room v3 + `@Fts4` + BM25 memory vault with TTL, duplicate/conflict detection & compaction
- [x] Optional LiteRT-LM / MediaPipe offline LLM provider (zero weights bundled)
- [x] Hybrid `OFFLINE / AUTO / ONLINE` failover router + L0–L4 risk gates + BiometricGate + Kill Switch
- [x] Persona (`CONCISE` / `FRIENDLY` / `ANALYTICAL`), TTS speed & Quiet Hours
- [x] Secret-ready GitHub Actions CI with automated Debug vs. Release APK size report
- [x] In-app update check & install from GitHub Releases (anonymous, read-only; system installer prompts every time) — on-device install still **Pending** (DEVICE_VALIDATION_PLAN `UPD-01`)
- [ ] Offline Persian STT spike integration (`sherpa-onnx` / Whisper tiny)
- [ ] Bundled offline `Vazirmatn` font assets in `res/font/`
- [ ] First signed GitHub Release APK & F-Droid / Play Store metadata
- [ ] Home-screen interactive voice widget polish & Wear OS companion research

---

## Recommended GitHub Repository Topics

To help developers discover Icy, add these topics under **GitHub Repo → About → Settings**:

```text
android kotlin jetpack-compose offline-ai on-device-llm litert mediapipe
gemini privacy-first persian rtl bm25 room-database open-source
```

---

## Contributing & Security

Contributions, benchmarks on real Android devices, and UI/RTL improvements are warmly welcomed!
- Read [`CONTRIBUTING.md`](CONTRIBUTING.md) for guidelines and `good first issue` ideas.
- Read [`SECURITY.md`](SECURITY.md) for our privacy model and vulnerability reporting process.
- If Icy inspires your own offline-first Android build, **consider starring the repo** — it genuinely helps others find it!

---

## معرفی فارسی

**آیسی (Icy)** یک دستیار هوشمند شخصی **آفلاین-محور و حریم‌خصوصی‌محور** برای اندروید (`com.icy.assistant`) است که با **Kotlin / Jetpack Compose / Room v3** ساخته شده و از دو حالت مکمل پشتیبانی می‌کند:
- **اجرای کاملاً آفلاین روی گوشی (LiteRT-LM / MediaPipe)** بدون قرار دادن فایل‌های سنگین مدل داخل APK (کاربر در صورت نیاز مدل `.task`، `.litertlm` یا `.bin` را روی دستگاه وارد می‌کند).
- **اتصال امن و اختیاری به Gemini** در حالت‌های `AUTO` و `ONLINE` با کلید رمزنگاری‌شده در **Android Keystore (`AES-256-GCM`)** و مسدودسازی کامل درخواست‌های ابری در حالت `OFFLINE`.

**امکانات شاخص:** حافظه ۴لایه با جستجوی BM25 و تشخیص تکراری/تعارض و انقضا (TTL)، گیت‌های امنیتی `L0–L4` همراه با `BiometricGate` و کلید توقف اضطراری (**Kill Switch**)، شخصیت دستیار و ساعات سکوت، زمان‌بند `Publish` و تقویم، پشتیبانی کامل دوزبانه فارسی/انگلیسی (RTL/LTR)، و پایپ‌لاین آماده سکرت برای **GitHub Actions**.

---

<div align="center">
  <sub>Released under the <a href="LICENSE">MIT License</a> · Crafted independently with privacy first.</sub>
</div>
