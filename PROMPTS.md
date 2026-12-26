# Jarvis — پرامپت‌های کامل پیاده‌سازی (AI Implementation Prompts)

> **راهنمای استفاده (مهم):**
> این فایل شامل ۳ پرامپت اصلی + ۱ پرامپت اضافه (اختیاری) است که بر اساس وضعیت فعلی همین ریپو نوشته شده‌اند.
> هر پرامپت را **جداگانه** کپی کن و داخل ابزار هوش مصنوعی‌ات (AI Studio / Cursor / Claude / …) پیست کن.
> همه را با هم در یک پیام نفرست — یکی‌یکی اجرا کن، بعد از هر کدام تست بگیر و کامیت بزن، بعد برو سراغ بعدی.
> ترتیب پیشنهادی: **پرامپت ۱ → ۲ → ۳ → (۴ اختیاری)**

---

## پرامپت ۱ — README + تمیزکاری برندینگ (اول انجام بده)

این پرامپت را کپی کن:

```text
ROLE
You are a senior full-stack engineer working on the Jarvis project — an
offline-first, privacy-first personal AI assistant (inspired by Tony Stark's
J.A.R.V.I.S.), bilingual Persian (RTL) / English (LTR), with an integrated
Publish module. The repo root is the current working directory.

CONTEXT — CURRENT STATE OF THE REPO
- Web prototype: React 19 + Vite + Tailwind CSS 4 + Express (server.ts) +
  Google Gemini via @google/genai. Entry: src/main.tsx, src/App.tsx.
- Domain logic (pure TS, unit-tested): src/domain/orchestrator.ts (intent
  parsing FA/EN, digit normalization, L0–L4 risk gate, hybrid router),
  src/domain/publish.ts, src/domain/memory.ts, src/domain/models.ts.
  Tests: src/domain/domain.test.ts (run with: node --test src/domain/domain.test.ts
  after building, or via tsx).
- Native Android scaffold (Phase 0, Kotlin/Compose): JarvisAndroid/
  (modules: app, core-model, core-domain, core-database). NOT yet a finished
  Android app — be honest about this everywhere you write.
- There is NO README.md at the repo root yet.
- package.json still has "name": "react-example".
- metadata.json still says "Publish + Jarvis" (legacy branding).
- server.ts startup log may still say "Publish + Jarvis server running...".
- Product identity rule: Jarvis is the primary product. Publish is ONE
  integrated module among others (Assistant, Calendar, Memory, Capabilities).
  Never present Publish as the main product.

TASK — DO ALL OF THE FOLLOWING, IN ORDER

1) CREATE README.md AT THE REPO ROOT with exactly these sections:
   - Title: "Jarvis — Personal AI Assistant" + one-line FA/EN tagline.
   - "What is Jarvis?" — 3-4 sentences: offline-first, privacy-first,
     hybrid local/cloud routing, 4-layer consented memory, L0–L4 action
     risk gate, voice-first HUD, integrated Publish module.
   - "Features" — bullet list grouped by: Assistant & Routing, Voice & HUD,
     Memory, Publish, Calendar & Reminders, Device Control & Security,
     Bilingual FA/EN (RTL/LTR, Vazirmatn).
   - "Project Structure" — tree of the repo (src/, server.ts, JarvisAndroid/,
     key docs: NATIVE_ANDROID_ARCHITECTURE.md, JARVIS_POST_REDESIGN_AUDIT.md,
     DEVICE_VALIDATION_PLAN.md, PROMPTS.md).
   - "Quick Start (Web Prototype)" — prerequisites (Node 20+), steps:
     npm install → copy .env.example to .env and set GEMINI_API_KEY →
     npm run dev (server on :3000). Note: without GEMINI_API_KEY the app
     still runs in Offline/Local mode; cloud chat returns 503 by design.
   - "Android (Phase 0 Scaffold)" — how to open JarvisAndroid/ in Android
     Studio (JDK 17, SDK 35), run ./gradlew :core-domain:test, honest status:
     Phase 0 scaffold only; Publish/Calendar screens are placeholders.
   - "Privacy & Security Model" — L0–L4 risk levels table, consented memory,
     store:false for Gemini, Android Keystore for API keys, no plaintext keys.
   - "Roadmap" — Phase 1 (Android Publish/Calendar), Phase 2 (real voice),
     Phase 3 (on-device LLM spike: LiteRT-LM / sherpa-onnx). Mark each as
     Planned / In Progress / Done honestly.
   - "Tests & Checks" — npm run lint (tsc --noEmit), npm run build,
     node --test for domain tests.
   - Keep the README bilingual-friendly: English main text with Persian
     headings or a short Persian intro section. Do NOT invent features,
     benchmarks, or device results that do not exist in the code.

2) FIX BRANDING / NAMING LEFTOVERS:
   - package.json: change "name" from "react-example" to "jarvis-assistant",
     add a proper "description" and keep scripts unchanged.
   - metadata.json: change "name" to "Jarvis" and rewrite "description" to
     describe Jarvis as the primary product (Publish as one module). Keep
     requestFramePermissions and majorCapabilities as-is.
   - server.ts: change the startup log to "Jarvis server running on
     http://localhost:${PORT}". Do NOT change any API behavior.
   - Grep the whole repo for "Publish + Jarvis" and "react-example" and fix
     every user-facing occurrence. EXCEPTION: do NOT rename the localStorage
     key 'publish_jarvis_state_v1' in src/data/seed.ts — it is intentionally
     preserved so existing users' saved data is not wiped. Add a code comment
     explaining this if one is missing.

3) VERIFY:
   - Run: npm run lint  (must pass: tsc --noEmit)
   - Run: npm run build (must succeed)
   - Run the domain tests and report pass/fail counts.
   - If any check fails, fix it before finishing. Do not leave the repo broken.

CONSTRAINTS
- Do NOT change business logic in src/domain/*, App.tsx state handling, or
  server.ts API routes. This task is docs + naming only.
- Do NOT add new dependencies.
- Keep all existing Persian/English UI strings intact.
- Follow the existing code style (TypeScript strict, no unused imports).

ACCEPTANCE CRITERIA (all must be true when you finish)
[ ] README.md exists at repo root and covers all sections above.
[ ] package.json name is "jarvis-assistant" (no "react-example" anywhere).
[ ] metadata.json name is "Jarvis".
[ ] server.ts log says "Jarvis server running...".
[ ] No user-facing "Publish + Jarvis" strings remain (grep proves it).
[ ] localStorage key 'publish_jarvis_state_v1' is UNCHANGED.
[ ] npm run lint passes. npm run build succeeds. Domain tests pass.

OUTPUT
- List every file you created or modified, with a 1-line summary each.
- Paste the final grep output proving no branding leftovers remain.
- Paste the lint/build/test results.
```

