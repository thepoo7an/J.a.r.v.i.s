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
  Send,
  ShieldCheck,
} from 'lucide-react';
import type { AppSettings, AppState, NavSection, RouterMode } from '../types';
import { formatDateTime } from '../utils/format';
import { JarvisRadialHud, type HudCoreState } from './JarvisRadialHud';

interface DashboardViewProps {
  state: AppState;
  cloudConfigured: boolean;
  isSending: boolean;
  onNavigate: (section: NavSection) => void;
  onQuickPrompt: (text: string) => void;
  onToggleReminder: (id: string) => void;
  onUpdateSettings: (patch: Partial<AppSettings>) => void;
}

const LINEAR_WAVE_HEIGHTS = [
  14, 22, 18, 34, 48, 28, 62, 42, 76, 54, 92, 68, 44, 80, 100, 66, 38, 72, 52, 26,
  60, 84, 46, 30, 56, 40, 24, 32, 18, 26, 14, 20,
];

function HudBrackets() {
  return (
    <>
      <span
        aria-hidden="true"
        className="pointer-events-none absolute top-0 start-0 h-5 w-5 border-t-2 border-s-2 border-sky-700/50 dark:border-[#00E5FF]/70"
      />
      <span
        aria-hidden="true"
        className="pointer-events-none absolute top-0 end-0 h-5 w-5 border-t-2 border-e-2 border-sky-700/50 dark:border-[#00E5FF]/70"
      />
      <span
        aria-hidden="true"
        className="pointer-events-none absolute bottom-0 start-0 h-5 w-5 border-b-2 border-s-2 border-sky-700/50 dark:border-[#00E5FF]/70"
      />
      <span
        aria-hidden="true"
        className="pointer-events-none absolute bottom-0 end-0 h-5 w-5 border-b-2 border-e-2 border-sky-700/50 dark:border-[#00E5FF]/70"
      />
    </>
  );
}

