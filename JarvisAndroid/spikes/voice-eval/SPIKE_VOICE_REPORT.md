# SPIKE_VOICE_REPORT — Isolated Offline Voice Evaluation

> **Status:** `PENDING PHYSICAL DEVICE RUN`  
> **Isolation:** `JarvisAndroid/spikes/voice-eval/` is **NOT** linked to `:app`. Zero unverified native voice binaries (`sherpa-onnx`, `openWakeWord`, `Piper`) are bundled into the APK yet.  
> **Honesty Note:** All metrics remain `TBD` until measured on a physical **Nothing Phone (2a) Plus**.

---

## 1. Candidate Matrix (All Pending Physical Run)

| Candidate | Stage | Cold Load (ms) | Latency / First Audio (ms) | RTF | Peak PSS (MB) | Battery (%/hr) | False Wake / hr | Verdict |
|---|---|---:|---:|---:|---:|---:|---:|---|
| `OPEN_WAKE_WORD_ONNX` | Wake Word | TBD | TBD | TBD | TBD | TBD | TBD | TBD |
| `SHERPA_ONNX_KWS` | Wake Word | TBD | TBD | TBD | TBD | TBD | TBD | TBD |
| `SHERPA_ONNX_STT_FA` | Persian STT | TBD | TBD | TBD | TBD | TBD | n/a | TBD |
| `ANDROID_SPEECH_RECOGNIZER_OFFLINE` | Persian STT | TBD | TBD | TBD | TBD | TBD | n/a | TBD |
| `PIPER_TTS_FA` | Persian TTS | TBD | TBD | TBD | TBD | TBD | n/a | TBD |
| `ANDROID_SYSTEM_TTS_FA` | Persian TTS | TBD | TBD | TBD | TBD | TBD | n/a | TBD |

---

## 2. Acceptance Thresholds (`VoiceSpikeThresholds`)

- **Wake Word CPU (idle listening):** `≤ 5%`
- **False wakes:** `≤ 0.5 / hour`
- **Battery drain (continuous wake word):** `≤ 4% / hour`
- **Persian STT Real-Time Factor (RTF):** `≤ 0.65`
- **Persian TTS time-to-first-audio:** `≤ 900 ms`
- **Combined voice runtime PSS:** `≤ 650 MB`

---

## 3. Device Test Commands (Airplane Mode)

```bash
# Memory footprint
adb shell dumpsys meminfo com.jarvis.assistant.voicespike

# Battery drain over 60 minutes idle wake-word listening
adb shell dumpsys batterystats --reset
# (wait 60 min with screen off)
adb shell dumpsys batterystats com.jarvis.assistant.voicespike

# Thermal state check
adb shell dumpsys thermalservice
```

---

## 4. License Checklist (Separate Code vs Model Weights)

- [ ] Confirm Apache-2.0 / MIT terms for `sherpa-onnx`, `openWakeWord`, and `Piper` runtime code.
- [ ] Confirm exact license & redistribution terms for every Persian `.onnx` STT/TTS voice weight before adding downloads.
- [ ] Keep `WakeWordProvider.isLocal == true` mandatory (never stream background microphone audio to cloud).
