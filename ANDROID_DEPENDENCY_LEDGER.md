# Android Dependency Evaluation Ledger — Jarvis (Personal AI Assistant)

**Application ID / Namespace:** `com.jarvis.assistant`  
**Governance Rule (per Architecture Independence Directive §3):**  
No dependency may be added to the native Android project until it passes all 7 gates:
1. Official source verified  
2. License verified (compatible with independent proprietary or commercial distribution)  
3. Android / target ABI (`arm64-v8a`) compatibility verified  
4. Maintenance status checked  
5. Offline capability verified  
6. Specific purpose documented  
7. Necessity confirmed (no adding a library solely because another Jarvis repo uses it)

**Status Key:** `Candidate` = scheduled for evaluation · `Spike Required` = requires physical Nothing Phone (2a) Plus test before adoption · `Deferred` = later phase · `Prohibited` = must never be added.

---

## 1. Core Android & Architecture Dependencies (Phase 0–1 Candidates)

| Library / Artifact | Official Source | License | Offline? | Purpose | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Kotlin & `kotlinx-coroutines` | `JetBrains/kotlin`, `Kotlin/kotlinx.coroutines` | Apache-2.0 | Yes | Language runtime, structured concurrency, `Flow` | Candidate |
| `androidx.core:core-ktx` | AndroidX / Google Maven | Apache-2.0 | Yes | Core Android compatibility extensions | Candidate |
| `androidx.lifecycle` (`viewmodel-compose`, `runtime-compose`) | AndroidX / Google Maven | Apache-2.0 | Yes | MVVM state holders, lifecycle-safe `Flow` collection | Candidate |
| Jetpack Compose BOM + `material3` | AndroidX / Google Maven | Apache-2.0 | Yes | Native declarative UI, RTL/LTR layout support | Candidate |
| `androidx.navigation:navigation-compose` | AndroidX / Google Maven | Apache-2.0 | Yes | Single-activity multi-module navigation | Candidate |
| `androidx.room` (`runtime`, `ktx`, `compiler` via KSP) | AndroidX / Google Maven | Apache-2.0 | Yes | Local relational SQLite database (17 entities + migrations) | Candidate |
| `androidx.datastore` (`preferences` or `proto`) | AndroidX / Google Maven | Apache-2.0 | Yes | Lightweight settings & router preferences | Candidate |
| `com.google.dagger:hilt-android` (+ KSP) | `google/dagger` | Apache-2.0 | Yes | Compile-time DI binding swappable AI/Voice/Repo interfaces | Candidate |
| `androidx.work:work-runtime-ktx` | AndroidX / Google Maven | Apache-2.0 | Yes | Deferrable background work, boot reschedule, model downloads | Candidate |
| `kotlinx-serialization-json` | `Kotlin/kotlinx.serialization` | Apache-2.0 | Yes | Structured JSON parsing for tool args, tags, and schemas (zero reflection) | Candidate |
| Google Tink / Android Keystore APIs | `tink-crypto/tink-java` / Android SDK | Apache-2.0 | Yes | Encrypted storage of user API keys & sensitive metadata (verify current `security-crypto` deprecation status before adoption) | Candidate |

> **Note:** Check `androidx.security:security-crypto` maintenance status before Phase 0 — prefer direct Android Keystore + actively maintained Tink AEAD if `security-crypto` remains deprecated.

---

## 2. Optional Networking (Phase 4 — Cloud Adapters Only)

| Library / Artifact | Official Source | License | Offline? | Purpose | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `com.squareup.okhttp3:okhttp` | `square/okhttp` | Apache-2.0 | N/A (Cloud only) | Lightweight HTTP/SSE client for swappable `LanguageModelProvider` adapters | Deferred (Phase 4) |

*Do not pull in heavy vendor SDKs if a minimal adapter over OkHttp satisfies `LanguageModelProvider` cleanly with smaller APK size and fewer transitive dependencies.*

---

## 3. Local AI & Voice Runtimes (Phase 3 — Spike Required)

**Do NOT commit any of these into the main app module until isolated spike benchmarks pass on the Nothing Phone (2a) Plus.**

| Candidate Runtime | Official Source | License | Offline? | Evaluation Focus | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `LiteRT-LM` / LiteRT | `google-ai-edge/LiteRT` | Apache-2.0 | Yes | On-device quantized LLM inference; check Dimensity 7350 Pro CPU/GPU backend (do **not** assume NPU works) | Spike Required |
| `llama.cpp` (NDK / JNI) | `ggml-org/llama.cpp` | MIT | Yes | GGUF `Q4_K_M` CPU/Vulkan inference, broad multilingual model ecosystem (Persian evaluation) | Spike Required |
| `MLC LLM` | `mlc-ai/mlc-llm` | Apache-2.0 | Yes | GPU-accelerated inference; verify Vulkan driver stability on MediaTek Mali GPU | Spike Required |
| `sherpa-onnx` | `k2-fsa/sherpa-onnx` | Apache-2.0 | Yes | Unified local VAD, Wake Word (`Hey Jarvis`), streaming STT, and offline TTS — verify actual Persian model quality & license separately! | Spike Required |
| `ONNX Runtime Mobile` | `microsoft/onnxruntime` | MIT | Yes | Lightweight local embedding model execution for 4-layer semantic memory | Spike Required |

### Separate Model-Weight License Gate
Runtime license ≠ model weights license! Before bundling or downloading **any** model file (LLM, STT, TTS, Wake Word, Embedding):
- Record exact model name, upstream organization, version, and SHA-256 hash.
- Verify commercial/redistribution license of the **weights** (e.g., Apache-2.0, MIT, CC-BY vs. restricted research-only licenses).
- Verify Persian quality on real bilingual test prompts/audio (do not rely on leaderboard claims).

---

## 4. Testing & Quality Dependencies

| Library / Artifact | Official Source | License | Purpose | Status |
| :--- | :--- | :--- | :--- | :--- |
| `junit` (4/5) + `kotlinx-coroutines-test` | JUnit / JetBrains | EPL-2.0 / Apache-2.0 | Pure Kotlin domain & orchestrator unit tests | Candidate |
| `app.cash.turbine:turbine` | `cashapp/turbine` | Apache-2.0 | Testing `Flow` emissions (streaming LLM, STT events, Room observers) | Candidate |
| `androidx.room:room-testing` | AndroidX / Google Maven | Apache-2.0 | `MigrationTestHelper` validation across DB versions | Candidate |
| `androidx.compose.ui:ui-test-junit4` | AndroidX / Google Maven | Apache-2.0 | UI & accessibility verification for Compose screens | Candidate |

---

## 5. Explicitly Prohibited Sources

| Source | Status | Reason |
| :--- | :--- | :--- |
| `https://github.com/judejulius/jarvis` (code, assets, prompts, backend, transitive forks) | **Prohibited** | Architecture Independence Directive §1 |
| `https://github.com/AnaaySampat/jarvis` (code, assets, prompts, backend, transitive forks) | **Prohibited** | Architecture Independence Directive §1 |
| Unverified GitHub fork mirrors / bundled unknown `.onnx`/`.gguf` weights | **Prohibited** | Supply-chain & license integrity |
| Broad `QUERY_ALL_PACKAGES` workarounds for app launching without review | **Avoid** | Play policy & least-privilege principle |
