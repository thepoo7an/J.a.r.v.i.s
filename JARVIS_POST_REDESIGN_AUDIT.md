# Jarvis — Post-Redesign Architecture & Implementation Audit

**Audit Date:** 2026-12-25  
**Scope:** Current web prototype codebase (`src/`, `server.ts`, `index.html`, `metadata.json`, `package.json`) and all four Native Android planning documents (`NATIVE_ANDROID_ARCHITECTURE.md`, `WEB_TO_ANDROID_MIGRATION.md`, `ANDROID_DEPENDENCY_LEDGER.md`, `DEVICE_VALIDATION_PLAN.md`).  
**Baseline Verification:** `12/12` pure-logic unit tests passed (`src/domain/domain.test.ts`), `vite build` succeeded, `tsc --noEmit` passed.  
**Important Framing:** This workspace is a **web prototype and architecture planning repository only**. Zero native Android/Kotlin code, Gradle modules, Room databases, or on-device ML runtimes have been implemented or tested on physical hardware.

---

## 1. Executive Summary

- **Product Identity:** The **web UI** is now cleanly **Jarvis-first** (`Home / Assistant` landing screen with dark minimal voice core, `Offline / Auto / Online` mode switch, and `Publish` positioned as one peer tool module). However, **four legacy `Publish + Jarvis` / `com.publishjarvis` references remain** in backend/config/docs (`server.ts`, `metadata.json`, `NATIVE_ANDROID_ARCHITECTURE.md`, `WEB_TO_ANDROID_MIGRATION.md`).
- **Native Android Readiness:** The architectural blueprint is coherent and modular, **but contains one concrete package-namespace contradiction** (`com.jarvis.assistant` in the header vs. `package com.publishjarvis.*` inside the Kotlin interface snippets) and a few missing specifications (vector index engine choice, `applicationId` vs. namespace, retry/timeout policy, and Play Services / Firebase exclusion).
- **Web Prototype Reality Check:** Deterministic domain logic (intent parsing, routing policy, soft-archive history, consent-filtered keyword retrieval, model RAM/storage budget math) is **fully implemented and unit-tested**. Live AI (`POST /api/assistant/chat`) works only when `GEMINI_API_KEY` is configured and lacks live web-search grounding. Voice, device control, local LLM inference, and Android persistence are **browser-fallback / UI-only / simulated** — **not** production native Android capabilities.
- **Independence:** Confirmed **zero** direct, indirect, copied, or runtime dependency on `github.com/judejulius/jarvis` or `github.com/AnaaySampat/jarvis`.

---

## 2. Product Identity Audit