---

## پرامپت ۲ — صدای واقعی وب: یکپارچه‌سازی STT + TTS (Web Speech API)

این پرامپت را کپی کن:

```text
ROLE
You are a senior frontend engineer working on Jarvis — a bilingual
Persian/English personal AI assistant with a voice-first HUD. React 19 +
TypeScript + Tailwind CSS 4. The repo root is the current working directory.

CONTEXT — CURRENT STATE OF VOICE (READ THE CODE FIRST)
- Speech-to-Text (STT) is PARTIALLY implemented but DUPLICATED:
  * src/components/AssistantView.tsx → handlePushToTalk()
  * src/components/DashboardView.tsx → handleVoiceTrigger()
  Both use window.SpeechRecognition / webkitSpeechRecognition with
  lang fa-IR / en-US, interimResults: false, and append the transcript to
  the input box. There is no shared hook.
- Text-to-Speech (TTS) exists ONLY as a test button in
  src/components/DeviceControlView.tsx (speechSynthesis, uses
  voice.ttsRate / voice.ttsVolume). Assistant replies are NOT spoken.
- Voice settings already exist in src/types.ts → VoiceConfig:
  wakeWord, wakeWordEnabled, sensitivity, sttLanguage ('auto'|'fa'|'en'),
  ttsRate (0.7–1.4), ttsVolume (0–100), ttsVoice
  ('persian_calm'|'persian_crisp'|'english_studio'), continuousMode,
  pushToTalkPreferred. Defaults live in src/data/seed.ts.
- HUD: src/components/JarvisRadialHud.tsx supports coreState:
  'idle' | 'listening' | 'thinking'. There is NO 'speaking' state yet.
- Chat flow: App.tsx handleSendMessage() → POST /api/assistant/chat (cloud)
  or buildLocalRuleReply() (offline). Messages live in AppState.messages.
- UI is bilingual: every string has a FA and EN version, driven by
  settings.locale ('fa' | 'en'). RTL for FA, LTR for EN. Vazirmatn font.

TASK — BUILD A UNIFIED, REAL VOICE SYSTEM FOR THE WEB PROTOTYPE

1) CREATE src/hooks/useJarvisVoice.ts — a single shared hook that owns ALL
   voice logic. It must expose at least:
     - isSupported: boolean (STT available), isTtsSupported: boolean
     - listening: boolean, speaking: boolean
     - interimTranscript: string
     - startListening(), stopListening()
     - speak(text: string), stopSpeaking()
     - error: string | null (bilingual-ready error code, not raw text)
   Requirements:
   - STT: SpeechRecognition || webkitSpeechRecognition; lang from
     settings.voice.sttLanguage ('en' → 'en-US', otherwise 'fa-IR';
     'auto' → follow settings.locale). interimResults: true so the user
     sees live transcription. continuous: settings.voice.continuousMode.
     maxAlternatives: 1. Auto-stop after silence (onend). Clean up on
     unmount (abort recognition, cancel speechSynthesis).
   - TTS: speechSynthesis + SpeechSynthesisUtterance. lang fa-IR/en-US.
     rate = voice.ttsRate, volume = voice.ttsVolume / 100. Voice selection:
     pick a matching system voice by lang; map ttsVoice to pitch:
     persian_calm → pitch 0.85, persian_crisp → pitch 1.05,
     english_studio → pitch 1.0. If no matching voice exists, fall back
     to default voice (never crash).
   - BARGE-IN: calling startListening() must immediately stopSpeaking().
     Calling speak() while listening must stop recognition first.
   - Text cleaning for TTS: strip markdown (**bold**, links, code fences),
     URLs, and excessive whitespace before speaking. Export this as a pure
     function cleanTextForSpeech(text: string) so it can be unit-tested.
   - Privacy guard: if settings.routerMode === 'offline', STT/TTS via
     Web Speech still sends audio to the browser vendor's cloud — show a
     one-time bilingual notice in the UI (do not silently pretend it is
     fully offline). Add a settings flag voice.webSpeechConsent (default
     false) — if false, voice buttons show the notice + a "Enable" action
     instead of starting recognition.

2) REFACTOR AssistantView.tsx and DashboardView.tsx to USE the hook:
   - Delete both duplicated handlePushToTalk/handleVoiceTrigger
     implementations. Both views must call useJarvisVoice with the same
     settings object.
   - AssistantView: live interim transcript appears in the input field
     while listening; on final result, fill the input (do NOT auto-send —
     the user reviews and presses Send, preserving the L2–L4 confirmation
     safety model).
   - DashboardView: HUD onActivate toggles listening. Pass the hook's
     listening/speaking state into JarvisRadialHud.

3) ADD 'speaking' STATE TO THE HUD:
   - Extend HudCoreState in JarvisRadialHud.tsx with 'speaking'.
   - Visual: reuse the existing wave/tick animation but with a distinct
     speed/color treatment for speaking (document your choice in a comment).
   - Respect prefers-reduced-motion (already handled — keep it working).

4) AUTO-SPEAK ASSISTANT REPLIES (the missing Jarvis feel):
   - Add settings.voice.autoSpeakReplies (boolean, default false) to
     VoiceConfig in src/types.ts + default in src/data/seed.ts.
   - In App.tsx (or AssistantView, your choice — justify it), when a new
     assistant message arrives AND autoSpeakReplies is on AND the user did
     NOT mute, call speak() with the cleaned reply text.
   - Add a mute/stop button visible while speaking (bilingual aria-label).
   - Never auto-speak proposed-action confirmations verbatim if they
     contain sensitive data — speak only the reply text field.

5) SETTINGS UI:
   - In SettingsView.tsx (General tab) add a "Voice / صدا" section with:
     STT language select (auto/fa/en), continuous mode toggle, auto-speak
     replies toggle, Web Speech consent toggle (with the privacy notice
     text in FA+EN), TTS rate slider (0.7–1.4), TTS volume slider, and a
     "Test voice / تست صدا" button that speaks a short bilingual sample.
   - Note under sensitivity: Web Speech API does not expose microphone
     sensitivity — either remove that control from the web UI or label it
     clearly as "Android only". Do not fake it.

6) ACCESSIBILITY & I18N:
   - All new strings bilingual (FA + EN), following the existing isFa
     pattern. Mic buttons need aria-label + aria-pressed.
   - Error notices (unsupported browser, mic denied, no speech detected)
     must be bilingual and actionable (tell the user what to do next).

7) TESTS:
   - Add unit tests for cleanTextForSpeech() in src/domain/domain.test.ts
     style (new file src/domain/voice.test.ts is fine): markdown stripping,
     URL removal, empty/whitespace input, Persian text preserved.
   - Run: npm run lint, npm run build, and the domain tests. All must pass.

CONSTRAINTS
- Do NOT change src/domain/orchestrator.ts routing/risk logic or server.ts.
- Do NOT add new npm dependencies. Web Speech API only.
- Do NOT break the existing text-chat flow or L2–L4 confirmation gates.
- Keep the Android story honest: web voice uses the browser vendor cloud;
  native Android will use on-device sherpa-onnx (already documented).
  Mention this in the privacy notice text.

ACCEPTANCE CRITERIA
[ ] One shared useJarvisVoice hook; zero duplicated STT code remains.
[ ] Push-to-talk works in both Dashboard (HUD) and Conversations views,
    with live interim transcription.
[ ] Assistant replies can be spoken aloud (auto-speak toggle + test button).
[ ] Barge-in works: mic press stops TTS instantly.
[ ] HUD shows idle / listening / thinking / speaking distinctly.
[ ] Offline-mode privacy notice + consent gate for Web Speech.
[ ] All strings bilingual FA/EN. No hardcoded English-only UI text.
[ ] npm run lint passes, npm run build succeeds, voice tests pass.

OUTPUT
- List every file created/modified with a 1-line summary.
- Explain where you put the auto-speak trigger and why.
- Paste lint/build/test results.
- Write a short manual QA checklist (browser, mic permission, FA + EN).
```

