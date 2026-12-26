# JarvisAndroid — Native Android (`com.jarvis.assistant`)

Independent Native Android (Kotlin + Jetpack Compose + Room v2 + Hilt + DataStore) implementation of **Jarvis — Personal AI Assistant**, featuring the **Electric Cyan Radial Arc HUD** and all 6 wired modules (`Assistant`, `Conversations`, `Capabilities`, `Publish`, `Calendar`, `Memory`).

> **Environment Note (Honest Verification Status):**  
> This project was generated inside a Node.js sandbox **without JDK, Gradle, or Android SDK installed**, so `./gradlew assembleDebug test`, Room `MigrationTestHelper` (`MIGRATION_1_2`), and physical device runs on **Nothing Phone (2a) Plus** have **not** yet been executed here. Open `JarvisAndroid/` in Android Studio Ladybug / Koala+ with JDK 17 and Android SDK 35 to sync Gradle, run unit tests, and build a fresh APK.

## Current Architecture Decisions
- **Location:** `JarvisAndroid/` (Android-only; the old web Jarvis prototype has been removed).
- **Application ID / Namespace:** `com.jarvis.assistant`
- **SDK Targets:** `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`.
- **UI Direction:** Deep OLED (`#040812`) + **Electric Cyan Radial Arc HUD** (`#00E5FF`) rendered natively at 60fps in Jetpack Compose `Canvas` (`JarvisRadialHud.kt`). All 6 routes in `MainActivity.kt` are wired to real screens (zero `ModulePlaceholder` stubs remain).
- **Cloud Transport:** Swappable `LanguageModelProvider` interface with BYOM failover router; user API keys stored exclusively inside **Android Keystore (`AES-256-GCM`)**, never in Room or DataStore.
- **Independence:** 100% independently authored; zero dependency on `judejulius/jarvis` or `AnaaySampat/jarvis`.

## Module Structure
- `:core-model` — Pure Kotlin domain models, enums (`RiskLevel`, `RouterMode`, `HudCoreState`), agent task models (`TaskPlan`, `TaskStep`, `ConversationBubble`), and interface contracts (`LanguageModelProvider`, `SpeechToTextProvider`, `TextToSpeechProvider`, `WakeWordProvider`, `AssistantTool`, `DeviceAction`, `MemoryRepository`, `AutomationEngine`).
- `:core-domain` — Pure Kotlin engines & use cases: `JarvisOrchestrator`, `MemorySearchEngine` (BM25 + Persian digit normalization + FTS query builder), `TaskPlanner`, `ConsentPolicyEngine`, `ProviderFailoverRouter`, and `PublishUseCases` + unit tests (`JarvisOrchestratorTest`, `PublishUseCasesTest`, `JarvisInspirationEnginesTest`).
- `:core-database` — Room v2 (`JarvisDatabase`, `exportSchema = true`, `MIGRATION_1_2`, no destructive migration) including `MemoryItemFtsEntity` (`@Fts4`), `ConversationDao`, and `ContentAndPublishDao`. `publish_history` intentionally omits `CASCADE` delete so history survives soft archival.
- `:app` — All 6 Jetpack Compose screens (`AssistantDashboardScreen`, `ConversationsScreen`, `CapabilitiesScreen`, `PublishScreen`, `CalendarScreen`, `MemoryVaultScreen`), `JarvisRadialHud`, `HudComponents`, Hilt `AppModule`, `KeystoreVault`, `JarvisPreferences`, `DeviceTelemetryMonitor`, `ConsentLeaseManager`, `ReminderAlarmScheduler` (with `cancel()`), `BootRescheduleReceiver`, `VoiceForegroundService`, `AndroidTtsProvider`, double-gated `JarvisAccessibilityService` & `JarvisNotificationListenerService`, and bilingual EN/FA resources (67/67 key parity).
- `spikes/` — Isolated hardware evaluations (`llm-eval/`, `voice-eval/`) kept outside the main app graph.

## Next Steps in Android Studio
1. Open `JarvisAndroid/` and let Gradle sync (`libs.versions.toml`).
2. Run `./gradlew :core-domain:test` and `MigrationTestHelper` verification for `MIGRATION_1_2`.
3. Rebuild and reinstall the APK on the **Nothing Phone (2a) Plus** (replace any older Phase 0 APK that still shows `ModulePlaceholder` screens), then validate `CORE-01`–`CORE-07` from `../DEVICE_VALIDATION_PLAN.md`.
4. Bundle offline `Vazirmatn` font files under `app/src/main/res/font/` for air-gapped Persian typography.
5. Run the isolated hardware spikes under `spikes/llm-eval/` and `spikes/voice-eval/` on physical hardware.
