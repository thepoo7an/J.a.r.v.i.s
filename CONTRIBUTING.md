# Contributing to Icy

Thank you for helping build an offline-first, privacy-respecting Android AI assistant!

## Ways to Contribute
- **Device Benchmarks (`good first issue`):** Test `.task` / `.litertlm` models on your Android device and open an issue with RAM, model name, and tokens/sec.
- **RTL & Localization:** Help refine Persian (`values-fa/strings.xml`) and English (`values/strings.xml`) strings — keep **100% key parity**.
- **Pure Kotlin Logic (`:core-domain`):** Add engines, edge-case fixes, and JUnit `@Test` cases with zero Android framework dependencies.
- **Offline Voice / STT:** Help evaluate `sherpa-onnx` or Whisper tiny models inside `JarvisAndroid/spikes/voice-eval/`.

## Pull Request Checklist
1. Keep changes focused and well-scoped.
2. **Never commit secrets:** No API keys, `.env`, `.jks`, `.keystore`, `keystore.properties`, `local.properties`, or model weight binaries (`.task`, `.litertlm`, `.bin`, `.gguf`).
3. Maintain strict `OFFLINE` isolation — never bypass `OFFLINE` mode to send network requests.
4. Keep `L3` / `L4` approval gates and `BiometricGate` intact.
5. Be honest about verification: state what you ran locally (`./gradlew :core-domain:test`, `npm run lint`, device model) vs. what relies on GitHub Actions CI.

## Running Checks
```bash
# Preview server check
npm run lint

# Android pure Kotlin domain tests (JDK 17)
cd JarvisAndroid && ./gradlew :core-domain:test
```
