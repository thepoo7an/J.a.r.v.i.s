# Jarvis — Personal AI Assistant (Native Android Architecture Specification)

**Document Status:** Architecture Proposal (Pre-Migration Blueprint — Jarvis-First Identity)  
**Product Identity:** **Jarvis** is the primary product; **Publish** is one integrated, pluggable tool module.  
**Target Platform:** Native Android (Min SDK 26 / Android 8.0+, Target SDK 35 / Android 15; subject to final runtime compatibility check)  
**Reference Hardware:** Nothing Phone (2a) Plus (MediaTek Dimensity 7350 Pro, 12 GB RAM)  
**Package Namespace:** `com.jarvis.assistant`  
**Architecture Style:** Multi-module Clean Architecture + MVVM + Jetpack Compose (Dark-First Minimal) + Offline-first Hybrid AI  
**Independence:** 100% independently designed and implemented; zero source/backend/runtime dependency on `judejulius/jarvis` or `AnaaySampat/jarvis`.

> **Prototype Clarification:** The current React/Vite/Express workspace in this repository is an **interactive web prototype and architecture explorer only**. It is **not** the final Android application. Web functionality (`localStorage`, browser Speech APIs, simulated device actions, and mock benchmark figures) **does not prove** native Android runtime behavior, battery impact, thermal limits, or local ML feasibility.

---

## 1. Multi-Module Project Structure & Dependency Graph

All core business logic resides in pure Kotlin modules with zero Android UI or AI-vendor dependencies.

```text
JarvisAndroid/
├── app/                         # Application shell, Hilt root, NavHost, AppInitializer
├── core/
│   ├── common/                  # Pure Kotlin: Result types, CoroutineDispatchers, Clock, IDs
│   ├── model/                   # Pure Kotlin domain models & enums (no Room/Compose annotations)
│   ├── database/                # Room database, Entities, DAOs, TypeConverters, Migrations
│   ├── datastore/               # Proto/Preferences DataStore (settings, router mode, voice config)
│   ├── security/                # Android Keystore wrapper, EncryptedFile / Tink-backed secrets
│   ├── network/                 # Optional HTTP client for Cloud AI adapters (strictly gated)
│   ├── localization/            # Persian (RTL) & English (LTR) string resources & BiDi formatters
│   ├── designsystem/            # Jetpack Compose Material 3 tokens, typography (Vazirmatn + Sans)
│   └── permissions/             # Runtime permission state contracts & Android Settings intent helpers
├── domain/
│   ├── content/                 # Content CRUD, soft-archive rules, tag normalization
│   ├── scheduling/              # Multi-platform schedules, timeline sorting, reminder offset math
│   ├── reminder/                # Reminder validation, timezone resolution, AlarmManager/WorkManager ports
│   ├── conversation/            # Conversation turn state, intent validation, confirmation state machine
│   ├── memory/                  # 4-layer memory rules, consent gate, top-K retrieval scoring
│   ├── device/                  # Action risk policy (L0–L4), DeviceAction contract, verification
│   └── automation/              # Rule trigger evaluation and execution guardrails
├── ai/
│   ├── api/                     # LanguageModelProvider, ModelRequest/Response, ToolCall contracts
│   ├── orchestrator/            # AssistantOrchestrator, IntentRecognizer, ConfirmationGate
│   ├── router/                  # HybridModelRouter (Auto / Offline / Online + RAM/thermal checks)
│   ├── local/                   # Runtime adapters (evaluated candidates: LiteRT-LM / llama.cpp / MLC)
│   ├── cloud/                   # Swappable adapters (Gemini / OpenAI / Anthropic / OpenAI-compatible)
│   ├── prompts/                 # Independently authored bilingual prompt templates & schemas
│   ├── tools/                   # ToolRegistry mapping AssistantTool → Domain UseCases
│   ├── context/                 # Bounded ContextBuilder (short-term turns + consented top-K memory)
│   └── evaluation/              # On-device latency, RAM, tok/s, and Persian quality harness
├── voice/
│   ├── api/                     # SpeechToTextProvider, TextToSpeechProvider, WakeWordProvider
│   ├── audio/                   # AudioRecord capture, resampling (16kHz PCM), VAD, audio focus
│   ├── wakeword/                # Local keyword spotting adapter (candidate: sherpa-onnx)
│   ├── stt/                     # Streaming/offline bilingual STT adapter (unverified on device)
│   ├── tts/                     # Local TTS adapter with instant barge-in stop (unverified on device)
│   └── session/                 # VoiceSessionManager (Push-to-Talk, Wake Word, bounded continuous)
├── platform/
│   ├── notifications/           # NotificationChannels, reminder delivery, active-mic foreground notice
│   ├── alarms/                  # AlarmManager exact alarms + BroadcastReceiver + boot reschedule
│   ├── work/                    # WorkManager jobs (model downloads, embedding index, DB maintenance)
│   ├── foreground/              # ForegroundService (type: microphone while-in-use only)
│   ├── boot/                    # BOOT_COMPLETED & TIMEZONE_CHANGED receivers
│   ├── shortcuts/               # App Shortcuts & Quick Settings tile for Push-to-Talk
│   ├── accessibility/           # Opt-in AccessibilityService (disabled by default; explicit consent)
│   ├── screencapture/           # Opt-in MediaProjection per-session screen understanding (Phase 4)
│   └── systemactions/           # Safe native Intents (open app, share media, open Settings)
├── data/
│   ├── repository/              # Concrete Repository implementations bridging Room/DataStore/Files
│   ├── local/                   # Scoped Storage URI manager, model file verifier (SHA-256)
│   └── remote/                  # Remote DTOs strictly isolated to Cloud AI adapters
└── feature/
    ├── assistant/               # START DESTINATION: Assistant Dashboard, Voice Core, Mode Switch, Text Input
    ├── conversations/           # Multi-turn history, structured intent proposals, Confirmation Gate UI
    ├── capabilities/            # Unified hub: Device Control, Voice/Wake Word, Automation Routines, Models
    ├── publish/                 # Integrated productivity tool module (content & scheduling)
    ├── calendar/                # Unified reminders, tasks, and multi-source timeline
    ├── memory/                  # 4-layer memory vault UI + consent switches
    └── settings/                # Language (FA/EN), dark/light theme, privacy policy, Architecture v1.0 ref
```

