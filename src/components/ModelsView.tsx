import { useState } from 'react';
import type { BenchmarkTarget, LocalModelSpec, Locale } from '../types';
import { evaluateBenchmarkTargets, evaluateModelCompatibility } from '../domain/models';

interface ModelsViewProps {
  models: LocalModelSpec[];
  benchmark: BenchmarkTarget;
  locale: Locale;
  onToggleInstall: (id: string) => void;
  onSetDefault: (id: string) => void;
  onUpdateBenchmark: (patch: Partial<BenchmarkTarget>) => void;
}

export function ModelsView({
  models,
  benchmark,
  locale,
  onToggleInstall,
  onSetDefault,
  onUpdateBenchmark,
}: ModelsViewProps) {
  const isFa = locale === 'fa';
  const [catFilter, setCatFilter] = useState<'all' | LocalModelSpec['category']>('all');

  const checks = evaluateBenchmarkTargets(benchmark);
  const installedSizeGb = models
    .filter((m) => m.installed)
    .reduce((acc, m) => acc + m.sizeGb, 0);

  const visibleModels = models.filter((m) => catFilter === 'all' || m.category === catFilter);

  const categories: Array<{ id: typeof catFilter; label: string }> = [
    { id: 'all', label: isFa ? 'همه' : 'All' },
    { id: 'llm', label: 'LLM' },
    { id: 'stt', label: 'STT' },
    { id: 'tts', label: 'TTS' },
    { id: 'embedding', label: 'Embedding' },
    { id: 'wakeword', label: 'Wake Word' },
  ];

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      {/* Target Hardware Benchmark Panel */}
      <section className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-6 space-y-5">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              {benchmark.soc}
              <span aria-hidden="true"> · </span>
              {benchmark.ramGb}GB RAM
              <span aria-hidden="true"> · </span>
              {benchmark.freeStorageGb}GB {isFa ? 'فضای آزاد' : 'free storage'}
            </p>
            <h2 className="text-xl font-bold text-slate-900 dark:text-white mt-0.5">
              {benchmark.device}
            </h2>
          </div>
          <p className="text-xs text-slate-500 dark:text-slate-400 max-w-sm leading-relaxed">
            {isFa
              ? 'این مقادیر معیار پذیرش اولیه هستند؛ پشتیبانی واقعی NPU و فشار حرارتی باید روی دستگاه واقعی اندازه‌گیری شود.'
              : 'Initial acceptance targets only. Actual NPU support and thermal throttling must be measured on device.'}
          </p>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 pt-3 border-t border-slate-100 dark:border-slate-800">
          <label className="space-y-1.5 text-xs">
            <span className="text-slate-500 dark:text-slate-400">
              {isFa ? 'زمان تا اولین توکن (هدف < 5s)' : 'First Token Latency (target < 5s)'}
            </span>
            <input
              type="number"
              step={0.1}
              min={0.5}
              max={20}
              value={benchmark.firstTokenLatencySec}
              onChange={(e) =>
                onUpdateBenchmark({ firstTokenLatencySec: Number(e.target.value) || 0.5 })
              }
              className="w-full min-h-[40px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] font-mono tabular-nums text-sm text-slate-900 dark:text-white"
            />
            <span
              className={`block font-medium ${
                checks.latencyMeetsTarget
                  ? 'text-emerald-700 dark:text-emerald-400'
                  : 'text-amber-700 dark:text-amber-400'
              }`}
            >
              {checks.latencyMeetsTarget
                ? isFa
                  ? 'در محدوده هدف'
                  : 'Meets target'
                : isFa
                  ? 'بالاتر از هدف'
                  : 'Above target'}
            </span>
          </label>

          <label className="space-y-1.5 text-xs">
            <span className="text-slate-500 dark:text-slate-400">
              {isFa ? 'سرعت تولید (هدف >= 8 tok/s)' : 'Generation Speed (target >= 8 tok/s)'}
            </span>
            <input
              type="number"
              step={0.5}
              min={1}
              max={60}
              value={benchmark.generationTokPerSec}
              onChange={(e) =>
                onUpdateBenchmark({ generationTokPerSec: Number(e.target.value) || 1 })
              }
              className="w-full min-h-[40px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] font-mono tabular-nums text-sm text-slate-900 dark:text-white"
            />
            <span
              className={`block font-medium ${
                checks.speedMeetsTarget
                  ? 'text-emerald-700 dark:text-emerald-400'
                  : 'text-amber-700 dark:text-amber-400'
              }`}
            >
              {checks.speedMeetsTarget
                ? isFa
                  ? 'قابل قبول'
                  : 'Meets target'
                : isFa
                  ? 'نیاز به بهینه‌سازی'
                  : 'Below target'}
            </span>
          </label>

          <label className="space-y-1.5 text-xs">
            <span className="text-slate-500 dark:text-slate-400">
              {isFa ? 'اوج مصرف RAM (GB)' : 'Peak RAM Usage (GB)'}
            </span>
            <input
              type="number"
              step={0.2}
              min={1}
              max={12}
              value={benchmark.peakRamGb}
              onChange={(e) => onUpdateBenchmark({ peakRamGb: Number(e.target.value) || 1 })}
              className="w-full min-h-[40px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] font-mono tabular-nums text-sm text-slate-900 dark:text-white"
            />
            <span
              className={`block font-medium ${
                checks.ramHealthy
                  ? 'text-emerald-700 dark:text-emerald-400'
                  : 'text-rose-700 dark:text-rose-400'
              }`}
            >
              {checks.ramHealthy
                ? isFa
                  ? 'حاشیه امن حافظه'
                  : 'Healthy headroom'
                : isFa
                  ? 'فشار حافظه بالا'
                  : 'High RAM pressure'}
            </span>
          </label>

          <div className="space-y-1.5 text-xs">
            <span className="text-slate-500 dark:text-slate-400">
              {isFa ? 'حجم کل مدل‌های نصب‌شده' : 'Total Installed Footprint'}
            </span>
            <p className="min-h-[40px] flex items-center px-3 rounded-lg bg-slate-100 dark:bg-slate-800/70 font-mono tabular-nums text-sm font-semibold text-slate-900 dark:text-white">
              {installedSizeGb.toFixed(2)} GB / {benchmark.freeStorageGb} GB
            </p>
            <span className="block text-slate-500 dark:text-slate-400">
              {isFa ? 'هر مؤلفه مستقل نصب می‌شود' : 'Independent module updates'}
            </span>
          </div>
        </div>
      </section>

      {/* Model Registry */}
      <section className="space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">
            {isFa ? 'رجیستری مدل‌های محلی (Model Manager)' : 'Local Model Registry'}
          </h2>
          <div className="flex flex-wrap items-center gap-1 p-1 bg-slate-100 dark:bg-slate-800/80 rounded-lg">
            {categories.map((cat) => (
              <button
                key={cat.id}
                type="button"
                onClick={() => setCatFilter(cat.id)}
                className={`px-3 py-1.5 text-xs font-medium rounded-md whitespace-nowrap shrink-0 ${
                  catFilter === cat.id
                    ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-300'
                }`}
              >
                {cat.label}
              </button>
            ))}
          </div>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {visibleModels.map((model) => {
            const compat = evaluateModelCompatibility(model, models, benchmark);
            return (
              <article
                key={model.id}
                className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-5 flex flex-col gap-3"
              >
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-xs font-mono text-slate-500 dark:text-slate-400">
                      {model.category.toUpperCase()}
                      <span aria-hidden="true"> · </span>
                      {model.runtime}
                      <span aria-hidden="true"> · </span>
                      {model.quantization}
                    </p>
                    <h3 className="text-sm font-semibold text-slate-900 dark:text-white mt-0.5">
                      {model.name}
                    </h3>
                  </div>
                  <span
                    className={`text-xs font-medium whitespace-nowrap shrink-0 ${
                      compat.status === 'compatible'
                        ? 'text-emerald-700 dark:text-emerald-400'
                        : compat.status === 'tight'
                          ? 'text-amber-700 dark:text-amber-400'
                          : 'text-rose-700 dark:text-rose-400'
                    }`}
                  >
                    {compat.status === 'compatible'
                      ? isFa
                        ? 'سازگار'
                        : 'Compatible'
                      : compat.status === 'tight'
                        ? isFa
                          ? 'حساس به رم'
                          : 'Tight RAM'
                        : isFa
                          ? 'سنگین برای دستگاه'
                          : 'Heavy'}
                  </span>
                </div>

                <p className="text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
                  {isFa ? model.notesFa : model.notesEn}
                </p>

                <p className="text-xs text-slate-500 dark:text-slate-400 font-mono tabular-nums">
                  {model.sizeGb} GB
                  <span aria-hidden="true"> · </span>
                  RAM {model.ramRequiredGb} GB
                  <span aria-hidden="true"> · </span>
                  SHA-256 {model.sha256Short}
                </p>

                <div className="mt-auto pt-2 flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={() => onToggleInstall(model.id)}
                    className={`px-3.5 py-2 rounded-lg text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                      model.installed
                        ? 'border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800'
                        : 'bg-slate-900 dark:bg-blue-600 text-white hover:bg-slate-800 dark:hover:bg-blue-500'
                    }`}
                  >
                    {model.installed
                      ? isFa
                        ? 'حذف مدل'
                        : 'Remove Model'
                      : isFa
                        ? 'نصب شبیه‌سازی‌شده'
                        : 'Install Model'}
                  </button>

                  {model.installed && !model.isDefault && (
                    <button
                      type="button"
                      onClick={() => onSetDefault(model.id)}
                      className="px-3.5 py-2 rounded-lg border border-blue-200 dark:border-blue-800 text-blue-700 dark:text-blue-400 text-xs font-medium hover:bg-blue-50 dark:hover:bg-blue-950/40 whitespace-nowrap shrink-0"
                    >
                      {isFa ? 'انتخاب پیش‌فرض' : 'Set Default'}
                    </button>
                  )}

                  {model.isDefault && model.installed && (
                    <span className="text-xs font-medium text-emerald-700 dark:text-emerald-400 ms-1">
                      {isFa ? 'پیش‌فرض فعال' : 'Active default'}
                    </span>
                  )}
                </div>
              </article>
            );
          })}
        </div>
      </section>
    </div>
  );
}
