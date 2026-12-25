import { useState, type FormEvent } from 'react';
import { CheckCircle2, Circle, Plus, Trash2 } from 'lucide-react';
import type { ContentItem, Locale, PublishSchedule, Reminder } from '../types';
import { sortSchedulesChronologically } from '../domain/publish';
import { formatDateTime, formatPlatformLabel } from '../utils/format';

interface CalendarViewProps {
  contents: ContentItem[];
  schedules: PublishSchedule[];
  reminders: Reminder[];
  locale: Locale;
  onAddReminder: (title: string, datetime: string) => void;
  onToggleReminder: (id: string) => void;
  onDeleteReminder: (id: string) => void;
}

export function CalendarView({
  contents,
  schedules,
  reminders,
  locale,
  onAddReminder,
  onToggleReminder,
  onDeleteReminder,
}: CalendarViewProps) {
  const isFa = locale === 'fa';
  const [title, setTitle] = useState('');
  const [datetime, setDatetime] = useState('2026-12-27T09:00');
  const [reminderFilter, setReminderFilter] = useState<'all' | 'open' | 'done'>('all');

  const sortedSchedules = sortSchedulesChronologically(schedules);
  const visibleReminders = reminders.filter((r) => {
    if (reminderFilter === 'open') return !r.completed;
    if (reminderFilter === 'done') return r.completed;
    return true;
  });

  const handleAdd = (e: FormEvent) => {
    e.preventDefault();
    if (!title.trim()) return;
    onAddReminder(title.trim(), new Date(datetime).toISOString());
    setTitle('');
  };

  return (
    <div className="max-w-6xl mx-auto grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
      {/* Left column: Standalone Reminders CRUD */}
      <section className="lg:col-span-6 rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-6 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">
            {isFa ? 'یادآورها' : 'Reminders'}
          </h2>
          <div className="flex items-center gap-1 p-1 bg-slate-100 dark:bg-slate-800/80 rounded-lg">
            {(['all', 'open', 'done'] as const).map((opt) => (
              <button
                key={opt}
                type="button"
                onClick={() => setReminderFilter(opt)}
                className={`px-2.5 py-1 text-xs font-medium rounded-md whitespace-nowrap shrink-0 ${
                  reminderFilter === opt
                    ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-300'
                }`}
              >
                {opt === 'all'
                  ? isFa
                    ? 'همه'
                    : 'All'
                  : opt === 'open'
                    ? isFa
                      ? 'باز'
                      : 'Open'
                    : isFa
                      ? 'انجام‌شده'
                      : 'Done'}
              </button>
            ))}
          </div>
        </div>

        <form onSubmit={handleAdd} className="space-y-3 pb-4 border-b border-slate-100 dark:border-slate-800">
          <input
            type="text"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            aria-label={isFa ? 'عنوان یادآور جدید' : 'New reminder title'}
            placeholder={isFa ? 'عنوان یادآور جدید...' : 'New reminder title...'}
            className="w-full min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white"
          />
          <div className="flex flex-col sm:flex-row gap-2">
            <input
              type="datetime-local"
              value={datetime}
              onChange={(e) => setDatetime(e.target.value)}
              aria-label={isFa ? 'زمان یادآوری' : 'Reminder date and time'}
              className="flex-1 min-h-[42px] px-3 rounded-lg border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] text-sm text-slate-900 dark:text-white tabular-nums"
            />
            <button
              type="submit"
              className="min-h-[42px] px-4 rounded-lg bg-slate-900 dark:bg-blue-600 text-white text-sm font-medium hover:bg-slate-800 dark:hover:bg-blue-500 flex items-center justify-center gap-1.5 whitespace-nowrap shrink-0"
            >
              <Plus className="h-4 w-4" />
              <span>{isFa ? 'ثبت یادآور' : 'Add Reminder'}</span>
            </button>
          </div>
        </form>

        <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
          {visibleReminders.map((rem) => (
            <div key={rem.id} className="py-3.5 first:pt-0 last:pb-0 flex items-start justify-between gap-3">
              <div className="flex items-start gap-3 min-w-0">
                <button
                  type="button"
                  onClick={() => onToggleReminder(rem.id)}
                  aria-label={
                    rem.completed
                      ? isFa
                        ? `بازگرداندن ${rem.title}`
                        : `Reopen ${rem.title}`
                      : isFa
                        ? `تکمیل ${rem.title}`
                        : `Complete ${rem.title}`
                  }
                  className="mt-0.5 text-slate-400 hover:text-emerald-600 dark:hover:text-emerald-400 shrink-0"
                >
                  {rem.completed ? (
                    <CheckCircle2 className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />
                  ) : (
                    <Circle className="h-4 w-4" />
                  )}
                </button>
                <div className="min-w-0">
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
                    {formatDateTime(rem.datetime, locale)}
                    <span aria-hidden="true"> · </span>
                    {rem.timezone}
                    <span aria-hidden="true"> · </span>
                    {rem.source}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => onDeleteReminder(rem.id)}
                aria-label={isFa ? `حذف ${rem.title}` : `Delete ${rem.title}`}
                className="p-1.5 rounded-lg text-slate-400 hover:text-rose-600 dark:hover:text-rose-400 hover:bg-slate-100 dark:hover:bg-slate-800 shrink-0"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          ))}
          {visibleReminders.length === 0 && (
            <p className="py-6 text-sm text-center text-slate-500 dark:text-slate-400">
              {isFa ? 'یادآوری در این دسته موجود نیست.' : 'No reminders in this view.'}
            </p>
          )}
        </div>
      </section>

      {/* Right column: Multi-platform Schedule Timeline */}
      <section className="lg:col-span-6 rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-6 space-y-5">
        <div>
          <h2 className="text-base font-semibold text-slate-900 dark:text-white">
            {isFa ? 'خط زمانی انتشار چندپلتفرمی' : 'Multi-platform Timeline'}
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
            {isFa
              ? 'هر برنامه انتشار مستقل است و یادآور اختصاصی خود را نگه می‌دارد.'
              : 'Each platform schedule stays independent with its own linked reminder.'}
          </p>
        </div>

        <div className="divide-y divide-slate-100 dark:divide-slate-800/80">
          {sortedSchedules.map((sch) => {
            const content = contents.find((c) => c.id === sch.contentId);
            return (
              <div key={sch.id} className="py-4 first:pt-0 last:pb-0 space-y-1">
                <div className="flex items-center justify-between gap-2 text-xs text-slate-500 dark:text-slate-400">
                  <span className="font-medium text-slate-900 dark:text-slate-200">
                    {formatPlatformLabel(sch.platform)}
                  </span>
                  <span className="tabular-nums">{formatDateTime(sch.scheduledAt, locale)}</span>
                </div>
                <p className="text-sm font-medium text-slate-900 dark:text-white">
                  {content?.title ?? sch.contentId}
                </p>
                {sch.notes && (
                  <p className="text-xs text-slate-600 dark:text-slate-400">{sch.notes}</p>
                )}
                <p className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                  {isFa
                    ? `یادآور: ${sch.reminderOffsetMinutes} دقیقه قبل از انتشار`
                    : `Auto reminder: ${sch.reminderOffsetMinutes} min before publish`}
                </p>
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
}