### Strict Dependency Graph Rules

```text
app ──────────► feature/*, platform/*, data/*, ai/*, voice/*
feature/* ────► domain/*, core/{model,common,designsystem,localization,permissions}
ai/orchestrator ► ai/{api,router,tools,context,prompts}, domain/*
ai/{local,cloud} ► ai/api, core/{common,model,network,security}
voice/{stt,tts,wakeword} ► voice/{api,audio}, core/{common,model}
platform/* ───► domain/*, core/{common,model,permissions}
data/repository ► domain/*, core/{database,datastore,security,common,model}
domain/* ─────► core/{common,model}   (PURE KOTLIN — zero Android/Compose/Room/AI SDK imports)
```

Enforced via Gradle module visibility (`implementation` vs `api`) and automated dependency checks:
1. No `feature/*` module may directly import `core/database` DAOs or another feature's internals.
2. No `ai/*` module may hold a reference to a Room DAO or directly mutate app state.
3. All mutations triggered by AI must travel: `AssistantOrchestrator` → `IntentParser` → `StructuredArgs` → `Validation` → `Permission & Risk Gate` → `User Confirmation (L2–L4)` → `Domain UseCase` → `Repository` → `Room` → `Post-execution Verification`.

---

## 2. Core Kotlin Interface Contracts

All interfaces live in pure Kotlin API modules (`ai/api`, `voice/api`, `domain/memory`, `domain/device`) so runtimes can be swapped via Hilt bindings without touching business logic.

### 2.1 `LanguageModelProvider` (`ai/api`)

