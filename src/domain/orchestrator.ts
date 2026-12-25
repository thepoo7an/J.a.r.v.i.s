import type {
  GroundingStatus,
  IntentType,
  Locale,
  PlatformType,
  ProposedAction,
  ResearchSource,
  RiskLevel,
  RouteDecision,
  RouterMode,
} from '../types';

export interface ParsedIntent {
  intent: IntentType;
  language: Locale;
  isSensitive: boolean;
  requiresResearch: boolean;
  complexity: 'simple' | 'standard' | 'complex';
  proposedAction?: ProposedAction;
}

export interface RoutingContext {
  mode: RouterMode;
  internetConnected: boolean;
  localModelAvailable: boolean;
  freeRamGb: number;
  cloudConsentForSensitive: boolean;
  parsed: ParsedIntent;
}

const PERSIAN_DIGIT_MAP: Record<string, string> = {
  '۰': '0',
  '۱': '1',
  '۲': '2',
  '۳': '3',
  '۴': '4',
  '۵': '5',
  '۶': '6',
  '۷': '7',
  '۸': '8',
  '۹': '9',
  '٠': '0',
  '١': '1',
  '٢': '2',
  '٣': '3',
  '٤': '4',
  '٥': '5',
  '٦': '6',
  '٧': '7',
  '٨': '8',
  '٩': '9',
};

export function normalizeDigits(input: string): string {
  return input.replace(/[۰-۹٠-٩]/g, (ch) => PERSIAN_DIGIT_MAP[ch] ?? ch);
}

export function detectLanguage(input: string): Locale {
  const persianChars = (input.match(/[\u0600-\u06FF]/g) ?? []).length;
  const latinChars = (input.match(/[A-Za-z]/g) ?? []).length;
  return persianChars >= latinChars ? 'fa' : 'en';
}

function makeActionId(prefix: string, seedText: string): string {
  let hash = 0;
  for (let i = 0; i < seedText.length; i++) {
    hash = (hash * 31 + seedText.charCodeAt(i)) >>> 0;
  }
  return `${prefix}-${hash.toString(36).slice(0, 6)}`;
}

function resolveRelativeDatetime(text: string, referenceNow: Date): string {
  const normalized = normalizeDigits(text).toLowerCase();
  const target = new Date(referenceNow.getTime());

  if (normalized.includes('فردا') || normalized.includes('tomorrow')) {
    target.setDate(target.getDate() + 1);
  } else if (normalized.includes('پس‌فردا') || normalized.includes('پس فردا')) {
    target.setDate(target.getDate() + 2);
  }

  const hourMatchFa = normalized.match(/ساعت\s*(\d{1,2})(?::(\d{2}))?/);
  const hourMatchEn = normalized.match(/(?:at|@)\s*(\d{1,2})(?::(\d{2}))?\s*(am|pm)?/);

  if (hourMatchFa) {
    const h = Math.min(23, Math.max(0, Number(hourMatchFa[1])));
    const m = hourMatchFa[2] ? Math.min(59, Number(hourMatchFa[2])) : 0;
    target.setHours(h, m, 0, 0);
  } else if (hourMatchEn) {
    let h = Math.min(23, Math.max(0, Number(hourMatchEn[1])));
    const m = hourMatchEn[2] ? Math.min(59, Number(hourMatchEn[2])) : 0;
    if (hourMatchEn[3] === 'pm' && h < 12) h += 12;
    if (hourMatchEn[3] === 'am' && h === 12) h = 0;
    target.setHours(h, m, 0, 0);
  } else {
    target.setHours(target.getHours() + 2, 0, 0, 0);
  }

  return target.toISOString();
}

function detectPlatform(lower: string): PlatformType {
  if (lower.includes('tiktok') || lower.includes('تیک‌تاک') || lower.includes('تیک تاک')) {
    return 'tiktok';
  }
  if (lower.includes('youtube') || lower.includes('یوتیوب') || lower.includes('shorts')) {
    return 'youtube_shorts';
  }
  if (lower.includes('linkedin') || lower.includes('لینکدین')) {
    return 'linkedin';
  }
  if (lower.includes('twitter') || lower.includes('توییتر') || lower.includes(' x ')) {
    return 'x_twitter';
  }
  return 'instagram';
}

