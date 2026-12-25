import type { ContentStatus, Locale, MemoryLayer, PlatformType, PrivacyPolicy } from '../types';

export function formatPlatformLabel(platform: PlatformType): string {
  switch (platform) {
    case 'instagram':
      return 'Instagram';
    case 'tiktok':
      return 'TikTok';
    case 'youtube_shorts':
      return 'YouTube Shorts';
    case 'x_twitter':
      return 'X / Twitter';
    case 'linkedin':
      return 'LinkedIn';
  }
}

export function formatStatusLabel(status: ContentStatus, locale: Locale): string {
  const map: Record<ContentStatus, { fa: string; en: string }> = {
    draft: { fa: 'پیش‌نویس', en: 'Draft' },
    ready: { fa: 'آماده', en: 'Ready' },
    scheduled: { fa: 'زمان‌بندی‌شده', en: 'Scheduled' },
    published: { fa: 'منتشرشده', en: 'Published' },
    archived: { fa: 'بایگانی‌شده', en: 'Archived' },
  };
  return map[status][locale];
}

export function formatMemoryLayer(layer: MemoryLayer, locale: Locale): string {
  const map: Record<MemoryLayer, { fa: string; en: string }> = {
    short_term: { fa: 'کوتاه‌مدت', en: 'Short-Term' },
    long_term: { fa: 'بلندمدت', en: 'Long-Term' },
    episodic: { fa: 'رویدادی', en: 'Episodic' },
    semantic: { fa: 'معنایی', en: 'Semantic' },
  };
  return map[layer][locale];
}

export function formatPrivacyPolicy(policy: PrivacyPolicy, locale: Locale): string {
  const map: Record<PrivacyPolicy, { fa: string; en: string }> = {
    local_only: { fa: 'کاملاً محلی', en: 'Local-only' },
    cloud_with_consent: { fa: 'ابری با رضایت', en: 'Cloud with Consent' },
    cloud_research: { fa: 'تحقیق ابری', en: 'Cloud Research' },
  };
  return map[policy][locale];
}

export function formatDateTime(iso: string, locale: Locale): string {
  try {
    const date = new Date(iso);
    if (Number.isNaN(date.getTime())) return iso;
    return new Intl.DateTimeFormat(locale === 'fa' ? 'fa-IR' : 'en-US', {
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    }).format(date);
  } catch {
    return iso;
  }
}

export function formatShortTime(iso: string, locale: Locale): string {
  try {
    const date = new Date(iso);
    return new Intl.DateTimeFormat(locale === 'fa' ? 'fa-IR' : 'en-US', {
      hour: '2-digit',
      minute: '2-digit',
    }).format(date);
  } catch {
    return iso;
  }
}