```kotlin
package com.jarvis.assistant.ai.api

import kotlinx.coroutines.flow.Flow

interface LanguageModelProvider {
    val providerId: String
    val isLocal: Boolean

    suspend fun generate(request: ModelRequest): ModelResponse
    fun stream(request: ModelRequest): Flow<ModelToken>
    suspend fun isAvailable(): Boolean
    suspend fun capabilities(): ModelCapabilities
    suspend fun unload()
}

data class ModelRequest(
    val systemPrompt: String,
    val turns: List<ConversationTurn>,
    val tools: List<ToolDefinition> = emptyList(),
    val responseSchemaJson: String? = null,
    val maxTokens: Int = 512,
    val privacyLevel: PrivacyLevel = PrivacyLevel.LOCAL_ONLY,
    val languageHint: String = "auto"
)

data class ModelResponse(
    val text: String,
    val toolCalls: List<ParsedToolCall> = emptyList(),
    val finishReason: FinishReason,
    val metrics: InferenceMetrics? = null
)

data class ModelToken(
    val delta: String,
    val isDone: Boolean = false
)

data class ModelCapabilities(
    val supportsStreaming: Boolean,
    val supportsStructuredJson: Boolean,
    val supportsToolCalling: Boolean,
    val supportsPersianWell: Boolean,
    val maxContextTokens: Int,
    val estimatedRamMb: Int
)

enum class PrivacyLevel { LOCAL_ONLY, CLOUD_WITH_CONSENT, CLOUD_RESEARCH }
```

### 2.2 `SpeechToTextProvider` (`voice/api`)

```kotlin
package com.jarvis.assistant.voice.api

import kotlinx.coroutines.flow.Flow

interface SpeechToTextProvider {
    val engineId: String
    val isLocal: Boolean

    suspend fun isModelReady(): Boolean
    fun transcribeStream(
        pcmAudio16kHz: Flow<ShortArray>,
        languageHint: LanguageHint = LanguageHint.AUTO
    ): Flow<TranscriptionEvent>
    suspend fun transcribeFile(audioFilePath: String, languageHint: LanguageHint): Result<String>
    suspend fun release()
}

enum class LanguageHint { AUTO, PERSIAN, ENGLISH }

sealed interface TranscriptionEvent {
    data class Partial(val text: String) : TranscriptionEvent
    data class Final(val text: String, val detectedLanguage: LanguageHint, val confidence: Float) : TranscriptionEvent
    data class Error(val cause: Throwable, val recoverable: Boolean) : TranscriptionEvent
}
```

### 2.3 `TextToSpeechProvider` (`voice/api`)

```kotlin
package com.jarvis.assistant.voice.api

interface TextToSpeechProvider {
    val engineId: String
    val isLocal: Boolean

    suspend fun isReady(): Boolean
    suspend fun availableVoices(): List<VoiceProfile>
    suspend fun speak(
        text: String,
        voiceId: String,
        rate: Float = 1.0f,
        volume: Float = 1.0f
    ): Result<Unit>
    fun stopImmediately()
    suspend fun release()
}

data class VoiceProfile(
    val id: String,
    val displayName: String,
    val languageTag: String, // "fa-IR", "en-US"
    val isLocal: Boolean
)
```

### 2.4 `WakeWordProvider` (`voice/api`)

```kotlin
package com.jarvis.assistant.voice.api

import kotlinx.coroutines.flow.Flow

interface WakeWordProvider {
    val engineId: String
    val isLocal: Boolean // Must always be true for privacy compliance

    suspend fun start(
        phrase: String,
        sensitivity: Float, // 0.0f..1.0f
        pcmAudio16kHz: Flow<ShortArray>
    ): Flow<WakeWordEvent>
    suspend fun stop()
    suspend fun release()
}

data class WakeWordEvent(
    val phrase: String,
    val confidence: Float,
    val timestampEpochMs: Long
)
```

### 2.5 `AssistantTool` (`ai/api`)

```kotlin
package com.jarvis.assistant.ai.api

interface AssistantTool {
    val id: String
    val name: String
    val description: String
    val inputJsonSchema: String
    val riskLevel: ActionRiskLevel

    suspend fun validate(arguments: Map<String, Any?>): ValidationResult
    suspend fun execute(arguments: Map<String, Any?>): ToolExecutionResult
}

enum class ActionRiskLevel { L0, L1, L2, L3, L4 }

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val reason: String, val field: String? = null) : ValidationResult
}

data class ToolExecutionResult(
    val success: Boolean,
    val summary: String,
    val verificationNote: String,
    val producedEntityId: String? = null
)
```

### 2.6 `DeviceAction` (`domain/device`)