---

## پرامپت ۳ — اندروید فاز ۱: ماژول‌های Publish و Calendar (Kotlin / Compose)

این پرامپت را کپی کن:

```text
ROLE
You are a senior Android engineer (Kotlin, Jetpack Compose, Room, Hilt,
Coroutines/Flow) working on JarvisAndroid/ — the native Android app for
Jarvis, a bilingual Persian/English personal AI assistant. Package:
com.jarvis.assistant. minSdk 26, targetSdk/compileSdk 35, JDK 17.

CONTEXT — CURRENT STATE OF JarvisAndroid/ (READ THE CODE FIRST)
- Modules: :app, :core-model, :core-domain, :core-database.
  settings.gradle.kts includes exactly these 4 modules.
- core-model: pure Kotlin domain models + contracts (RiskLevel L0–L4,
  RouterMode, LanguageModelProvider, MemoryRepository, AutomationEngine…).
- core-domain: JarvisOrchestrator (FA/EN detection, digit normalization,
  L0–L4 authorization gate, hybrid router) + JarvisOrchestratorTest.
- core-database: Room v1, JarvisDatabase (exportSchema = true, NO
  destructive migration), 17 entities. Relevant DAOs already exist:
  ContentAndPublishDao (contents, schedules, publish_history) and
  ReminderDao. publish_history intentionally has NO CASCADE delete so
  history survives content archival (soft-archive rule).
- :app: MainActivity with NavHost. Publish and Calendar routes currently
  render ModulePlaceholder("Publish Module (Phase 1)") and
  ModulePlaceholder("Calendar & Exact Reminders (Phase 1)") — these are
  the placeholders you must replace.
- Platform already present: ReminderAlarmScheduler + ReminderReceiver +
  BootRescheduleReceiver (exact alarms), VoiceForegroundService,
  KeystoreVault (AES-256-GCM, API keys NEVER in Room/DataStore),
  JarvisPreferences (DataStore), JarvisTheme (dark OLED #040812 +
  cyan #00E5FF), JarvisRadialHud, bilingual strings in
  res/values/strings.xml + res/values-fa/strings.xml.
- Web reference implementation (port its RULES, not its code):
  src/domain/publish.ts — createScheduleWithReminder() creates a schedule
  + a reminder 30 minutes before (default offset) + a history entry;
  archiveContentSafely() soft-archives (archived=true, status=archived)
  and appends history; restoreContentItem() reverses it;
  sortSchedulesChronologically(); filterContents(). Timezone: Asia/Tehran.
- Docs: ../NATIVE_ANDROID_ARCHITECTURE.md (Clean Architecture + MVVM,
  dependency rules), ../DEVICE_VALIDATION_PLAN.md (CORE-01…CORE-07),
  ../ANDROID_DEPENDENCY_LEDGER.md. Follow the dependency rules:
  feature/UI → domain → core-model; data layer bridges Room; AI never
  touches DAOs directly.

TASK — IMPLEMENT PHASE 1: PUBLISH + CALENDAR/REMINDERS, END TO END

1) DATA LAYER (in :app for Phase 1 simplicity — note the future
   multi-module split in a comment; do NOT create new Gradle modules yet):
   - ContentRepository, ReminderRepository, PublishRepository (or one
     unified repository — justify your choice): wrap ContentAndPublishDao
     and ReminderDao, expose Flow<List<…>> for observation, map
     Entity ↔ core-model domain types. All DB writes on Dispatchers.IO.
   - Provide all repositories + DAOs in di/AppModule.kt (Hilt).

2) DOMAIN USE CASES (pure Kotlin, in :core-domain, zero Android imports):
   - CreateContentUseCase, SchedulePublishUseCase,
     ArchiveContentUseCase, RestoreContentUseCase,
     CreateReminderUseCase, ToggleReminderUseCase, DeleteReminderUseCase.
   - SchedulePublishUseCase MUST replicate the web rule exactly:
     schedule + reminder at (scheduledAt − reminderOffsetMinutes,
     default 30) + history entry, timezone Asia/Tehran, IDs generated
     deterministically/testably (inject a Clock/ID generator — no
     System.currentTimeMillis() scattered in logic).
   - Archive MUST be soft-delete only: never delete publish_history rows.
   - Validation: blank titles rejected, scheduledAt in the past rejected
     (with a typed error/result, not exceptions for control flow).

3) UI (Jetpack Compose, in :app — ui/publish/ and ui/calendar/):
   - PublishScreen: list of contents (title, platform, status chip),
     search/filter by status, create-content dialog (title, description,
     tags, content type), schedule dialog (platform picker: Instagram,
     TikTok, YouTube Shorts, X, LinkedIn + date/time + reminder offset),
     archive/restore actions, history section (from publish_history).
     Empty states in FA + EN.
   - CalendarScreen: unified timeline of reminders + schedules sorted
     chronologically (reuse the web sorting rule), add-reminder dialog,
     toggle complete, delete, overdue highlighting.
   - Both screens: ViewModel + StateFlow, Material3, JarvisTheme colors,
     RTL support for Persian (LayoutDirection + string resources in
     values-fa), Vazirmatn font note (do not bundle font files in this
     task — just use the theme's font family and leave a TODO comment).
   - Replace the two ModulePlaceholder routes in MainActivity.kt with the
     real screens. Keep Assistant as startDestination.

4) ALARM INTEGRATION:
   - On CreateReminderUseCase success → ReminderAlarmScheduler.schedule().
   - On delete/complete → cancel the alarm.
   - Handle SCHEDULE_EXACT_ALARM permission: check canScheduleExactAlarms(),
     fall back to inexact alarm + document the fallback in a comment.
     BootRescheduleReceiver must already re-register active reminders —
     verify and fix if needed.

5) STRINGS & I18N:
   - Every user-visible string in res/values/strings.xml AND
     res/values-fa/strings.xml (Persian translations). No hardcoded
     strings in composables.

6) TESTS:
   - JUnit tests in :core-domain for every use case (schedule creates
     reminder+history with correct offset, archive preserves history,
     restore works, past-date rejection, chronological sorting).
   - Repository tests with fake DAOs if the existing test setup allows;
     otherwise cover the use cases thoroughly and say so honestly.
   - Run: ./gradlew :core-domain:test and ./gradlew assembleDebug.
     Both must pass. If Gradle/Android SDK is unavailable in your
     environment, say so explicitly, run what you can (at minimum verify
     Kotlin syntax by inspection), and list the exact commands for the
     user to run in Android Studio. NEVER claim a build passed if you
     did not run it.

CONSTRAINTS
- Do NOT change the Room schema (17 entities, v1) or add destructive
  migrations. Do NOT store API keys or secrets in Room/DataStore.
- Do NOT add new Gradle modules or new third-party dependencies beyond
  what libs.versions.toml already declares (Room, Hilt, Navigation
  Compose, WorkManager, DataStore are available).
- Do NOT touch the web prototype (src/, server.ts) in this task.
- Keep core-domain pure Kotlin: no android.*, no Compose, no Room imports.

ACCEPTANCE CRITERIA
[ ] PublishScreen + CalendarScreen replace both placeholders; app
    navigates Assistant → Publish → Calendar without crashes.
[ ] Create content → schedule it → reminder + history entry appear
    (30-min offset, Asia/Tehran).
[ ] Archive keeps history; restore returns content to draft.
[ ] Reminders schedule/cancel AlarmManager alarms correctly.
[ ] Timeline sorted chronologically; overdue state visible.
[ ] Full FA + EN string resources; RTL layout works in Persian.
[ ] ./gradlew :core-domain:test passes; assembleDebug succeeds
    (or honest report if SDK unavailable, with commands for the user).
[ ] No schema change, no new dependencies, no secrets in DB.

OUTPUT
- List every file created/modified with a 1-line summary.
- Explain the repository/use-case split and why.
- Paste test/build results (or the honest unavailable-SDK report).
- List which DEVICE_VALIDATION_PLAN.md CORE checks this unblocks.
```

