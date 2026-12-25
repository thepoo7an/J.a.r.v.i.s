import { useEffect, useMemo, useState } from 'react';
import { Menu } from 'lucide-react';
import type {
  AppSettings,
  AppState,
  BenchmarkTarget,
  ChatMessage,
  ContentItem,
  DevicePermission,
  GroundingStatus,
  MemoryItem,
  MemoryLayer,
  NavSection,
  PlatformType,
  ProposedAction,
  ResearchSource,
  RiskLevel,
  VoiceConfig,
} from './types';
import { INITIAL_STATE, STORAGE_KEY } from './data/seed';
import {
  buildLocalRuleReply,
  canCallCloudEndpoint,
  classifyResearchResponse,
  evaluateActionAuthorization,
  parseUserRequest,
  resolveModelRoute,
  shouldCheckCloudHealth,
} from './domain/orchestrator';
import {
  archiveContentSafely,
  createScheduleWithReminder,
  restoreContentItem,
} from './domain/publish';
import { retrieveRelevantMemories } from './domain/memory';
import { Sidebar } from './components/Sidebar';
import { DashboardView } from './components/DashboardView';
import { AssistantView } from './components/AssistantView';
import { PublishView } from './components/PublishView';
import { CalendarView } from './components/CalendarView';
import { MemoryView } from './components/MemoryView';
import { CapabilitiesView } from './components/CapabilitiesView';
import { SettingsView } from './components/SettingsView';

function loadInitialState(): AppState {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return INITIAL_STATE;
    const parsed = JSON.parse(raw) as Partial<AppState>;
    const migratedDark = localStorage.getItem('jarvis_identity_dark_v2') === '1';
    if (!migratedDark) {
      localStorage.setItem('jarvis_identity_dark_v2', '1');
    }
    return {
      ...INITIAL_STATE,
      ...parsed,
      settings: {
        ...INITIAL_STATE.settings,
        ...(parsed.settings ?? {}),
        theme: migratedDark ? (parsed.settings?.theme ?? 'dark') : 'dark',
        voice: {
          ...INITIAL_STATE.settings.voice,
          ...(parsed.settings?.voice ?? {}),
        },
      },
      benchmark: {
        ...INITIAL_STATE.benchmark,
        ...(parsed.benchmark ?? {}),
      },
    };
  } catch {
    return INITIAL_STATE;
  }
}

const SECTION_TITLES: Record<NavSection, { fa: string; en: string }> = {
  home: { fa: 'دستیار هوشمند Jarvis', en: 'Jarvis Assistant' },
  conversations: { fa: 'گفتگوها و تأیید اقدامات', en: 'Conversations' },
  capabilities: { fa: 'قابلیت‌ها و ابزارها', en: 'Capabilities' },
  publish: { fa: 'ماژول Publish', en: 'Publish Module' },
  calendar: { fa: 'تقویم و یادآورها', en: 'Calendar & Reminders' },
  memory: { fa: 'حافظه شخصی', en: 'Memory Vault' },
  settings: { fa: 'تنظیمات', en: 'Settings' },
};

