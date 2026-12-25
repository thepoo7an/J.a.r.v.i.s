import { useState, type FormEvent } from 'react';
import { Plus, Search, Trash2 } from 'lucide-react';
import type { Locale, MemoryItem, MemoryLayer } from '../types';
import { filterMemories, retrieveRelevantMemories } from '../domain/memory';
import { formatDateTime, formatMemoryLayer } from '../utils/format';

interface MemoryViewProps {
  memories: MemoryItem[];
  memoryCaptureEnabled: boolean;
  locale: Locale;
  onToggleGlobalCapture: (enabled: boolean) => void;
  onAddMemory: (input: {
    layer: MemoryLayer;
    topic: string;
    content: string;
    keywords: string[];
  }) => void;
  onToggleConsent: (id: string) => void;
  onDeleteMemory: (id: string) => void;
}

const LAYERS: Array<'all' | MemoryLayer> = ['all', 'short_term', 'long_term', 'episodic', 'semantic'];

export function MemoryView({
  memories,
  memoryCaptureEnabled,
  locale,
  onToggleGlobalCapture,
  onAddMemory,
  onToggleConsent,
  onDeleteMemory,
}: MemoryViewProps) {
  const isFa = locale === 'fa';
  const [layer, setLayer] = useState<'all' | MemoryLayer>('all');
  const [query, setQuery] = useState('');
  const [simQuery, setSimQuery] = useState('');
  const [newLayer, setNewLayer] = useState<MemoryLayer>('long_term');
  const [topic, setTopic] = useState('');
  const [content, setContent] = useState('');
  const [keywordsRaw, setKeywordsRaw] = useState('');

  const filtered = filterMemories(memories, layer, query);
  const retrieved = retrieveRelevantMemories(simQuery, memories, 3);

  const handleAdd = (e: FormEvent) => {
    e.preventDefault();
    if (!topic.trim() || !content.trim()) return;
    onAddMemory({
      layer: newLayer,
      topic: topic.trim(),
      content: content.trim(),
      keywords: keywordsRaw
        .split(/[,،]+/)
        .map((k) => k.trim())
        .filter(Boolean),
    });
    setTopic('');
    setContent('');
    setKeywordsRaw('');
  };

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      {/* Privacy policy control header */}
      <section className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-5 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">
            {isFa ? 'سیاست کنترل حافظه چهارلایه' : 'Four-Layer Memory Consent Policy'}
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
            {memoryCaptureEnabled
              ? isFa
                ? 'هر پیامی به‌صورت خودکار وارد حافظه بلندمدت نمی‌شود. فقط موارد دارای رضایت در Prompt بازیابی می‌شوند.'
                : 'Not every message is stored automatically. Only consented items are eligible for retrieval.'
              : isFa
                ? 'ثبت حافظه جدید از گفتگو متوقف است؛ تمام حافظه‌های ذخیره‌شده فعلی حفظ شده‌اند.'
                : 'New assistant memory capture is paused; all existing stored memories are preserved.'}
          </p>
        </div>
        <label className="flex items-center gap-2.5 text-sm font-medium text-slate-700 dark:text-slate-200 cursor-pointer">
          <input
            type="checkbox"
            checked={memoryCaptureEnabled}
            onChange={(e) => onToggleGlobalCapture(e.target.checked)}
            className="h-4 w-4 accent-blue-600"
          />
          <span>{isFa ? 'پیشنهاد ذخیره حافظه فعال' : 'Memory capture enabled'}</span>
        </label>
      </section>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        <div className="lg:col-span-8 space-y-4">
          <div className="flex flex-col sm:flex-row gap-3 items-stretch sm:items-center justify-between">
            <div className="relative flex-1">
              <Search className="h-4 w-4 text-slate-400 absolute top-1/2 -translate-y-1/2 start-3.5" />
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                aria-label={isFa ? 'جستجو در حافظه' : 'Search memory items'}
                placeholder={isFa ? 'جستجو در موضوع یا کلیدواژه...' : 'Search topic or keyword...'}
                className="w-full min-h-[42px] ps-10 pe-3 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#111827] text-sm text-slate-900 dark:text-white"
              />
            </div>

            <div className="flex flex-wrap items-center gap-1 p-1 bg-slate-100 dark:bg-slate-800/80 rounded-lg">
              {LAYERS.map((l) => (
                <button
                  key={l}
                  type="button"
                  onClick={() => setLayer(l)}
                  className={`px-2.5 py-1.5 text-xs font-medium rounded-md whitespace-nowrap shrink-0 ${
                    layer === l
                      ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                      : 'text-slate-600 dark:text-slate-300'
                  }`}
                >
                  {l === 'all' ? (isFa ? 'همه' : 'All') : formatMemoryLayer(l, locale)}
                </button>
              ))}
            </div>
          </div>

          <div className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800/80">
            {filtered.map((item) => (
              <article key={item.id} className="p-5 space-y-2">
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <p className="text-xs text-slate-500 dark:text-slate-400">
                      {formatMemoryLayer(item.layer, locale)}
                      <span aria-hidden="true"> · </span>
                      <span className="tabular-nums">{formatDateTime(item.updatedAt, locale)}</span>
                      <span aria-hidden="true"> · </span>
                      <span
                        className={
                          item.consentGranted
                            ? 'text-emerald-700 dark:text-emerald-400'
                            : 'text-amber-700 dark:text-amber-400'
                        }
                      >
                        {item.consentGranted
                          ? isFa
                            ? 'مجاز برای بازیابی'
                            : 'Consented'
                          : isFa
                            ? 'غیرفعال در بازیابی'
                            : 'Excluded'}
                      </span>
                    </p>
                    <h3 className="text-sm font-semibold text-slate-900 dark:text-white mt-0.5">
                      {item.topic}
                    </h3>
                  </div>

                  <div className="flex items-center gap-2 shrink-0">
                    <button
                      type="button"
                      onClick={() => onToggleConsent(item.id)}
                      className="text-xs px-2.5 py-1 rounded-md border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 whitespace-nowrap"
                    >
                      {item.consentGranted
                        ? isFa
                          ? 'محدود کردن'
                          : 'Exclude'
                        : isFa
                          ? 'اجازه بازیابی'
                          : 'Allow'}
                    </button>
                    <button
                      type="button"
                      onClick={() => onDeleteMemory(item.id)}
                      aria-label={isFa ? `حذف ${item.topic}` : `Delete ${item.topic}`}
                      className="p-1.5 rounded-md text-slate-400 hover:text-rose-600 dark:hover:text-rose-400 hover:bg-slate-100 dark:hover:bg-slate-800"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>

                <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                  {item.content}
                </p>

                {item.keywords.length > 0 && (
                  <p className="text-xs text-slate-500 dark:text-slate-400">
                    {item.keywords.join(' · ')}
                  </p>
                )}
              </article>
            ))}

            {filtered.length === 0 && (
              <p className="p-8 text-sm text-center text-slate-500 dark:text-slate-400">
                {isFa ? 'موردی در حافظه یافت نشد.' : 'No memory items match your filter.'}
              </p>
            )}
          </div>
        </div>

        <div className="lg:col-span-4 space-y-5">
          {/* Add memory form */}
          <form
            onSubmit={handleAdd}
            className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-5 space-y-3"
          >
            <h3 className="text-sm font-semibold text-slate-900 dark:text-white">
              {isFa ? 'افزودن حافظه ساختاریافته' : 'Add Structured Memory'}
            </h3>

            <select
              value={newLayer}
              onChange={(e) => setNewLayer(e.target.value as MemoryLayer)}
              aria-label={isFa ? 'لایه حافظه' : 'Memory layer'}
              className="w-full min-h-[40px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
            >
              <option value="short_term">{formatMemoryLayer('short_term', locale)}</option>
              <option value="long_term">{formatMemoryLayer('long_term', locale)}</option>
              <option value="episodic">{formatMemoryLayer('episodic', locale)}</option>
              <option value="semantic">{formatMemoryLayer('semantic', locale)}</option>
            </select>

            <input
              type="text"
              value={topic}
              onChange={(e) => setTopic(e.target.value)}
              placeholder={isFa ? 'موضوع...' : 'Topic...'}
              className="w-full min-h-[40px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
            />

            <textarea
              rows={3}
              value={content}
              onChange={(e) => setContent(e.target.value)}
              placeholder={isFa ? 'محتوای دقیق...' : 'Structured content...'}
              className="w-full p-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
            />

            <input
              type="text"
              value={keywordsRaw}
              onChange={(e) => setKeywordsRaw(e.target.value)}
              placeholder={isFa ? 'کلیدواژه‌ها (با کاما)' : 'Keywords (comma separated)'}
              className="w-full min-h-[40px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
            />

            <button
              type="submit"
              className="w-full min-h-[40px] rounded-lg bg-slate-900 dark:bg-blue-600 text-white text-xs font-medium hover:bg-slate-800 dark:hover:bg-blue-500 flex items-center justify-center gap-1.5"
            >
              <Plus className="h-3.5 w-3.5" />
              <span>{isFa ? 'ذخیره در حافظه محلی' : 'Save to Local Memory'}</span>
            </button>
          </form>

          {/* Selective retrieval tester */}
          <div className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-5 space-y-3">
            <h3 className="text-sm font-semibold text-slate-900 dark:text-white">
              {isFa ? 'آزمایش بازیابی انتخابی (Top 3)' : 'Selective Retrieval Tester'}
            </h3>
            <p className="text-xs text-slate-500 dark:text-slate-400">
              {isFa
                ? 'بررسی کنید برای یک درخواست نمونه کدام موارد به Prompt اضافه می‌شوند.'
                : 'Preview which consented items are injected for a given query.'}
            </p>
            <input
              type="text"
              value={simQuery}
              onChange={(e) => setSimQuery(e.target.value)}
              placeholder={isFa ? 'مثلاً: publish offline یا رم گوشی' : 'e.g. publish offline or benchmark'}
              className="w-full min-h-[40px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
            />
            {simQuery.trim() && (
              <div className="space-y-2 pt-1">
                {retrieved.map((m) => (
                  <div
                    key={m.id}
                    className="p-3 rounded-lg bg-slate-50 dark:bg-[#0B0F17] border border-slate-200 dark:border-slate-800 text-xs"
                  >
                    <p className="font-semibold text-slate-900 dark:text-white">{m.topic}</p>
                    <p className="text-slate-600 dark:text-slate-400 mt-0.5">{m.content}</p>
                  </div>
                ))}
                {retrieved.length === 0 && (
                  <p className="text-xs text-slate-500 dark:text-slate-400">
                    {isFa ? 'مورد مرتبط مجاز یافت نشد.' : 'No consented memory matched.'}
                  </p>
                )}
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