---

## پرامپت ۴ (اختیاری) — اسپایک LLM روی دیوایس (فاز ۳، جدا از اپ اصلی)

این پرامپت را کپی کن:

```text
ROLE
You are a senior Android/ML engineer. Task: an ISOLATED feasibility spike
for on-device LLM inference for Jarvis (Persian/English assistant) on a
Nothing Phone (2a) Plus (MediaTek Dimensity 7350 Pro, 12 GB RAM).
This spike must NOT be merged into the main app flow. It produces evidence,
not product code.

CONTEXT
- JarvisAndroid/ is a Kotlin/Compose app (com.jarvis.assistant, minSdk 26,
  targetSdk 35). core-model already defines a LanguageModelProvider
  interface — your spike should implement a throwaway adapter behind that
  interface, or a standalone benchmark harness, without changing the
  interface.
- Web reference: src/domain/models.ts (RAM budget = 55% of device RAM,
  storage headroom ≥ 1.5 GB, tok/s and latency targets in
  BenchmarkTarget: firstTokenLatencySec < 5, generationTokPerSec >= 8,
  peakRamGb <= 65% of RAM). DEVICE_VALIDATION_PLAN.md defines the
  benchmark protocol — follow it.
- Candidates to evaluate (pick ONE primary + note the other):
  LiteRT-LM (Google) or llama.cpp via JNI. Persian quality matters more
  than English benchmark vanity metrics.

TASK
1) Create a standalone spike module or harness (e.g. JarvisAndroid/spike-llm/
   or a separate benchmark app target — your choice, justify it) that:
   - Loads ONE small quantized model (document exact model name, size,
     quantization, license, download source, SHA-256).
   - Runs a fixed Persian + English prompt set (10 prompts: reminder,
     memory, publish scheduling, small talk, one sensitive L4 refusal).
   - Measures: cold start, time-to-first-token, tokens/sec, peak RAM,
     thermal state, battery drain per 100 tokens, Persian output quality
     (manual rubric: fluent / understandable / broken).
2) Write SPIKE_LLM_REPORT.md with: setup steps, raw numbers table,
   honest verdict (viable / tight / not viable on this hardware), and a
   clear recommendation (which runtime + model size to adopt, or to stay
   hybrid cloud-first). Include failure modes you hit.
3) Do NOT wire the spike into MainActivity, the orchestrator, or any
   production path. Do NOT change core-model contracts.

CONSTRAINTS
- No new production dependencies in :app. Spike-only dependencies must be
  isolated and clearly marked.
- Never fabricate numbers. If you cannot run on real hardware, say so and
  provide the exact Android Studio steps to run the harness.

ACCEPTANCE CRITERIA
[ ] Spike harness exists, isolated from production code paths.
[ ] SPIKE_LLM_REPORT.md with real measured numbers (or honest
    "not run — steps to run" statement).
[ ] Clear go/no-go recommendation for Phase 3.
```

---

## چک‌لیست نهایی قبل از انتشار (بعد از هر ۳ پرامپت)

- [ ] `npm run lint` ✅ و `npm run build` ✅
- [ ] تست‌های دامنه سبز ✅
- [ ] `./gradlew :core-domain:test` ✅ (در Android Studio)
- [ ] README به‌روز و صادقانه (بدون ادعای قابلیتِ پیاده‌نشده) ✅
- [ ] هر تغییر در یک کامیت جدا با پیام واضح ✅

موفق باشی، آقای استارک. 🦾
