import { useState, type FormEvent } from 'react';
import {
  ArrowLeft,
  ArrowRight,
  Brain,
  CalendarClock,
  CheckCircle2,
  Circle,
  Globe,
  Mic,
  MicOff,
  Send,
  ShieldCheck,
} from 'lucide-react';
import type { AppSettings, AppState, NavSection, RouterMode } from '../types';
import { formatDateTime } from '../utils/format';

interface DashboardViewProps {
  state: AppState;
  cloudConfigured: boolean;
  onNavigate: (section: NavSection) => void;
  onQuickPrompt: (text: string) => void;
  onToggleReminder: (id: string) => void;
  onUpdateSettings: (patch: Partial<AppSettings>) => void;
}

export function DashboardView({
  state,
  cloudConfigured,
  onNavigate,
  onQuickPrompt,
  onToggleReminder,
  onUpdateSettings,
}: DashboardViewProps) {
  const { settings } = state;
  const isFa = settings.locale === 'fa';
  const [prompt, setPrompt] = useState('');
  const [listening, setListening] = useState(false);
  const [voiceNotice, setVoiceNotice] = useState<string | null>(null);
  const ArrowIcon = isFa ? ArrowLeft : ArrowRight;

  const activeDefaultLlm = state.models.find((m) => m.category === 'llm' && m.installed && m.isDefault);
  const pendingApprovals = state.messages.filter((m) => m.proposedAction?.status === 'pending');

  const activeModelLabel =
    settings.routerMode === 'offline'
      ? activeDefaultLlm
        ? activeDefaultLlm.name
        : isFa
          ? 'موتور قطعی محلی'
          : 'Local Rule Engine'
      : settings.routerMode === 'online'
        ? cloudConfigured && settings.internetConnected
          ? 'Gemini Cloud (gemini-helium)'
          : isFa
            ? 'آفلاین — بدون اتصال ابر'
            : 'Offline — Cloud unreachable'
        : activeDefaultLlm
          ? `${activeDefaultLlm.name} / Hybrid`
          : isFa
            ? 'Auto — محلی + ابر'
            : 'Auto — Local + Cloud';

  const modeOptions: Array<{ id: RouterMode; fa: string; en: string }> = [
    { id: 'offline', fa: 'آفلاین', en: 'Offline' },
    { id: 'auto', fa: 'خودکار', en: 'Auto' },
    { id: 'online', fa: 'آنلاین', en: 'Online' },
  ];

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = prompt.trim();
    if (!trimmed) return;
    onQuickPrompt(trimmed);
    setPrompt('');
  };

  const handleVoiceTrigger = () => {
    setVoiceNotice(null);
    const w = window as unknown as {
      SpeechRecognition?: new () => {
        lang: string;
        interimResults: boolean;
        onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onerror: () => void;
        onend: () => void;
        start: () => void;
      };
      webkitSpeechRecognition?: new () => {
        lang: string;
        interimResults: boolean;
        onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onerror: () => void;
        onend: () => void;
        start: () => void;
      };
    };

    const Recognition = w.SpeechRecognition ?? w.webkitSpeechRecognition;
    if (!Recognition) {
      setVoiceNotice(
        isFa
          ? 'تشخیص گفتار در این مرورگر در دسترس نیست. در اپلیکیشن اندروید، موتور محلی پس از آزمون روی سخت‌افزار فعال می‌شود.'
          : 'Browser speech recognition is unavailable here. Native Android uses an on-device STT runtime pending device validation.'
      );
      return;
    }

    try {
      const rec = new Recognition();
      rec.lang = settings.voice.sttLanguage === 'en' ? 'en-US' : 'fa-IR';
      rec.interimResults = false;
      setListening(true);
      rec.onresult = (event) => {
        const transcript = event.results?.[0]?.[0]?.transcript;
        if (transcript) {
          setPrompt(transcript);
        }
      };
      rec.onerror = () => {
        setListening(false);
        setVoiceNotice(
          isFa ? 'دسترسی به میکروفون برقرار نشد.' : 'Could not access microphone input.'
        );
      };
      rec.onend = () => setListening(false);
      rec.start();
    } catch {
      setListening(false);
    }
  };

  const quickCapabilities = [
    {
      id: 'remind',
      labelFa: 'ثبت یادآور',
      labelEn: 'Set Reminder',
      icon: CalendarClock,
      action: () =>
        onQuickPrompt(
          isFa
            ? 'فردا ساعت ۹ یادآوری کن و اسمش رو بازبینی برنامه روزانه بذار'
            : 'Remind me tomorrow at 9 to review daily priorities'
        ),
    },
    {
      id: 'research',
      labelFa: 'تحقیق آنلاین',
      labelEn: 'Web Research',
      icon: Globe,
      action: () =>
        onQuickPrompt(
          isFa
            ? 'آخرین نسخه کتابخانه sherpa-onnx چیه؟'
            : 'Compare latest sherpa-onnx version'
        ),
    },
    {
      id: 'device',
      labelFa: 'کنترل گوشی',
      labelEn: 'Device Action',
      icon: ShieldCheck,
      action: () =>
        onQuickPrompt(isFa ? 'اینستاگرام رو باز کن' : 'Open Instagram'),
    },
    {
      id: 'memory',
      labelFa: 'ذخیره حافظه',
      labelEn: 'Save Memory',
      icon: Brain,
      action: () => onNavigate('memory'),
    },
    {
      id: 'publish',
      labelFa: 'ماژول Publish',
      labelEn: 'Publish Tool',
      icon: Send,
      action: () => onNavigate('publish'),
    },
  ];

  const todaysReminders = state.reminders.slice(0, 5);
  const recentActivity = state.actionLogs.slice(0, 5);

  return (
    <div className="max-w-5xl mx-auto space-y-6 pb-20 lg:pb-6">
      {/* Assistant Core Hero — identity, mode selector, central voice orb, text composer */}
      <section className="rounded-2xl bg-white dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80 p-6 md:p-8 flex flex-col items-center text-center">
        {/* Top bar inside core: status & mode switcher */}
        <div className="w-full flex flex-col sm:flex-row items-center justify-between gap-4 mb-8">
          <div className="text-center sm:text-start">
            <h2 className="text-xl font-bold tracking-tight text-slate-900 dark:text-white">
              Jarvis
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
              <bdi>{activeModelLabel}</bdi>
              <span aria-hidden="true"> · </span>
              {settings.internetConnected
                ? cloudConfigured
                  ? isFa
                    ? 'شبکه و ابر آماده'
                    : 'Network & Cloud ready'
                  : isFa
                    ? 'شبکه متصل (ابر پیکربندی نشده)'
                    : 'Network on (Cloud off)'
                : isFa
                  ? 'آفلاین محلی'
                  : 'Local offline'}
            </p>
          </div>

          <div
            role="group"
            aria-label={isFa ? 'انتخاب حالت پردازش' : 'AI processing mode'}
            className="flex items-center gap-1 p-1 rounded-lg bg-slate-100 dark:bg-[#070B12] border border-slate-200 dark:border-slate-800"
          >
            {modeOptions.map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => onUpdateSettings({ routerMode: opt.id })}
                className={`px-3.5 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 min-h-[34px] ${
                  settings.routerMode === opt.id
                    ? 'bg-white dark:bg-sky-500/20 text-slate-900 dark:text-sky-300 shadow-sm'
                    : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                {isFa ? opt.fa : opt.en}
              </button>
            ))}
          </div>
        </div>

        {/* Minimal Geometric Central Voice Trigger */}
        <button
          type="button"
          onClick={handleVoiceTrigger}
          aria-label={
            listening
              ? isFa
                ? 'در حال شنیدن فرمان صوتی'
                : 'Listening for voice command'
              : isFa
                ? 'شروع فرمان صوتی (Push-to-Talk)'
                : 'Start Push-to-Talk voice command'
          }
          className={`relative h-32 w-32 rounded-full flex items-center justify-center transition-transform duration-200 active:scale-95 ${
            listening
              ? 'bg-sky-500/20 border-2 border-sky-400 text-sky-300'
              : 'bg-slate-900 dark:bg-[#0A101D] border border-slate-700 dark:border-sky-500/40 text-white dark:text-sky-300 hover:dark:border-sky-400/70'
          }`}
        >
          <span
            aria-hidden="true"
            className={`absolute inset-2.5 rounded-full border ${
              listening
                ? 'border-sky-400/70'
                : 'border-white/15 dark:border-sky-400/20'
            }`}
          />
          <span
            aria-hidden="true"
            className={`absolute inset-5 rounded-full border ${
              listening
                ? 'border-sky-300/60'
                : 'border-white/10 dark:border-sky-400/10'
            }`}
          />
          {listening ? <MicOff className="h-8 w-8 relative" /> : <Mic className="h-8 w-8 relative" />}
        </button>

        <p className="mt-4 text-sm font-medium text-slate-900 dark:text-slate-100">
          {listening
            ? isFa
              ? 'در حال شنیدن...'
              : 'Listening...'
            : isFa
              ? 'برای گفتگو با صدا لمس کنید یا فرمان بنویسید'
              : 'Tap to speak or enter a command below'}
        </p>
        <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
          {isFa
            ? 'Push-to-Talk · حریم خصوصی محلی پیش‌فرض · بدون اجرای پنهانی'
            : 'Push-to-Talk · Local privacy by default · User-confirmed actions'}
        </p>

        {voiceNotice && (
          <p className="mt-3 text-xs text-amber-700 dark:text-amber-400 max-w-md">{voiceNotice}</p>
        )}

        {/* Text Conversation Input */}
        <form onSubmit={handleSubmit} className="w-full max-w-2xl mt-7 flex flex-col sm:flex-row gap-2.5">
          <input
            type="text"
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            aria-label={isFa ? 'فرمان یا سوال برای Jarvis' : 'Ask or command Jarvis'}
            placeholder={
              isFa
                ? 'چه کاری انجام دهم؟ مثلاً: فردا ساعت ۹ یادآوری کن...'
                : 'How can I help? e.g. Remind me tomorrow at 9...'
            }
            className="flex-1 min-h-[48px] px-4 rounded-xl border border-slate-300 dark:border-slate-700/90 bg-slate-50 dark:bg-[#070B12] text-sm text-slate-900 dark:text-white placeholder:text-slate-400 dark:placeholder:text-slate-500"
          />
          <button
            type="submit"
            className="min-h-[48px] px-5 rounded-xl bg-slate-900 dark:bg-sky-600 text-white text-sm font-medium hover:bg-slate-800 dark:hover:bg-sky-500 transition-colors flex items-center justify-center gap-2 whitespace-nowrap shrink-0"
          >
            <span>{isFa ? 'ارسال' : 'Send'}</span>
            <ArrowIcon className="h-4 w-4" />
          </button>
        </form>
      </section>

      {/* Quick Capability Triggers (Publish is one peer tool among others) */}
      <section aria-label={isFa ? 'دسترسی سریع به قابلیت‌ها' : 'Quick capabilities'}>
        <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 gap-3">
          {quickCapabilities.map((cap) => {
            const Icon = cap.icon;
            return (
              <button
                key={cap.id}
                type="button"
                onClick={cap.action}
                className="min-h-[52px] px-4 py-3 rounded-xl bg-white dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80 hover:border-slate-300 dark:hover:border-sky-500/40 text-start flex items-center gap-3 transition-colors"
              >
                <Icon className="h-4 w-4 text-slate-600 dark:text-sky-400 shrink-0" />
                <span className="text-xs font-medium text-slate-800 dark:text-slate-200 truncate">
                  {isFa ? cap.labelFa : cap.labelEn}
                </span>
              </button>
            );
          })}
        </div>
      </section>

      {/* Pending Confirmation Notice (only shown when action awaits user approval) */}
      {pendingApprovals.length > 0 && (
        <section className="rounded-xl border border-amber-300/70 dark:border-amber-500/40 bg-amber-50/70 dark:bg-amber-950/20 px-5 py-3.5 flex flex-wrap items-center justify-between gap-3">
          <p className="text-sm text-amber-900 dark:text-amber-200">
            {isFa
              ? `${pendingApprovals.length} اقدام منتظر تأیید شماست.`
              : `${pendingApprovals.length} action proposal awaits your approval.`}
          </p>
          <button
            type="button"
            onClick={() => onNavigate('conversations')}
            className="text-xs font-semibold text-amber-900 dark:text-amber-300 hover:underline whitespace-nowrap shrink-0"
          >
            {isFa ? 'بررسی در گفتگوها' : 'Review in Conversations'}
          </button>
        </section>
      )}

      {/* Two-Column Operational Snapshot: Today's Reminders & Tasks + Recent Activity */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-stretch">
        <section className="lg:col-span-6 rounded-xl bg-white dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80 p-5 flex flex-col">
          <div className="flex items-center justify-between gap-3 mb-4">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-white">
              {isFa ? 'یادآورها و کارهای مهم امروز' : "Today's Reminders & Tasks"}
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('calendar')}
              className="text-xs font-medium text-sky-700 dark:text-sky-400 hover:underline whitespace-nowrap shrink-0"
            >
              {isFa ? 'تقویم' : 'Calendar'}
            </button>
          </div>

          <div className="divide-y divide-slate-100 dark:divide-slate-800/70 flex-1">
            {todaysReminders.map((rem) => (
              <div key={rem.id} className="py-3 first:pt-0 last:pb-0 flex items-start gap-3">
                <button
                  type="button"
                  onClick={() => onToggleReminder(rem.id)}
                  aria-label={
                    rem.completed
                      ? isFa
                        ? `بازگرداندن ${rem.title}`
                        : `Mark ${rem.title} incomplete`
                      : isFa
                        ? `تکمیل ${rem.title}`
                        : `Mark ${rem.title} complete`
                  }
                  className="mt-0.5 text-slate-400 hover:text-emerald-600 dark:hover:text-emerald-400 shrink-0"
                >
                  {rem.completed ? (
                    <CheckCircle2 className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
                  ) : (
                    <Circle className="h-4 w-4" />
                  )}
                </button>
                <div className="min-w-0 flex-1">
                  <p
                    className={`text-sm ${
                      rem.completed
                        ? 'line-through text-slate-400 dark:text-slate-500'
                        : 'text-slate-900 dark:text-slate-100'
                    }`}
                  >
                    {rem.title}
                  </p>
                  <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5 tabular-nums">
                    {formatDateTime(rem.datetime, settings.locale)}
                    <span aria-hidden="true"> · </span>
                    {rem.source}
                  </p>
                </div>
              </div>
            ))}
            {todaysReminders.length === 0 && (
              <p className="py-6 text-sm text-center text-slate-500 dark:text-slate-400">
                {isFa ? 'یادآور فعالی ثبت نشده است.' : 'No active reminders yet.'}
              </p>
            )}
          </div>
        </section>

        <section className="lg:col-span-6 rounded-xl bg-white dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80 p-5 flex flex-col">
          <div className="flex items-center justify-between gap-3 mb-4">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-white">
              {isFa ? 'فعالیت‌های اخیر دستیار' : 'Recent Assistant Activity'}
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('capabilities')}
              className="text-xs font-medium text-sky-700 dark:text-sky-400 hover:underline whitespace-nowrap shrink-0"
            >
              {isFa ? 'مشاهده لاگ‌ها' : 'View logs'}
            </button>
          </div>

          <div className="divide-y divide-slate-100 dark:divide-slate-800/70 flex-1">
            {recentActivity.map((log) => (
              <div key={log.id} className="py-3 first:pt-0 last:pb-0 flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-sm text-slate-900 dark:text-slate-100 truncate">{log.label}</p>
                  <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                    <span className="font-mono">{log.riskLevel}</span>
                    <span aria-hidden="true"> · </span>
                    <span className="tabular-nums">{formatDateTime(log.timestamp, settings.locale)}</span>
                  </p>
                </div>
                <span
                  className={`text-xs font-medium whitespace-nowrap shrink-0 ${
                    log.status === 'blocked' || log.status === 'denied'
                      ? 'text-rose-600 dark:text-rose-400'
                      : log.status === 'confirmed'
                        ? 'text-emerald-600 dark:text-emerald-400'
                        : 'text-slate-500 dark:text-slate-400'
                  }`}
                >
                  {log.status}
                </span>
              </div>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
}
