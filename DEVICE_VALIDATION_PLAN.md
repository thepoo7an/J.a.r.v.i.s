# Device Validation Plan — Icy (package `com.jarvis.assistant`) on Nothing Phone (2a) Plus

**Application ID:** `com.jarvis.assistant` (product name: **Icy**; formerly Jarvis during development)  
**Reference Hardware:** Nothing Phone (2a) Plus  
**SoC:** MediaTek Dimensity 7350 Pro (ARM64 `arm64-v8a`)  
**Memory:** 12 GB physical RAM (available free RAM varies heavily with OS & background apps)  
**OS:** Nothing OS (Android 14/15 — record exact build number before every test run)  
**Validation Rule:** No local AI, Persian STT, Persian TTS, Wake Word, background reminder, or Accessibility feature may be marked **Implemented / Verified** until physical device measurements are recorded in this log.

---

## 1. Pre-Test Baseline Checklist

Before running any benchmark:
- [ ] Record exact Nothing OS version, Android API level, security patch, and free internal storage (`StatFs`).
- [ ] Record ambient room temperature (`°C`) and starting battery percentage (`%`).
- [ ] Disable battery saver / adaptive charging temporarily for controlled runs; **also** run a separate test with standard Nothing OS battery optimization enabled.
- [ ] Capture `adb shell dumpsys meminfo` baseline before launching the app.
- [ ] Test both **Wi-Fi ON** and **Airplane Mode (100% Offline)**.

---

## 2. Core Offline App Reliability Matrix (Phase 1–2)

