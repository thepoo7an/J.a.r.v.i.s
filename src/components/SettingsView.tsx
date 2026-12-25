import { useState } from 'react';
import type { AppSettings, RouterMode } from '../types';
import { ArchitectureView } from './ArchitectureView';

interface SettingsViewProps {
  settings: AppSettings;
  onUpdateSettings: (patch: Partial<AppSettings>) => void;
}

export function SettingsView({ settings, onUpdateSettings }: SettingsViewProps) {
  const isFa = settings.locale === 'fa';
  const [tab, setTab] = useState<'general' | 'architecture'>('general');

  return (
    <div className="max-w-5xl mx-auto space-y-6 pb-20 lg:pb-6">
      <div className="flex items-center gap-1 p-1 w-fit rounded-lg bg-slate-100 dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80">
        <button
          type="button"
          onClick={() => setTab('general')}
          className={`px-3.5 py-2 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
            tab === 'general'
              ? 'bg-white dark:bg-sky-500/20 text-slate-900 dark:text-sky-300 shadow-sm'
              : 'text-slate-600 dark:text-slate-400'
          }`}
        >
          {isFa ? 'تنظیمات عمومی و حریم خصوصی' : 'General & Privacy'}
        </button>
        <button
          type="button"
          onClick={() => setTab('architecture')}
          className={`px-3.5 py-2 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
            tab === 'architecture'
              ? 'bg-white dark:bg-sky-500/20 text-slate-900 dark:text-sky-300 shadow-sm'
              : 'text-slate-600 dark:text-slate-400'
          }`}
        >
          {isFa ? 'معماری نسخه ۱.۰' : 'Architecture v1.0'}
        </button>
      </div>

      {tab === 'general' ? (
        <div className="space-y-5">
          <section className="rounded-xl bg-white dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80 p-6 space-y-4">
            <h2 className="text-base font-semibold text-slate-900 dark:text-white">
              {isFa ? 'زبان و ظاهر' : 'Language & Appearance'}
            </h2>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-sm">
              <label className="space-y-1.5 block">
                <span className="text-xs text-slate-500 dark:text-slate-400">
                  {isFa ? 'زبان رابط کاربری' : 'Interface Language'}
                </span>
                <select
                  value={settings.locale}
                  onChange={(e) =>
                    onUpdateSettings({ locale: e.target.value as AppSettings['locale'] })
                  }
                  className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#070B12] text-slate-900 dark:text-white"
                >
                  <option value="fa">فارسی (RTL)</option>
                  <option value="en">English (LTR)</option>
                </select>
              </label>

              <label className="space-y-1.5 block">
                <span className="text-xs text-slate-500 dark:text-slate-400">
                  {isFa ? 'تم نمایش' : 'Theme'}
                </span>
                <select
                  value={settings.theme}
                  onChange={(e) =>
                    onUpdateSettings({ theme: e.target.value as AppSettings['theme'] })
                  }
                  className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#070B12] text-slate-900 dark:text-white"
                >
                  <option value="dark">{isFa ? 'تیره (پیش‌فرض Jarvis)' : 'Dark (Jarvis Default)'}</option>
                  <option value="light">{isFa ? 'روشن' : 'Light'}</option>
                </select>
              </label>
            </div>
          </section>

          <section className="rounded-xl bg-white dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80 p-6 space-y-4">
            <h2 className="text-base font-semibold text-slate-900 dark:text-white">
              {isFa ? 'مسیریابی مدل و حریم خصوصی' : 'Model Routing & Privacy'}
            </h2>

            <label className="space-y-1.5 block text-sm max-w-xs">
              <span className="text-xs text-slate-500 dark:text-slate-400">
                {isFa ? 'حالت پیش‌فرض پردازش' : 'Default Processing Mode'}
              </span>
              <select
                value={settings.routerMode}
                onChange={(e) =>
                  onUpdateSettings({ routerMode: e.target.value as RouterMode })
                }
                className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#070B12] text-slate-900 dark:text-white"
              >
                <option value="auto">{isFa ? 'خودکار (Auto)' : 'Auto (Hybrid)'}</option>
                <option value="offline">{isFa ? 'آفلاین (Local-only)' : 'Offline (Local-only)'}</option>
                <option value="online">{isFa ? 'آنلاین (Cloud)' : 'Online (Cloud)'}</option>
              </select>
            </label>

            <div className="divide-y divide-slate-100 dark:divide-slate-800/70 pt-2">
              <label className="py-3 flex items-center justify-between gap-4 cursor-pointer text-sm">
                <span>
                  {isFa
                    ? 'اجازه ذخیره حافظه بلندمدت با تأیید'
                    : 'Allow consented long-term memory capture'}
                </span>
                <input
                  type="checkbox"
                  checked={settings.memoryCaptureEnabled}
                  onChange={(e) => onUpdateSettings({ memoryCaptureEnabled: e.target.checked })}
                  className="h-4 w-4 accent-sky-500"
                />
              </label>
              <label className="py-3 flex items-center justify-between gap-4 cursor-pointer text-sm">
                <span>
                  {isFa
                    ? 'اجازه ارسال اطلاعات حساس به مدل ابری'
                    : 'Allow sensitive data on cloud AI providers'}
                </span>
                <input
                  type="checkbox"
                  checked={settings.cloudConsentForSensitive}
                  onChange={(e) => onUpdateSettings({ cloudConsentForSensitive: e.target.checked })}
                  className="h-4 w-4 accent-sky-500"
                />
              </label>
              <label className="py-3 flex items-center justify-between gap-4 cursor-pointer text-sm">
                <div className="space-y-0.5">
                  <span className="block">
                    {isFa
                      ? 'تأیید خودکار اقدامات غیرحساس سطح L2'
                      : 'Auto-confirm non-sensitive L2 actions'}
                  </span>
                  <span className="block text-xs text-slate-500 dark:text-slate-400">
                    {isFa
                      ? 'اقدامات سطح L3 و L4 همیشه نیازمند تأیید صریح کاربر باقی می‌مانند.'
                      : 'L3 and L4 actions always require explicit user confirmation.'}
                  </span>
                </div>
                <input
                  type="checkbox"
                  checked={settings.l2AutoConfirm}
                  onChange={(e) => onUpdateSettings({ l2AutoConfirm: e.target.checked })}
                  className="h-4 w-4 accent-sky-500 shrink-0"
                />
              </label>
            </div>
          </section>

          <p className="text-xs text-slate-500 dark:text-slate-400 px-1 leading-relaxed">
            {isFa
              ? 'توجه: این محیط یک نمونه اولیه وب (Prototype) است. نسخه نهایی اندروید با Kotlin، Jetpack Compose و Room به‌صورت مستقل پیاده‌سازی می‌شود.'
              : 'Note: This workspace is a web prototype. The final Android product will be implemented natively with Kotlin, Jetpack Compose, and Room.'}
          </p>
        </div>
      ) : (
        <ArchitectureView locale={settings.locale} />
      )}
    </div>
  );
}
