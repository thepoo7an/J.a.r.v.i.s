import { useState } from 'react';
import { Volume2, Square } from 'lucide-react';
import type { ActionLogEntry, DevicePermission, Locale, RiskLevel, VoiceConfig } from '../types';
import { RISK_MATRIX } from '../data/architectureSpec';
import { formatDateTime } from '../utils/format';

interface DeviceControlViewProps {
  permissions: DevicePermission[];
  actionLogs: ActionLogEntry[];
  voice: VoiceConfig;
  locale: Locale;
  onTogglePermission: (id: DevicePermission['id']) => void;
  onRunTestAction: (actionId: string, label: string, riskLevel: RiskLevel, requiresAccessibility: boolean) => void;
  onUpdateVoice: (patch: Partial<VoiceConfig>) => void;
}

export function DeviceControlView({
  permissions,
  actionLogs,
  voice,
  locale,
  onTogglePermission,
  onRunTestAction,
  onUpdateVoice,
}: DeviceControlViewProps) {
  const isFa = locale === 'fa';
  const [speaking, setSpeaking] = useState(false);

  const accessibilityGranted = permissions.find((p) => p.id === 'accessibility')?.granted ?? false;

  const handleTestTts = () => {
    if (!('speechSynthesis' in window)) return;
    window.speechSynthesis.cancel();
    const utterance = new SpeechSynthesisUtterance(
      isFa
        ? 'سلام، سیستم صوتی محلی Publish و Jarvis آماده است.'
        : 'Hello, local speech output for Publish and Jarvis is ready.'
    );
    utterance.lang = isFa ? 'fa-IR' : 'en-US';
    utterance.rate = voice.ttsRate;
    utterance.volume = voice.ttsVolume / 100;
    utterance.onend = () => setSpeaking(false);
    utterance.onerror = () => setSpeaking(false);
    setSpeaking(true);
    window.speechSynthesis.speak(utterance);
  };

  const handleStopTts = () => {
    if ('speechSynthesis' in window) window.speechSynthesis.cancel();
    setSpeaking(false);
  };

  const testActions: Array<{
    id: string;
    fa: string;
    en: string;
    risk: RiskLevel;
    requiresAccessibility: boolean;
  }> = [
    {
      id: 'read_status',
      fa: 'خواندن اطلاعات عمومی برنامه',
      en: 'Read general app status',
      risk: 'L0',
      requiresAccessibility: false,
    },
    {
      id: 'open_app',
      fa: 'باز کردن اپلیکیشن (Native Intent)',
      en: 'Open external app (Intent)',
      risk: 'L1',
      requiresAccessibility: false,
    },
    {
      id: 'ui_click',
      fa: 'کلیک روی عنصر صفحه (Accessibility)',
      en: 'Tap UI node (Accessibility)',
      risk: 'L2',
      requiresAccessibility: true,
    },
    {
      id: 'schedule_publish',
      fa: 'ارسال یا انتشار محتوا',
      en: 'Send message / publish content',
      risk: 'L3',
      requiresAccessibility: false,
    },
    {
      id: 'security_change',
      fa: 'حذف مهم یا تغییر امنیتی',
      en: 'Critical delete / security change',
      risk: 'L4',
      requiresAccessibility: false,
    },
  ];

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        {/* Permissions */}
        <section className="lg:col-span-7 rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-6 space-y-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900 dark:text-white">
              {isFa ? 'مجوزهای اندروید و کنترل دسترسی' : 'Android Permissions & Access'}
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
              {isFa
                ? 'سرویس‌های حساس Accessibility و MediaProjection به‌صورت پیش‌فرض خاموش هستند و فعال‌سازی صریح می‌خواهند.'
                : 'Sensitive Accessibility and MediaProjection controls default to off and require explicit opt-in.'}
            </p>
          </div>

          <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
            {permissions.map((perm) => (
              <label
                key={perm.id}
                className="py-3.5 first:pt-0 last:pb-0 flex items-start justify-between gap-4 cursor-pointer"
              >
                <div className="min-w-0">
                  <p className="text-sm font-medium text-slate-900 dark:text-white">
                    {isFa ? perm.nameFa : perm.nameEn}
                    <span className="ms-2 text-xs font-mono text-slate-500 dark:text-slate-400">
                      {perm.riskLevel}
                    </span>
                  </p>
                  <p className="text-xs text-slate-600 dark:text-slate-400 mt-0.5 leading-relaxed">
                    {isFa ? perm.descriptionFa : perm.descriptionEn}
                  </p>
                </div>
                <input
                  type="checkbox"
                  checked={perm.granted}
                  onChange={() => onTogglePermission(perm.id)}
                  className="mt-1 h-4 w-4 accent-blue-600 shrink-0"
                />
              </label>
            ))}
          </div>
        </section>

        {/* Voice System Configuration */}
        <section className="lg:col-span-5 rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-6 space-y-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900 dark:text-white">
              {isFa ? 'پیکربندی سیستم صوتی' : 'Voice System Config'}
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
              {isFa
                ? 'پردازش Wake Word، STT و TTS محلی است. به دلیل محدودیت Android while-in-use، Push-to-Talk مسیر همیشه قابل اتکاست.'
                : 'Wake word, STT, and TTS run locally. Push-to-Talk remains the most reliable path under Android background mic limits.'}
            </p>
          </div>

          <div className="space-y-4 text-xs">
            <label className="flex items-center justify-between text-slate-700 dark:text-slate-200">
              <span>{isFa ? `فعال‌سازی عبارت «${voice.wakeWord}»` : `Enable "${voice.wakeWord}"`}</span>
              <input
                type="checkbox"
                checked={voice.wakeWordEnabled}
                onChange={(e) => onUpdateVoice({ wakeWordEnabled: e.target.checked })}
                className="h-4 w-4 accent-blue-600"
              />
            </label>

            <label className="block space-y-1 text-slate-700 dark:text-slate-200">
              <div className="flex justify-between">
                <span>{isFa ? 'حساسیت Wake Word' : 'Wake Word sensitivity'}</span>
                <span className="font-mono tabular-nums">{voice.sensitivity}%</span>
              </div>
              <input
                type="range"
                min={20}
                max={95}
                value={voice.sensitivity}
                onChange={(e) => onUpdateVoice({ sensitivity: Number(e.target.value) })}
                className="w-full accent-blue-600"
              />
            </label>

            <label className="block space-y-1 text-slate-700 dark:text-slate-200">
              <span>{isFa ? 'زبان تشخیص گفتار (STT)' : 'Speech-to-Text language'}</span>
              <select
                value={voice.sttLanguage}
                onChange={(e) =>
                  onUpdateVoice({ sttLanguage: e.target.value as VoiceConfig['sttLanguage'] })
                }
                className="w-full min-h-[40px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
              >
                <option value="auto">{isFa ? 'تشخیص خودکار فارسی/انگلیسی' : 'Auto (Persian / English)'}</option>
                <option value="fa">{isFa ? 'فارسی' : 'Persian'}</option>
                <option value="en">{isFa ? 'انگلیسی' : 'English'}</option>
              </select>
            </label>

            <label className="block space-y-1 text-slate-700 dark:text-slate-200">
              <div className="flex justify-between">
                <span>{isFa ? 'سرعت پاسخ صوتی (TTS)' : 'TTS speech rate'}</span>
                <span className="font-mono tabular-nums">{voice.ttsRate.toFixed(1)}x</span>
              </div>
              <input
                type="range"
                min={0.7}
                max={1.4}
                step={0.1}
                value={voice.ttsRate}
                onChange={(e) => onUpdateVoice({ ttsRate: Number(e.target.value) })}
                className="w-full accent-blue-600"
              />
            </label>

            <label className="block space-y-1 text-slate-700 dark:text-slate-200">
              <div className="flex justify-between">
                <span>{isFa ? 'بلندی صدا' : 'TTS volume'}</span>
                <span className="font-mono tabular-nums">{voice.ttsVolume}%</span>
              </div>
              <input
                type="range"
                min={10}
                max={100}
                value={voice.ttsVolume}
                onChange={(e) => onUpdateVoice({ ttsVolume: Number(e.target.value) })}
                className="w-full accent-blue-600"
              />
            </label>

            <div className="flex items-center gap-2 pt-2">
              <button
                type="button"
                onClick={handleTestTts}
                className="flex-1 min-h-[40px] rounded-lg bg-slate-900 dark:bg-blue-600 text-white text-xs font-medium hover:bg-slate-800 dark:hover:bg-blue-500 flex items-center justify-center gap-1.5"
              >
                <Volume2 className="h-4 w-4" />
                <span>{isFa ? 'تست صدای خروجی' : 'Test Speech Output'}</span>
              </button>
              {speaking && (
                <button
                  type="button"
                  onClick={handleStopTts}
                  aria-label={isFa ? 'توقف فوری صدا' : 'Stop speech immediately'}
                  className="min-h-[40px] px-3 rounded-lg border border-rose-300 dark:border-rose-800 text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/50"
                >
                  <Square className="h-4 w-4" />
                </button>
              )}
            </div>
          </div>
        </section>
      </div>

      {/* Risk Levels Matrix & Action Tester */}
      <section className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-6 space-y-5">
        <div>
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">
            {isFa ? 'ماتریس سطوح ریسک اقدامات (DeviceAction Contract)' : 'Action Risk Levels Matrix'}
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
            {isFa
              ? 'هر ابزار گوشی از سه متد validate، execute و riskLevel پیروی می‌کند و نتیجه آن راستی‌آزمایی می‌شود.'
              : 'Every device tool implements validate, execute, and riskLevel with post-execution verification.'}
          </p>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-slate-200 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400">
                <th className="text-start py-2.5 pe-4 font-medium">{isFa ? 'سطح' : 'Level'}</th>
                <th className="text-start py-2.5 pe-4 font-medium">{isFa ? 'نوع عملیات' : 'Action Type'}</th>
                <th className="text-start py-2.5 pe-4 font-medium">{isFa ? 'سیاست مجوز' : 'Approval Policy'}</th>
                <th className="text-end py-2.5 font-medium">{isFa ? 'آزمایش' : 'Simulate'}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800/80">
              {RISK_MATRIX.map((row, idx) => {
                const action = testActions[idx];
                const blocked = action.requiresAccessibility && !accessibilityGranted;
                return (
                  <tr key={row.level}>
                    <td className="py-3 pe-4 font-mono text-xs font-semibold text-slate-900 dark:text-white">
                      {row.level}
                    </td>
                    <td className="py-3 pe-4 text-slate-700 dark:text-slate-200">
                      {isFa ? row.fa : row.en}
                    </td>
                    <td className="py-3 pe-4 text-xs text-slate-500 dark:text-slate-400">
                      {isFa ? row.policyFa : row.policyEn}
                    </td>
                    <td className="py-3 text-end">
                      <button
                        type="button"
                        onClick={() =>
                          onRunTestAction(
                            action.id,
                            isFa ? action.fa : action.en,
                            action.risk,
                            action.requiresAccessibility
                          )
                        }
                        className="px-3 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 whitespace-nowrap"
                      >
                        {blocked
                          ? isFa
                            ? 'بررسی (مسدود)'
                            : 'Test (Blocked)'
                          : isFa
                            ? 'اجرای آزمایشی'
                            : 'Run Check'}
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>

      {/* Immutable Action Audit Log */}
      <section className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-6 space-y-4">
        <h2 className="text-base font-semibold text-slate-900 dark:text-white">
          {isFa ? 'تاریخچه اقدامات ثبت‌شده (action_logs)' : 'Recorded Action Logs'}
        </h2>
        <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
          {actionLogs.map((log) => (
            <div key={log.id} className="py-3 first:pt-0 last:pb-0 flex flex-wrap items-center justify-between gap-3">
              <div>
                <p className="text-sm font-medium text-slate-900 dark:text-slate-100">{log.label}</p>
                <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                  <span className="font-mono">{log.actionId}</span>
                  <span aria-hidden="true"> · </span>
                  <span className="font-mono">{log.riskLevel}</span>
                  <span aria-hidden="true"> · </span>
                  {log.verification}
                </p>
              </div>
              <div className="text-end text-xs">
                <span
                  className={`font-medium ${
                    log.status === 'blocked' || log.status === 'denied'
                      ? 'text-rose-700 dark:text-rose-400'
                      : log.status === 'confirmed'
                        ? 'text-emerald-700 dark:text-emerald-400'
                        : 'text-slate-600 dark:text-slate-300'
                  }`}
                >
                  {log.status}
                </span>
                <p className="text-slate-400 tabular-nums mt-0.5">
                  {formatDateTime(log.timestamp, locale)}
                </p>
              </div>
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