export function extractReminderTitle(raw: string): string {
  const cleaned = normalizeDigits(raw).trim();
  const faNamed = cleaned.match(/اسمش(?:\s+رو|\s+را)?\s+(.+?)\s+(?:بذار|بگذار|قرار بده)/);
  if (faNamed?.[1]) return faNamed[1].trim();

  const enNamed = cleaned.match(/(?:titled|called|named|for|to)\s+["']?([^"']+)["']?$/i);
  if (enNamed?.[1]) {
    return enNamed[1].replace(/\s+(?:tomorrow|today|at \d+.*)/gi, '').trim();
  }

  const stripped = cleaned
    .replace(/(فردا|امروز|ساعت\s*\d{1,2}(?::\d{2})?|یادم بنداز|یادآوری کن|remind me|tomorrow|today|at\s*\d{1,2}(?::\d{2})?)/gi, '')
    .replace(/^[\s،,:-]+|[\s،,:-]+$/g, '')
    .trim();

  return stripped.length > 0 ? stripped.slice(0, 64) : 'یادآوری جدید';
}

export function classifyRiskLevel(actionId: string): RiskLevel {
  if (actionId.startsWith('read_') || actionId.startsWith('list_') || actionId.startsWith('summary_')) {
    return 'L0';
  }
  if (actionId === 'open_app' || actionId === 'navigate_screen') {
    return 'L1';
  }
  if (actionId === 'create_reminder' || actionId === 'save_memory' || actionId === 'draft_content') {
    return 'L2';
  }
  if (actionId === 'schedule_publish' || actionId === 'publish_now' || actionId === 'send_message') {
    return 'L3';
  }
  if (actionId === 'delete_data' || actionId === 'payment_action' || actionId === 'security_change') {
    return 'L4';
  }
  return 'L2';
}

