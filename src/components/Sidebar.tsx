import {
  Brain,
  CalendarClock,
  Cpu,
  MessageSquare,
  Mic,
  Moon,
  Send,
  Settings,
  Sun,
  X,
} from 'lucide-react';
import type { Locale, NavSection, ThemeMode } from '../types';

interface SidebarProps {
  activeSection: NavSection;
  onSelect: (section: NavSection) => void;
  locale: Locale;
  onToggleLocale: () => void;
  theme: ThemeMode;
  onToggleTheme: () => void;
  pendingConfirmations: number;
  mobileOpen: boolean;
  onCloseMobile: () => void;
}

const NAV_ITEMS: Array<{
  id: NavSection;
  labelFa: string;
  labelEn: string;
  icon: typeof Mic;
}> = [
  { id: 'home', labelFa: 'دستیار Jarvis', labelEn: 'Assistant', icon: Mic },
  { id: 'conversations', labelFa: 'گفتگوها', labelEn: 'Conversations', icon: MessageSquare },
  { id: 'capabilities', labelFa: 'قابلیت‌ها و ابزارها', labelEn: 'Capabilities', icon: Cpu },
  { id: 'publish', labelFa: 'ماژول Publish', labelEn: 'Publish', icon: Send },
  { id: 'calendar', labelFa: 'تقویم و یادآورها', labelEn: 'Calendar', icon: CalendarClock },
  { id: 'memory', labelFa: 'حافظه شخصی', labelEn: 'Memory', icon: Brain },
  { id: 'settings', labelFa: 'تنظیمات', labelEn: 'Settings', icon: Settings },
];

const MOBILE_BOTTOM_ITEMS: Array<{
  id: NavSection;
  labelFa: string;
  labelEn: string;
  icon: typeof Mic;
}> = [
  { id: 'home', labelFa: 'دستیار', labelEn: 'Home', icon: Mic },
  { id: 'conversations', labelFa: 'گفتگو', labelEn: 'Chat', icon: MessageSquare },
  { id: 'capabilities', labelFa: 'ابزارها', labelEn: 'Tools', icon: Cpu },
  { id: 'publish', labelFa: 'Publish', labelEn: 'Publish', icon: Send },
];

export function Sidebar({
  activeSection,
  onSelect,
  locale,
  onToggleLocale,
  theme,
  onToggleTheme,
  pendingConfirmations,
  mobileOpen,
  onCloseMobile,
}: SidebarProps) {
  const isFa = locale === 'fa';

  const navContent = (
    <div className="flex h-full flex-col bg-white dark:bg-[#050A15] border-slate-200 dark:border-[#00E5FF]/15 border-e">
      <div className="flex items-center justify-between px-5 h-14 border-b border-slate-200/80 dark:border-[#00E5FF]/15 shrink-0">
        <span dir="ltr" className="font-mono text-[17px] font-bold tracking-[0.2em] text-slate-900 dark:text-[#7DEFFF] whitespace-nowrap shrink-0">
          JARVIS
        </span>
        <button
          type="button"
          onClick={onCloseMobile}
          aria-label={isFa ? 'بستن منو' : 'Close menu'}
          className="lg:hidden p-2 rounded-lg text-slate-500 hover:text-slate-900 dark:text-slate-400 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      <nav
        aria-label={isFa ? 'منوی اصلی' : 'Primary navigation'}
        className="flex-1 overflow-y-auto px-3 py-4 space-y-1"
      >
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = activeSection === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => {
                onSelect(item.id);
                onCloseMobile();
              }}
              aria-current={active ? 'page' : undefined}
              className={`w-full flex items-center justify-between gap-2.5 px-3 py-2.5 text-sm font-medium transition-colors whitespace-nowrap shrink-0 border ${
                active
                  ? 'bg-slate-900 text-white border-transparent dark:bg-[#00E5FF]/12 dark:text-[#7DEFFF] dark:border-[#00E5FF]/40'
                  : 'border-transparent text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-[#00E5FF]/6 hover:text-slate-900 dark:hover:text-[#E6FAFF]'
              }`}
            >
              <span className="flex items-center gap-2.5 min-w-0">
                <Icon className="h-4 w-4 shrink-0" />
                <span className="truncate">{isFa ? item.labelFa : item.labelEn}</span>
              </span>
              {item.id === 'conversations' && pendingConfirmations > 0 && (
                <span
                  className={`text-xs tabular-nums font-mono ${
                    active ? 'text-white/90 dark:text-sky-300' : 'text-amber-600 dark:text-amber-400'
                  }`}
                >
                  {pendingConfirmations}
                </span>
              )}
            </button>
          );
        })}
      </nav>

      <div className="p-3 border-t border-slate-200/80 dark:border-slate-800/70 shrink-0">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onToggleLocale}
            className="flex-1 py-2 px-3 rounded-lg text-xs font-medium border border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800/60 transition-colors whitespace-nowrap shrink-0"
          >
            {isFa ? 'English (LTR)' : 'فارسی (RTL)'}
          </button>
          <button
            type="button"
            onClick={onToggleTheme}
            aria-label={
              theme === 'light'
                ? isFa
                  ? 'حالت تیره'
                  : 'Switch to dark mode'
                : isFa
                  ? 'حالت روشن'
                  : 'Switch to light mode'
            }
            className="p-2 rounded-lg border border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800/60 transition-colors shrink-0"
          >
            {theme === 'light' ? <Moon className="h-4 w-4" /> : <Sun className="h-4 w-4" />}
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <>
      <aside className="hidden lg:block w-[248px] shrink-0 sticky top-0 h-screen">
        {navContent}
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div className="w-[272px] max-w-[82vw] h-full shadow-2xl">{navContent}</div>
          <button
            type="button"
            aria-label={isFa ? 'بستن پس‌زمینه منو' : 'Dismiss navigation overlay'}
            onClick={onCloseMobile}
            className="flex-1 bg-slate-950/60 backdrop-blur-[1px]"
          />
        </div>
      )}

      {/* Mobile Android-style bottom navigation bar */}
      <nav
        aria-label={isFa ? 'ناوبری پایین موبایل' : 'Mobile bottom navigation'}
        className="lg:hidden fixed bottom-0 inset-x-0 z-40 h-16 bg-white/95 dark:bg-[#050A15]/95 backdrop-blur-md border-t border-slate-200 dark:border-[#00E5FF]/18 grid grid-cols-4 px-2"
      >
        {MOBILE_BOTTOM_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = activeSection === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelect(item.id)}
              aria-current={active ? 'page' : undefined}
              className={`flex flex-col items-center justify-center gap-1 rounded-lg text-[11px] font-medium transition-colors ${
                active
                  ? 'text-sky-600 dark:text-[#00E5FF]'
                  : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              <Icon className="h-5 w-5" />
              <span className="truncate">{isFa ? item.labelFa : item.labelEn}</span>
            </button>
          );
        })}
      </nav>
    </>
  );
}
