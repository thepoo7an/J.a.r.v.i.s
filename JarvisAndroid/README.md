# JarvisAndroid — Icy Native Android (`com.icy.assistant`)

Native Android (**Kotlin + Jetpack Compose + Room v3 + Hilt + DataStore + MediaPipe LiteRT-LM**) source for **Icy (`آیسی`)**, featuring the **Electric Cyan Radial Arc HUD**, all 7 wired routes (`Assistant`, `Conversations`, `Capabilities`, `Publish`, `Calendar`, `Memory`, `Settings`), optional on-device LLM inference (`tasks-genai:0.10.35`, zero weights bundled), and Keystore-encrypted **Gemini Interactions API** support (`gemini-helium`).

> **Note on Identifiers:** Play Store `applicationId` is `com.icy.assistant` (`versionCode = 4`, `versionName = "0.4.0"`). Internal Kotlin `namespace` remains `com.jarvis.assistant` so existing imports and generated `R` references stay intact.

## Quick Build (Android Studio / Gradle)

- **SDK Targets:** `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`, JDK 17.
- **Unit tests (`:core-domain`, 30 `@Test`s):**
  ```bash
  ./gradlew :core-domain:test
  ```
- **Debug APK:**
  ```bash
  ./gradlew :app:assembleDebug
  ```
- **Optional Signed Release APK:**
  Copy `keystore.properties.example` to `keystore.properties` (gitignored) and fill in your local keystore path and passwords, or pass `ICY_KEYSTORE_PATH`, `ICY_KEYSTORE_PASSWORD`, `ICY_KEY_ALIAS`, and `ICY_KEY_PASSWORD` via environment variables (used automatically by `.github/workflows/android-ci.yml`).

## Module Structure

- `:core-model` — Pure Kotlin domain models, enums (`AssistantTone`, `RouterMode`, risk levels), and provider contracts.
- `:core-domain` — Pure Kotlin engines & use cases: `JarvisOrchestrator`, `MemorySearchEngine` (BM25 + Persian digit normalization), `MemoryIntelligence` (TTL expiration, FA/EN duplicate & conflict detection, compaction), `OnDeviceModelPolicy`, `PersonaPolicy`, `TaskPlanner`, `ConsentPolicyEngine`, `ProviderFailoverRouter`, and `PublishUseCases` + JUnit tests.
- `:core-database` — Room v3 (`JarvisDatabase`, `exportSchema = true`, `MIGRATION_1_2` FTS4 sync triggers + `MIGRATION_2_3` for `expires_at_epoch_ms`, no destructive migration).
- `:app` — All 7 Jetpack Compose screens, `LocalOnDeviceModelProvider` (MediaPipe `LlmInference`), `GeminiLanguageModelProvider`, `BiometricGate`, `KeystoreVault` (`AES-256-GCM`), `VoiceForegroundService`, `AndroidTtsProvider`, `JarvisWidgetProvider`, `JarvisQuickSettingsTileService`, `ReminderAlarmScheduler`, `BootRescheduleReceiver`, adaptive icons, and **152/152** EN/FA `strings.xml` entries.
- `spikes/` — Isolated hardware evaluations (`llm-eval/`, `voice-eval/`).

## Release Optimizations

- R8 minification (`isMinifyEnabled = true`) & resource shrinking (`isShrinkResources = true`).
- `localeFilters += listOf("en", "fa")`.
- Safe `packaging.resources.excludes` for duplicate metadata/license notices.
- Zero LLM model weights bundled inside the APK (imported via Android SAF `OpenDocument` into `filesDir/models/`).

## Next Steps on Physical Hardware

1. Run `./gradlew :core-domain:test` and Room `MigrationTestHelper` (`MIGRATION_1_2`, `MIGRATION_2_3`).
2. Install on a physical Android device, grant `RECORD_AUDIO`, test `OFFLINE / AUTO / ONLINE` switching, and run the validation cases in `../DEVICE_VALIDATION_PLAN.md`.
3. Optionally bundle `Vazirmatn` font files under `app/src/main/res/font/` for fully air-gapped Persian typography.