export function parseUserRequest(input: string, referenceNow = new Date('2026-12-25T09:00:00Z')): ParsedIntent {
  const raw = input.trim();
  const normalized = normalizeDigits(raw).toLowerCase();
  const language = detectLanguage(raw);

  // Sensitive / L4 check first
  if (/(پرداخت|حذف کل|پاک کردن کامل|delete all|payment|transfer money|security setting|رمز عبور)/.test(normalized)) {
    const actionId = /(پرداخت|payment|transfer money)/.test(normalized) ? 'payment_action' : 'delete_data';
    return {
      intent: 'command',
      language,
      isSensitive: true,
      requiresResearch: false,
      complexity: 'standard',
      proposedAction: {
        id: makeActionId('act', raw),
        intent: 'command',
        actionId,
        title: language === 'fa' ? 'اقدام حساس با سطح ریسک بالا' : 'High-risk sensitive action',
        description:
          language === 'fa'
            ? 'این عملیات نیازمند تأیید صریح و مستقل کاربر در مسیر امنیتی L4 است.'
            : 'This action requires explicit independent approval under L4 security policy.',
        riskLevel: classifyRiskLevel(actionId),
        requiresConfirmation: true,
        arguments: { request: raw },
        status: 'pending',
      },
    };
  }

  // Device command: Open app
  const openAppFa = normalized.match(/(.+?)\s+(?:رو|را)\s+باز\s*کن/);
  const openAppEn = normalized.match(/open\s+([a-z0-9\s]+)$/i);
  if (openAppFa || openAppEn) {
    const appName = (openAppFa?.[1] ?? openAppEn?.[1] ?? 'App').trim();
    const actionId = 'open_app';
    return {
      intent: 'command',
      language,
      isSensitive: false,
      requiresResearch: false,
      complexity: 'simple',
      proposedAction: {
        id: makeActionId('act', raw),
        intent: 'command',
        actionId,
        title: language === 'fa' ? `باز کردن اپلیکیشن ${appName}` : `Open app ${appName}`,
        description:
          language === 'fa'
            ? 'اجرا از طریق Native Android Intent (سطح دسترسی L1).'
            : 'Executed via Native Android Intent (L1 access policy).',
        riskLevel: classifyRiskLevel(actionId),
        requiresConfirmation: false,
        arguments: { appName },
        status: 'pending',
      },
    };
  }

  // Memory capture
  if (/(یادت باشه|به خاطر بسپار|ذخیره کن در حافظه|remember that|save to memory)/.test(normalized)) {
    const note = raw
      .replace(/(یادت باشه|به خاطر بسپار|ذخیره کن در حافظه|remember that|save to memory)/gi, '')
      .replace(/^[\s،,:-]+/, '')
      .trim();
    return {
      intent: 'memory',
      language,
      isSensitive: true,
      requiresResearch: false,
      complexity: 'simple',
      proposedAction: {
        id: makeActionId('mem', raw),
        intent: 'memory',
        actionId: 'save_memory',
        title: language === 'fa' ? 'ثبت در حافظه بلندمدت' : 'Save to long-term memory',
        description:
          language === 'fa'
            ? 'اطلاعات شخصی فقط با رضایت شما به حافظه محلی اضافه می‌شود.'
            : 'Personal data is added to local memory only with your consent.',
        riskLevel: 'L2',
        requiresConfirmation: true,
        arguments: { content: note || raw, topic: language === 'fa' ? 'یادداشت شخصی' : 'Personal Note' },
        status: 'pending',
      },
    };
  }

  // Publish / Schedule content
  if (/(منتشر|زمان‌بندی|زمان بندی|انتشار|schedule|publish|post this)/.test(normalized)) {
    const platform = detectPlatform(normalized);
    const scheduledAt = resolveRelativeDatetime(raw, referenceNow);
    const isDirectReminder = /(یادآوری کن|یادم بنداز|remind me)/.test(normalized);

    if (isDirectReminder && !/(اینستاگرام|تیک|یوتیوب|instagram|tiktok|youtube|linkedin)/.test(normalized)) {
      const title = extractReminderTitle(raw);
      return {
        intent: 'reminder',
        language,
        isSensitive: true,
        requiresResearch: false,
        complexity: 'simple',
        proposedAction: {
          id: makeActionId('rem', raw),
          intent: 'reminder',
          actionId: 'create_reminder',
          title: language === 'fa' ? `ایجاد یادآور: ${title}` : `Create reminder: ${title}`,
          description:
            language === 'fa'
              ? 'ثبت ساختاریافته توسط Reminder UseCase — مدل مستقیم دیتابیس را تغییر نمی‌دهد.'
              : 'Validated via Reminder UseCase — the LLM never mutates the database directly.',
          riskLevel: 'L2',
          requiresConfirmation: true,
          arguments: { title, datetime: scheduledAt },
          status: 'pending',
        },
      };
    }

    const title = raw
      .replace(/(این|رو|را|منتشر کنم|منتشر کن|زمان‌بندی کن|زمان بندی کن|schedule|publish|on instagram|on tiktok|on youtube|فردا|ساعت\s*\d{1,2}(?::\d{2})?|tomorrow|at\s*\d{1,2}(?::\d{2})?)/gi, '')
      .replace(/^[\s،,:-]+|[\s،,:-]+$/g, '')
      .trim();

    return {
      intent: 'publish',
      language,
      isSensitive: true,
      requiresResearch: false,
      complexity: 'standard',
      proposedAction: {
        id: makeActionId('pub', raw),
        intent: 'publish',
        actionId: 'schedule_publish',
        title: language === 'fa' ? `زمان‌بندی انتشار در ${platform}` : `Schedule publish on ${platform}`,
        description:
          language === 'fa'
            ? 'عملیات انتشار نیازمند تأیید نهایی کاربر (سطح L3) و ایجاد یادآور ۳۰ دقیقه قبل است.'
            : 'Publishing requires explicit user approval (L3) and creates a 30-min prior reminder.',
        riskLevel: 'L3',
        requiresConfirmation: true,
        arguments: {
          title: title || (language === 'fa' ? 'محتوای جدید' : 'New Content'),
          platform,
          scheduledAt,
        },
        status: 'pending',
      },
    };
  }

  // Reminder intent
  if (/(یادآوری|یادم بنداز|آلارم|remind me|reminder|alarm)/.test(normalized)) {
    const title = extractReminderTitle(raw);
    const datetime = resolveRelativeDatetime(raw, referenceNow);
    return {
      intent: 'reminder',
      language,
      isSensitive: true,
      requiresResearch: false,
      complexity: 'simple',
      proposedAction: {
        id: makeActionId('rem', raw),
        intent: 'reminder',
        actionId: 'create_reminder',
        title: language === 'fa' ? `ایجاد یادآور: ${title}` : `Create reminder: ${title}`,
        description:
          language === 'fa'
            ? 'درخواست از Intent Parser و اعتبارسنجی عبور کرده و منتظر تأیید شماست.'
            : 'Request parsed to structured arguments and awaiting your confirmation.',
        riskLevel: 'L2',
        requiresConfirmation: true,
        arguments: { title, datetime },
        status: 'pending',
      },
    };
  }

  // Research intent
  if (/(آخرین نسخه|تحقیق|جستجو|جست‌وجو|latest version|research|compare|search web|benchmark)/.test(normalized)) {
    return {
      intent: 'research',
      language,
      isSensitive: false,
      requiresResearch: true,
      complexity: 'complex',
    };
  }

  // Multi-step workflow
  if (/(بررسی کن و|ذخیره کن و|analyze and save|step by step|multi-step)/.test(normalized)) {
    return {
      intent: 'multi_step',
      language,
      isSensitive: true,
      requiresResearch: false,
      complexity: 'complex',
    };
  }

  return {
    intent: 'conversation',
    language,
    isSensitive: false,
    requiresResearch: false,
    complexity: raw.length > 120 ? 'complex' : 'standard',
  };
}

