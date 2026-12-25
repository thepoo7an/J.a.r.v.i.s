export interface ArchitectureLayer {
  id: string;
  order: number;
  titleEn: string;
  titleFa: string;
  modules: string[];
  responsibilityFa: string;
  responsibilityEn: string;
  keyRuleFa: string;
  keyRuleEn: string;
}

export const ARCHITECTURE_LAYERS: ArchitectureLayer[] = [
  {
    id: 'presentation',
    order: 1,
    titleEn: 'Presentation',
    titleFa: 'لایه نمایش (Presentation)',
    modules: ['Dashboard', 'Chat', 'Voice', 'Calendar', 'Floating Assistant', 'Settings', 'App Control'],
    responsibilityFa: 'ارائه رابط کاربری دوزبانه (فارسی/انگلیسی) و مدیریت وضعیت صفحه بدون منطق تجاری مستقیم.',
    responsibilityEn: 'Delivers bilingual RTL/LTR screens and view states with no direct business or DB logic.',
    keyRuleFa: 'فقط به Domain و Core وابسته است؛ دسترسی مستقیم به دیتابیس ممنوع.',
    keyRuleEn: 'Depends only on Domain and Core; never mutates another module database directly.',
  },
  {
    id: 'orchestrator',
    order: 2,
    titleEn: 'Assistant Orchestrator',
    titleFa: 'هماهنگ‌کننده دستیار (Orchestrator)',
    modules: ['Conversation Manager', 'Intent Recognition', 'Context Manager', 'Model Router', 'Tool Registry', 'Permission & Confirmation Gate'],
    responsibilityFa: 'مغز مرکزی سیستم؛ تشخیص زبان و Intent، بازیابی حافظه محدود، انتخاب موتور محلی یا ابری و عبور از دروازه تأیید.',
    responsibilityEn: 'Central coordinator handling intent parsing, scoped memory retrieval, hybrid routing, and confirmation gates.',
    keyRuleFa: 'مدل زبانی فقط پیشنهاد ساختاریافته می‌سازد و حق تغییر مستقیم دیتابیس ندارد.',
    keyRuleEn: 'LLMs produce structured proposals only and never write directly to persistent storage.',
  },
  {
    id: 'local_ai',
    order: 3,
    titleEn: 'Local AI Engine',
    titleFa: 'موتور هوش مصنوعی محلی (Local AI)',
    modules: ['Local LLM', 'Local STT', 'Local TTS', 'Wake Word', 'Local Embeddings'],
    responsibilityFa: 'اجرای تمام عملکردهای ضروری بدون اینترنت و حفظ کامل حریم خصوصی روی سخت‌افزار گوشی.',
    responsibilityEn: 'Powers offline dialogue, speech, wake word, and vector embeddings entirely on-device.',
    keyRuleFa: 'در نبود مدل محلی، بازگشت ایمن به موتور Rule-based بدون ارسال پنهانی داده به ابر.',
    keyRuleEn: 'Falls back to deterministic rule engine if unavailable; never silently sends data to cloud.',
  },
  {
    id: 'cloud_ai',
    order: 4,
    titleEn: 'Cloud AI Engine',
    titleFa: 'موتور هوش مصنوعی ابری (Cloud AI)',
    modules: ['Cloud LLM', 'Online Research', 'Cloud Tools', 'Remote Services'],
    responsibilityFa: 'تحقیق اینترنتی و پردازش‌های سنگین تنها در صورت اتصال آنلاین و رضایت شفاف کاربر.',
    responsibilityEn: 'Handles online research and complex tasks behind explicit consent and provider abstraction.',
    keyRuleFa: 'جداسازی کامل از منطق محصول از طریق LanguageModelProvider Interface.',
    keyRuleEn: 'Swappable behind LanguageModelProvider without rewriting Publish or Reminder engines.',
  },
  {
    id: 'action',
    order: 5,
    titleEn: 'Action Engine',
    titleFa: 'موتور اجرا (Action Engine)',
    modules: ['Publish Tools', 'Reminder Tools', 'Memory Tools', 'Android Device Tools', 'App Interaction', 'System Integration'],
    responsibilityFa: 'اجرای کنترل‌شده ابزارها بر اساس قرارداد DeviceAction با سطوح ریسک L0 تا L4 و بررسی نتیجه اجرا.',
    responsibilityEn: 'Executes tools under the DeviceAction contract (validate, execute, riskLevel) with post-check verification.',
    keyRuleFa: 'صدور دستور به‌تنهایی به‌معنی موفقیت نیست؛ نتیجه اجرا همیشه راستی‌آزمایی می‌شود.',
    keyRuleEn: 'Dispatching an action is not success; outcomes are always verified and logged.',
  },
  {
    id: 'domain',
    order: 6,
    titleEn: 'Domain Services',
    titleFa: 'سرویس‌های دامنه (Domain Services)',
    modules: ['Content Management', 'Scheduling', 'Reminder Engine', 'Calendar', 'Memory Management', 'Task Management', 'Device Automation', 'Activity History'],
    responsibilityFa: 'منطق خالص کسب‌وکار مستقل از Android UI و مستقل از ارائه‌دهنده هوش مصنوعی.',
    responsibilityEn: 'Pure business rules completely decoupled from Android UI frameworks and AI providers.',
    keyRuleFa: 'حذف محتوا به‌صورت Soft Delete انجام می‌شود تا PublishHistory از بین نرود.',
    keyRuleEn: 'Content deletion uses Soft Archive so historical publish records stay intact.',
  },
  {
    id: 'data',
    order: 7,
    titleEn: 'Data Layer',
    titleFa: 'لایه داده و امنیت (Data Layer)',
    modules: ['Room Database (17 tables)', 'Local Files', 'Vector Index', 'Encrypted Secrets (Keystore)', 'DataStore Preferences'],
    responsibilityFa: 'نگهداری امن و نسخه‌بندی‌شده اطلاعات روی دستگاه با رمزنگاری کلیدها و سیاست محلی پیش‌فرض.',
    responsibilityEn: 'Versioned Room migrations, Keystore-backed secrets, local files, and vector index.',
    keyRuleFa: 'ذخیره API Key در متن ساده و ثبت اطلاعات حساس در لاگ‌ها ممنوع است.',
    keyRuleEn: 'Plaintext API keys and sensitive payloads in logs or crash reports are prohibited.',
  },
];

