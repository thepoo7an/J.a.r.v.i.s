# Jarvis — Native Android Personal AI Assistant (`com.jarvis.assistant`)

این مخزن نسخه **Native Android** دستیار هوشمند شخصی **Jarvis** است (`JarvisAndroid/`). فایل‌های `server.mjs`، `public/` و `package.json` در ریشه فقط برای سرور سبک **Preview** (وضعیت فایل‌های Kotlin و پیش‌نمایش) نگه داشته شده‌اند.

> **وضعیت صادقانه بیلد و آزمون:**  
> در این محیط `JDK 21`، `Gradle 8.8` و `Android SDK 35` وجود دارد، اما به دلیل محدودیت نرخ (HTTP 429) در دسترسی به Maven Central، اجرای کامل دانلود پلاگین‌های Gradle (`ksp` و ...) و ساخت APK در اینجا ممکن نشد. workflow خودکار **GitHub Actions** در `.github/workflows/android-ci.yml` برای اجرای `:core-domain:test` و `:app:assembleDebug` اضافه شده است. بنچمارک‌های سخت‌افزاری همچنان باید روی گوشی واقعی **Nothing Phone (2a) Plus** اجرا شوند.

## ویژگی‌های کلیدی پیاده‌سازی‌شده در `JarvisAndroid/`

تمامی ۶ قابلیت الهام‌گرفته از اکوسیستم JARVIS به‌صورت **۱۰۰٪ مستقل** (بدون کپی یا وابستگی به `judejulius/jarvis` و `AnaaySampat/jarvis`) پیاده‌سازی شده‌اند:

1. **حافظه محلی سبک با Room `@Fts4` + BM25 (`MemorySearchEngine` + `MemoryVaultScreen`):**
   - ارتقای دیتابیس به **v2** با `MIGRATION_1_2` (بدون destructive migration).
   - جستجوی تمام‌متن محلی با رتبه‌بندی BM25 و اعمال سخت‌گیرانه `consentGranted == true` بدون نیاز به دیتابیس وکتور سنگین.
   - *(توضیح فنی: `@Fts4` نسبت به `FTS5` روی تمام نسخه‌های Android API 26+ به‌صورت پیش‌فرض و قابل‌اتکا پشتیبانی می‌شود.)*
2. **پایپ‌لاین برنامه‌ریزی چندمرحله‌ای (`TaskPlanner` + `ConversationsScreen`):**
   - تجزیه فرمان‌های ترکیبی فارسی و انگلیسی به مراحل وابسته به هم با ریسک مستقل (`L0`–`L4`).
   - توقف اجباری در گیت تأیید برای تمام مراحل `L3` و `L4` (بدون امکان دور زدن).
3. **رضایت زمان‌دار و کلید توقف اضطراری (`ConsentPolicyEngine` + `ConsentLeaseManager`):**
   - دسترسی‌های حساس (`AccessibilityService`، `NotificationListenerService`، `MediaProjection`) پیش‌فرض خاموش هستند.
   - اعطای مجوز موقت `15m` یا `60m` با شمارش معکوس زنده + **Emergency Kill Switch** که فوری تمام مجوزها را لغو می‌کند.
4. **پنل زنده فعالیت ایجنت و طراحی یکدست OLED Cyan HUD (`HudComponents` + `CapabilitiesScreen`):**
   - تمام ۶ صفحه (`Assistant`, `Conversations`, `Capabilities`, `Publish`, `Calendar`, `Memory`) بدون هیچ Placeholder و با تم یکدست `#040812` + `#00E5FF`.
5. **روتر Failover + تله‌متری واقعی سخت‌افزار (`ProviderFailoverRouter` + `DeviceTelemetryMonitor`):**
   - انتخاب زنجیره جایگزین بر اساس حالت پردازش (`OFFLINE` / `AUTO` / `ONLINE`)، RAM آزاد واقعی، وضعیت حرارت (`PowerManager`) و Rate Limit.
   - ایزوله‌سازی کامل حالت `OFFLINE` از هر مسیر ابری.
6. **صدای اندروید + اسپایک ایزوله صدای آفلاین (`AndroidTtsProvider` + `spikes/voice-eval/`):**
   - پخش محلی-محور با قطع فوری صدا (barge-in) + اسپایک جدا از Gradle برای ارزیابی `openWakeWord`، `sherpa-onnx` و `Piper` روی گوشی واقعی.

## ساختار مخزن

```text
JarvisAndroid/
├── app/                # Compose UI (6 صفحه واقعی OLED HUD)، Hilt، DataStore، Keystore، AlarmManager، Telemetry
├── core-model/         # مدل‌ها، Enumها و قراردادهای خالص Kotlin
├── core-domain/        # Orchestrator، PublishUseCases، MemorySearchEngine، TaskPlanner، ConsentPolicyEngine، ProviderFailoverRouter + تست‌های JUnit
├── core-database/      # Room v2 (17 جدول + memory_items_fts + MIGRATION_1_2)
└── spikes/
    ├── llm-eval/       # اسپایک ایزوله LLM روی دستگاه (SPIKE_LLM_REPORT.md)
    └── voice-eval/     # اسپایک ایزوله Wake Word / STT / TTS (SPIKE_VOICE_REPORT.md)
```

## اجرای پروژه در Android Studio

1. پوشه `JarvisAndroid/` را در Android Studio باز کنید (JDK 17 + Android SDK 35).
2. Gradle Sync را اجرا کنید و سپس تست‌های خالص Kotlin را بزنید:
   ```bash
   ./gradlew :core-domain:test
   ```
3. اپ را روی **Nothing Phone (2a) Plus** نصب و سناریوهای `DEVICE_VALIDATION_PLAN.md` و اسپایک‌های `spikes/llm-eval/` و `spikes/voice-eval/` را اجرا کنید.
4. *(توصیه هنگام اولین Sync)*: با `MigrationTestHelper` صحت `MIGRATION_1_2` جدول `@Fts4` را روی دیتابیس واقعی تأیید کنید.