export function resolveModelRoute(ctx: RoutingContext): RouteDecision {
  const { mode, internetConnected, localModelAvailable, freeRamGb, cloudConsentForSensitive, parsed } = ctx;
  const hasEnoughRam = freeRamGb >= 2.5;
  const canUseLocalLlm = localModelAvailable && hasEnoughRam;

  // Offline mode: strictly local, never exfiltrate data
  if (mode === 'offline') {
    if (canUseLocalLlm) {
      return {
        engine: 'local_llm',
        providerLabel: 'Local LLM (LiteRT-LM)',
        privacyPolicy: 'local_only',
        reasonFa: 'حالت آفلاین فعال است؛ هیچ داده‌ای از دستگاه خارج نمی‌شود.',
        reasonEn: 'Offline mode active; no data leaves the device.',
        fallbackUsed: false,
      };
    }
    return {
      engine: 'local_rule_engine',
      providerLabel: 'Local Rule Engine',
      privacyPolicy: 'local_only',
      reasonFa: hasEnoughRam
        ? 'مدل محلی در دسترس نیست؛ بازگشت امن به موتور فرمان‌های قطعی محلی.'
        : 'حافظه آزاد RAM کافی نیست؛ بازگشت امن به موتور فرمان‌های محلی.',
      reasonEn: hasEnoughRam
        ? 'Local model unavailable; safely falling back to deterministic rule engine.'
        : 'Free RAM is low; safely falling back to deterministic rule engine.',
      fallbackUsed: true,
    };
  }

  // Online mode
  if (mode === 'online') {
    if (!internetConnected) {
      return {
        engine: canUseLocalLlm ? 'local_llm' : 'local_rule_engine',
        providerLabel: canUseLocalLlm ? 'Local LLM (LiteRT-LM)' : 'Local Rule Engine',
        privacyPolicy: 'local_only',
        reasonFa: 'اینترنت قطع است؛ سیستم خودکار به مسیر محلی منتقل شد.',
        reasonEn: 'No internet connection; automatically routed to local execution.',
        fallbackUsed: true,
      };
    }
    if (parsed.isSensitive && !cloudConsentForSensitive) {
      return {
        engine: canUseLocalLlm ? 'local_llm' : 'local_rule_engine',
        providerLabel: canUseLocalLlm ? 'Local LLM (Privacy Guard)' : 'Local Rule Engine',
        privacyPolicy: 'local_only',
        reasonFa: 'داده حساس شناسایی شد و رضایت ارسال به ابر فعال نیست؛ پردازش محلی انجام شد.',
        reasonEn: 'Sensitive data detected without cloud consent; kept strictly local.',
        fallbackUsed: true,
      };
    }
    return {
      engine: parsed.requiresResearch ? 'cloud_research' : 'cloud_llm',
      providerLabel: parsed.requiresResearch ? 'Cloud Research (Gemini)' : 'Cloud LLM (Gemini)',
      privacyPolicy: parsed.requiresResearch ? 'cloud_research' : 'cloud_with_consent',
      reasonFa: 'حالت آنلاین با سیاست انتقال شفاف انتخاب شده است.',
      reasonEn: 'Online mode selected with explicit transfer policy.',
      fallbackUsed: false,
    };
  }

  // Auto mode (default recommended)
  if (parsed.intent === 'command' || parsed.intent === 'publish' || parsed.intent === 'reminder' || parsed.intent === 'memory') {
    return {
      engine: canUseLocalLlm ? 'local_llm' : 'local_rule_engine',
      providerLabel: canUseLocalLlm ? 'Local LLM (Auto)' : 'Local Rule Engine (Auto)',
      privacyPolicy: 'local_only',
      reasonFa: 'طبق سیاست Auto، فرمان‌ها و اطلاعات شخصی به‌صورت محلی اجرا می‌شوند.',
      reasonEn: 'Per Auto policy, commands and personal records execute locally.',
      fallbackUsed: !canUseLocalLlm,
    };
  }

  if (parsed.requiresResearch) {
    if (internetConnected) {
      return {
        engine: 'cloud_research',
        providerLabel: 'Cloud Research (Gemini)',
        privacyPolicy: 'cloud_research',
        reasonFa: 'درخواست نیازمند تحقیق اینترنتی است و اتصال آنلاین برقرار است.',
        reasonEn: 'Research query routed to cloud with public context.',
        fallbackUsed: false,
      };
    }
    return {
      engine: canUseLocalLlm ? 'local_llm' : 'local_rule_engine',
      providerLabel: canUseLocalLlm ? 'Local LLM (Offline Fallback)' : 'Local Rule Engine',
      privacyPolicy: 'local_only',
      reasonFa: 'برای تحقیق اینترنتی اتصال برقرار نیست؛ پاسخ محلی ارائه می‌شود.',
      reasonEn: 'Internet unavailable for web research; using local fallback.',
      fallbackUsed: true,
    };
  }

  if (parsed.complexity === 'complex' && internetConnected && (!parsed.isSensitive || cloudConsentForSensitive)) {
    return {
      engine: 'cloud_llm',
      providerLabel: 'Cloud LLM (Gemini)',
      privacyPolicy: 'cloud_with_consent',
      reasonFa: 'درخواست پیچیده با مجوز حریم خصوصی به مدل ابری سپرده شد.',
      reasonEn: 'Complex request routed to cloud LLM within privacy policy.',
      fallbackUsed: false,
    };
  }

  return {
    engine: canUseLocalLlm ? 'local_llm' : 'local_rule_engine',
    providerLabel: canUseLocalLlm ? 'Local LLM (Auto)' : 'Local Rule Engine',
    privacyPolicy: 'local_only',
    reasonFa: 'مکالمه عادی در مسیر محلی پردازش می‌شود.',
    reasonEn: 'Standard conversation stays on local engine by default.',
    fallbackUsed: !canUseLocalLlm,
  };
}

