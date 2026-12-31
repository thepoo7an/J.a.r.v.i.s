# Phase 3 Reference Notes — OpenUltron (`codeWithNitish01/OpenUltron`)

> **Status: REFERENCE ONLY — nothing from this document is vendored, ported, or linked into Jarvis.**
> Written 2026-12-29. Reviewed the `main` branch as pushed on 2026-12-29 (Android test APK `android-v1.0.11-test`).
> This file is the **attribution and boundary record** for ideas that may later inform Phase 3.

## 1. What the project is (honest snapshot)

OpenUltron is an Apache-2.0 open-source personal AI assistant by Nitish (`codeWithNitish01`), built on Stanford's OpenJarvis lineage:

- **PC (Windows 10/11)**: Python core; wake word + Whisper STT run locally; BYOM keys (free OpenRouter / NVIDIA / Google, paid Claude / OpenAI behind an explicit cost warning); "Pilot" drives the mouse/keyboard and websites; desktop orb / HUD (React frontend, WebGL2 visuals); voice ID; vision; Telegram; PC-care; reminders, calendar, Gmail.
- **Android**: a **Tauri (Rust) + React WebView** test APK, not a native app. Tested in emulator + real Xiaomi / Honor / Samsung / Motorola / Pixel devices. Claims 18,000+ Android downloads (self-reported). "Linked to PC over Tailscale (QR pairing)" or standalone with cloud keys, or **Google Gemma on-device** (~2.5 GB one-time, Wi-Fi download). Instant commands (alarms, timers, flashlight, volume, battery, calls, app launch) work without AI; consent-gated Pilot (Android 11+) refuses banking / password apps; camera translation/vision; memory stays on device.
- **Languages**: English, Hindi, Brazilian Portuguese, and Spanish and Italian on phone. **No Persian.**
- **Security model**: pairing key required for PC responses; pairing/unpairing only from PC; phone keys encrypted with Android Keystore and excluded from backups; paid keys copied only after opt-in cost warning; no remote-control server of its own.

Related repositories that are **not** what is meant by “Ultron” here: `Open-Ultron/OpenUltron` (same lineage fork, ~35★, WebGL2 orb + Ollama fallback) and `modelscope/ultron` (Alibaba collective-intelligence framework — unrelated).

## 2. What we deliberately do NOT take

| Item | Why not |
|---|---|
| Code (Python / Rust / Tauri / React) | Jarvis is independently authored native Kotlin + Compose; nothing to link against. |
| HUD visuals (red orb, humanoid, WebGL2) | Jarvis identity is the Electric Cyan Radial Arc HUD (`#040812` / `#00E5FF`). Inspiration only. |
| Pilot screen automation (Accessibility / MediaProjection) | Our stance: `JarvisAccessibilityService` is strictly opt-in, off by default, double-gated; no autonomous tap loops. |
| PC-link over Tailscale / QR pairing | Out of Jarvis scope (phone-first); adds a network attack surface we don't want. |
| Their language set | Jarvis is Persian-first (fa-IR) with English; they have no Persian path. |
| Their “$0 / free AI keys” framing as-is | We surface the same free-key BYOM presets; their self-reported download/star counts are not our claims. |

## 3. Patterns worth adopting for Phase 3 (mapped to our status)

1. **On-device Gemma via separate Wi-Fi download.** Ultron ships a small APK and downloads Gemma (~2.5 GB, Wi-Fi) on first run from Settings. For Phase 3's local LLM this is the right distribution pattern: no bundled weights in the APK, explicit user consent for size, clear privacy label ("runs on this phone"), graceful fallback to the deterministic rule engine when the model is absent, corrupt, or too slow. *Status: candidate design, not started; benchmark targets in `DEVICE_VALIDATION_PLAN.md` (`Phase 3` rows) still apply.*
2. **Instant commands without the LLM.** Alarms, timers, flashlight, volume, battery query, opening settings — all without any AI call. Fits our deterministic OFFLINE path as L0/L1 actions with Persian grammar. *Status: candidate expansion of the rule engine; not implemented.*
3. **“One fails → next answers” chain.** Cloud key fails → next key → Gemma → rules. Our `ProviderFailoverRouter` already does this. *Status: implemented (OFFLINE hard-isolated).*
4. **Free-first, cost-warning before paid AI.** Paid providers only activate after explicit switch-on + cost acknowledgement. Our BYOM + sensitive-consent UI matches the spirit; keep the cost warning explicit. *Status: present (consent + BYOM); could be made more prominent in Settings.*
5. **Wake word, honestly scoped.** Hands-free only while the app is open; no background listening. *Status: same label requirement applies to our Phase 3 wake-word spike before any release.*
6. **Routines ("when I say X, do Y, Z").** Stored multi-step phrases; runs fully on-device. *Status: interesting for a later `TaskPlanner` extension with Persian grammar; not scheduled; would need its own DEVICE_VALIDATION row.*
7. **Foreground-only instant hardware actions + "X" refusal for password boxes.** Informs any future automation work; irrelevant until/unless we revisit Pilot-like automation. *Status: noted only.*

## 4. Verification honesty

- All numbers above (stars, downloads, device matrix, "18,000+ downloads", "68,000+ cloned") are **their** self-reported figures, not verified by us; the Android APK is a **test** build.
- OpenUltron is independently authored; Jarvis remains 100% independently authored — **no code, assets, or resources were taken**, and none are claimed.
- Apache-2.0 would permit reuse with attribution; we attribute anyway, and if any pattern in §3 is later implemented it must cite this file in the implementing commit.
- If any snippet, string, asset, or icon from their repo ever ends up in ours, add a `NOTICE` entry and say so explicitly here.

## 5. Cross-references

- `NATIVE_ANDROID_ARCHITECTURE.md` §6 (Phase 3 definition and hardware-benchmark acceptance criteria)
- `DEVICE_VALIDATION_PLAN.md` (Phase 3: `Phase 3` rows, plus `PRE-01`, `GEM-01`, `UPD-01`, `SET-01`)
- `README.md` (independent-authorship statement)
- Upstream: https://github.com/codeWithNitish01/OpenUltron (reviewed 2026-12-29; android-v1.0.11-test)
