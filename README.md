# Jarvis — Native Android Personal AI Assistant (`com.jarvis.assistant`)

این مخزن **فقط نسخه Native Android** دستیار هوشمند شخصی **Jarvis** است (نسخه نمونه اولیه وب طبق درخواست کاربر به‌طور کامل حذف شده است).

> **وضعیت صادقانه بیلد و آزمون:**  
> این محیط توسعه فاقد **JDK 17 / Gradle / Android SDK** و دستگاه فیزیکی **Nothing Phone (2a) Plus** است؛ بنابراین کامپایل Gradle، تست‌های JUnit و بنچمارک‌های سخت‌افزاری باید در **Android Studio** و روی گوشی واقعی اجرا شوند.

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
6. **ورودی صوتی Push-to-Talk + صدای خروجی (`VoiceInputController` + `AndroidTtsProvider`):**
   - ورودی صوتی **واقعی** با `SpeechRecognizer` سیستم (fa-IR / en-US) داخل صفحه گفتگو: transcription جزئی زنده، متن نهایی در فیلد می‌نشیند و **هرگز خودکار ارسال/اجرا نمی‌شود** — همیشه تأیید کاربر لازم است (ایمنی فرمان‌های شنیده‌شدهٔ اشتباه).
   - دسترسی میکروفون با درخواست runtime در اولین لمس؛ رد آن و نبود سرویس گفتار با پیام صادقانه EN/FA گزارش می‌شود. هیچ شنود backgroundی وجود ندارد؛ میکروفون فقط با لمس کاربر باز می‌شود.
   - تشخیص گفتار سیستم ممکن است به شبکه نیاز داشته باشد (یا پکیج آفلاین دستگاه نصب باشد) — این مسیر «آفلاین تضمین‌شده» نیست. مسیر کاملاً آفلاین (sherpa-onnx / openWakeWord / Piper) همچنان فقط اسپایک `spikes/voice-eval/` است و عمداً چیزی در APK سنجاق نشده است.
   - خروجی: TTS محلی با تلاش برای انتخاب صدای غیرشبکه‌ای و قطع فوری (barge-in). کیفیت فارسی وابسته به پک صدای OEM/Google است. تست صوتی روی دستگاه فیزیکی هنوز انجام نشده است.
7. **مسیر ابری BYOM واقعی (`CloudProviders` + `CloudChatCoordinator`):**
   - کلاینت واقعی HTTP برای **Gemini** (Generative Language REST API) و هر endpoint **سازگار با OpenAI** (OpenAI / Groq / OpenRouter / NVIDIA NIM / Mistral) با `java.net.HttpURLConnection`.
   - کلید API فقط در **Android Keystore (AES-256-GCM)** نگهداری می‌شود؛ در DataStore فقط ciphertext ذخیره می‌شود (هرگز متن‌ساده، هرگز در Room، هرگز در log).
   - روتر `ProviderFailoverRouter` با `healthById` صادقانه سیم‌کشی شده: `local_llm` و سرور LAN همچنان «نصب‌نشده» گزارش می‌شوند؛ فقط مسیر cloud با کلید معتبر انتخاب می‌شود، ترجیح با ارائه‌دهنده‌ی انتخابی کاربر؛ در شکست (401/429/…) به‌صورت خودکار به ارائه‌دهنده‌ی دوم و در نهایت به قواعد محلی fallback می‌شود.
   - تشخیص اینترنت واقعی با `ConnectivityManager` و `NET_CAPABILITY_VALIDATED` (دیگر `internetConnected = false` سخت‌کد نیست).
   - **LLM هرگز ابزار اجرا نمی‌کند** — فقط متن پاسخ دستیار را می‌سازد؛ اجرا و تأیید L3/L4 کاملاً در گیت محلی باقی می‌ماند. حافظه‌ی فرستاده‌شده به ابر فقط snippetهای consented و حداکثر ۳ مورد + ۲۰۰ کاراکتر با redact خودکار الگوهای کلید API است.
   - در حالت `OFFLINE` هیچ مسیری به ابر نمی‌رود — حتی با کلید معتبر. رضایت حساس (`cloudConsentForSensitive`) در همین دیالوگ با سوییچ صریح و برچسب EN/FA کنترل می‌شود؛ پیش‌فرض خاموش است و متن حساس بدون آن هرگز به ابر نمی‌رود.
   - **تحقیق با grounding واقعی (`cloud_research`):** وقتی پرسش تحقیقاتی باشد («پیدا کن…»، «آخرین…»، «search …»، «latest …»)، پاسخ با ابزار `google_search` جمینی (`generateContent`) و **با منبع واقعی** (`groundingMetadata.groundingChunks` → حداکثر ۶ لینک dedupe‌شده با http/https) برگردانده و در حباب با عنوان `SOURCES //` نمایش داده می‌شود. مسیر ترجیحی research همیشه جمینی است (تنها ارائه‌دهندهٔ دارای retrieval زنده). اگر فقط endpoint سازگار با OpenAI تنظیم شده باشد، پاسخ داده می‌شود ولی صریحاً **UNGROUNDED** برچسب می‌خورد (توضیح بدون منبعِ مدل) و یادداشت ایستای EN/FA زیر پاسخ می‌نشیند — هرگز منبع جعلی نمایش داده نمی‌شود. اگر هیچ کلیدی نباشد، research هرگز جواب ساختگی نمی‌دهد: fallback به قواعد محلی + یادداشت «مسیر ابری در دسترس نبود».
   - مدل‌های `local_llm`/`lan_openai_compat` هنوز نصب/پیاده‌سازی نشده‌اند (عمداً «unavailable» گزارش می‌شوند). `cloud_research` فقط با کلید جمینی معتبر «available» گزارش می‌شود. تست اتصال و تست research روی دستگاه فیزیکی انجام نشده است.