```kotlin
package com.jarvis.assistant.domain.device

import com.jarvis.assistant.ai.api.ActionRiskLevel
import com.jarvis.assistant.ai.api.ValidationResult

interface DeviceAction {
    val id: String
    val requiredPermissions: Set<AndroidPermissionType>

    fun riskLevel(): ActionRiskLevel
    suspend fun validate(arguments: ActionArguments): ValidationResult
    suspend fun execute(arguments: ActionArguments): ActionResult
}

data class ActionArguments(val values: Map<String, Any?>)

data class ActionResult(
    val status: ActionExecutionStatus,
    val message: String,
    val verifiedAfterExecution: Boolean,
    val auditDetail: String
)

enum class ActionExecutionStatus { SUCCESS, BLOCKED_PERMISSION, DENIED_USER, FAILED_VALIDATION, FAILED_RUNTIME }
enum class AndroidPermissionType { NOTIFICATIONS, RECORD_AUDIO, ACCESSIBILITY_SERVICE, MEDIA_PROJECTION, EXACT_ALARM }
```

### 2.7 `MemoryRepository` (`domain/memory`)

```kotlin
package com.jarvis.assistant.domain.memory

import kotlinx.coroutines.flow.Flow

interface MemoryRepository {
    fun observeAll(layer: MemoryLayer? = null): Flow<List<MemoryItem>>
    suspend fun upsert(item: MemoryItem): Result<Unit>
    suspend fun setConsent(id: String, granted: Boolean): Result<Unit>
    suspend fun delete(id: String): Result<Unit>
    suspend fun searchConsented(
        query: String,
        queryEmbedding: FloatArray?,
        layers: Set<MemoryLayer> = MemoryLayer.entries.toSet(),
        limit: Int = 3
    ): List<MemoryItem>
    suspend fun clearLayer(layer: MemoryLayer): Result<Unit>
}

enum class MemoryLayer { SHORT_TERM, LONG_TERM, EPISODIC, SEMANTIC }
```

---

## 3. Room Database Schema (17 Entities) & Migration Strategy

`JarvisDatabase` (schema version `1`, `exportSchema = true`) stores all persistent app records locally on-device.

| # | Table Name | Key Columns & Relationships |
| :-- | :--- | :--- |
| 1 | `contents` | `id (PK)`, `title`, `description`, `content_type`, `tags_json`, `status`, `is_archived`, `created_at`, `updated_at` |
| 2 | `publish_schedules` | `id (PK)`, `content_id (FK -> contents.id ON DELETE RESTRICT)`, `platform`, `scheduled_at_epoch_ms`, `status`, `reminder_offset_min`, `notes` |
| 3 | `reminders` | `id (PK)`, `title`, `trigger_at_epoch_ms`, `timezone_id`, `schedule_id (FK nullable -> publish_schedules.id ON DELETE SET NULL)`, `is_completed`, `source`, `created_at` |
| 4 | `publish_history` | `id (PK)`, `content_id (no cascading delete!)`, `content_title_snapshot`, `platform`, `event_type`, `detail`, `timestamp_epoch_ms` |
| 5 | `media_assets` | `id (PK)`, `content_id (FK -> contents.id)`, `asset_type`, `content_uri`, `display_label`, `size_bytes`, `is_thumbnail` |
| 6 | `conversations` | `id (PK)`, `title`, `mode`, `created_at`, `updated_at` |
| 7 | `messages` | `id (PK)`, `conversation_id (FK -> conversations.id ON DELETE CASCADE)`, `role`, `text`, `language`, `intent`, `route_engine`, `privacy_policy`, `proposed_action_json`, `action_status`, `timestamp` |
| 8 | `memory_items` | `id (PK)`, `layer`, `topic`, `content`, `keywords_json`, `consent_granted`, `source_conversation_id`, `created_at`, `updated_at` |
| 9 | `memory_embeddings` | `memory_id (PK, FK -> memory_items.id ON DELETE CASCADE)`, `model_id`, `vector_blob (FloatArray)`, `dimension`, `updated_at` |
| 10 | `assistant_preferences` | `pref_key (PK)`, `pref_value`, `updated_at` (structured overrides alongside DataStore) |
| 11 | `automation_rules` | `id (PK)`, `name`, `trigger_type`, `trigger_json`, `action_id`, `action_args_json`, `risk_level`, `enabled`, `created_at` |
| 12 | `automation_executions` | `id (PK)`, `rule_id (FK -> automation_rules.id ON DELETE CASCADE)`, `status`, `verification_note`, `executed_at` |
| 13 | `device_permissions` | `permission_id (PK)`, `granted_last_checked`, `risk_level`, `user_note`, `last_checked_at` |
| 14 | `action_logs` | `id (PK)`, `action_id`, `label`, `risk_level`, `status`, `verification_note`, `timestamp_epoch_ms` (never stores secrets/raw PII) |
| 15 | `model_registry` | `id (PK)`, `name`, `category`, `runtime`, `quantization`, `size_bytes`, `ram_required_mb`, `persian_tier`, `version`, `sha256_hash`, `local_path`, `is_installed`, `is_default` |
| 16 | `model_downloads` | `model_id (PK, FK -> model_registry.id)`, `work_manager_id`, `bytes_downloaded`, `total_bytes`, `state`, `error_message`, `updated_at` |
| 17 | `provider_settings` | `provider_id (PK)`, `display_name`, `base_url`, `model_name`, `enabled`, `privacy_policy`, `keystore_alias` (no plaintext API keys!) |