| Test ID | Scenario | Steps | Pass Criteria | Result (TBD) |
| :--- | :--- | :--- | :--- | :--- |
| `CORE-01` | Offline Launch & CRUD | Enable Airplane Mode; launch cold; create content, 3 schedules, 2 reminders, 1 memory; force-stop & reopen. | All data persists accurately in Room; zero crashes or network timeouts. | Pending |
| `CORE-02` | Exact Reminder Screen-Off | Schedule reminder +15 min; lock screen; leave idle in Doze. | Notification fires within target window; verify both with and without battery exemption. | Pending |
| `CORE-03` | Reboot Reschedule | Create reminders; reboot phone; do not open app manually. | `BOOT_COMPLETED` reschedules alarms and fires notification on time. | Pending |
| `CORE-04` | Timezone Change | Create reminder; change system timezone; inspect trigger time. | Trigger aligns properly without duplicating or dropping alarms. | Pending |
| `CORE-05` | Soft-Archive Integrity | Archive a scheduled content item; inspect `publish_history`. | Item leaves active list; all historical rows remain untouched. | Pending |
| `CORE-06` | RTL/LTR & Font Offline | Toggle Persian (RTL) ↔ English (LTR) in Airplane Mode. | Bundled `Vazirmatn` renders cleanly; no BiDi clipping; zero external font fetches. | Pending |
| `CORE-07` | Permission Revoke Recovery | Revoke `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `RECORD_AUDIO`, and `Accessibility`. | No crashes; app displays clear manual settings path and falls back cleanly. | Pending |

---

## 3. Local LLM Benchmark Matrix (Phase 3 Spike)

Run each candidate (`LiteRT-LM`, `llama.cpp`, `MLC LLM`) independently across CPU and GPU backends (do **not** assume NPU works without documented vendor delegate proof).

**Fixed Test Prompt Set:**
- 10 Persian conversational prompts (short, medium, summarizing content).
- 10 mixed Persian/English commands (`«فردا ساعت ۹ یادآوری کن و اسمش رو انتشار ادیت بذار»`, schedule changes, app launch).
- 5 structured JSON tool-calling prompts.

| Metric | Target (Initial Acceptance) | Measurement Method | Candidate A (TBD) | Candidate B (TBD) |
| :--- | :--- | :--- | :--- | :--- |
| Cold Start (model load to ready) | Record baseline (prefer `< 5s` warm, `< 12s` cold) | Wall-clock monotonic timer | Pending | Pending |
| First Token Latency (TTFT) | `< 5.0 s` | Monotonic timer (prompt submit → token #1) | Pending | Pending |
| Generation Speed | `>= 8.0 tok/s` | Tokens emitted / decode duration (median of 5 runs) | Pending | Pending |
| Peak PSS / RAM Usage | Stay within safe headroom (no LMK kills of OS/UI) | `dumpsys meminfo` + `ActivityManager.MemoryInfo` | Pending | Pending |
| Sustained Thermal (10 min loop) | No severe throttling / `THERMAL_STATUS_SEVERE` | `PowerManager.getCurrentThermalStatus()` + skin temp | Pending | Pending |
| Battery Drain (15 min active chat) | Record `%` drop & mAh | `dumpsys batterystats` delta | Pending | Pending |
| JSON Tool Validity | `>= 90%` valid parseable schema on test set | Automated parser check | Pending | Pending |
| Persian Quality | Human rubric 1–5 (grammar, naturalness, no hallucinated script) | Blind review of 10 outputs | Pending | Pending |
| Backend Tested | CPU / GPU (Vulkan) / NPU (only if proven) | Runtime config log | Pending | Pending |

**Fallback Check (`LLM-FB`):** Simulate low free RAM (`< 2.5 GB`) or corrupt model hash; confirm router immediately falls back to deterministic Kotlin Rule Engine without crashing or sending data to cloud.

---

## 4. Voice Pipeline Validation (Phase 3 Spike)

| Test ID | Component | Test Conditions | Metrics to Capture | Status |
| :--- | :--- | :--- | :--- | :--- |
| `VOX-01` | Local Persian STT | 30 utterances: quiet room, street noise, mixed Persian+English (`«این ادیت رو فردا روی Instagram منتشر کن»`). | WER (Word Error Rate), latency after end-of-speech, CPU %. | Pending |
| `VOX-02` | Local Persian TTS | 15 sentences (numbers, dates, English loanwords, rate 0.8x–1.3x). | Time-to-first-audio, naturalness rubric (1–5), instant stop responsiveness (`< 150ms`). | Pending |
| `VOX-03` | Wake Word (`Hey Jarvis`) | 30 min idle + 20 intentional triggers + 30 min TV/speech background noise. | False-accept rate/hr, false-reject rate, CPU %, battery drain/hr. | Pending |
| `VOX-04` | Push-to-Talk & Foreground Service | Screen on, screen locked, switched to another app, incoming phone call interruption. | Verify Android `while-in-use` compliance, persistent notification visible, clean audio-focus release. | Pending |
| `VOX-05` | Push-to-Talk (System `SpeechRecognizer`, shipped in app) | `fa-IR` and `en-US` utterances; mic permission granted vs revoked; no network vs flaky network; hold-to-stop behavior; partial results stream live; final text lands in the field **without auto-sending**. | Time-to-final (informal), honest error caption on failure, permission-denied path, no crash on config change/rotation. | Pending |

---

## 5. Device Control & Privacy Audit (Phase 4)

| Test ID | Check | Expected Result | Status |
| :--- | :--- | :--- | :--- |
| `SEC-01` | Airplane-mode network sniffer / packet check | Zero outbound DNS/HTTP attempts in `Offline Mode`. | Pending |
| `SEC-02` | Sensitive prompt in `Auto` / `Online` mode without consent | Kept local; never transmitted to Cloud AI adapter. | Pending |
| `SEC-03` | `AccessibilityService` disabled by default | Fresh install never prompts silently; disabling blocks L2/L3 UI tools and logs `BLOCKED_PERMISSION`. | Pending |
| `SEC-04` | L3 / L4 confirmation gate | Publish action (`L3`) and delete/security action (`L4`) cannot execute without explicit user tap. | Pending |
| `SEC-05` | Logcat / Crash report hygiene | Zero API keys, raw transcripts, or private memory content written to `logcat` in release builds. | Pending |
| `SHR-01` | Share-to-Jarvis (`SEND` / text-plain) | Share from Chrome/Telegram/Gallery: choose each of the 4 actions. | Summarize reaches conversations; «Save to memory» writes LOCAL memory without network; «Remind in 2h» fires a real notification; «Save publish draft» creates a draft; all without crashes. | Pending |
| `BRF-01` | Morning Brief | Tap the brief tile with reminders/schedules today; test online and in Airplane Mode; Persian TTS voice quality; repeat/dismiss buttons. | Correct counts/dates; headline only appears online; offline brief works with no error; TTS audible; dismissed brief stays dismissed. | Pending |
| `ROU-01` | Nightly 23:00 routine | Enable switch, wait for 23:00; reboot phone before 23:00; toggle off before 23:00. | One «بخوان» notification exactly once per night with tap action opening the brief; cancellation stops it; reboot re-arms it. | Pending |
| `WID-01` | Widget & Quick Settings tile | Add 1×1 mic widget to home screen and keyguard? (keyguard depends on launcher); pull QS shade; tap both. | Both open the app directly into PTT listening state; permission flow identical to in-app mic; no audio captured before grant. | Pending |
| `ASK-01` | «Ask your memory» | Populate ≥3 memories with distinct topics; «از حافظه‌ات بپرس…» query matches one; query with no match; query with ezafe/Arabic letters (e.g. «معماریِ», «علي»). | Answer cites only real topics/dates from local FTS4 + BM25 + on-device char n-gram re-rank; ezafe/ZWNJ/Arabic-variant queries resolve to the Persian document; empty case honestly says not found; zero network; answer never invents facts. | Pending |
| `JAL-01` | Jalali dates | Set app language Persian; open Calendar, Morning Brief, Memory vault rows. | All dates render Jalali «جمعه ۵ دی ۱۴۰۵»-style with Persian digits; weekday correct; EN locale still Gregorian. | Pending |
| `DLY-01` | «امروز چه خبر؟» daily card | Tap the card; edit sunset city/lat/lng to a non-Tehran location and save; tap again. | Battery/RAM/thermal shown; reminder count matches Calendar; sunset recomputed for saved coords; TTS speaks Persian/English per locale; no network used. | Pending |
| `CAL-01` | System calendar (opt-in) | Grant READ_CALENDAR when prompted; check section; create two overlapping events in Google/Phone calendar; pull-to-refresh. | Only today's timed events listed (all-day excluded); overlap warning names both events with minutes; denial shows honest note; nothing leaves device. | Pending |
| `OCR-01` | Share image → OCR (eng+fas) | Share a screenshot of a Persian note and an English invoice; also share an app icon (no text). | Latin and Persian text extracted on-device; no text found case shows honest toast; extracted text flows into the same 4-action share sheet; first run initializes models without crash. | Pending |
| `GEM-01` | Gemini ListModels picker + Helium chip | Paste AI Studio key (with and without billing) → open dialog; tap «لیست مدل‌های این کلید»; tap Gemini 4 Helium chip; Test. | Dialog auto-discovers models via official ListModels (paid Helium listed only if the account has access); tap fills model field; Test answers; billing-disabled account gets an honest API error, no crash; no model ID is hardcoded as default — stored default stays `gemini-2.5-flash`. | Pending |
| `PRE-01` | BYOM free-plan presets (DeepSeek direct/China, Gonka, Vaaya, Runcrate, Groq) | Open Conversations → AI provider → OpenAI-compatible → tap each preset; paste your own key; tap Test; repeat from inside Iran (no VPN). | Each preset prefills the correct base URL + model; test succeeds/fails honestly per provider; DeepSeek direct reachable from Iran without VPN (or report otherwise); GapGPT/Liara base URL + key from their official sites work in the same fields; no key is embedded in the APK; zero data leaves device until user taps Test/Send. | Pending |
| `UPD-01` | In-app update check & install | Fresh install of v0.3.0 (or any tag); open app with network; wait for auto-check; tap update; when a newer release exists in repo: banner appears within one app open ×6h throttle; tap «دانلود و نصب»; grant unknown-sources prompt if asked; system installer opens with the downloaded APK. | Banner shows correct newer tag/size; download completes with progress; FileProvider hands the APK to the installer; denied install permission leaves banner with honest retry; auto-check toggle persists; no personal data sent (anonymous GET to api.github.com). | Pending |
| `SET-01` | Settings screen (Language / Routing mode / memory capture / L2 auto / cloud consent) + OS permission panel | Open app → gear icon on dashboard → Settings. Toggle language (FA/EN, RTL/LTR switches), routing mode, memory capture, L2 auto-confirm, sensitive cloud consent; verify each persists across app restart (DataStore). In the OS permission panel: RECORD_AUDIO grant via runtime dialog; POST_NOTIFICATIONS (Android 13+) runtime dialog; SCHEDULE_EXACT_ALARM opens system screen; ACCESSIBILITY_SERVICE and NOTIFICATION_LISTENER show «System Settings» deep link; granted rows show «فعال/Granted». Compare with a fresh grant/revoke cycle. | Every toggle persists; permission checks reflect real OS state (not cached); deep links open the right system screens; back button returns to dashboard. | Pending |
| `RES-01` | Grounded Research (`cloud_research`) | Research query («پیدا کن … جدیدترین …») with Gemini key saved: response shows a `SOURCES //` block whose URLs actually resolve; with only an OpenAI-compatible key: reply carries the explicit UNGROUNDED note and no sources; with no key: falls back to local rules with the «cloud unavailable» note; in OFFLINE mode: never reaches network. | Real clickable URLs vs label honesty, correct fallback chain, offline isolation. | Pending |

---

## 6. Sign-Off Gate

A Phase 3 runtime is approved for production integration only when:
- All **Core Offline (`CORE-01`–`CORE-07`)** and **Security (`SEC-01`–`SEC-05`)** tests pass.
- At least one **Local LLM + STT + TTS** combination meets latency, memory, thermal, and Persian quality thresholds — or the feature is explicitly labeled experimental/optional with Push-to-Talk and Rule Engine kept as the guaranteed reliable path.
- Actual device metrics replace all placeholder estimates in the app UI and docs.
