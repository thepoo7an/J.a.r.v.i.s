import { useState } from 'react';
import type {
  ActionLogEntry,
  BenchmarkTarget,
  DevicePermission,
  LocalModelSpec,
  Locale,
  RiskLevel,
  VoiceConfig,
} from '../types';
import { DeviceControlView } from './DeviceControlView';
import { ModelsView } from './ModelsView';

interface CapabilitiesViewProps {
  permissions: DevicePermission[];
  actionLogs: ActionLogEntry[];
  voice: VoiceConfig;
  models: LocalModelSpec[];
  benchmark: BenchmarkTarget;
  locale: Locale;
  onTogglePermission: (id: DevicePermission['id']) => void;
  onRunTestAction: (
    actionId: string,
    label: string,
    riskLevel: RiskLevel,
    requiresAccessibility: boolean
  ) => void;
  onUpdateVoice: (patch: Partial<VoiceConfig>) => void;
  onToggleModelInstall: (id: string) => void;
  onSetDefaultModel: (id: string) => void;
  onUpdateBenchmark: (patch: Partial<BenchmarkTarget>) => void;
}

export function CapabilitiesView({
  permissions,
  actionLogs,
  voice,
  models,
  benchmark,
  locale,
  onTogglePermission,
  onRunTestAction,
  onUpdateVoice,
  onToggleModelInstall,
  onSetDefaultModel,
  onUpdateBenchmark,
}: CapabilitiesViewProps) {
  const isFa = locale === 'fa';
  const [subTab, setSubTab] = useState<'device_voice' | 'models' | 'routines'>('device_voice');

  const plannedRoutines = [
    {
      id: 'rtn-morning',
      titleFa: 'خلاصه شروع روز',
      titleEn: 'Morning Briefing',
      detailFa: 'جمع‌بندی یادآورهای امروز، کارهای باز و زمان‌بندی‌های پیش‌رو به‌صورت آفلاین.',
      detailEn: 'Summarize today’s reminders, open tasks, and upcoming schedules offline.',
      risk: 'L0',
    },
    {
      id: 'rtn-publish-check',
      titleFa: 'یادآوری بازبینی قبل از انتشار',
      titleEn: 'Pre-Publish Review',
      detailFa: '۳۰ دقیقه قبل از هر زمان‌بندی ماژول Publish اعلان تایید بفرست.',
      detailEn: 'Trigger review notification 30 minutes before any Publish module schedule.',
      risk: 'L2',
    },
    {
      id: 'rtn-privacy-lock',
      titleFa: 'سیاست محافظت از حریم خصوصی شبانه',
      titleEn: 'Night Privacy Lock',
      detailFa: 'غیرفعال‌سازی موقت اتصال ابری و انتقال خودکار به مسیر کاملاً محلی.',
      detailEn: 'Automatically hold cloud routing and keep assistant interactions local-only.',
      risk: 'L1',
    },
  ];

  return (
    <div className="max-w-6xl mx-auto space-y-6 pb-20 lg:pb-6">
      <div className="flex flex-wrap items-center gap-1 p-1 w-fit rounded-lg bg-slate-100 dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80">
        <button
          type="button"
          onClick={() => setSubTab('device_voice')}
          className={`px-3.5 py-2 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
            subTab === 'device_voice'
              ? 'bg-white dark:bg-sky-500/20 text-slate-900 dark:text-sky-300 shadow-sm'
              : 'text-slate-600 dark:text-slate-400'
          }`}
        >
          {isFa ? 'کنترل گوشی و صدا' : 'Device & Voice'}
        </button>
        <button
          type="button"
          onClick={() => setSubTab('models')}
          className={`px-3.5 py-2 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
            subTab === 'models'
              ? 'bg-white dark:bg-sky-500/20 text-slate-900 dark:text-sky-300 shadow-sm'
              : 'text-slate-600 dark:text-slate-400'
          }`}
        >
          {isFa ? 'مدل‌های محلی و بنچمارک' : 'Local AI & Benchmarks'}
        </button>
        <button
          type="button"
          onClick={() => setSubTab('routines')}
          className={`px-3.5 py-2 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
            subTab === 'routines'
              ? 'bg-white dark:bg-sky-500/20 text-slate-900 dark:text-sky-300 shadow-sm'
              : 'text-slate-600 dark:text-slate-400'
          }`}
        >
          {isFa ? 'اتوماسیون و روتین‌ها' : 'Automation & Routines'}
        </button>
      </div>

      {subTab === 'device_voice' && (
        <DeviceControlView
          permissions={permissions}
          actionLogs={actionLogs}
          voice={voice}
          locale={locale}
          onTogglePermission={onTogglePermission}
          onRunTestAction={onRunTestAction}
          onUpdateVoice={onUpdateVoice}
        />
      )}

      {subTab === 'models' && (
        <ModelsView
          models={models}
          benchmark={benchmark}
          locale={locale}
          onToggleInstall={onToggleModelInstall}
          onSetDefault={onSetDefaultModel}
          onUpdateBenchmark={onUpdateBenchmark}
        />
      )}

      {subTab === 'routines' && (
        <section className="rounded-xl bg-white dark:bg-[#0D1321] border border-slate-200 dark:border-slate-800/80 p-6 space-y-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900 dark:text-white">
              {isFa ? 'روتین‌های پیشنهادی دستیار' : 'Planned Assistant Routines'}
            </h2>
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
              {isFa
                ? 'اجرای پس‌زمینه واقعی در نسخه بومی اندروید از طریق WorkManager و AlarmManager پیاده‌سازی می‌شود.'
                : 'Real background execution will run on native Android via WorkManager and AlarmManager.'}
            </p>
          </div>
          <div className="divide-y divide-slate-100 dark:divide-slate-800/70">
            {plannedRoutines.map((r) => (
              <div key={r.id} className="py-4 first:pt-0 last:pb-0 flex items-start justify-between gap-4">
                <div>
                  <h3 className="text-sm font-semibold text-slate-900 dark:text-white">
                    {isFa ? r.titleFa : r.titleEn}
                  </h3>
                  <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
                    {isFa ? r.detailFa : r.detailEn}
                  </p>
                </div>
                <span className="font-mono text-xs text-slate-500 dark:text-slate-400 shrink-0">
                  {r.risk}
                </span>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