export const PROJECT_MODULES = [
  { group: 'app/', items: ['MainActivity', 'Application', 'Navigation', 'AppInitializer'] },
  { group: 'core/', items: ['common', 'database', 'datastore', 'security', 'network', 'localization', 'design', 'permissions'] },
  { group: 'feature/', items: ['dashboard', 'publish', 'calendar', 'reminders', 'assistant', 'chat', 'voice', 'memory', 'devicecontrol', 'automation', 'statistics', 'settings'] },
  { group: 'domain/', items: ['content', 'scheduling', 'reminder', 'conversation', 'memory', 'device', 'automation'] },
  { group: 'ai/', items: ['api', 'orchestrator', 'router', 'local', 'cloud', 'prompts', 'tools', 'context', 'evaluation'] },
  { group: 'voice/', items: ['wakeword', 'stt', 'tts', 'audio', 'conversation'] },
  { group: 'platform/', items: ['accessibility', 'notifications', 'foreground', 'boot', 'shortcuts', 'systemactions'] },
  { group: 'data/', items: ['repository', 'local', 'remote', 'migrations'] },
];

export const ROOM_TABLES = [
  { name: 'contents', domain: 'Publish', descFa: 'عنوان، توضیحات، نوع محتوا، تگ‌ها، وضعیت و پرچم Archive', descEn: 'Title, description, content type, tags, status, soft-archive flag' },
  { name: 'publish_schedules', domain: 'Publish', descFa: 'زمان‌بندی‌های مستقل چندپلتفرمی متصل به هر محتوا', descEn: 'Multi-platform independent schedules linked to content' },
  { name: 'reminders', domain: 'Reminder', descFa: 'یادآورهای مستقل یا متصل به برنامه‌های انتشار', descEn: 'Standalone or schedule-linked reminders with timezone' },
  { name: 'publish_history', domain: 'Publish', descFa: 'تاریخچه تغییرناپذیر انتشار و بایگانی', descEn: 'Immutable history preserved across content archival' },
  { name: 'media_assets', domain: 'Publish', descFa: 'مسیر فایل‌های ویدئو، تصویر و Thumbnail انتخاب‌شده', descEn: 'Scoped URIs for main media files and thumbnails' },
  { name: 'conversations', domain: 'Assistant', descFa: 'نشست‌های متنی و صوتی کاربر', descEn: 'Conversation threads across text and voice modes' },
  { name: 'messages', domain: 'Assistant', descFa: 'پیام‌ها، Intent، مسیر پردازش و پیشنهاد ابزار', descEn: 'Messages with intent metadata, route policy, and tool proposals' },
  { name: 'memory_items', domain: 'Memory', descFa: 'حافظه چهارلایه با فیلتر اهمیت و رضایت کاربر', descEn: '4-layer structured memory with consent tracking' },
  { name: 'memory_embeddings', domain: 'Memory', descFa: 'بردارهای محلی برای بازیابی معنایی', descEn: 'Local vector embeddings for semantic retrieval' },
  { name: 'assistant_preferences', domain: 'Settings', descFa: 'سیاست‌های مسیر مدل، زبان و ترجیحات صوتی', descEn: 'Router mode, language, and voice configuration' },
  { name: 'automation_rules', domain: 'Automation', descFa: 'قوانین خودکارسازی مجاز با سطح ریسک مشخص', descEn: 'User-approved automation triggers and actions' },
  { name: 'automation_executions', domain: 'Automation', descFa: 'تاریخچه اجرای قوانین و نتیجه راستی‌آزمایی', descEn: 'Execution records and verification status' },
  { name: 'device_permissions', domain: 'Platform', descFa: 'وضعیت مجوزهای Accessibility، میکروفون و MediaProjection', descEn: 'Tracked runtime state of sensitive Android permissions' },
  { name: 'action_logs', domain: 'Security', descFa: 'ثبت اقدامات حساس و تأییدهای L0 تا L4', descEn: 'Audit trail of actions and L0-L4 confirmations' },
  { name: 'model_registry', domain: 'Local AI', descFa: 'مدل‌های LLM، STT، TTS و Embedding و Hash فایل‌ها', descEn: 'Catalog of local models, versions, and SHA-256 hashes' },
  { name: 'model_downloads', domain: 'Local AI', descFa: 'وضعیت دانلود و بررسی فضای ذخیره‌سازی', descEn: 'Download progress and integrity checks' },
  { name: 'provider_settings', domain: 'Cloud AI', descFa: 'تنظیمات ارائه‌دهنده‌های قابل تعویض (کلیدها در Keystore)', descEn: 'Swappable provider settings (secrets stored in Keystore)' },
];

export const RISK_MATRIX = [
  { level: 'L0' as const, fa: 'مشاهده اطلاعات عمومی', en: 'Read general info', policyFa: 'مجاز', policyEn: 'Allowed automatically' },
  { level: 'L1' as const, fa: 'باز کردن اپ، Navigation', en: 'Open app, Navigation', policyFa: 'مجاز با تنظیم اولیه', policyEn: 'Allowed via initial setting' },
  { level: 'L2' as const, fa: 'تایپ یا تغییر فرم غیرحساس', en: 'Non-sensitive input / draft', policyFa: 'تأیید بر اساس تنظیم کاربر', policyEn: 'User-configurable confirm' },
  { level: 'L3' as const, fa: 'ارسال پیام یا انتشار محتوا', en: 'Send message or publish', policyFa: 'تأیید نهایی الزامی', policyEn: 'Mandatory final approval' },
  { level: 'L4' as const, fa: 'پرداخت، حذف مهم، تغییرات امنیتی', en: 'Payment, delete, security', policyFa: 'تأیید صریح و مستقل', policyEn: 'Explicit independent approval' },
];