export function buildLocalRuleReply(parsed: ParsedIntent, language: Locale): string {
  if (parsed.proposedAction) {
    const act = parsed.proposedAction;
    if (language === 'fa') {
      if (act.actionId === 'open_app') {
        return `دستور «${act.title}» شناسایی شد. می‌توانید اجرای ابزار اندروید (سطح ${act.riskLevel}) را تأیید کنید.`;
      }
      if (act.actionId === 'create_reminder') {
        return `درخواست یادآوری به ساختار استاندارد تبدیل شد: «${act.arguments.title}». برای ثبت در دیتابیس محلی، لطفاً تأیید کنید.`;
      }
      if (act.actionId === 'schedule_publish') {
        return `پیشنهاد زمان‌بندی انتشار برای پلتفرم ${act.arguments.platform} آماده شد. پس از تأیید نهایی (L3)، برنامه و یادآور ۳۰ دقیقه قبل ثبت می‌شوند.`;
      }
      if (act.actionId === 'save_memory') {
        return `مورد زیر به‌عنوان کاندیدای حافظه بلندمدت استخراج شد. تنها پس از رضایت شما ذخیره می‌شود.`;
      }
      return `این اقدام سطح ریسک ${act.riskLevel} دارد و پیش از اجرا نیازمند تأیید صریح و مستقل شماست.`;
    }

    if (act.actionId === 'open_app') {
      return `Parsed command: ${act.title}. Ready to invoke the Android tool (${act.riskLevel}).`;
    }
    if (act.actionId === 'create_reminder') {
      return `Parsed structured reminder "${act.arguments.title}". Please confirm before writing to the local database.`;
    }
    if (act.actionId === 'schedule_publish') {
      return `Drafted publish schedule for ${act.arguments.platform}. Confirm under L3 policy to save schedule and 30-min prior reminder.`;
    }
    if (act.actionId === 'save_memory') {
      return `Extracted a candidate long-term memory item. Nothing is stored without your explicit consent.`;
    }
    return `This action carries risk level ${act.riskLevel} and requires independent confirmation before execution.`;
  }

  if (language === 'fa') {
    if (parsed.intent === 'research') {
      return 'این درخواست نیازمند تحقیق آنلاین است. در حالت آفلاین فقط می‌توانم از حافظه و داده‌های محلی دستگاه پاسخ دهم.';
    }
    return 'در مسیر محلی پاسخ آماده شد. اگر می‌خواهید یادآوری، زمان‌بندی انتشار، حافظه یا کنترل گوشی انجام شود، فرمان را مستقیم بنویسید.';
  }

  if (parsed.intent === 'research') {
    return 'This query requires online research. In offline mode I can only reason over local device data and saved memories.';
  }
  return 'Processed on the local engine. Ask me to schedule content, set a reminder, save a memory, or run a device action.';
}