### Verified Jarvis-First Elements
- `index.html`: `<title>Jarvis — دستیار هوش مصنوعی شخصی</title>`, `og:title: Jarvis — Personal AI Assistant`, `class="dark"`, `theme-color: #070B12`.
- `src/components/Sidebar.tsx`: Brand mark is `Jarvis`. Navigation order is: `Assistant` (`home`), `Conversations`, `Capabilities`, `Publish`, `Calendar`, `Memory`, `Settings`. Mobile bottom bar shows `Home`, `Chat`, `Tools`, `Publish`.
- `src/components/DashboardView.tsx`: Opens on the **Assistant Dashboard** (identity, active model/connection line, `Offline / Auto / Online` segmented selector, central geometric Push-to-Talk voice core, text input, quick capability strip where `Publish` is 1 of 5 peer tools, today's reminders/tasks, recent assistant activity). Zero publishing photo cards appear on Home.
- `src/App.tsx`: Default route is `'home'`; `SettingsView` nests `Architecture v1.0` cleanly outside the primary nav.
- `src/data/seed.ts`: Default theme is `'dark'`; welcome greeting introduces Jarvis broadly across tasks, reminders, memory, device control, research, and Publish.
- `src/components/ArchitectureView.tsx`: Heading reads `Jarvis Master Architecture`.

### Remaining Legacy `Publish + Jarvis` Branding / Identifiers

| File & Line | Finding | Severity | Action Recommendation |
| :--- | :--- | :--- | :--- |
| `server.ts:76` | `systemInstruction` still reads `"You are Publish + Jarvis, an offline-first, privacy-first personal assistant and content publishing strategist."` | **Medium** | Update to `"You are Jarvis, an offline-first, privacy-first personal AI assistant..."` (mentioning Publish only as one available module). |
| `server.ts:143` | Startup log prints `"Publish + Jarvis server running..."` | **Low** | Update log string to `"Jarvis server running..."`. |
| `metadata.json:2–3` | `"name": "Publish + Jarvis"` and publishing-first description | **Low (Platform-constrained)** | Flagged intentionally: AI Studio metadata normally locks the app name after Turn 1. Keep noted; do not rely on it as product branding. |
| `src/data/seed.ts:3` | `STORAGE_KEY = 'publish_jarvis_state_v1'` | **Low (Intentional)** | Preserved intentionally so existing prototype `localStorage` data is not wiped. Use clean naming (`jarvis_*`) on native Android DataStore/Room. |
| `src/data/seed.ts:268` | Storage permission description mentions only `مدیریت انتشار` (Publish management) | **Low** | Broaden copy to "user-selected files and media across Jarvis tasks and Publish". |
| `NATIVE_ANDROID_ARCHITECTURE.md:20` & `WEB_TO_ANDROID_MIGRATION.md:51,62` | Suggested Android repo folder name is still `PublishJarvisAndroid/` | **Low** | Rename recommendation to `JarvisAndroid/`. |

---

## 3. Native Android Architecture Audit (4 Documents)

### Consistency Check

| Check | Status | Details |
| :--- | :--- | :--- |
| Product identity: Jarvis primary, Publish integrated module | **Pass** | Consistent across titles, `feature/assistant` start destination, and `feature/publish` placement. |
| Application ID: `com.jarvis.assistant` | **Contradiction Found** | `NATIVE_ANDROID_ARCHITECTURE.md:7` & `WEB_TO_ANDROID_MIGRATION.md:7` specify `com.jarvis.assistant`, **but Kotlin snippets in `NATIVE_ANDROID_ARCHITECTURE.md:108, 160, 189, 218, 245, 276, 278, 279, 306` still use `package com.publishjarvis.*`**. `DEVICE_VALIDATION_PLAN.md` and `ANDROID_DEPENDENCY_LEDGER.md` do not mention the application ID. |
| Navigation start destination | **Pass** | `feature/assistant` explicitly marked as `startDestination`. |
| Core stack (Kotlin, Compose, Room, DataStore, Hilt, WorkManager, AlarmManager) | **Pass** | Consistent across architecture, migration plan, and dependency ledger. |
| Hybrid AI provider abstraction | **Pass** | `LanguageModelProvider`, `SpeechToTextProvider`, `TextToSpeechProvider`, `WakeWordProvider`, `AssistantTool`, `DeviceAction`, `MemoryRepository` cleanly defined. |
| Full offline operation requirement | **Partial** | Well described in architecture doc, but **missing concrete spec for vector similarity storage/execution** (`memory_embeddings` BLOB exists, but no decision between in-memory cosine scan vs. native SQLite vector extension vs. FTS5-only MVP). |
| Privacy, permissions, security | **Pass with minor gap** | Keystore, no-plaintext-keys, L0–L4 matrix, and `AccessibilityService` opt-in rules are consistent. Missing explicit specification for **HTTP timeout/cancellation/retry policy** in `core/network` and **rate limiting / input length cap** on `AssistantOrchestrator`. |
| Device validation honesty | **Pass** | All benchmark cells and test statuses are accurately marked `Pending` / `TBD`; no fake hardware claims. |

### Specific Missing Specifications & Technical Gaps in Docs
1. **Unresolved package/namespace split:** Align all Kotlin snippets in `NATIVE_ANDROID_ARCHITECTURE.md` to `com.jarvis.assistant.*` and explicitly document `applicationId` vs. per-module namespaces.
2. **Vector search implementation gap:** Clarify how `memory_embeddings` is actually queried offline on Android (e.g., brute-force cosine similarity in Kotlin for `< 5,000` vectors vs. `Room FTS4/FTS5` hybrid before considering native vector extensions).
3. **Database encryption decision:** `NATIVE_ANDROID_ARCHITECTURE.md` states sensitive data must be encrypted, but `ANDROID_DEPENDENCY_LEDGER.md` does not list SQLCipher (or clarify whether Room DB stays unencrypted inside Android app-private sandbox with only API keys/sensitive fields encrypted via Tink + Android Keystore).
4. **Missing `minSdk` / `targetSdk` in `DEVICE_VALIDATION_PLAN.md`:** Add explicit SDK matrix and exact Nothing OS version capture field; add a dedicated test case for `SCHEDULE_EXACT_ALARM` revoked fallback and `memory_embeddings` query latency at 1,000+ rows.
5. **Missing `com.jarvis.assistant.automation` rule engine interface & Room schema sync note:** `automation_rules` and `automation_executions` tables exist, and `domain/automation` is listed, but there is no `AutomationEngine` interface snippet alongside the other 7 contracts.
6. **Note on `src/data/architectureSpec.ts` vs. docs:** Both correctly list 17 Room tables (`contents` through `provider_settings`), though one comment in `NATIVE_ANDROID_ARCHITECTURE.md` / `src/data/architectureSpec.ts` (`Room Database (16 tables)`) still says `16` instead of `17`!

---

## 4. Web Prototype Implementation Audit (Source Code Verification)

Classification key:  
**A.** Fully implemented and tested · **B.** Partially implemented · **C.** UI-only or simulated · **D.** Not implemented

| Capability | Status | Factual Evidence from Source Code |
| :--- | :---: | :--- |
| **Assistant Orchestrator** | **B** | Deterministic Persian/English intent parser, digit normalizer, reminder title extractor, and L0–L4 risk classifier in `src/domain/orchestrator.ts` are **implemented and unit-tested** (`12/12` pass). **Gap:** Rule/regex based only; multi-step workflow execution (`multi_step` intent) is recognized as a label but has no multi-step execution planner. |
| **Local and Cloud Model Routing** | **B** | `resolveModelRoute()` in `src/domain/orchestrator.ts` is **implemented and unit-tested** (respects `offline`/`online`/`auto`, network, RAM threshold, local availability, sensitive cloud consent). Cloud calls go through real server-side Express route `POST /api/assistant/chat` using `@google/genai` (`gemini-helium`, `store: false`). **Gaps:** (1) "Local LLM" replies are deterministic rule strings (`buildLocalRuleReply`), **not** a real local neural LLM. (2) "Web Research" calls `gemini-helium` **without** `google_search` grounding tool enabled in `server.ts`. (3) No retry/backoff or streaming SSE in `server.ts`. |
| **Offline Mode Network Isolation** | **B** | When `routerMode === 'offline'`, `handleSendMessage` never calls `/api/assistant/chat`. **Gaps:** (1) `src/App.tsx:106` unconditionally calls `fetch('/api/health')` on initial mount regardless of `routerMode`. (2) `index.html:19–22` loads external stylesheets from `fonts.googleapis.com` / `fonts.gstatic.com`. |
| **Conversation Management** | **B** | Single linear chat history (`state.messages`) works with send, confirmation proposals, clear chat, and `localStorage` persistence. **Gap:** No multi-thread session list, renaming, archiving, or switching between conversations (unlike the planned `conversations` Room table). |
| **Memory Persistence and Retrieval** | **B** | Add, delete, filter by 4 layers, per-item consent toggle, persistence in `localStorage`, and Top-3 keyword retrieval (`retrieveRelevantMemories`, unit-tested) all work. **Gaps:** (1) Editing an existing memory item is **not** implemented. (2) `memoryCaptureEnabled` toggle exists in state/UI (`MemoryView`, `SettingsView`), **but `handleSendMessage` never checks it** before emitting a `save_memory` proposal. (3) No vector embeddings / semantic similarity — keyword matching only. |
| **Publish Scheduling and History** | **B** | Create content, search, status filter, add multi-platform schedule (auto-creating linked `-30m` reminder + `publish_history` entry), soft-archive, restore, and history table are **implemented and tested**. **Gaps:** (1) Cannot edit existing content fields or edit/cancel individual schedules. (2) No media file attachment/thumbnail picker for new items. (3) No real platform API publishing (by design for MVP). |
| **Reminders and Calendar** | **B** | Standalone reminder CRUD (create, toggle complete, delete, filter) and chronological schedule timeline work and persist in `localStorage`. **Gaps:** (1) No visual month/week calendar grid. (2) No OS notifications, alarm triggers, recurrence, or snooze. (3) No timezone selector (hardcoded `'Asia/Tehran'`). |
| **Voice Input and Output** | **C** | **Browser API / UI-only.** Push-to-Talk uses `window.SpeechRecognition` / `webkitSpeechRecognition` (unavailable in some browsers and often cloud-backed inside Chromium — **not** offline local STT). TTS test uses `window.speechSynthesis`. Wake Word, sensitivity slider, continuous mode, and voice profile selector are **UI configuration state only** — no real Wake Word, VAD, or auto-spoken replies exist. |
| **Device Control** | **C** | **Simulated only.** Permission toggles (`Accessibility`, `MediaProjection`, `Microphone`, etc.) and risk-level action buttons only append mock entries to `actionLogs` in React state. Cannot open apps, inspect UI trees, click nodes, or read screens. |
| **Permission and Confirmation Gates** | **B** | Pending action proposals (`L1–L4`) display structured JSON and require clicking `Approve & Execute` / `Explicitly Approve L4` or `Cancel` before mutating state (`App.tsx:249–399`). `Capabilities` tester blocks `ui_click` if the simulated `accessibility` toggle is off. **Gaps:** (1) `AppSettings.l2AutoConfirm` is never wired in code (always forces confirmation — safe fail-closed default, though dead setting). (2) `L1` (`open_app`) still asks for confirmation in chat even though `requiresConfirmation: false` in the parser. |
| **Error Handling and Result Verification** | **B** | `server.ts` returns real HTTP status codes (`400`, `403`, `429`, `502`, `503`, `500`) and the UI renders error messages honestly without masking them with fake cloud replies. Actions record a `verification` string. **Gaps:** (1) `localStorage` quota/parse errors are silently swallowed. (2) No retry/backoff or abort/cancel button for in-flight cloud requests. (3) `verification` strings are static confirmation messages rather than post-read state assertions. |

---

## 5. Independence & Dependency Audit

Verified directly via full-text search of `package.json`, `bun.lock`, `src/`, `server.ts`, `index.html`, and all 4 Markdown docs:

- **Prohibited repositories (`github.com/judejulius/jarvis`, `github.com/AnaaySampat/jarvis`):** **0 code, import, fork, submodule, prompt, asset, or backend dependencies.** Only mentioned in compliance documentation stating they are prohibited.
- **Runtime & dev dependencies (18 npm packages):** All from official upstream maintainers (`react`, `vite`, `express`, `tailwindcss`, `lucide-react`, `dotenv`, `typescript`, `tsx`, `esbuild`, `@google/genai`, `@types/*`).
- **License profile:** Strictly permissive — **MIT**, **Apache-2.0**, **BSD-2-Clause**, and **ISC**. Zero GPL/AGPL/copyleft packages in runtime or dev dependencies.
- **Architecture boundaries:** Pure logic (`src/domain/*`) has zero React, DOM, Express, or `@google/genai` imports. `@google/genai` is isolated strictly to server-side `server.ts`. No external Jarvis servers, APIs, auth systems, or databases exist.
- **Licensing / Supply-Chain Watchlist for Future Android Build:**
  1. Model **weights** licenses must be audited separately from runtime licenses (`LiteRT-LM` Apache-2.0 / `llama.cpp` MIT / `sherpa-onnx` Apache-2.0 do **not** guarantee downloaded model weights allow commercial/redistribution use).
  2. External Google Fonts CDN (`index.html`) must be replaced with bundled font assets (`res/font/vazirmatn_*.ttf`) on Android (and optionally on web) for true air-gapped offline independence.
  3. Confirm `androidx.security:security-crypto` deprecation status before Phase 0; prefer direct Android Keystore + actively maintained Tink AEAD.

---

## 6. Technical Risks

| Risk | Likelihood | Impact | Mitigation |
| :--- | :--- | :--- | :--- |
| **Persian local LLM quality & speed on Dimensity 7350 Pro** | High | High | Keep deterministic Kotlin rule engine as guaranteed Tier 2 fallback; run isolated Phase 3 spike before committing to a runtime or model size. |
| **Offline Persian STT accuracy & Wake Word battery drain** | High | High | Make Push-to-Talk the primary guaranteed input; evaluate `sherpa-onnx` Persian models carefully for WER and idle CPU % on real hardware. |
| **Android 14/15 background mic & exact alarm restrictions** | Medium | High | Design around `while-in-use` foreground mic limits and provide graceful inexact alarm fallback if `SCHEDULE_EXACT_ALARM` is denied. |
| **AccessibilityService Play Store / OEM restriction** | High | Medium | Keep strictly optional, off by default, never used as an auto-publish substitute, and prioritize official native Intents / App Shortcuts first. |
| **Namespace drift (`com.publishjarvis` vs `com.jarvis.assistant`)** | Low (Easy fix) | Medium | Fix all documentation snippets before generating the Android Gradle project so package names start clean on Day 1. |
| **Web prototype mistaken for production proof** | Medium | High | Keep explicit prototype notice in README/Settings and track real verification exclusively in `DEVICE_VALIDATION_PLAN.md`. |

---

## 7. Prioritized Next-Step Plan (Awaiting Your Approval)

### Priority 1 — Small Cleanups in Existing Workspace (Low effort, zero rewrite)
1. Fix `package com.publishjarvis.*` → `package com.jarvis.assistant.*` across all Kotlin snippets in `NATIVE_ANDROID_ARCHITECTURE.md`, update `PublishJarvisAndroid/` → `JarvisAndroid/`, fix `16 tables` → `17 tables`, and add `AutomationEngine` interface + vector search / DB encryption decisions to the spec.
2. Update the two legacy strings in `server.ts` (`Publish + Jarvis` → `Jarvis`) and broaden the storage permission copy in `src/data/seed.ts`.
3. Close the 3 small prototype logic gaps: check `memoryCaptureEnabled` before creating `save_memory` proposals, skip `/api/health` mount fetch when `routerMode === 'offline'`, and enable `l2AutoConfirm` handling (or remove the unused flag cleanly).

### Priority 2 — Optional Web Prototype Polish (Only if you still want web iteration)
4. Add `google_search` grounding specifically for the `research` intent in `server.ts` (when Cloud is configured), or clearly label research responses as LLM-only until grounded.
5. Self-host fonts locally in the web prototype if you want 100% air-gapped offline web testing.

### Priority 3 — Start Native Android Phase 0 (Recommended Main Track)
6. Confirm the 4 open decisions (`JarvisAndroid/` sibling repo vs `android/` folder, `minSdk 26` vs `29`, Jalali calendar support in Phase 1, and Cloud transport strategy).
7. Scaffold the independent multi-module Kotlin/Jetpack Compose project (`com.jarvis.assistant`) with `feature/assistant` as `startDestination`, Room v1 (`17` exported entities), DataStore, Hilt, Android Keystore wrapper, and bundled `Vazirmatn` offline fonts.
8. Execute Phase 1 (**Offline Publish, Calendar, Reminders with `AlarmManager` + `BOOT_COMPLETED`**) and test `CORE-01`–`CORE-07` on the physical Nothing Phone (2a) Plus.
9. Execute the Phase 3 **isolated Local AI & Persian Voice spike** (`LiteRT-LM` / `llama.cpp` / `sherpa-onnx`) on hardware and record actual measured numbers in `DEVICE_VALIDATION_PLAN.md` before locking any runtime dependency.

**Status:** **Priority 1 complete and verified.** Stopping before Native Android Phase 0 pending your confirmation of the 4 open Android decisions.

---

## 8. Priority 1 Execution Record (Completed 2026-12-25)

### Completed Fixes
1. **Package namespace & spec alignment (`com.jarvis.assistant`):**
   - Replaced all `com.publishjarvis.*` Kotlin snippet namespaces with `com.jarvis.assistant.*`, renamed `PublishJarvisAndroid/` → `JarvisAndroid/`, and renamed `PublishJarvisDatabase` → `JarvisDatabase` in `NATIVE_ANDROID_ARCHITECTURE.md`.
   - Updated `PublishJarvisAndroid/` → `JarvisAndroid/` in `WEB_TO_ANDROID_MIGRATION.md`.
   - Added `com.jarvis.assistant` header metadata to `ANDROID_DEPENDENCY_LEDGER.md` and `DEVICE_VALIDATION_PLAN.md`.
   - Fixed `Room Database (16 tables)` → `Room Database (17 tables)` in `src/data/architectureSpec.ts` to match the 17 defined entities.
2. **Legacy copy & identity cleanup:**
   - Updated `server.ts` `systemInstruction` and startup console log from `Publish + Jarvis` → `Jarvis` (referencing Publish as one integrated module).
   - Broadened storage permission description in `src/data/seed.ts` to cover user-selected files and media across both Jarvis tools and Publish.
   - Kept `metadata.json` (`"name": "Publish + Jarvis"`) untouched per platform lock and kept `STORAGE_KEY = 'publish_jarvis_state_v1'` intact so existing prototype `localStorage` data is preserved.
3. **`memoryCaptureEnabled` wiring:**
   - Enforced in the pure `evaluateActionAuthorization()` gate (`src/domain/orchestrator.ts`) and called in both `handleSendMessage()` and `handleConfirmAction()` (`src/App.tsx`).
   - When disabled, `save_memory` proposals are blocked before creation and even stale pending `save_memory` cards cannot persist when clicked; existing stored memories remain untouched. Added paused status copy in `src/components/MemoryView.tsx`.
4. **`l2AutoConfirm` wiring & authoritative risk gate:**
   - Exposed `l2AutoConfirm` toggle in `src/components/SettingsView.tsx` with explicit notice that L3 and L4 always require user confirmation.
   - Enforced via `evaluateActionAuthorization()` using `getAuthoritativeRiskLevel()` (takes the stricter of `classifyRiskLevel(actionId)` and the proposed `riskLevel`, preventing spoofed downgrades).
   - `l2AutoConfirm: true` allows non-sensitive `L2` execution after validation; `L3` and `L4` **never** bypass mandatory explicit confirmation. `L1` (`open_app`) executes directly when permitted and logs `status: 'allowed'`.
5. **Offline mode network isolation:**
   - Added pure helpers `shouldCheckCloudHealth()` and `canCallCloudEndpoint()` in `src/domain/orchestrator.ts`.
   - Gated `fetch('/api/health')` in `src/App.tsx` on `routerMode !== 'offline' && internetConnected` (re-evaluated on change). In `offline` mode, `cloudConfigured` is set to `false` with zero mount-time or message-time network requests.
   - Verified `resolveModelRoute()` never routes research or normal requests to cloud in `offline` mode.
6. **Grounded research calls & honest source distinction:**
   - Added `tools: [{ type: 'google_search' }]` for `research` queries (`body.intent === 'research' || body.routeEngine === 'cloud_research'`) in `server.ts`, with explicit instructions to distinguish retrieved facts, model-generated explanations, and unavailable information without fabricating citations.
   - Added pure helpers `extractUrlCitations()` (keeps only deduplicated `http:`/`https:` `url_citation` annotations from `model_output` text blocks) and `classifyResearchResponse()` (`'grounded'` | `'ungrounded_explanation'` | `'unavailable'`).
   - Added `ResearchSource` and `GroundingStatus` types to `ChatMessage` (`src/types.ts`) and rendered honest grounding labels + clickable source links in `src/components/AssistantView.tsx`.

### Files Changed
- `NATIVE_ANDROID_ARCHITECTURE.md`
- `WEB_TO_ANDROID_MIGRATION.md`
- `ANDROID_DEPENDENCY_LEDGER.md`
- `DEVICE_VALIDATION_PLAN.md`
- `src/data/architectureSpec.ts`
- `src/data/seed.ts`
- `src/types.ts`
- `src/domain/orchestrator.ts`
- `server.ts`
- `src/App.tsx`
- `src/components/AssistantView.tsx`
- `src/components/SettingsView.tsx`
- `src/components/MemoryView.tsx`
- `src/domain/domain.test.ts`
- `JARVIS_POST_REDESIGN_AUDIT.md`

### Verification & Exact Results
- **Unit & regression tests** (`npx --yes tsx --test src/domain/domain.test.ts`): **17/17 passed** (`0` failed, `671ms`), covering:
  - All 12 baseline domain tests
  - `l2AutoConfirm` allowing `L2` while never bypassing `L3` or `L4` (including spoofed lower `riskLevel` values)
  - `memoryCaptureEnabled: false` blocking `save_memory` even when `l2AutoConfirm: true`
  - `ui_click` blocked when `accessibilityGranted: false`
  - Offline mode blocking `/api/health`, `/api/assistant/chat`, and cloud research fallback
  - `extractUrlCitations()` deduplication & unsafe-scheme (`javascript:`) rejection, and `classifyResearchResponse()` status classification
- **Production build** (`compile_applet`): **Succeeded**
- **TypeScript check** (`lint_applet` / `tsc --noEmit`): **Succeeded (0 errors)**
- **Namespace & legacy string scan (`grep`):** **0** remaining hits for `com.publishjarvis`, `PublishJarvisAndroid`, `PublishJarvisDatabase`, `Room Database (16 tables)`, or `Publish + Jarvis` in active source code or Android docs (only `metadata.json` remains platform-locked, plus historical `.playwright-cli/` snapshot logs and this audit document).

### Remaining Limitations (Honest Disclosure)
- **Live `google_search` grounding end-to-end not exercised:** `server.ts` grounding extraction and classification logic are unit-tested, and TypeScript builds cleanly, but live end-to-end search calls depend on `GEMINI_API_KEY` being configured on the server runtime.
- **Browser speech & device control remain simulated:** Web Speech API, `speechSynthesis`, Wake Word config, and `action_logs` execution are prototype simulations, not native Android capabilities.
- **No local neural LLM or vector index in web prototype:** Local fallback remains deterministic rule-based parsing and keyword retrieval.
- **External web fonts CDN:** `index.html` still loads `fonts.googleapis.com` / `fonts.gstatic.com` (Android Phase 0 will bundle `Vazirmatn` offline inside `res/font/`).
- **Platform-locked `metadata.json`:** Name remains `"Publish + Jarvis"` per AI Studio environment constraints.
- **Architecture doc specs still deferred to Phase 0:** `AutomationEngine` Kotlin interface snippet, Room vector search engine choice (in-memory cosine vs. FTS5), and DB sandbox encryption policy (Keystore/Tink vs. SQLCipher) should be finalized when bootstrapping Phase 0.
- **No multi-thread conversation management, content editing, or real OS alarms** in the web prototype (intentionally reserved for Native Android).

### Updated Readiness Assessment for Native Android Phase 0
- **Ready for Phase 0 — YES.** All Priority 1 namespace contradictions, legacy server/permission strings, and prototype authorization/offline/grounding safety gaps are resolved and covered by automated checks.
- **Before scaffolding `JarvisAndroid/`:** Confirm the 4 open decisions from `WEB_TO_ANDROID_MIGRATION.md` (sibling `JarvisAndroid/` vs. `android/` subdirectory, `minSdk 26` vs. `29`, Phase 1 Jalali calendar support, and Cloud AI transport strategy).

