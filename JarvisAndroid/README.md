# JarvisAndroid — Native Android Phase 0 (`com.jarvis.assistant`)

Independent Native Android (Kotlin + Jetpack Compose + Room + Hilt + DataStore) implementation of **Jarvis — Personal AI Assistant**, featuring the **Electric Cyan Radial Arc HUD** as the primary Assistant start destination.

> **Environment Note (Honest Verification Status):**  
> This scaffold was generated inside a Node.js web sandbox **without JDK, Gradle, or Android SDK installed**, so `./gradlew assembleDebug test` and physical device runs on **Nothing Phone (2a) Plus** have **not** yet been executed here. Open this folder (`JarvisAndroid/`) in Android Studio Ladybug / Koala+ with JDK 17 and Android SDK 35 to sync Gradle, run unit tests, and build.

## Phase 0 Locked Decisions
- **Location:** `JarvisAndroid/` subdirectory (preserving the interactive web prototype untouched).
- **Application ID / Namespace:** `com.jarvis.assistant`
- **SDK Targets:** `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`.
- **UI Direction:** Deep OLED (`#040812`) + **Electric Cyan Radial Arc HUD** (`#00E5FF`) rendered natively at 60fps in Jetpack Compose `Canvas` (`JarvisRadialHud.kt`).
- **Cloud Transport:** Swappable `LanguageModelProvider` interface; user API keys stored exclusively inside **Android Keystore (`AES-256-GCM`)**, never in Room or DataStore.
- **Independence:** 100% independently authored; zero dependency on `judejulius/jarvis` or `AnaaySampat/jarvis`.

## Module Structure
- `:core-model` — Pure Kotlin domain models, enums (`RiskLevel`, `RouterMode`, `HudCoreState`), and interface contracts (`LanguageModelProvider`, `SpeechToTextProvider`, `TextToSpeechProvider`, `WakeWordProvider`, `AssistantTool`, `DeviceAction`, `MemoryRepository`, `AutomationEngine`).
- `:core-domain` — Pure Kotlin `JarvisOrchestrator` (Persian/English detection, digit normalization, authoritative L0–L4 authorization gate, hybrid offline-first router, consent-filtered memory retrieval) + `JarvisOrchestratorTest` JUnit suite.
- `:core-database` — Room v1 (`JarvisDatabase`, `exportSchema = true`, no destructive migration) with **all 17 entities** (`contents` → `provider_settings`). `publish_history` intentionally omits `CASCADE` delete so history survives content archival.
- `:app` — Jetpack Compose shell (`Assistant` start destination), `JarvisRadialHud`, `AssistantDashboardScreen`, Hilt `AppModule`, `KeystoreVault`, `JarvisPreferences` (DataStore), `ReminderAlarmScheduler` + `BootRescheduleReceiver`, `VoiceForegroundService` (`microphone`), opt-in `JarvisAccessibilityService` (password-guarded) & `JarvisNotificationListenerService`, and bilingual EN/FA resources.

## Next Steps in Android Studio
1. Open `JarvisAndroid/` and let Gradle sync (`libs.versions.toml`).
2. Run `./gradlew :core-domain:test` to verify the pure Kotlin orchestrator rules.
3. Bundle offline `Vazirmatn` font files under `app/src/main/res/font/` for air-gapped Persian typography.
4. Implement **Phase 1** repositories and screens (`Publish`, `Calendar`, `Reminders`), then verify `CORE-01`–`CORE-07` from `../DEVICE_VALIDATION_PLAN.md` on the Nothing Phone (2a) Plus.
5. Execute **Phase 3** isolated hardware spike for on-device LLM (`LiteRT-LM` / `llama.cpp`) and Persian voice (`sherpa-onnx`).