export interface AuthorizationSettings {
  l2AutoConfirm: boolean;
  memoryCaptureEnabled: boolean;
  accessibilityGranted?: boolean;
}

export interface ActionAuthorizationDecision {
  authoritativeRiskLevel: RiskLevel;
  allowedToExecuteImmediately: boolean;
  requiresConfirmation: boolean;
  blocked: boolean;
  reasonFa: string;
  reasonEn: string;
}

const RISK_ORDER: Record<RiskLevel, number> = {
  L0: 0,
  L1: 1,
  L2: 2,
  L3: 3,
  L4: 4,
};

export function getAuthoritativeRiskLevel(action: Pick<ProposedAction, 'actionId' | 'riskLevel'>): RiskLevel {
  const classified = classifyRiskLevel(action.actionId);
  return RISK_ORDER[classified] >= RISK_ORDER[action.riskLevel] ? classified : action.riskLevel;
}

export function evaluateActionAuthorization(
  action: Pick<ProposedAction, 'actionId' | 'riskLevel'>,
  settings: AuthorizationSettings
): ActionAuthorizationDecision {
  const authoritativeRiskLevel = getAuthoritativeRiskLevel(action);

  if (action.actionId === 'save_memory' && !settings.memoryCaptureEnabled) {
    return {
      authoritativeRiskLevel,
      allowedToExecuteImmediately: false,
      requiresConfirmation: false,
      blocked: true,
      reasonFa: 'ثبت حافظه جدید غیرفعال است؛ حافظه‌های ذخیره‌شده فعلی بدون تغییر باقی می‌مانند.',
      reasonEn: 'Memory capture is disabled; no new long-term memory is captured and existing memories remain intact.',
    };
  }

  if (action.actionId === 'ui_click' && settings.accessibilityGranted === false) {
    return {
      authoritativeRiskLevel,
      allowedToExecuteImmediately: false,
      requiresConfirmation: false,
      blocked: true,
      reasonFa: 'سرویس Accessibility فعال نیست؛ عملیات تعامل با صفحه متوقف شد.',
      reasonEn: 'Blocked because Accessibility Service is disabled.',
    };
  }

  // Mandatory confirmation for L3 and L4 — l2AutoConfirm can never bypass these levels.
  if (authoritativeRiskLevel === 'L3' || authoritativeRiskLevel === 'L4') {
    return {
      authoritativeRiskLevel,
      allowedToExecuteImmediately: false,
      requiresConfirmation: true,
      blocked: false,
      reasonFa: `اقدام سطح ${authoritativeRiskLevel} همیشه نیازمند تأیید صریح کاربر است.`,
      reasonEn: `${authoritativeRiskLevel} actions always require explicit user confirmation.`,
    };
  }

  if (authoritativeRiskLevel === 'L2') {
    if (settings.l2AutoConfirm) {
      return {
        authoritativeRiskLevel,
        allowedToExecuteImmediately: true,
        requiresConfirmation: false,
        blocked: false,
        reasonFa: 'تأیید خودکار L2 فعال است؛ اقدام غیرحساس پس از اعتبارسنجی اجرا شد.',
        reasonEn: 'L2 auto-confirm is enabled; non-sensitive action executed after validation.',
      };
    }
    return {
      authoritativeRiskLevel,
      allowedToExecuteImmediately: false,
      requiresConfirmation: true,
      blocked: false,
      reasonFa: 'تأیید خودکار L2 خاموش است؛ اقدام منتظر تأیید کاربر است.',
      reasonEn: 'L2 auto-confirm is off; awaiting user confirmation.',
    };
  }

  // L0 / L1
  return {
    authoritativeRiskLevel,
    allowedToExecuteImmediately: true,
    requiresConfirmation: false,
    blocked: false,
    reasonFa: `اقدام سطح ${authoritativeRiskLevel} طبق سیاست دسترسی مجاز است.`,
    reasonEn: `${authoritativeRiskLevel} action is allowed under access policy.`,
  };
}

