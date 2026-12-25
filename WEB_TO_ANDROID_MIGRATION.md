# Jarvis — Web Prototype → Native Android Migration Plan

**Status:** Pre-Migration Plan (Jarvis-First Identity — Prototype Preserved Intact)  
**Product Identity:** **Jarvis** is the primary Personal AI Assistant; **Publish** is one integrated module.  
**Source Prototype:** Current React 19 / TypeScript / Vite / Express workspace (`src/` and `server.ts`)  
**Target:** Independent Native Android Kotlin / Jetpack Compose project (`com.jarvis.assistant`) with `feature/assistant` as `startDestination`

> **Important Distinction:** The existing web app is a **functional prototype and interactive specification explorer**. It will **not** be deleted, overwritten, or shipped inside a WebView as the Android app. Nothing in the web prototype constitutes proof of native Android performance, background reliability, offline ML accuracy, or OS permission compliance.

---

## 1. Module-by-Module Classification

| Prototype File / Area | Classification | Native Android Destination | Notes & Migration Work Required |
| :--- | :--- | :--- | :--- |
| `src/types.ts` | **Functional Reference** | `core/model` (`*.kt` data classes & sealed interfaces) | Translate types cleanly to immutable Kotlin data classes, `java.time.Instant` / `ZoneId`, and strict enums. |
| `src/domain/orchestrator.ts` | **Functional Reference → Reimplement in Kotlin** | `ai/orchestrator` & `ai/router` | Reimplement digit normalization, bilingual intent parsing, L0–L4 risk classification, and hybrid routing rules in Kotlin; add real RAM (`ActivityManager`), battery, and thermal (`PowerManager.getThermalHeadroom`) inputs. |
| `src/domain/publish.ts` | **Functional Reference → Reimplement in Kotlin** | `domain/content`, `domain/scheduling`, `domain/reminder` | Port linked `-30m` reminder creation, soft-archive rules, and chronological sorting into pure Kotlin UseCases backed by Room transactions. |
| `src/domain/memory.ts` | **Functional Reference → Reimplement in Kotlin** | `domain/memory` + `data/repository` | Keep consent gate and Top-K bounding logic; replace simple keyword-only scoring with Room FTS + real local vector embedding similarity (once embedding model is benchmarked on device). |
| `src/domain/models.ts` | **Functional Reference → Reimplement in Kotlin** | `ai/evaluation` + `feature/models` | Port storage/RAM budget evaluation; replace mock numbers with real `StatFs`, `ActivityManager.MemoryInfo`, and actual benchmark run outputs. |
| `src/domain/domain.test.ts` | **Test Case Reference → Port to JUnit** | `*/src/test/kotlin/...` (JUnit 5 / Kotlin Test + Turbine) | Port all 12 scenarios as deterministic JVM unit tests; expand with Room DAO, migration, and WorkManager tests. |
| `src/data/architectureSpec.ts` | **Documentation Reference** | `docs/` & `core/database` schema | Reference for the 17 Room entities and L0–L4 matrix; actual DB entities live in `core/database`. |
| `src/data/seed.ts` | **Sample Fixture Only** | `androidTest` fixtures / optional debug seed | Do **not** auto-seed production user databases with fake content or fake benchmark numbers. |
| `src/components/*.tsx` | **UX/Layout Reference → Reimplement in Compose** | `feature/*` (Jetpack Compose screens + ViewModels) | Rebuild natively in Compose Material 3 with proper RTL/LTR (`LayoutDirection.Rtl`), `WindowInsets`, edge-to-edge layout, and Android accessibility semantics. |
| `src/utils/format.ts` | **Reimplement in Kotlin** | `core/localization` | Replace `Intl.DateTimeFormat` with `java.time` + Android locale/Jalali (Persian) calendar formatting library (audited before adding). |
| `localStorage` (`publish_jarvis_state_v1`) | **Prototype Only — Do NOT Reuse** | `core/database` (Room) + `core/datastore` | `localStorage` is **not** equivalent to Room. Room provides relational integrity, foreign keys, transactions, migrations, indexed queries, and background service safety. |
| `SpeechRecognition` / `speechSynthesis` (Browser APIs) | **Prototype Only — Do NOT Reuse** | `voice/{audio,stt,tts,wakeword}` | Browser speech APIs depend on browser vendors and often require cloud servers. Native voice must be implemented and tested on Android hardware. |
| `server.ts` (`/api/assistant/chat`) | **Optional Reference Only** | `ai/cloud` (`GeminiProvider : LanguageModelProvider`) | Native Android should NOT require running a Node/Express server for core operation. Optional cloud providers connect via clean adapters with Keystore-protected user configuration or your own optional relay backend. |
| `src/assets/images/*.jpg` | **Design/Seed Assets Only** | Optional debug drawable fixtures | Real user content thumbnails come from Scoped Storage URIs (`ACTION_OPEN_DOCUMENT` / Photo Picker). |

