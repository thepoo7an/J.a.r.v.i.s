import { useState, type FormEvent } from 'react';
import { Archive, CalendarPlus, Plus, RotateCcw, Search, X } from 'lucide-react';
import type {
  ContentItem,
  Locale,
  PlatformType,
  PublishHistoryEntry,
  PublishSchedule,
} from '../types';
import { filterContents } from '../domain/publish';
import { formatDateTime, formatPlatformLabel, formatStatusLabel } from '../utils/format';

interface PublishViewProps {
  contents: ContentItem[];
  schedules: PublishSchedule[];
  history: PublishHistoryEntry[];
  locale: Locale;
  onCreateContent: (input: {
    title: string;
    description: string;
    contentType: ContentItem['contentType'];
    tags: string[];
  }) => void;
  onAddSchedule: (input: {
    contentId: string;
    platform: PlatformType;
    scheduledAt: string;
    reminderOffsetMinutes: number;
    notes: string;
  }) => void;
  onArchiveContent: (contentId: string) => void;
  onRestoreContent: (contentId: string) => void;
}

const PLATFORMS: PlatformType[] = ['instagram', 'tiktok', 'youtube_shorts', 'x_twitter', 'linkedin'];

export function PublishView({
  contents,
  schedules,
  history,
  locale,
  onCreateContent,
  onAddSchedule,
  onArchiveContent,
  onRestoreContent,
}: PublishViewProps) {
  const isFa = locale === 'fa';
  const [tab, setTab] = useState<'library' | 'history'>('library');
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<
    'active' | 'draft' | 'ready' | 'scheduled' | 'published' | 'archived'
  >('active');
  const [showCreateForm, setShowCreateForm] = useState(false);
  const [scheduleTarget, setScheduleTarget] = useState<ContentItem | null>(null);

  // Create content state
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [contentType, setContentType] = useState<ContentItem['contentType']>('video_edit');
  const [tagsRaw, setTagsRaw] = useState('');
  const [formError, setFormError] = useState<string | null>(null);

  // Add schedule state
  const [platform, setPlatform] = useState<PlatformType>('instagram');
  const [scheduledDate, setScheduledDate] = useState('2026-12-30T19:00');
  const [reminderOffset, setReminderOffset] = useState(30);
  const [scheduleNotes, setScheduleNotes] = useState('');

  const filtered = filterContents(contents, query, statusFilter);

  const handleCreate = (e: FormEvent) => {
    e.preventDefault();
    if (!title.trim()) {
      setFormError(isFa ? 'عنوان محتوا الزامی است.' : 'Content title is required.');
      return;
    }
    const tags = tagsRaw
      .split(/[,،]+/)
      .map((t) => t.trim())
      .filter(Boolean);
    onCreateContent({
      title: title.trim(),
      description: description.trim(),
      contentType,
      tags: tags.length > 0 ? tags : ['draft'],
    });
    setTitle('');
    setDescription('');
    setTagsRaw('');
    setFormError(null);
    setShowCreateForm(false);
  };

  const handleSchedule = (e: FormEvent) => {
    e.preventDefault();
    if (!scheduleTarget || !scheduledDate) return;
    onAddSchedule({
      contentId: scheduleTarget.id,
      platform,
      scheduledAt: new Date(scheduledDate).toISOString(),
      reminderOffsetMinutes: Number(reminderOffset) || 30,
      notes: scheduleNotes.trim(),
    });
    setScheduleNotes('');
    setScheduleTarget(null);
  };

  const filterTabs: Array<{ id: typeof statusFilter; fa: string; en: string }> = [
    { id: 'active', fa: 'فعال', en: 'Active' },
    { id: 'scheduled', fa: 'زمان‌بندی‌شده', en: 'Scheduled' },
    { id: 'ready', fa: 'آماده', en: 'Ready' },
    { id: 'draft', fa: 'پیش‌نویس', en: 'Draft' },
    { id: 'archived', fa: 'بایگانی', en: 'Archived' },
  ];

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-1 p-1 bg-slate-100 dark:bg-slate-800/80 rounded-lg">
          <button
            type="button"
            onClick={() => setTab('library')}
            className={`px-3.5 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
              tab === 'library'
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-300'
            }`}
          >
            {isFa ? 'کتابخانه محتوا' : 'Content Library'}
          </button>
          <button
            type="button"
            onClick={() => setTab('history')}
            className={`px-3.5 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
              tab === 'history'
                ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-300'
            }`}
          >
            {isFa ? `تاریخچه انتشار (${history.length})` : `Publish History (${history.length})`}
          </button>
        </div>

        <button
          type="button"
          onClick={() => setShowCreateForm(true)}
          className="min-h-[40px] px-4 py-2 rounded-lg bg-slate-900 dark:bg-blue-600 text-white text-sm font-medium hover:bg-slate-800 dark:hover:bg-blue-500 transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
        >
          <Plus className="h-4 w-4" />
          <span>{isFa ? 'محتوای جدید' : 'New Content'}</span>
        </button>
      </div>

      {tab === 'library' ? (
        <>
          <div className="flex flex-col md:flex-row gap-3 items-stretch md:items-center justify-between">
            <div className="relative flex-1 max-w-md">
              <Search className="h-4 w-4 text-slate-400 absolute top-1/2 -translate-y-1/2 start-3.5" />
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                aria-label={isFa ? 'جستجو در محتواها' : 'Search content items'}
                placeholder={isFa ? 'جستجو در عنوان یا تگ‌ها...' : 'Search by title or tags...'}
                className="w-full min-h-[42px] ps-10 pe-3 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#111827] text-sm text-slate-900 dark:text-white"
              />
            </div>

            <div className="flex flex-wrap items-center gap-1 p-1 bg-slate-100 dark:bg-slate-800/80 rounded-lg">
              {filterTabs.map((ft) => (
                <button
                  key={ft.id}
                  type="button"
                  onClick={() => setStatusFilter(ft.id)}
                  className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                    statusFilter === ft.id
                      ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                      : 'text-slate-600 dark:text-slate-300'
                  }`}
                >
                  {isFa ? ft.fa : ft.en}
                </button>
              ))}
            </div>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            {filtered.map((item) => {
              const itemSchedules = schedules.filter((s) => s.contentId === item.id);
              return (
                <article
                  key={item.id}
                  className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 overflow-hidden flex flex-col"
                >
                  {item.thumbnailUri && (
                    <div className="aspect-[16/9] w-full bg-slate-100 dark:bg-slate-800 overflow-hidden">
                      <img
                        src={item.thumbnailUri}
                        alt={item.title}
                        referrerPolicy="no-referrer"
                        className="w-full h-full object-cover"
                      />
                    </div>
                  )}
                  <div className="p-5 flex-1 flex flex-col space-y-3">
                    <div>
                      <p className="text-xs text-slate-500 dark:text-slate-400 mb-1">
                        {formatStatusLabel(item.status, locale)}
                        <span aria-hidden="true"> · </span>
                        {item.contentType.replace('_', ' ')}
                        <span aria-hidden="true"> · </span>
                        {item.tags.join(' / ')}
                      </p>
                      <h3 className="text-base font-semibold text-slate-900 dark:text-white">
                        {item.title}
                      </h3>
                      <p className="text-sm text-slate-600 dark:text-slate-300 mt-1 leading-relaxed">
                        {item.description || (isFa ? 'بدون توضیحات' : 'No description provided.')}
                      </p>
                    </div>

                    {itemSchedules.length > 0 && (
                      <div className="pt-3 border-t border-slate-100 dark:border-slate-800 space-y-1.5">
                        <p className="text-xs font-medium text-slate-500 dark:text-slate-400">
                          {isFa ? 'برنامه‌های انتشار متصل' : 'Linked schedules'}
                        </p>
                        {itemSchedules.map((sch) => (
                          <div
                            key={sch.id}
                            className="flex items-center justify-between text-xs text-slate-700 dark:text-slate-300"
                          >
                            <span>
                              <bdi>{formatPlatformLabel(sch.platform)}</bdi>
                              <span aria-hidden="true"> · </span>
                              <span className="tabular-nums">
                                {formatDateTime(sch.scheduledAt, locale)}
                              </span>
                            </span>
                            <span dir="ltr" className="text-slate-500 dark:text-slate-400 tabular-nums inline-block">
                              -{sch.reminderOffsetMinutes}m
                            </span>
                          </div>
                        ))}
                      </div>
                    )}

                    <div className="pt-3 mt-auto flex flex-wrap items-center gap-2">
                      {!item.archived ? (
                        <>
                          <button
                            type="button"
                            onClick={() => setScheduleTarget(item)}
                            className="px-3.5 py-2 rounded-lg bg-slate-900 dark:bg-blue-600 text-white text-xs font-medium hover:bg-slate-800 dark:hover:bg-blue-500 transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
                          >
                            <CalendarPlus className="h-3.5 w-3.5" />
                            <span>{isFa ? 'افزودن زمان‌بندی' : 'Add Schedule'}</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => onArchiveContent(item.id)}
                            aria-label={
                              isFa ? `بایگانی ${item.title}` : `Archive ${item.title}`
                            }
                            className="px-3.5 py-2 rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 text-xs font-medium hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
                          >
                            <Archive className="h-3.5 w-3.5" />
                            <span>{isFa ? 'بایگانی (امن)' : 'Soft Archive'}</span>
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          onClick={() => onRestoreContent(item.id)}
                          aria-label={
                            isFa ? `بازیابی ${item.title}` : `Restore ${item.title}`
                          }
                          className="px-3.5 py-2 rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 text-xs font-medium hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
                        >
                          <RotateCcw className="h-3.5 w-3.5" />
                          <span>{isFa ? 'بازیابی به پیش‌نویس' : 'Restore to Draft'}</span>
                        </button>
                      )}
                    </div>
                  </div>
                </article>
              );
            })}
          </div>

          {filtered.length === 0 && (
            <div className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-10 text-center space-y-3">
              <p className="text-sm text-slate-600 dark:text-slate-300">
                {isFa ? 'محتوایی با این فیلتر پیدا نشد.' : 'No content matches this filter.'}
              </p>
              <button
                type="button"
                onClick={() => {
                  setQuery('');
                  setStatusFilter('active');
                }}
                className="px-4 py-2 rounded-lg border border-slate-300 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800"
              >
                {isFa ? 'پاک کردن فیلتر' : 'Reset filters'}
              </button>
            </div>
          )}
        </>
      ) : (
        <div className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className="border-b border-slate-200 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400">
                <th className="text-start py-3 px-4 font-medium">{isFa ? 'محتوا' : 'Content'}</th>
                <th className="text-start py-3 px-4 font-medium">{isFa ? 'پلتفرم' : 'Platform'}</th>
                <th className="text-start py-3 px-4 font-medium">{isFa ? 'رویداد' : 'Event'}</th>
                <th className="text-start py-3 px-4 font-medium">{isFa ? 'جزئیات' : 'Detail'}</th>
                <th className="text-end py-3 px-4 font-medium">{isFa ? 'زمان' : 'Timestamp'}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-slate-800/80">
              {history.map((entry) => (
                <tr key={entry.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="py-3 px-4 font-medium text-slate-900 dark:text-slate-100">
                    {entry.contentTitle}
                  </td>
                  <td className="py-3 px-4 text-slate-600 dark:text-slate-300">
                    {formatPlatformLabel(entry.platform)}
                  </td>
                  <td className="py-3 px-4 font-mono text-xs text-slate-700 dark:text-slate-300">
                    {entry.event}
                  </td>
                  <td className="py-3 px-4 text-xs text-slate-500 dark:text-slate-400">
                    {entry.detail}
                  </td>
                  <td className="py-3 px-4 text-end text-xs tabular-nums text-slate-500 dark:text-slate-400 whitespace-nowrap">
                    {formatDateTime(entry.timestamp, locale)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Create Content Modal */}
      {showCreateForm && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4">
          <form
            onSubmit={handleCreate}
            className="w-full max-w-lg rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-700 p-6 space-y-4 shadow-xl"
          >
            <div className="flex items-center justify-between">
              <h2 className="text-base font-semibold text-slate-900 dark:text-white">
                {isFa ? 'ثبت محتوای جدید' : 'Create Content Item'}
              </h2>
              <button
                type="button"
                aria-label={isFa ? 'بستن' : 'Close dialog'}
                onClick={() => setShowCreateForm(false)}
                className="p-1.5 rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {formError && <p className="text-xs text-rose-600 dark:text-rose-400">{formError}</p>}

            <div className="space-y-3">
              <label className="block space-y-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                <span>{isFa ? 'عنوان محتوا' : 'Title'}</span>
                <input
                  type="text"
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
                  placeholder={isFa ? 'مثلاً: ریلز معرفی قابلیت جدید' : 'e.g. Launch teaser reel'}
                />
              </label>

              <label className="block space-y-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                <span>{isFa ? 'توضیحات' : 'Description'}</span>
                <textarea
                  rows={3}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  className="w-full p-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
                />
              </label>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <label className="block space-y-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                  <span>{isFa ? 'نوع محتوا' : 'Content Type'}</span>
                  <select
                    value={contentType}
                    onChange={(e) => setContentType(e.target.value as ContentItem['contentType'])}
                    className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
                  >
                    <option value="video_edit">video_edit</option>
                    <option value="short_reel">short_reel</option>
                    <option value="article">article</option>
                    <option value="podcast_clip">podcast_clip</option>
                    <option value="design_post">design_post</option>
                  </select>
                </label>

                <label className="block space-y-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                  <span>{isFa ? 'تگ‌ها (با کاما)' : 'Tags (comma separated)'}</span>
                  <input
                    type="text"
                    value={tagsRaw}
                    onChange={(e) => setTagsRaw(e.target.value)}
                    placeholder="music, reel, launch"
                    className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
                  />
                </label>
              </div>
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setShowCreateForm(false)}
                className="px-4 py-2 rounded-lg border border-slate-300 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-300"
              >
                {isFa ? 'انصراف' : 'Cancel'}
              </button>
              <button
                type="submit"
                className="px-4 py-2 rounded-lg bg-slate-900 dark:bg-blue-600 text-white text-xs font-medium hover:bg-slate-800 dark:hover:bg-blue-500"
              >
                {isFa ? 'ذخیره محتوا' : 'Save Content'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Add Schedule Modal */}
      {scheduleTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4">
          <form
            onSubmit={handleSchedule}
            className="w-full max-w-md rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-700 p-6 space-y-4 shadow-xl"
          >
            <div className="flex items-center justify-between">
              <h2 className="text-base font-semibold text-slate-900 dark:text-white">
                {isFa ? 'افزودن زمان‌بندی انتشار' : 'Add Platform Schedule'}
              </h2>
              <button
                type="button"
                aria-label={isFa ? 'بستن' : 'Close dialog'}
                onClick={() => setScheduleTarget(null)}
                className="p-1.5 rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <p className="text-xs text-slate-500 dark:text-slate-400">{scheduleTarget.title}</p>

            <div className="space-y-3">
              <label className="block space-y-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                <span>{isFa ? 'پلتفرم' : 'Platform'}</span>
                <select
                  value={platform}
                  onChange={(e) => setPlatform(e.target.value as PlatformType)}
                  className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
                >
                  {PLATFORMS.map((p) => (
                    <option key={p} value={p}>
                      {formatPlatformLabel(p)}
                    </option>
                  ))}
                </select>
              </label>

              <label className="block space-y-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                <span>{isFa ? 'تاریخ و ساعت انتشار' : 'Publish Date & Time'}</span>
                <input
                  type="datetime-local"
                  value={scheduledDate}
                  onChange={(e) => setScheduledDate(e.target.value)}
                  className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
                />
              </label>

              <label className="block space-y-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                <span>{isFa ? 'یادآور خودکار (دقیقه قبل)' : 'Auto reminder (minutes prior)'}</span>
                <input
                  type="number"
                  min={5}
                  max={1440}
                  value={reminderOffset}
                  onChange={(e) => setReminderOffset(Number(e.target.value))}
                  className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white tabular-nums"
                />
              </label>

              <label className="block space-y-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                <span>{isFa ? 'یادداشت' : 'Notes'}</span>
                <input
                  type="text"
                  value={scheduleNotes}
                  onChange={(e) => setScheduleNotes(e.target.value)}
                  className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
                />
              </label>
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setScheduleTarget(null)}
                className="px-4 py-2 rounded-lg border border-slate-300 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-300"
              >
                {isFa ? 'انصراف' : 'Cancel'}
              </button>
              <button
                type="submit"
                className="px-4 py-2 rounded-lg bg-slate-900 dark:bg-blue-600 text-white text-xs font-medium hover:bg-slate-800 dark:hover:bg-blue-500"
              >
                {isFa ? 'ثبت زمان‌بندی و یادآور' : 'Save Schedule & Reminder'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