export function shouldCheckCloudHealth(settings: {
  routerMode: RouterMode;
  internetConnected: boolean;
}): boolean {
  return settings.routerMode !== 'offline' && settings.internetConnected;
}

export function canCallCloudEndpoint(
  route: RouteDecision,
  settings: { routerMode: RouterMode; internetConnected: boolean },
  hasProposedAction: boolean
): boolean {
  if (settings.routerMode === 'offline' || !settings.internetConnected || hasProposedAction) {
    return false;
  }
  return route.engine === 'cloud_llm' || route.engine === 'cloud_research';
}

export function classifyResearchResponse(reply: string, sources: ResearchSource[]): GroundingStatus {
  if (!reply.trim()) {
    return 'unavailable';
  }
  return sources.length > 0 ? 'grounded' : 'ungrounded_explanation';
}

export function extractUrlCitations(steps: unknown): ResearchSource[] {
  if (!Array.isArray(steps)) return [];
  const seen = new Set<string>();
  const sources: ResearchSource[] = [];

  for (const step of steps) {
    if (!step || typeof step !== 'object') continue;
    const s = step as { type?: unknown; content?: unknown };
    if (s.type !== 'model_output' || !Array.isArray(s.content)) continue;

    for (const block of s.content) {
      if (!block || typeof block !== 'object') continue;
      const b = block as { type?: unknown; annotations?: unknown };
      if (b.type !== 'text' || !Array.isArray(b.annotations)) continue;

      for (const ann of b.annotations) {
        if (!ann || typeof ann !== 'object') continue;
        const a = ann as { type?: unknown; url?: unknown; title?: unknown };
        if (a.type !== 'url_citation' || typeof a.url !== 'string') continue;

        const trimmedUrl = a.url.trim();
        if (!/^https?:\/\//i.test(trimmedUrl) || seen.has(trimmedUrl)) continue;
        seen.add(trimmedUrl);
        sources.push({
          url: trimmedUrl,
          title: typeof a.title === 'string' && a.title.trim() ? a.title.trim() : undefined,
        });
      }
    }
  }

  return sources;
}