---

## 2. Exact Differences: Web Prototype vs. Real Android Requirements

| Capability | Web Prototype Status | Real Native Android Status |
| :--- | :--- | :--- |
| Persistent database | `localStorage` JSON blob | **Not started** — requires Room (17 tables, SQLite, migrations) |
| Exact reminders & alarms | In-memory list only | **Not started** — requires `AlarmManager`, `BroadcastReceiver`, `BOOT_COMPLETED` |
| Local LLM inference | Simulated rule fallback | **Not started / unverified** — requires benchmarking `LiteRT-LM` / `llama.cpp` on device |
| Persian STT (offline) | Browser Web Speech API | **Not started / unverified** — requires testing candidate models (e.g., `sherpa-onnx`) on real audio |
| Persian TTS (offline) | Browser `speechSynthesis` | **Not started / unverified** — requires real local Persian voice evaluation |
| Wake Word (`Hey Jarvis`) | Config slider only | **Not started / unverified** — requires `AudioRecord` + low-CPU keyword spotter + foreground mic limits |
| Android device control | Simulated action logs | **Not started / unverified** — requires Native Intents first, then opt-in `AccessibilityService` |
| Hardware benchmarks | Editable target placeholders | **Not measured** — real metrics must be captured on Nothing Phone (2a) Plus |

---

## 3. Recommended Migration Execution Order

1. **Preserve this web repo untouched** as the living UX/spec reference (`prototype-reference` tag/branch if using Git).
2. **Initialize a sibling native Android project** (`JarvisAndroid/`) using Gradle Kotlin DSL + Version Catalog (`libs.versions.toml`).
3. **Port pure Kotlin modules first** (`core/common`, `core/model`, `domain/*`, `ai/api`, `ai/orchestrator`, `ai/router`) together with JVM unit tests converted from `src/domain/domain.test.ts`.
4. **Implement `core/database` (Room), `core/datastore`, `core/security`, and `data/repository`** with exported schema JSON and `MigrationTestHelper` tests.
5. **Build core Jetpack Compose features** (`Publish`, `Calendar`, `Reminders`, `Memory`, `Settings`) wired to `AlarmManager` + `WorkManager`. Verify full offline operation on physical hardware before adding heavy ML runtimes.
6. **Run isolated Phase 3 hardware spike** on Nothing Phone (2a) Plus for Local LLM, STT, TTS, and Wake Word (see `DEVICE_VALIDATION_PLAN.md`) **before** locking in any ML runtime dependency.
7. **Integrate optional Cloud AI adapters and opt-in Device Control** only after offline MVP passes acceptance tests.

---

## 4. Open Decisions Requiring Your Approval Before Migration

1. **Repository layout:** Sibling directory (`JarvisAndroid/`) vs. `android/` subdirectory inside this repository.
2. **Minimum Android SDK:** Confirm `minSdk = 26` (Android 8.0) vs. `minSdk = 29` (Android 10, simpler scoped storage & modern thermal APIs).
3. **Jalali (Solar Hijri) Calendar display:** Confirm whether the native Calendar/DatePicker should support Jalali alongside Gregorian from Phase 1.
4. **Cloud AI transport:** Direct user-configured provider API key in Android Keystore vs. an independently hosted lightweight proxy backend you control.