### History Preservation Rule
`publish_history` intentionally stores `content_title_snapshot` and **does not use `ON DELETE CASCADE`** from `contents`, guaranteeing that soft-archiving or even explicitly purging a content item never silently destroys past publishing audit records.

### Room Migration Strategy
- `exportSchema = true` committed under `core/database/schemas/` for every released version.
- **No `fallbackToDestructiveMigration()`** in release builds.
- Every schema bump ships an explicit `Migration(from, to)` plus an instrumented `MigrationTestHelper` test validating data retention across upgrades (especially `contents`, `publish_history`, `reminders`, and `memory_items`).
- Sensitive fields and API keys are **never** stored in Room; API keys use **Android Keystore**-backed encryption (`core/security`), and temporary voice clips stay strictly inside `context.cacheDir` with immediate deletion after transcription.

---

## 4. Offline-First Runtime Architecture

When network access is unavailable (or `Offline Mode` is selected):
1. **Persistence:** 100% of Publish content, schedules, reminders, history, conversations, 4-layer memory, and logs read/write directly to Room + DataStore.
2. **Scheduling & Reminders:**
   - **Exact time reminders:** Scheduled via `AlarmManager.setExactAndAllowWhileIdle(...)` (when `SCHEDULE_EXACT_ALARM` is allowed; graceful inexact fallback if denied) triggering a `BroadcastReceiver` → `NotificationCompat` alert.
   - **Reboot/Timezone resilience:** `BOOT_COMPLETED` and `TIMEZONE_CHANGED` receivers trigger a `WorkManager` reschedule task reading active reminders from Room.
   - **Background maintenance:** `WorkManager` runs non-urgent tasks (embedding indexing, resumable model downloads when online, cache cleanup, SHA-256 verification).
3. **Hybrid AI Fallback Ladder:**
   - **Tier 1:** Local LLM adapter (only if installed, SHA-256 verified, free RAM >= threshold, and thermal status is not `CRITICAL/SEVERE`).
   - **Tier 2:** Deterministic Kotlin **Rule & Intent Engine** (handles reminder parsing, schedule creation, app-open intents, memory CRUD, and schedule summaries with zero LLM RAM cost).
   - **Tier 3 (strictly opt-in):** Cloud AI adapter is **never** invoked automatically as a fallback when offline or when `LOCAL_ONLY` privacy policy applies.
4. **Assets & Typography:** All fonts (`Vazirmatn`, sans, mono) and UI assets are bundled inside `res/font/` and `res/drawable/` so rendering requires zero internet access.

---

## 5. Android Permissions & Platform Limitations