8. **لایهٔ تجربه و دسترسی سریع (Share-to-Jarvis + Morning Brief + روتین شبانه + ویجت/تایل + waveform زنده):**
   - **Share-to-Jarvis:** هر متنی را از هر اپ Share کنید → «به اشتراک گذاشته شد با جارویس» با ۴ مسیر: خلاصه/تحلیل (از طریق پایپ‌لاین گفتگو)، ذخیرهٔ مستقیم در حافظهٔ محلی (بدون نیاز به شبکه)، یادآور ۲ ساعت دیگر (AlarmManager واقعی)، و پیش‌نویس انتشار در ماژول Publish. هیچ‌کدام بی‌اجازهٔ کاربر اجرا نمی‌شوند.
   - **Morning Brief فارسی/انگلیسی:** یک دکمه در داشبورد → خلاصهٔ روز (تاریخ، یادآوری‌های امروز، انتشارهای زمان‌بندی‌شده امروز) با TTS خوانده می‌شود؛ فقط اگر آنلاین باشید یک تیتر خبری **grounded** (با `google_search` جمینی) اضافه می‌شود؛ آفلاین = بدون تیتر، بدون خطا. هرگز در بک‌گراند خودبه‌خود پخش نمی‌شود.
   - **روتین شبانه (۲۳:۰۰):** سوییچ در داشبورد؛ `AlarmManager` فقط یک **اطلاعیهٔ** «بخوان» می‌فرستد — صدا بدون لمس کاربر هرگز پخش نمی‌شود. بعد از reboot/تغییر timezone با `BOOT_COMPLETED`/`TIMEZONE_CHANGED` دوباره arm می‌شود.
   - **ویجت صفحهٔ اصلی + Quick Settings tile «صدای جارویس»:** یک لمس → مستقیم وارد حالت شنیدن PTT (با همان permission flow درون‌اپی؛ هیچ صدایی قبل از اجازهٔ میکروفون ضبط نمی‌شود).
   - **waveform زنده:** حین شنیدن، آمپلیتود واقعی میکروفون (`onRmsChanged`) به‌صورت زنده به‌شکل ۵۶ ستون cyan رندر می‌شود + انیمیشن تنفس حتی وقتی سرویس RMS ندهد.
   - **"J.A.R.V.I.S. — SYSTEM ONLINE"** boot overlay روی استارت سرد با fade نرم.
   - تست روی دستگاه فیزیکی انجام نشده است (سناریوهای `BRF-01`, `ROU-01`, `SHR-01`, `WID-01` در `DEVICE_VALIDATION_PLAN.md`).

