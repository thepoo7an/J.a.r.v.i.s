## Summary
<!-- Briefly explain what this PR changes and why -->

## Checklist
- [ ] No secrets, API keys, `.jks`/`.keystore`, `keystore.properties`, or model weights are committed
- [ ] `OFFLINE` mode isolation remains strictly enforced
- [ ] `L3`/`L4` approval gates and `BiometricGate` are preserved
- [ ] EN/FA `strings.xml` key parity maintained (if UI strings changed)

## Verification
- [ ] `npm run lint` (web preview)
- [ ] `./gradlew :core-domain:test` (Android pure Kotlin unit tests)
- [ ] Tested on physical device / emulator (specify model below if applicable)