export function DashboardView({
  state,
  cloudConfigured,
  isSending,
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

  const hudState: HudCoreState = listening ? 'listening' : isSending ? 'thinking' : 'idle';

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
      labelFa: 'حافظه شخصی',
      labelEn: 'Memory Vault',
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
    <div className="max-w-5xl mx-auto space-y-5 pb-20 lg:pb-8">
      {/* Main Holographic Radial Arc HUD Bay */}
      <section className="relative overflow-hidden bg-white dark:bg-[#040812] border border-sky-700/20 dark:border-[#00E5FF]/20 hud-grid-bg px-4 py-5 sm:px-8 sm:py-7 flex flex-col items-center text-center">
        <HudBrackets />

        {/* Subtle side telemetry tick rulers on wider screens */}
        <span
          aria-hidden="true"
          className="hidden md:block pointer-events-none absolute top-14 bottom-14 start-3 w-2 hud-tick-ruler opacity-65"
        />
        <span
          aria-hidden="true"
          className="hidden md:block pointer-events-none absolute top-14 bottom-14 end-3 w-2 hud-tick-ruler opacity-65"
        />

        {/* Top Telemetry Strip */}
        <div className="relative z-10 w-full flex flex-col sm:flex-row items-center justify-between gap-4 pb-4 border-b border-slate-200/80 dark:border-[#00E5FF]/15">
          <div className="text-center sm:text-start">
            <div className="flex items-center justify-center sm:justify-start gap-2.5">
              <h2
                dir="ltr"
                className="font-mono text-lg font-bold tracking-[0.22em] text-slate-900 dark:text-[#7DEFFF]"
              >
                JARVIS
              </h2>
              <span
                dir="ltr"
                className="font-mono text-[10px] tracking-[0.14em] text-sky-700 dark:text-[#00E5FF]/75 uppercase"
              >
                {`// ${settings.routerMode.toUpperCase()}`}
              </span>
            </div>
            <p className="text-xs text-slate-600 dark:text-sky-200/65 mt-0.5">
              <bdi>{activeModelLabel}</bdi>
              <span aria-hidden="true"> · </span>
              <span dir="ltr" className="font-mono text-[11px]">
                {`RAM ${settings.freeRamGb.toFixed(1)}G · MEM ${state.memories.length}`}
              </span>
            </p>
          </div>

          <div
            role="group"
            aria-label={isFa ? 'انتخاب حالت پردازش' : 'AI processing mode'}
            className="flex items-center gap-0.5 p-1 bg-slate-100/90 dark:bg-[#06101F]/90 border border-slate-300/70 dark:border-[#00E5FF]/25"
          >
            {modeOptions.map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => onUpdateSettings({ routerMode: opt.id })}
                className={`px-3.5 py-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 min-h-[34px] ${
                  settings.routerMode === opt.id
                    ? 'bg-sky-700 text-white dark:bg-[#00E5FF]/18 dark:text-[#7DEFFF] dark:border dark:border-[#00E5FF]/55'
                    : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-[#00E5FF] border border-transparent'
                }`}
              >
                {isFa ? opt.fa : opt.en}
              </button>
            ))}
          </div>
        </div>

        {/* Central Rotating Electric Cyan Radial Arc Core */}
        <div className="relative z-10 mt-5 mb-2 flex flex-col items-center">
          <JarvisRadialHud
            coreState={hudState}
            routerMode={settings.routerMode}
            locale={settings.locale}
            onActivate={handleVoiceTrigger}
          />

          {/* Compact Linear Audio Waveform Readout */}
          <div
            aria-hidden="true"
            className="mt-2 h-7 flex items-center justify-center gap-[3px] w-full max-w-[260px]"
          >
            {LINEAR_WAVE_HEIGHTS.map((h, idx) => (
              <span
                key={idx}
                className={`w-[2px] rounded-full bg-sky-700/70 dark:bg-[#00E5FF] ${
                  hudState === 'listening'
                    ? 'hud-wave-bar'
                    : hudState === 'thinking'
                      ? 'hud-wave-bar opacity-80'
                      : 'opacity-40'
                }`}
                style={{
                  height: `${Math.max(4, Math.round((h / 100) * 26))}px`,
                  animationDelay: `${(idx % 9) * 0.09}s`,
                  animationDuration: hudState === 'listening' ? '0.68s' : '1.45s',
                }}
              />
            ))}
          </div>

          <p
            className={`mt-2.5 text-sky-800 dark:text-[#7DEFFF]/90 ${
              isFa
                ? 'text-xs font-medium tracking-normal'
                : 'font-mono text-[11px] tracking-[0.14em] uppercase'
            }`}
          >
            {hudState === 'listening'
              ? isFa
                ? 'در حال شنیدن فرمان صوتی...'
                : 'LISTENING...'
              : hudState === 'thinking'
                ? isFa
                  ? 'در حال همگام‌سازی و پردازش...'
                  : 'SYNCHRONIZING...'
                : isFa
                  ? 'آماده دریافت فرمان — با صدا لمس کنید'
                  : 'STANDBY — TAP CORE OR SPEAK'}
          </p>
          <p className="text-[11px] text-slate-500 dark:text-sky-200/50 mt-1">
            {settings.internetConnected
              ? cloudConfigured
                ? isFa
                  ? 'شبکه متصل · ابر آماده · حریم خصوصی محلی پیش‌فرض'
                  : 'Network on · Cloud ready · Local privacy by default'
                : isFa
                  ? 'شبکه متصل (ابر پیکربندی نشده) · پردازش محلی فعال'
                  : 'Network on (Cloud unconfigured) · Local execution active'
              : isFa
                ? 'کاملاً آفلاین · هیچ داده‌ای از دستگاه خارج نمی‌شود'
                : 'Strictly offline · Zero data leaves the device'}
          </p>

          {voiceNotice && (
            <p className="mt-2.5 text-xs text-amber-700 dark:text-amber-300 max-w-md">{voiceNotice}</p>
          )}
        </div>

        {/* Hairline Command Composer Dock */}
        <form
          onSubmit={handleSubmit}
          className="relative z-10 w-full max-w-2xl mt-5 flex items-center gap-1.5 sm:gap-2 p-1.5 bg-slate-100/80 dark:bg-[#06101F]/90 border border-sky-700/30 dark:border-[#00E5FF]/35 focus-within:dark:border-[#00E5FF]/80 focus-within:dark:shadow-[0_0_22px_rgba(0,229,255,0.16)] transition-all"
        >
          <button
            type="button"
            onClick={handleVoiceTrigger}
            aria-label={isFa ? 'فرمان صوتی' : 'Voice command'}
            className={`min-h-[42px] min-w-[40px] flex items-center justify-center transition-colors shrink-0 ${
              listening
                ? 'bg-sky-600 dark:bg-[#00E5FF] text-white dark:text-[#040812]'
                : 'text-sky-700 dark:text-[#00E5FF]/85 hover:bg-sky-500/10'
            }`}
          >
            <Mic className="h-4 w-4" />
          </button>

          <input
            type="text"
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            aria-label={isFa ? 'فرمان یا سوال برای Jarvis' : 'Ask or command Jarvis'}
            placeholder={
              isFa
                ? 'فرمان خود را بنویسید...'
                : 'Speak or enter command...'
            }
            className="flex-1 min-w-0 min-h-[42px] px-1.5 sm:px-2 bg-transparent text-sm text-slate-900 dark:text-[#E6FAFF] placeholder:text-slate-400 dark:placeholder:text-sky-200/40 focus:outline-none"
          />

          <button
            type="submit"
            className="min-h-[42px] px-3 sm:px-4 bg-sky-700 dark:bg-[#00E5FF]/15 dark:border dark:border-[#00E5FF]/55 text-white dark:text-[#7DEFFF] text-xs font-medium hover:bg-sky-600 dark:hover:bg-[#00E5FF]/25 transition-colors flex items-center justify-center gap-1.5 sm:gap-2 whitespace-nowrap shrink-0"
          >
            <span>{isFa ? 'اجرا' : 'Execute'}</span>
            <ArrowIcon className="h-4 w-4" />
          </button>
        </form>
      </section>

      {/* Quick Capability Dock (Publish is one peer module among others) */}
      <section aria-label={isFa ? 'دسترسی سریع به قابلیت‌ها' : 'Quick capabilities'}>
        <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 gap-3">
          {quickCapabilities.map((cap) => {
            const Icon = cap.icon;
            return (
              <button
                key={cap.id}
                type="button"
                onClick={cap.action}
                className="relative min-h-[50px] px-4 py-3 bg-white dark:bg-[#060E1B] border border-slate-200 dark:border-[#00E5FF]/20 hover:border-sky-600/50 dark:hover:border-[#00E5FF]/60 hover:dark:bg-[#081529] text-start flex items-center gap-3 transition-colors group"
              >
                <span
                  aria-hidden="true"
                  className="pointer-events-none absolute top-0 start-0 h-2 w-2 border-t border-s border-transparent group-hover:dark:border-[#00E5FF]/80 transition-colors"
                />
                <Icon className="h-4 w-4 text-sky-700 dark:text-[#00E5FF] shrink-0" />
                <span className="text-xs font-medium text-slate-800 dark:text-sky-100/90 truncate">
                  {isFa ? cap.labelFa : cap.labelEn}
                </span>
              </button>
            );
          })}
        </div>
      </section>

      {/* Pending Confirmation Notice */}
      {pendingApprovals.length > 0 && (
        <section className="relative border border-amber-300/70 dark:border-amber-400/45 bg-amber-50/70 dark:bg-amber-950/20 px-5 py-3.5 flex flex-wrap items-center justify-between gap-3">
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

      {/* Two-Column HUD Operational Panels */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-stretch">
        <section className="relative lg:col-span-6 bg-white dark:bg-[#060E1B] border border-slate-200 dark:border-[#00E5FF]/18 p-5 flex flex-col">
          <span
            aria-hidden="true"
            className="pointer-events-none absolute top-0 start-0 h-3 w-3 border-t border-s border-sky-700/40 dark:border-[#00E5FF]/60"
          />
          <span
            aria-hidden="true"
            className="pointer-events-none absolute bottom-0 end-0 h-3 w-3 border-b border-e border-sky-700/40 dark:border-[#00E5FF]/60"
          />
          <div className="flex items-center justify-between gap-3 mb-4 pb-2.5 border-b border-slate-100 dark:border-[#00E5FF]/12">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-[#E6FAFF]">
              {isFa ? 'یادآورها و کارهای مهم امروز' : "Today's Reminders & Tasks"}
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('calendar')}
              className="text-xs font-medium text-sky-700 dark:text-[#00E5FF] hover:underline whitespace-nowrap shrink-0"
            >
              {isFa ? 'تقویم' : 'Calendar'}
            </button>
          </div>

          <div className="divide-y divide-slate-100 dark:divide-[#00E5FF]/10 flex-1">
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
                        : 'text-slate-900 dark:text-sky-50'
                    }`}
                  >
                    {rem.title}
                  </p>
                  <p className="text-xs text-slate-500 dark:text-sky-200/55 mt-0.5 tabular-nums">
                    {formatDateTime(rem.datetime, settings.locale)}
                    <span aria-hidden="true"> · </span>
                    <bdi className="font-mono text-[11px]">{rem.source}</bdi>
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

        <section className="relative lg:col-span-6 bg-white dark:bg-[#060E1B] border border-slate-200 dark:border-[#00E5FF]/18 p-5 flex flex-col">
          <span
            aria-hidden="true"
            className="pointer-events-none absolute top-0 start-0 h-3 w-3 border-t border-s border-sky-700/40 dark:border-[#00E5FF]/60"
          />
          <span
            aria-hidden="true"
            className="pointer-events-none absolute bottom-0 end-0 h-3 w-3 border-b border-e border-sky-700/40 dark:border-[#00E5FF]/60"
          />
          <div className="flex items-center justify-between gap-3 mb-4 pb-2.5 border-b border-slate-100 dark:border-[#00E5FF]/12">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-[#E6FAFF]">
              {isFa ? 'فعالیت‌های اخیر دستیار' : 'Recent Assistant Activity'}
            </h3>
            <button
              type="button"
              onClick={() => onNavigate('capabilities')}
              className="text-xs font-medium text-sky-700 dark:text-[#00E5FF] hover:underline whitespace-nowrap shrink-0"
            >
              {isFa ? 'مشاهده لاگ‌ها' : 'View logs'}
            </button>
          </div>

          <div className="divide-y divide-slate-100 dark:divide-[#00E5FF]/10 flex-1">
            {recentActivity.map((log) => (
              <div key={log.id} className="py-3 first:pt-0 last:pb-0 flex items-start justify-between gap-3">
                <div className="min-w-0">
                  <p className="text-sm text-slate-900 dark:text-sky-50 truncate">{log.label}</p>
                  <p className="text-xs text-slate-500 dark:text-sky-200/55 mt-0.5">
                    <span dir="ltr" className="font-mono">{log.riskLevel}</span>
                    <span aria-hidden="true"> · </span>
                    <span className="tabular-nums">{formatDateTime(log.timestamp, settings.locale)}</span>
                  </p>
                </div>
                <span
                  dir="ltr"
                  className={`font-mono text-[11px] uppercase tracking-wider whitespace-nowrap shrink-0 ${
                    log.status === 'blocked' || log.status === 'denied'
                      ? 'text-rose-600 dark:text-rose-400'
                      : log.status === 'confirmed'
                        ? 'text-emerald-600 dark:text-emerald-400'
                        : 'text-sky-700 dark:text-[#00E5FF]/80'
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