export default function App() {
  const [state, setState] = useState<AppState>(() => loadInitialState());
  const [activeSection, setActiveSection] = useState<NavSection>('home');
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [cloudConfigured, setCloudConfigured] = useState(false);
  const [isSending, setIsSending] = useState(false);

  const isFa = state.settings.locale === 'fa';

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      // Ignore storage quota errors gracefully
    }
  }, [state]);

  useEffect(() => {
    const html = document.documentElement;
    html.lang = state.settings.locale;
    html.dir = state.settings.locale === 'fa' ? 'rtl' : 'ltr';
    if (state.settings.theme === 'dark') {
      html.classList.add('dark');
    } else {
      html.classList.remove('dark');
    }
  }, [state.settings.locale, state.settings.theme]);

  useEffect(() => {
    if (!shouldCheckCloudHealth(state.settings)) {
      setCloudConfigured(false);
      return;
    }
    let active = true;
    fetch('/api/health')
      .then((r) => (r.ok ? r.json() : null))
      .then((data: { cloudConfigured?: boolean } | null) => {
        if (active && data) setCloudConfigured(Boolean(data.cloudConfigured));
      })
      .catch(() => {
        if (active) setCloudConfigured(false);
      });
    return () => {
      active = false;
    };
  }, [state.settings.routerMode, state.settings.internetConnected]);

  const pendingConfirmations = useMemo(
    () => state.messages.filter((m) => m.proposedAction?.status === 'pending').length,
    [state.messages]
  );

  const updateSettings = (patch: Partial<AppSettings>) => {
    setState((prev) => ({
      ...prev,
      settings: { ...prev.settings, ...patch },
    }));
  };

  const updateVoice = (patch: Partial<VoiceConfig>) => {
    setState((prev) => ({
      ...prev,
      settings: {
        ...prev.settings,
        voice: { ...prev.settings.voice, ...patch },
      },
    }));
  };

  const applyAuthorizedAction = (
    prev: AppState,
    action: ProposedAction,
    nowIso: string,
    idSuffix: string,
    logStatus: 'allowed' | 'confirmed',
    noteSuffix?: string
  ) => {
    let nextContents = prev.contents;
    let nextSchedules = prev.schedules;
    let nextReminders = prev.reminders;
    let nextHistory = prev.history;
    let nextMemories = prev.memories;
    let resultMessage = isFa
      ? 'عملیات پس از تأیید کاربر اجرا و بررسی شد.'
      : 'Action executed and verified after user approval.';

    if (action.actionId === 'create_reminder') {
      const title = String(action.arguments.title ?? (isFa ? 'یادآور جدید' : 'New Reminder'));
      const dt = String(action.arguments.datetime ?? nowIso);
      nextReminders = [
        {
          id: `rem-${idSuffix}`,
          title,
          datetime: dt,
          timezone: 'Asia/Tehran',
          completed: false,
          source: 'assistant',
          createdAt: nowIso,
        },
        ...prev.reminders,
      ];
      resultMessage = isFa
        ? `یادآور «${title}» با موفقیت در تقویم ثبت شد.`
        : `Reminder "${title}" saved to Calendar & Reminders.`;
    } else if (action.actionId === 'schedule_publish') {
      const title = String(action.arguments.title ?? (isFa ? 'محتوای جدید' : 'New Content'));
      const platform = (action.arguments.platform as PlatformType) ?? 'instagram';
      const scheduledAt = String(action.arguments.scheduledAt ?? nowIso);

      let content = prev.contents.find((c) => c.title === title && !c.archived);
      if (!content) {
        content = {
          id: `cnt-${idSuffix}`,
          title,
          description: isFa
            ? 'ثبت‌شده از طریق هماهنگ‌کننده دستیار Jarvis.'
            : 'Created via Jarvis Orchestrator proposal.',
          contentType: 'short_reel',
          tags: ['jarvis', platform],
          status: 'scheduled',
          createdAt: nowIso,
          updatedAt: nowIso,
          archived: false,
        };
        nextContents = [content, ...prev.contents];
      } else {
        nextContents = prev.contents.map((c) =>
          c.id === content!.id ? { ...c, status: 'scheduled', updatedAt: nowIso } : c
        );
      }

      const bundle = createScheduleWithReminder(
        { content, platform, scheduledAt, reminderOffsetMinutes: 30 },
        idSuffix,
        nowIso
      );
      nextSchedules = [bundle.schedule, ...prev.schedules];
      nextReminders = [bundle.reminder, ...prev.reminders];
      nextHistory = [bundle.historyEntry, ...prev.history];
      resultMessage = isFa
        ? `زمان‌بندی انتشار «${title}» در ${platform} همراه با یادآور ۳۰ دقیقه قبل ثبت شد.`
        : `Scheduled "${title}" on ${platform} with a -30m linked reminder.`;
    } else if (action.actionId === 'save_memory') {
      const memContent = String(action.arguments.content ?? '');
      const topic = String(action.arguments.topic ?? (isFa ? 'یادداشت شخصی' : 'Personal Note'));
      const newMem: MemoryItem = {
        id: `mem-${idSuffix}`,
        layer: 'long_term',
        topic,
        content: memContent,
        keywords: memContent
          .split(/[\s،,]+/)
          .filter((k) => k.length > 2)
          .slice(0, 5),
        consentGranted: true,
        createdAt: nowIso,
        updatedAt: nowIso,
      };
      nextMemories = [newMem, ...prev.memories];
      resultMessage = isFa
        ? 'اطلاعات با رضایت شما به حافظه بلندمدت اضافه شد.'
        : 'Saved to long-term local memory with your consent.';
    } else if (action.actionId === 'open_app') {
      const appName = String(action.arguments.appName ?? 'App');
      resultMessage = isFa
        ? `Intent باز کردن «${appName}» شبیه‌سازی و در action_logs ثبت شد.`
        : `Simulated native intent to open "${appName}" and recorded in action_logs.`;
    } else {
      resultMessage = isFa
        ? `اقدام حساس (${action.riskLevel}) با تأیید مستقل کاربر بررسی و ثبت شد.`
        : `Sensitive ${action.riskLevel} action explicitly approved and logged.`;
    }

    const fullMessage = noteSuffix ? `${resultMessage} (${noteSuffix})` : resultMessage;
    const nextLogs = [
      {
        id: `log-${idSuffix}`,
        actionId: action.actionId,
        label: action.title,
        riskLevel: action.riskLevel,
        status: logStatus,
        timestamp: nowIso,
        verification: fullMessage,
      },
      ...prev.actionLogs,
    ];

    return {
      nextContents,
      nextSchedules,
      nextReminders,
      nextHistory,
      nextMemories,
      nextLogs,
      resultMessage: fullMessage,
    };
  };

  const handleSendMessage = async (text: string) => {
    const nowIso = new Date().toISOString();
    const parsed = parseUserRequest(text, new Date());
    const route = resolveModelRoute({
      mode: state.settings.routerMode,
      internetConnected: state.settings.internetConnected,
      localModelAvailable: state.settings.localModelAvailable,
      freeRamGb: state.settings.freeRamGb,
      cloudConsentForSensitive: state.settings.cloudConsentForSensitive,
      parsed,
    });

    const retrievedMemories = retrieveRelevantMemories(text, state.memories, 3);
    const userMsg: ChatMessage = {
      id: `msg-u-${Date.now()}`,
      role: 'user',
      text,
      timestamp: nowIso,
      language: parsed.language,
      intent: parsed.intent,
    };

    const accessibilityGranted =
      state.permissions.find((p) => p.id === 'accessibility')?.granted ?? false;

    const shouldCallCloud = canCallCloudEndpoint(
      route,
      state.settings,
      Boolean(parsed.proposedAction)
    );

    if (!shouldCallCloud) {
      if (parsed.proposedAction) {
        const auth = evaluateActionAuthorization(parsed.proposedAction, {
          l2AutoConfirm: state.settings.l2AutoConfirm,
          memoryCaptureEnabled: state.settings.memoryCaptureEnabled,
          accessibilityGranted,
        });

        const normalizedAction: ProposedAction = {
          ...parsed.proposedAction,
          riskLevel: auth.authoritativeRiskLevel,
          requiresConfirmation: auth.requiresConfirmation,
        };

        if (auth.blocked) {
          const blockedMsg: ChatMessage = {
            id: `msg-b-${Date.now() + 1}`,
            role: 'assistant',
            text: parsed.language === 'fa' ? auth.reasonFa : auth.reasonEn,
            timestamp: new Date().toISOString(),
            language: parsed.language,
            intent: parsed.intent,
            route,
            retrievedMemoryIds: retrievedMemories.map((m) => m.id),
          };
          setState((prev) => ({
            ...prev,
            messages: [...prev.messages, userMsg, blockedMsg],
            actionLogs: [
              {
                id: `log-blk-${Date.now().toString(36)}`,
                actionId: normalizedAction.actionId,
                label: normalizedAction.title,
                riskLevel: auth.authoritativeRiskLevel,
                status: 'blocked',
                timestamp: new Date().toISOString(),
                verification: parsed.language === 'fa' ? auth.reasonFa : auth.reasonEn,
              },
              ...prev.actionLogs,
            ],
          }));
          return;
        }

        if (auth.allowedToExecuteImmediately) {
          const execNow = new Date().toISOString();
          const execId = `${Date.now().toString(36)}-auto`;
          const logStatus: 'allowed' | 'confirmed' =
            auth.authoritativeRiskLevel === 'L0' || auth.authoritativeRiskLevel === 'L1'
              ? 'allowed'
              : 'confirmed';
          const autoNote =
            auth.authoritativeRiskLevel === 'L2'
              ? parsed.language === 'fa'
                ? 'تأیید خودکار L2'
                : 'L2 auto-confirmed'
              : undefined;

          setState((prev) => {
            const executed = applyAuthorizedAction(
              prev,
              normalizedAction,
              execNow,
              execId,
              logStatus,
              autoNote
            );
            const assistantMsg: ChatMessage = {
              id: `msg-a-${Date.now() + 1}`,
              role: 'assistant',
              text: executed.resultMessage,
              timestamp: execNow,
              language: parsed.language,
              intent: parsed.intent,
              route,
              proposedAction: {
                ...normalizedAction,
                status: 'executed',
                resultMessage: executed.resultMessage,
              },
              retrievedMemoryIds: retrievedMemories.map((m) => m.id),
            };
            return {
              ...prev,
              contents: executed.nextContents,
              schedules: executed.nextSchedules,
              reminders: executed.nextReminders,
              history: executed.nextHistory,
              memories: executed.nextMemories,
              actionLogs: executed.nextLogs,
              messages: [...prev.messages, userMsg, assistantMsg],
            };
          });
          return;
        }

        // L2 (when auto-confirm is off), L3, and L4 stay pending explicit user confirmation
        const replyText = buildLocalRuleReply(
          { ...parsed, proposedAction: normalizedAction },
          parsed.language
        );
        const assistantMsg: ChatMessage = {
          id: `msg-a-${Date.now() + 1}`,
          role: 'assistant',
          text: replyText,
          timestamp: new Date().toISOString(),
          language: parsed.language,
          intent: parsed.intent,
          route,
          proposedAction: normalizedAction,
          retrievedMemoryIds: retrievedMemories.map((m) => m.id),
        };
        setState((prev) => ({ ...prev, messages: [...prev.messages, userMsg, assistantMsg] }));
        return;
      }

      const replyText = buildLocalRuleReply(parsed, parsed.language);
      const isOfflineResearch = parsed.intent === 'research';
      const assistantMsg: ChatMessage = {
        id: `msg-a-${Date.now() + 1}`,
        role: 'assistant',
        text: replyText,
        timestamp: new Date().toISOString(),
        language: parsed.language,
        intent: parsed.intent,
        route,
        retrievedMemoryIds: retrievedMemories.map((m) => m.id),
        ...(isOfflineResearch ? { sources: [], groundingStatus: 'unavailable' as const } : {}),
      };
      setState((prev) => ({ ...prev, messages: [...prev.messages, userMsg, assistantMsg] }));
      return;
    }

    setState((prev) => ({ ...prev, messages: [...prev.messages, userMsg] }));
    setIsSending(true);
    try {
      const response = await fetch('/api/assistant/chat', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          message: text,
          locale: parsed.language,
          intent: parsed.intent,
          routeEngine: route.engine,
          memories: retrievedMemories.map((m) => ({ topic: m.topic, content: m.content })),
          history: state.messages.slice(-6).map((m) => ({ role: m.role, text: m.text })),
        }),
      });
      const data = (await response.json()) as {
        reply?: string;
        error?: string;
        model?: string;
        sources?: ResearchSource[];
        groundingStatus?: GroundingStatus;
      };

      const isResearch = parsed.intent === 'research' || route.engine === 'cloud_research';

      if (!response.ok || !data.reply) {
        const errorMsg: ChatMessage = {
          id: `msg-e-${Date.now() + 1}`,
          role: 'assistant',
          text:
            data.error ??
            (parsed.language === 'fa'
              ? 'پاسخ ابری دریافت نشد. می‌توانید حالت آفلاین (Local) را فعال کنید.'
              : 'Cloud response failed. Switch to Offline (Local) mode to continue locally.'),
          timestamp: new Date().toISOString(),
          language: parsed.language,
          intent: parsed.intent,
          route,
          isError: true,
          ...(isResearch ? { sources: [], groundingStatus: 'unavailable' as const } : {}),
        };
        setState((prev) => ({ ...prev, messages: [...prev.messages, errorMsg] }));
      } else {
        const safeSources = Array.isArray(data.sources) ? data.sources : [];
        const groundingStatus = isResearch
          ? (data.groundingStatus ?? classifyResearchResponse(data.reply, safeSources))
          : undefined;
        const cloudReply: ChatMessage = {
          id: `msg-c-${Date.now() + 1}`,
          role: 'assistant',
          text: data.reply,
          timestamp: new Date().toISOString(),
          language: parsed.language,
          intent: parsed.intent,
          route: {
            ...route,
            providerLabel: data.model ? `Cloud (${data.model})` : route.providerLabel,
          },
          retrievedMemoryIds: retrievedMemories.map((m) => m.id),
          ...(isResearch ? { sources: safeSources, groundingStatus } : {}),
        };
        setState((prev) => ({ ...prev, messages: [...prev.messages, cloudReply] }));
      }
    } catch {
      const isResearch = parsed.intent === 'research' || route.engine === 'cloud_research';
      const netErr: ChatMessage = {
        id: `msg-net-${Date.now() + 1}`,
        role: 'assistant',
        text:
          parsed.language === 'fa'
            ? 'ارتباط با سرور ابری برقرار نشد. وضعیت شبکه را بررسی کنید یا به حالت Offline بروید.'
            : 'Unable to reach cloud endpoint. Check network or switch to Offline mode.',
        timestamp: new Date().toISOString(),
        language: parsed.language,
        intent: parsed.intent,
        route,
        isError: true,
        ...(isResearch ? { sources: [], groundingStatus: 'unavailable' as const } : {}),
      };
      setState((prev) => ({ ...prev, messages: [...prev.messages, netErr] }));
    } finally {
      setIsSending(false);
    }
  };

  const handleConfirmAction = (messageId: string, action: ProposedAction) => {
    const nowIso = new Date().toISOString();
    const idSuffix = Date.now().toString(36);

    setState((prev) => {
      const accessibilityGranted =
        prev.permissions.find((p) => p.id === 'accessibility')?.granted ?? false;
      const auth = evaluateActionAuthorization(action, {
        l2AutoConfirm: prev.settings.l2AutoConfirm,
        memoryCaptureEnabled: prev.settings.memoryCaptureEnabled,
        accessibilityGranted,
      });

      // Defense-in-depth: block stale save_memory or permission-revoked actions even on explicit click
      if (auth.blocked) {
        const blockedReason = isFa ? auth.reasonFa : auth.reasonEn;
        return {
          ...prev,
          actionLogs: [
            {
              id: `log-blk-${idSuffix}`,
              actionId: action.actionId,
              label: action.title,
              riskLevel: auth.authoritativeRiskLevel,
              status: 'blocked' as const,
              timestamp: nowIso,
              verification: blockedReason,
            },
            ...prev.actionLogs,
          ],
          messages: prev.messages.map((m) =>
            m.id === messageId && m.proposedAction
              ? {
                  ...m,
                  proposedAction: {
                    ...m.proposedAction,
                    status: 'rejected' as const,
                    resultMessage: blockedReason,
                  },
                }
              : m
          ),
        };
      }

      const normalizedAction: ProposedAction = {
        ...action,
        riskLevel: auth.authoritativeRiskLevel,
      };
      const executed = applyAuthorizedAction(prev, normalizedAction, nowIso, idSuffix, 'confirmed');

      const nextMessages = prev.messages.map((m) =>
        m.id === messageId && m.proposedAction
          ? {
              ...m,
              proposedAction: {
                ...m.proposedAction,
                riskLevel: auth.authoritativeRiskLevel,
                status: 'executed' as const,
                resultMessage: executed.resultMessage,
              },
            }
          : m
      );

      return {
        ...prev,
        contents: executed.nextContents,
        schedules: executed.nextSchedules,
        reminders: executed.nextReminders,
        history: executed.nextHistory,
        memories: executed.nextMemories,
        actionLogs: executed.nextLogs,
        messages: nextMessages,
      };
    });
  };

  const handleRejectAction = (messageId: string, action: ProposedAction) => {
    const nowIso = new Date().toISOString();
    setState((prev) => ({
      ...prev,
      messages: prev.messages.map((m) =>
        m.id === messageId && m.proposedAction
          ? {
              ...m,
              proposedAction: {
                ...m.proposedAction,
                status: 'rejected' as const,
              },
            }
          : m
      ),
      actionLogs: [
        {
          id: `log-rej-${Date.now().toString(36)}`,
          actionId: action.actionId,
          label: action.title,
          riskLevel: action.riskLevel,
          status: 'denied',
          timestamp: nowIso,
          verification: isFa ? 'توسط کاربر لغو شد' : 'Cancelled by user',
        },
        ...prev.actionLogs,
      ],
    }));
  };

  const handleQuickPrompt = (text: string) => {
    setActiveSection('conversations');
    void handleSendMessage(text);
  };

  const handleCreateContent = (input: {
    title: string;
    description: string;
    contentType: ContentItem['contentType'];
    tags: string[];
  }) => {
    const nowIso = new Date().toISOString();
    const id = `cnt-${Date.now().toString(36)}`;
    const newItem: ContentItem = {
      id,
      title: input.title,
      description: input.description,
      contentType: input.contentType,
      tags: input.tags,
      status: 'draft',
      createdAt: nowIso,
      updatedAt: nowIso,
      archived: false,
    };
    setState((prev) => ({
      ...prev,
      contents: [newItem, ...prev.contents],
      history: [
        {
          id: `hist-${Date.now().toString(36)}`,
          contentId: id,
          contentTitle: input.title,
          platform: 'instagram',
          event: 'created',
          timestamp: nowIso,
          detail: 'Content created as draft',
        },
        ...prev.history,
      ],
    }));
  };

  const handleAddSchedule = (input: {
    contentId: string;
    platform: PlatformType;
    scheduledAt: string;
    reminderOffsetMinutes: number;
    notes: string;
  }) => {
    const nowIso = new Date().toISOString();
    const content = state.contents.find((c) => c.id === input.contentId);
    if (!content) return;
    const bundle = createScheduleWithReminder(
      {
        content,
        platform: input.platform,
        scheduledAt: input.scheduledAt,
        reminderOffsetMinutes: input.reminderOffsetMinutes,
        notes: input.notes,
      },
      Date.now().toString(36),
      nowIso
    );
    setState((prev) => ({
      ...prev,
      contents: prev.contents.map((c) =>
        c.id === content.id ? { ...c, status: 'scheduled', updatedAt: nowIso } : c
      ),
      schedules: [bundle.schedule, ...prev.schedules],
      reminders: [bundle.reminder, ...prev.reminders],
      history: [bundle.historyEntry, ...prev.history],
    }));
  };

  const handleArchiveContent = (contentId: string) => {
    const nowIso = new Date().toISOString();
    setState((prev) => {
      const result = archiveContentSafely(prev.contents, prev.history, contentId, nowIso);
      return { ...prev, contents: result.contents, history: result.history };
    });
  };

  const handleRestoreContent = (contentId: string) => {
    const nowIso = new Date().toISOString();
    setState((prev) => {
      const result = restoreContentItem(prev.contents, prev.history, contentId, nowIso);
      return { ...prev, contents: result.contents, history: result.history };
    });
  };

  const handleToggleReminder = (id: string) => {
    setState((prev) => ({
      ...prev,
      reminders: prev.reminders.map((r) => (r.id === id ? { ...r, completed: !r.completed } : r)),
    }));
  };

  const handleAddReminder = (title: string, datetime: string) => {
    const nowIso = new Date().toISOString();
    setState((prev) => ({
      ...prev,
      reminders: [
        {
          id: `rem-${Date.now().toString(36)}`,
          title,
          datetime,
          timezone: 'Asia/Tehran',
          completed: false,
          source: 'manual',
          createdAt: nowIso,
        },
        ...prev.reminders,
      ],
    }));
  };

  const handleDeleteReminder = (id: string) => {
    setState((prev) => ({
      ...prev,
      reminders: prev.reminders.filter((r) => r.id !== id),
    }));
  };

  const handleAddMemory = (input: {
    layer: MemoryLayer;
    topic: string;
    content: string;
    keywords: string[];
  }) => {
    const nowIso = new Date().toISOString();
    setState((prev) => ({
      ...prev,
      memories: [
        {
          id: `mem-${Date.now().toString(36)}`,
          layer: input.layer,
          topic: input.topic,
          content: input.content,
          keywords: input.keywords,
          consentGranted: true,
          createdAt: nowIso,
          updatedAt: nowIso,
        },
        ...prev.memories,
      ],
    }));
  };

  const handleToggleMemoryConsent = (id: string) => {
    setState((prev) => ({
      ...prev,
      memories: prev.memories.map((m) =>
        m.id === id ? { ...m, consentGranted: !m.consentGranted } : m
      ),
    }));
  };

  const handleDeleteMemory = (id: string) => {
    setState((prev) => ({
      ...prev,
      memories: prev.memories.filter((m) => m.id !== id),
    }));
  };

  const handleTogglePermission = (id: DevicePermission['id']) => {
    setState((prev) => ({
      ...prev,
      permissions: prev.permissions.map((p) => (p.id === id ? { ...p, granted: !p.granted } : p)),
    }));
  };

  const handleRunTestAction = (
    actionId: string,
    label: string,
    riskLevel: RiskLevel,
    requiresAccessibility: boolean
  ) => {
    const accessibilityGranted =
      state.permissions.find((p) => p.id === 'accessibility')?.granted ?? false;
    const blocked = requiresAccessibility && !accessibilityGranted;
    const status = blocked
      ? 'blocked'
      : riskLevel === 'L0' || riskLevel === 'L1'
        ? 'allowed'
        : 'confirmed';

    const verification = blocked
      ? isFa
        ? 'سرویس Accessibility فعال نیست؛ عملیات متوقف شد.'
        : 'Blocked because Accessibility Service is disabled.'
      : isFa
        ? `اجرا بر اساس سیاست ${riskLevel} راستی‌آزمایی شد.`
        : `Simulated and verified under ${riskLevel} policy.`;

    setState((prev) => ({
      ...prev,
      actionLogs: [
        {
          id: `log-${Date.now().toString(36)}`,
          actionId,
          label,
          riskLevel,
          status,
          timestamp: new Date().toISOString(),
          verification,
        },
        ...prev.actionLogs,
      ],
    }));
  };

  const handleToggleModelInstall = (id: string) => {
    setState((prev) => ({
      ...prev,
      models: prev.models.map((m) =>
        m.id === id ? { ...m, installed: !m.installed, isDefault: !m.installed ? m.isDefault : false } : m
      ),
    }));
  };

  const handleSetDefaultModel = (id: string) => {
    setState((prev) => {
      const target = prev.models.find((m) => m.id === id);
      if (!target) return prev;
      return {
        ...prev,
        models: prev.models.map((m) =>
          m.category === target.category ? { ...m, isDefault: m.id === id } : m
        ),
      };
    });
  };

  const handleUpdateBenchmark = (patch: Partial<BenchmarkTarget>) => {
    setState((prev) => ({
      ...prev,
      benchmark: { ...prev.benchmark, ...patch },
    }));
  };

  const routerModeLabel =
    state.settings.routerMode === 'offline'
      ? isFa
        ? 'آفلاین · محلی'
        : 'Offline · Local'
      : state.settings.routerMode === 'online'
        ? isFa
          ? 'آنلاین · ابری'
          : 'Online · Cloud'
        : isFa
          ? 'Auto · هیبرید'
          : 'Auto · Hybrid';

  return (
    <div className="min-h-screen flex bg-slate-50 dark:bg-[#040812] text-slate-900 dark:text-[#E6FAFF]">
      <Sidebar
        activeSection={activeSection}
        onSelect={setActiveSection}
        locale={state.settings.locale}
        onToggleLocale={() =>
          updateSettings({ locale: state.settings.locale === 'fa' ? 'en' : 'fa' })
        }
        theme={state.settings.theme}
        onToggleTheme={() =>
          updateSettings({ theme: state.settings.theme === 'light' ? 'dark' : 'light' })
        }
        pendingConfirmations={pendingConfirmations}
        mobileOpen={mobileMenuOpen}
        onCloseMobile={() => setMobileMenuOpen(false)}
      />

      <div className="flex-1 flex flex-col min-w-0">
        {/* Clean single-row top header */}
        <header className="sticky top-0 z-30 h-14 px-4 sm:px-6 lg:px-8 bg-white/95 dark:bg-[#040812]/90 backdrop-blur-md border-b border-slate-200 dark:border-[#00E5FF]/15 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label={isFa ? 'باز کردن منو' : 'Open navigation menu'}
              className="lg:hidden p-2 -ms-2 rounded-lg text-slate-600 dark:text-[#7DEFFF] hover:bg-slate-100 dark:hover:bg-[#00E5FF]/10"
            >
              <Menu className="h-5 w-5" />
            </button>
            <h1 className="text-base font-semibold text-slate-900 dark:text-[#E6FAFF] truncate">
              {isFa ? SECTION_TITLES[activeSection].fa : SECTION_TITLES[activeSection].en}
            </h1>
          </div>

          <button
            type="button"
            onClick={() => setActiveSection('conversations')}
            className="px-3 py-1.5 border border-slate-300 dark:border-[#00E5FF]/35 bg-slate-900 dark:bg-[#00E5FF]/10 text-white dark:text-[#7DEFFF] text-xs font-medium hover:bg-slate-800 dark:hover:bg-[#00E5FF]/20 transition-colors whitespace-nowrap shrink-0"
          >
            {routerModeLabel}
          </button>
        </header>

        <main className="flex-1 px-4 sm:px-6 lg:px-8 py-6">
          {activeSection === 'home' && (
            <DashboardView
              state={state}
              cloudConfigured={cloudConfigured}
              isSending={isSending}
              onNavigate={setActiveSection}
              onQuickPrompt={handleQuickPrompt}
              onToggleReminder={handleToggleReminder}
              onUpdateSettings={updateSettings}
            />
          )}

          {activeSection === 'conversations' && (
            <AssistantView
              messages={state.messages}
              memories={state.memories}
              settings={state.settings}
              cloudConfigured={cloudConfigured}
              isSending={isSending}
              onSendMessage={(text) => void handleSendMessage(text)}
              onConfirmAction={handleConfirmAction}
              onRejectAction={handleRejectAction}
              onUpdateSettings={updateSettings}
              onClearChat={() =>
                setState((prev) => ({ ...prev, messages: INITIAL_STATE.messages }))
              }
            />
          )}

          {activeSection === 'capabilities' && (
            <CapabilitiesView
              permissions={state.permissions}
              actionLogs={state.actionLogs}
              voice={state.settings.voice}
              models={state.models}
              benchmark={state.benchmark}
              locale={state.settings.locale}
              onTogglePermission={handleTogglePermission}
              onRunTestAction={handleRunTestAction}
              onUpdateVoice={updateVoice}
              onToggleModelInstall={handleToggleModelInstall}
              onSetDefaultModel={handleSetDefaultModel}
              onUpdateBenchmark={handleUpdateBenchmark}
            />
          )}

          {activeSection === 'publish' && (
            <PublishView
              contents={state.contents}
              schedules={state.schedules}
              history={state.history}
              locale={state.settings.locale}
              onCreateContent={handleCreateContent}
              onAddSchedule={handleAddSchedule}
              onArchiveContent={handleArchiveContent}
              onRestoreContent={handleRestoreContent}
            />
          )}

          {activeSection === 'calendar' && (
            <CalendarView
              contents={state.contents}
              schedules={state.schedules}
              reminders={state.reminders}
              locale={state.settings.locale}
              onAddReminder={handleAddReminder}
              onToggleReminder={handleToggleReminder}
              onDeleteReminder={handleDeleteReminder}
            />
          )}

          {activeSection === 'memory' && (
            <MemoryView
              memories={state.memories}
              memoryCaptureEnabled={state.settings.memoryCaptureEnabled}
              locale={state.settings.locale}
              onToggleGlobalCapture={(enabled) =>
                updateSettings({ memoryCaptureEnabled: enabled })
              }
              onAddMemory={handleAddMemory}
              onToggleConsent={handleToggleMemoryConsent}
              onDeleteMemory={handleDeleteMemory}
            />
          )}

          {activeSection === 'settings' && (
            <SettingsView settings={state.settings} onUpdateSettings={updateSettings} />
          )}
        </main>
      </div>
    </div>
  );
}