9. **لایهٔ ۲ — آگاهی روزانه، حافظهٔ پرسش‌پذیر و OCR محلی:**
   - **«امروز چه خبر؟» (`DAILY PULSE`):** یک کارت آفلاینِ کامل در داشبورد: باتری/رم آزاد/وضعیت حرارتی (`PowerManager`)، شمار و نخستین یادآورِ امروز، تعداد انتشارهای زمان‌بندی‌شدهٔ امروز، و **ساعت غروب آفتاب** — محاسبه‌شده با الگوریتم NOAA خورشیدی (بدون شبکه) برای مختصات شهرِ انتخابی شما (پیش‌فرض تهران؛ با دکمهٔ Location در همان کارت قابل تغییر و ذخیره در DataStore). خروجی با TTS فارسی/انگلیسی خوانده می‌شود؛ در حالت قطبی (بدون طلوع/غروب) صادقانه «قابل محاسبه نیست» نشان داده می‌شود.
   - **Ask your memory («از حافظه‌ات بپرس»):** در صفحهٔ Vault یک فیلد پرسش: پاسخ **استخراج‌محور** فقط از حافظهٔ محلیِ شما ساخته می‌شود (FTS4 + BM25 + رتبه‌بندی معناییِ محلی مبتنی بر n-gram کاراکتری، همان `searchConsented`)، با ذکر مبحث/تاریخِ هر آیتم و منبع «جستجوی محلی — هیچ داده‌ای از دستگاه خارج نشد». بدون LLM در این مسیر → هیچ چیزی اختراع نمی‌شود؛ اگر مرتبط پیدا نشد، صادقانه همین را می‌گوید.
   - **تاریخ و ساعت جلالی واقعی (`JalaliCalendar`):** در Morning Brief، تقویم (Timeline یادآورها/انتشارها) و کارت DAILY PULSE — با نام روز فارسی و ارقام فارسی، مستقل از locale دستگاه؛ تایم‌استمپ‌ها «۱۴۰۵/۱۰/۰۵ ۱۴:۳۰». واحد-تست‌شده (`JalaliCalendarTest`).
   - **تقویم گوشی (opt-in با `READ_CALENDAR`):** فقط رویدادهای **زمان‌دارِ امروز**، فقط خواندنی؛ با دکمهٔ «فعال‌سازی خواندن تقویم» (runtime permission) روشن می‌شود؛ تداخل‌های زمانی با `CalendarOverlapDetector` (pure Kotlin + unit test) مشخص می‌شود (هشدار کهربایی «تداخل: «A» و «B» (N دقیقه)»). رویدادهای all-day عمداً حذف می‌شوند (هشدار کاذب نسازند). هیچ‌چیز از دستگاه خارج نمی‌شود.
   - **اشتراک تصویر → OCR کاملاً روی دستگاه (`tess-two`، مدل‌های سبک `tessdata_fast` برای `eng` + `fas`):** تصویر را به جارویس بفرستید → متن استخراج می‌شود (بدون شبکه) → همان شیت ۴ اکشن (خلاصه/حافظه/یادآور/پیش‌نویس انتشار) باز می‌شود. متنی پیدا نشود → پیام صادقانه. پیش‌فرض digest فهرست شده و downscale تا ۱۶۰۰px.
   - **محدودیت صادقانهٔ OCR:** کیفیت `fas` خوب است ولی متن‌های دست‌نویس/کم‌کیفیت ضعیف‌اند؛ `eng+fas` هر دو پشتیبانی می‌شوند اما RTL mixing ممکن است نامرتب رندر شود. مدل‌ها فقط موقع اولین اجرا در `filesDir` کپی می‌شوند.
   - تست روی دستگاه فیزیکی انجام نشده است (سناریوهای `ASK-01`, `JAL-01`, `DLY-01`, `CAL-01`, `OCR-01` در `DEVICE_VALIDATION_PLAN.md`).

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