| Permission / Service | Why Needed | Real Android Limitation / Risk |
| :--- | :--- | :--- |
| `POST_NOTIFICATIONS` (API 33+) | Reminder delivery & foreground mic indicator | Denied by default until runtime prompt; app must remain usable via in-app reminder list. |
| `SCHEDULE_EXACT_ALARM` (API 31+) | Minute-accurate publish & task reminders | Restricted on Android 14+; fallback to inexact `WorkManager` / `setWindow` if user revokes. |
| `RECORD_AUDIO` | Push-to-Talk, STT, Wake Word | Runtime permission; Android 14+ enforces `while-in-use` restrictions on `foregroundServiceType="microphone"`. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` | Active voice session | Cannot be silently started from background; requires visible persistent notification. Always keep Push-to-Talk as primary fallback. |
| `RECEIVE_BOOT_COMPLETED` | Reschedule `AlarmManager` reminders after reboot | Some OEM battery savers delay boot receivers; verify on Nothing OS. |
| `INTERNET` + `ACCESS_NETWORK_STATE` | Optional Cloud AI & model downloads | Never required for core offline features; router checks connectivity before any remote call. |
| `AccessibilityService` (Opt-in) | Level-2 UI reading/clicking inside other apps | Explicit user activation in System Settings; must never collect sensitive screens (passwords/banking), never automate stealth actions, and never replace official publish APIs. |
| `MediaProjection` (Opt-in, Phase 4) | Level-3 screen understanding | Android 14+ requires per-session user consent dialog; no persistent background capture. |
| `QUERY_ALL_PACKAGES` (Avoid if possible) | Opening user apps by name | Google Play restricts broad queries; prefer explicit `<queries>` intents and user-configured app shortcuts. |
| **Auto-publishing to Instagram / TikTok / YouTube** | Future Phase | **Not in MVP.** Requires per-platform official OAuth/APIs, account tiers, and rate limits. Accessibility must not be relied on as an auto-publish substitute. |

---

## 6. Phased Implementation Plan & Measurable Acceptance Criteria

> **Reference:** Phase 3 scoping may consult `PHASE3_REFERENCE_NOTES.md` (OpenUltron, Apache-2.0). Reference and boundary rules only — nothing is imported from that project.

| Phase | Scope | Measurable Acceptance Criteria |
| :--- | :--- | :--- |
| **Phase 0: Foundation & CI** | Create Android Studio multi-module repo, Gradle convention plugins, Hilt DI, Room DB v1 (`17` entities + exported schema), DataStore, Keystore wrapper, bilingual RTL/LTR Compose design system (`Vazirmatn` bundled offline). | Clean `./gradlew assembleDebug test` builds with zero Jarvis repo references; `MigrationTestHelper` baseline passes; RTL/LTR toggle flips layout direction cleanly offline. |
| **Phase 1: Publish Core, Calendar & Reminders (MVP Offline Core)** | Implement pure Kotlin `domain/{content,scheduling,reminder}`, Room repositories, `Publish`, `Calendar`, `Reminders` screens, soft-archive history retention, `AlarmManager` + `BOOT_COMPLETED` rescheduling. | Airplane-mode CRUD test passes 100%; soft-archiving content retains all `publish_history` rows; scheduled reminder fires notification on real Nothing Phone (2a) Plus after screen-off and after device reboot. |
| **Phase 2: Assistant Orchestrator & Deterministic Tools + Memory** | Implement pure Kotlin `IntentParser` (Persian/English), `HybridModelRouter`, `ToolRegistry`, `ConfirmationGate` (L0–L4), 4-layer `MemoryRepository` with consent switches, `ActionLogs`, and safe `Native Intent` actions. | Unit tests cover Persian/English reminders, schedules, app launch, sensitive L4 block, and privacy guardrails; no tool mutates Room without passing validation and confirmation. |
| **Phase 3: Voice Pipeline & Local AI Evaluation on Hardware** | Integrate evaluated candidate runtimes on Nothing Phone (2a) Plus: `sherpa-onnx` (VAD/Wake Word/STT), candidate local LLM (`LiteRT-LM` / `llama.cpp`), local TTS, and `Model Manager` with SHA-256 verification. | Measured on-device benchmarks recorded in `DEVICE_VALIDATION_PLAN.md`: cold start, TTFT (`target < 5s`), tok/s (`target >= 8 tok/s`), peak RAM, thermal behavior, battery drain/hr, and Persian accuracy rubric. Any runtime failing targets is swapped or gated honestly. |
| **Phase 4: Opt-in Cloud Adapters & Advanced Device Control** | Add swappable Cloud AI provider adapters (`LanguageModelProvider`) with explicit consent UI, optional `AccessibilityService` helper (off by default), and optional per-session `MediaProjection` analysis. | Cloud keys stored strictly in Android Keystore; zero sensitive data sent without opt-in; disabling Accessibility cleanly blocks L2/L3 UI actions and logs `BLOCKED_PERMISSION`. |
