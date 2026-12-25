import type {
  ContentItem,
  PlatformType,
  PublishHistoryEntry,
  PublishSchedule,
  Reminder,
} from '../types';

export interface CreateScheduleInput {
  content: ContentItem;
  platform: PlatformType;
  scheduledAt: string;
  reminderOffsetMinutes?: number;
  notes?: string;
}

export interface ScheduleBundleResult {
  schedule: PublishSchedule;
  reminder: Reminder;
  historyEntry: PublishHistoryEntry;
}

export function createScheduleWithReminder(
  input: CreateScheduleInput,
  idSuffix: string,
  nowIso: string,
  timezone = 'Asia/Tehran'
): ScheduleBundleResult {
  const offset = input.reminderOffsetMinutes ?? 30;
  const scheduledDate = new Date(input.scheduledAt);
  const reminderDate = new Date(scheduledDate.getTime() - offset * 60 * 1000);
  const scheduleId = `sch-${idSuffix}`;

  const schedule: PublishSchedule = {
    id: scheduleId,
    contentId: input.content.id,
    platform: input.platform,
    scheduledAt: scheduledDate.toISOString(),
    status: 'scheduled',
    reminderOffsetMinutes: offset,
    notes: input.notes,
  };

  const reminder: Reminder = {
    id: `rem-${idSuffix}`,
    title: `${input.content.title} (${input.platform})`,
    datetime: reminderDate.toISOString(),
    timezone,
    scheduleId,
    completed: false,
    source: 'publish',
    createdAt: nowIso,
  };

  const historyEntry: PublishHistoryEntry = {
    id: `hist-${idSuffix}`,
    contentId: input.content.id,
    contentTitle: input.content.title,
    platform: input.platform,
    event: 'scheduled',
    timestamp: nowIso,
    detail: `Scheduled for ${scheduledDate.toISOString()} with -${offset}m reminder`,
  };

  return { schedule, reminder, historyEntry };
}

export function archiveContentSafely(
  contents: ContentItem[],
  history: PublishHistoryEntry[],
  contentId: string,
  nowIso: string
): { contents: ContentItem[]; history: PublishHistoryEntry[] } {
  const target = contents.find((c) => c.id === contentId);
  if (!target) return { contents, history };

  const updatedContents = contents.map((item) =>
    item.id === contentId
      ? { ...item, archived: true, status: 'archived' as const, updatedAt: nowIso }
      : item
  );

  // Soft delete rule: never destroy publish history
  const entry: PublishHistoryEntry = {
    id: `hist-arch-${Date.now().toString(36)}-${contentId}`,
    contentId: target.id,
    contentTitle: target.title,
    platform: 'instagram',
    event: 'archived',
    timestamp: nowIso,
    detail: 'Soft-archived content; historical publish records preserved.',
  };

  return { contents: updatedContents, history: [entry, ...history] };
}

export function restoreContentItem(
  contents: ContentItem[],
  history: PublishHistoryEntry[],
  contentId: string,
  nowIso: string
): { contents: ContentItem[]; history: PublishHistoryEntry[] } {
  const target = contents.find((c) => c.id === contentId);
  if (!target) return { contents, history };

  const updatedContents = contents.map((item) =>
    item.id === contentId
      ? { ...item, archived: false, status: 'draft' as const, updatedAt: nowIso }
      : item
  );

  const entry: PublishHistoryEntry = {
    id: `hist-res-${Date.now().toString(36)}-${contentId}`,
    contentId: target.id,
    contentTitle: target.title,
    platform: 'instagram',
    event: 'restored',
    timestamp: nowIso,
    detail: 'Restored content from archive to draft.',
  };

  return { contents: updatedContents, history: [entry, ...history] };
}

export function sortSchedulesChronologically(schedules: PublishSchedule[]): PublishSchedule[] {
  return [...schedules].sort(
    (a, b) => new Date(a.scheduledAt).getTime() - new Date(b.scheduledAt).getTime()
  );
}

export function filterContents(
  contents: ContentItem[],
  query: string,
  statusFilter: 'all' | 'active' | 'draft' | 'ready' | 'scheduled' | 'published' | 'archived'
): ContentItem[] {
  const q = query.trim().toLowerCase();
  return contents.filter((item) => {
    if (statusFilter === 'active' && item.archived) return false;
    if (statusFilter === 'archived' && !item.archived) return false;
    if (
      statusFilter !== 'all' &&
      statusFilter !== 'active' &&
      statusFilter !== 'archived' &&
      item.status !== statusFilter
    ) {
      return false;
    }

    if (!q) return true;
    return (
      item.title.toLowerCase().includes(q) ||
      item.description.toLowerCase().includes(q) ||
      item.tags.some((t) => t.toLowerCase().includes(q))
    );
  });
}
