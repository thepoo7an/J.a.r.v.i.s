# SPIKE_LLM_REPORT — Isolated On-Device LLM Evaluation

> **Status:** `PENDING PHYSICAL DEVICE RUN`  
> **Isolation:** This folder (`JarvisAndroid/spikes/llm-eval/`) is **NOT** linked to `:app`, `:core-model`, `:core-domain`, or `:core-database`. No LLM runtime dependencies have been added to the main Android build.  
> **Honesty Note:** Zero hardware numbers are fabricated below. All metrics remain `TBD` until executed on a physical device.

---

## 1. Objective & Target Hardware

Evaluate whether **LiteRT-LM** or **llama.cpp** (CPU vs Vulkan GPU — **do not assume MediaTek NPU support without vendor delegate verification**) can run a compact quantized Persian-capable model reliably on:

- **Device:** Nothing Phone (2a) Plus
- **SoC:** MediaTek Dimensity 7350 Pro (ARM64)
- **RAM:** 12 GB LPDDR5 (target app memory budget: **≤ 5.5 GB peak PSS** to avoid Android LMK kills)
- **Prompt Suite:** `prompts_fa_en.json` (10 Persian chat, 10 mixed FA/EN, 5 strict JSON tool-calling prompts)

---

## 2. Candidate Matrix & Results (All Pending Physical Run)

| Runtime / Backend | Model + Quantization | Cold Load (ms) | TTFT (ms) | Decode (tok/s) | Peak PSS (MB) | Thermal (10 min) | Valid JSON Rate | Verdict |
|---|---|---:|---:|---:|---:|---|---:|---|
| `LITERT_LM_CPU` | `TBD (.task / INT4)` | TBD | TBD | TBD | TBD | TBD | TBD | TBD |
| `LITERT_LM_GPU` | `TBD (.task / INT4)` | TBD | TBD | TBD | TBD | TBD | TBD | TBD |
| `LLAMA_CPP_CPU_Q4` | `TBD (Q4_K_M .gguf)` | TBD | TBD | TBD | TBD | TBD | TBD | TBD |
| `LLAMA_CPP_VULKAN_Q4` | `TBD (Q4_K_M .gguf)` | TBD | TBD | TBD | TBD | TBD | TBD | TBD |

---

## 3. Pass / Fail Acceptance Thresholds

Defined in `LlmSpikeRunner.kt` (`SpikeAcceptanceThresholds`):

- **Cold model load:** `≤ 8,000 ms`
- **Time to first token (TTFT):** `≤ 3,500 ms`
- **Decode speed:** `≥ 8.0 tok/s`
- **Peak memory (PSS):** `≤ 5,500 MB` (via `adb shell dumpsys meminfo com.jarvis.assistant.spike`)
- **Strict JSON tool-output validity:** `≥ 80%` (≥ 4/5 on `json-01`..`json-05`)
- **Thermal state:** Must not sustain `THERMAL_STATUS_SEVERE` or higher during a 10-minute session (`PowerManager.getCurrentThermalStatus()`).

---

## 4. Device Execution Procedure (Android Studio + ADB)

1. Create a temporary standalone Android spike app (or instrumentation module) importing `LlmSpikeRunner.kt` and `prompts_fa_en.json` — keep `:app` untouched.
2. Push test model weights to `/data/local/tmp/jarvis-spike/` via `adb push` (do NOT bundle multi-GB weights in the APK).
3. Put the device in **Airplane Mode** so no network calls interfere.
4. Capture baseline and peak memory:
   ```bash
   adb shell dumpsys meminfo com.jarvis.assistant.spike
   ```
5. Record thermal transitions during 10 continuous prompts:
   ```bash
   adb shell dumpsys thermalservice
   ```
6. Replace every `TBD` cell above with the measured median across 3 runs, noting exact model SHA-256 and runtime commit/tag.

---

## 5. License Verification Checklist (Before Promoting to `:app`)

Separate **runtime code license** from **model weight license**:

- [ ] **Runtime:** Confirm Apache-2.0 / MIT compatibility (`LiteRT-LM` / `llama.cpp`) and retain required `NOTICE` files.
- [ ] **Model weights:** Verify redistribution rights, commercial/personal use terms, and Persian capability for the exact chosen checkpoint before adding any download manifest entry to `:app`.
- [ ] **SHA-256 Integrity:** Verify downloaded model files match pinned SHA-256 hashes before loading into memory.

---

## 6. Architectural Fallback Guarantee

Until a candidate runtime passes **all** thresholds on a physical Nothing Phone (2a) Plus, Jarvis Android must stay honestly on `LOCAL_RULE_ENGINE` in Offline mode (with optional user-consented cloud routing in Auto/Online modes).
