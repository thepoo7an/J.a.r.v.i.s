import { useState } from 'react';
import { Search } from 'lucide-react';
import type { Locale } from '../types';
import { ARCHITECTURE_LAYERS, PROJECT_MODULES, ROOM_TABLES } from '../data/architectureSpec';

interface ArchitectureViewProps {
  locale: Locale;
}

export function ArchitectureView({ locale }: ArchitectureViewProps) {
  const isFa = locale === 'fa';
  const [selectedLayerId, setSelectedLayerId] = useState<string>(ARCHITECTURE_LAYERS[1].id);
  const [tableQuery, setTableQuery] = useState('');
  const [subTab, setSubTab] = useState<'layers' | 'modules' | 'database'>('layers');

  const activeLayer =
    ARCHITECTURE_LAYERS.find((l) => l.id === selectedLayerId) ?? ARCHITECTURE_LAYERS[0];

  const filteredTables = ROOM_TABLES.filter((t) => {
    const q = tableQuery.trim().toLowerCase();
    if (!q) return true;
    return (
      t.name.toLowerCase().includes(q) ||
      t.domain.toLowerCase().includes(q) ||
      t.descFa.toLowerCase().includes(q) ||
      t.descEn.toLowerCase().includes(q)
    );
  });

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            {isFa
              ? 'نسخه ۱.۰ · پیشنهاد معماری · Android Native + Modular Hybrid AI'
              : 'Version 1.0 · Architecture Proposal · Native Android + Modular Hybrid AI'}
          </p>
          <h2 className="text-xl font-bold text-slate-900 dark:text-white mt-0.5">
            {isFa ? 'معماری کلان دستیار Jarvis' : 'Jarvis Master Architecture'}
          </h2>
        </div>

        <div className="flex items-center gap-1 p-1 bg-slate-100 dark:bg-slate-800/80 rounded-lg">
          <button
            type="button"
            onClick={() => setSubTab('layers')}
            className={`px-3.5 py-1.5 text-xs font-medium rounded-md whitespace-nowrap shrink-0 ${
              subTab === 'layers'
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-300'
            }`}
          >
            {isFa ? 'هفت لایه سیستم' : '7 System Layers'}
          </button>
          <button
            type="button"
            onClick={() => setSubTab('modules')}
            className={`px-3.5 py-1.5 text-xs font-medium rounded-md whitespace-nowrap shrink-0 ${
              subTab === 'modules'
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-300'
            }`}
          >
            {isFa ? 'ماژول‌های پروژه' : 'Project Modules'}
          </button>
          <button
            type="button"
            onClick={() => setSubTab('database')}
            className={`px-3.5 py-1.5 text-xs font-medium rounded-md whitespace-nowrap shrink-0 ${
              subTab === 'database'
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-300'
            }`}
          >
            {isFa ? `جداول Room (${ROOM_TABLES.length})` : `Room Schema (${ROOM_TABLES.length})`}
          </button>
        </div>
      </div>

      {subTab === 'layers' && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          <div className="lg:col-span-6 space-y-2">
            {ARCHITECTURE_LAYERS.map((layer) => {
              const selected = layer.id === selectedLayerId;
              return (
                <button
                  key={layer.id}
                  type="button"
                  onClick={() => setSelectedLayerId(layer.id)}
                  className={`w-full text-start p-4 rounded-xl border transition-colors flex items-center justify-between gap-4 ${
                    selected
                      ? 'bg-slate-900 dark:bg-blue-600 border-slate-900 dark:border-blue-600 text-white'
                      : 'bg-white dark:bg-[#111827] border-slate-200 dark:border-slate-800 text-slate-900 dark:text-slate-100 hover:border-slate-300 dark:hover:border-slate-700'
                  }`}
                >
                  <div className="min-w-0">
                    <p
                      className={`text-xs font-mono ${
                        selected ? 'text-white/75' : 'text-slate-500 dark:text-slate-400'
                      }`}
                    >
                      0{layer.order}
                    </p>
                    <p className="text-sm font-semibold truncate">
                      {isFa ? layer.titleFa : layer.titleEn}
                    </p>
                  </div>
                  <span
                    className={`text-xs tabular-nums whitespace-nowrap shrink-0 ${
                      selected ? 'text-white/80' : 'text-slate-500 dark:text-slate-400'
                    }`}
                  >
                    {layer.modules.length} {isFa ? 'مؤلفه' : 'parts'}
                  </span>
                </button>
              );
            })}
          </div>

          <section className="lg:col-span-6 rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-6 space-y-5">
            <div>
              <p className="text-xs font-mono text-slate-500 dark:text-slate-400">
                Layer 0{activeLayer.order} · {activeLayer.titleEn}
              </p>
              <h3 className="text-lg font-bold text-slate-900 dark:text-white mt-1">
                {isFa ? activeLayer.titleFa : activeLayer.titleEn}
              </h3>
            </div>

            <div className="space-y-2">
              <p className="text-xs font-medium text-slate-500 dark:text-slate-400">
                {isFa ? 'مسئولیت اصلی' : 'Primary Responsibility'}
              </p>
              <p className="text-sm text-slate-700 dark:text-slate-300 leading-relaxed">
                {isFa ? activeLayer.responsibilityFa : activeLayer.responsibilityEn}
              </p>
            </div>

            <div className="space-y-2 pt-4 border-t border-slate-100 dark:border-slate-800">
              <p className="text-xs font-medium text-slate-500 dark:text-slate-400">
                {isFa ? 'قانون کلیدی وابستگی و امنیت' : 'Dependency & Safety Rule'}
              </p>
              <p className="text-sm font-medium text-slate-900 dark:text-slate-100 leading-relaxed">
                {isFa ? activeLayer.keyRuleFa : activeLayer.keyRuleEn}
              </p>
            </div>

            <div className="space-y-2 pt-4 border-t border-slate-100 dark:border-slate-800">
              <p className="text-xs font-medium text-slate-500 dark:text-slate-400">
                {isFa ? 'زیرماژول‌ها' : 'Included Components'}
              </p>
              <p className="text-sm text-slate-700 dark:text-slate-300 leading-loose">
                {activeLayer.modules.join(' · ')}
              </p>
            </div>
          </section>
        </div>
      )}

      {subTab === 'modules' && (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {PROJECT_MODULES.map((mod) => (
            <section
              key={mod.group}
              className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-5 space-y-3"
            >
              <h3 dir="ltr" className="text-sm font-mono font-semibold text-slate-900 dark:text-white">
                {mod.group}
              </h3>
              <ul className="space-y-1.5 text-xs font-mono text-slate-600 dark:text-slate-300" dir="ltr">
                {mod.items.map((item) => (
                  <li key={item}>{item}</li>
                ))}
              </ul>
            </section>
          ))}
        </div>
      )}

      {subTab === 'database' && (
        <section className="space-y-4">
          <div className="relative max-w-md">
            <Search className="h-4 w-4 text-slate-400 absolute top-1/2 -translate-y-1/2 start-3.5" />
            <input
              type="search"
              value={tableQuery}
              onChange={(e) => setTableQuery(e.target.value)}
              aria-label={isFa ? 'جستجو در جدول‌های Room' : 'Filter Room tables'}
              placeholder={isFa ? 'جستجو در نام جدول یا دامنه...' : 'Search table name or domain...'}
              className="w-full min-h-[42px] ps-10 pe-3 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#111827] text-sm text-slate-900 dark:text-white"
            />
          </div>

          <div className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className="border-b border-slate-200 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400">
                  <th className="text-start py-3 px-4 font-medium">{isFa ? 'نام جدول' : 'Table Name'}</th>
                  <th className="text-start py-3 px-4 font-medium">{isFa ? 'دامنه' : 'Domain'}</th>
                  <th className="text-start py-3 px-4 font-medium">{isFa ? 'شرح' : 'Description'}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-slate-800/80">
                {filteredTables.map((t) => (
                  <tr key={t.name} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                    <td className="py-3 px-4 font-mono text-xs font-medium text-slate-900 dark:text-white whitespace-nowrap">
                      {t.name}
                    </td>
                    <td className="py-3 px-4 text-xs text-slate-500 dark:text-slate-400 whitespace-nowrap">
                      {t.domain}
                    </td>
                    <td className="py-3 px-4 text-xs text-slate-700 dark:text-slate-300">
                      {isFa ? t.descFa : t.descEn}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </div>
  );
}
