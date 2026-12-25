import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Check, Mic, MicOff, Send, SlidersHorizontal, Trash2, X } from 'lucide-react';
import type { AppSettings, ChatMessage, MemoryItem, ProposedAction, RouterMode } from '../types';
import { formatPrivacyPolicy, formatShortTime } from '../utils/format';

interface AssistantViewProps {
  messages: ChatMessage[];
  memories: MemoryItem[];
  settings: AppSettings;
  cloudConfigured: boolean;
  isSending: boolean;
  onSendMessage: (text: string) => void;
  onConfirmAction: (messageId: string, action: ProposedAction) => void;
  onRejectAction: (messageId: string, action: ProposedAction) => void;
  onUpdateSettings: (patch: Partial<AppSettings>) => void;
  onClearChat: () => void;
}

export function AssistantView({
  messages,
  memories,
  settings,
  cloudConfigured,
  isSending,
  onSendMessage,
  onConfirmAction,
  onRejectAction,
  onUpdateSettings,
  onClearChat,
}: AssistantViewProps) {
  const isFa = settings.locale === 'fa';
  const [input, setInput] = useState('');
  const [showRouterControls, setShowRouterControls] = useState(false);
  const [listening, setListening] = useState(false);
  const [voiceNotice, setVoiceNotice] = useState<string | null>(null);
  const endRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length, isSending]);

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = input.trim();
    if (!trimmed || isSending) return;
    onSendMessage(trimmed);
    setInput('');
  };

  const handlePushToTalk = () => {
    setVoiceNotice(null);
    const w = window as unknown as {
      SpeechRecognition?: new () => {
        lang: string;
        interimResults: boolean;
        onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onerror: () => void;
        onend: () => void;
        start: () => void;
      };
      webkitSpeechRecognition?: new () => {
        lang: string;
        interimResults: boolean;
        onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void;
        onerror: () => void;
        onend: () => void;
        start: () => void;
      };
    };

    const Recognition = w.SpeechRecognition ?? w.webkitSpeechRecognition;
    if (!Recognition) {
      setVoiceNotice(
        isFa
          ? 'مرورگر فعلی از Web Speech API پشتیبانی نمی‌کند. در نسخه اندروید موتور محلی sherpa-onnx این وظیفه را انجام می‌دهد.'
          : 'This browser lacks Web Speech API. Native Android uses on-device sherpa-onnx STT.'
      );
      return;
    }

    try {
      const rec = new Recognition();
      rec.lang = settings.voice.sttLanguage === 'en' ? 'en-US' : 'fa-IR';
      rec.interimResults = false;
      setListening(true);
      rec.onresult = (event) => {
        const transcript = event.results?.[0]?.[0]?.transcript;
        if (transcript) {
          setInput((prev) => (prev ? `${prev} ${transcript}` : transcript));
        }
      };
      rec.onerror = () => {
        setListening(false);
        setVoiceNotice(
          isFa ? 'دسترسی به میکروفون در دسترس نیست.' : 'Microphone recognition unavailable.'
        );
      };
      rec.onend = () => setListening(false);
      rec.start();
    } catch {
      setListening(false);
    }
  };

  const modeOptions: Array<{ id: RouterMode; fa: string; en: string }> = [
    { id: 'auto', fa: 'خودکار (Auto)', en: 'Auto' },
    { id: 'offline', fa: 'آفلاین (Local)', en: 'Offline' },
    { id: 'online', fa: 'آنلاین (Cloud)', en: 'Online' },
  ];

  const promptShortcuts = isFa
    ? [
        'فردا ساعت ۹ یادآوری کن و اسمش رو انتشار ادیت بذار',
        'این ادیت موزیک رو فردا ساعت ۲۰ روی اینستاگرام منتشر کن',
        'یادت باشه رنگ برند اصلی سرمه‌ای و سفید است',
        'اینستاگرام رو باز کن',
        'پرداخت قبض رو انجام بده',
      ]
    : [
        'Remind me tomorrow at 9 to publish music edit',
        'Schedule this synth reel on TikTok tomorrow at 18:00',
        'Remember that my main target phone is Nothing Phone 2a Plus',
        'Open Instagram',
        'Run payment transfer now',
      ];

  return (
    <div className="max-w-5xl mx-auto flex flex-col h-[calc(100vh-8.5rem)] min-h-[540px]">
      {/* Router toolbar */}
      <div className="rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-4 mb-4 space-y-3 shrink-0">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-1 p-1 bg-slate-100 dark:bg-slate-800/80 rounded-lg">
            {modeOptions.map((opt) => (
              <button
                key={opt.id}
                type="button"
                onClick={() => onUpdateSettings({ routerMode: opt.id })}
                className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  settings.routerMode === opt.id
                    ? 'bg-white dark:bg-slate-900 text-slate-900 dark:text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                }`}
              >
                {isFa ? opt.fa : opt.en}
              </button>
            ))}
          </div>

          <div className="flex items-center gap-3 text-xs text-slate-500 dark:text-slate-400">
            <span>
              {settings.internetConnected
                ? isFa
                  ? 'شبکه متصل'
                  : 'Network on'
                : isFa
                  ? 'شبکه قطع'
                  : 'Network off'}
              <span aria-hidden="true"> · </span>
              {cloudConfigured
                ? isFa
                  ? 'ابر آماده'
                  : 'Cloud ready'
                : isFa
                  ? 'فقط محلی'
                  : 'Local only'}
            </span>
            <button
              type="button"
              onClick={() => setShowRouterControls((v) => !v)}
              aria-expanded={showRouterControls}
              className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 whitespace-nowrap shrink-0"
            >
              <SlidersHorizontal className="h-3.5 w-3.5" />
              <span>{isFa ? 'شبیه‌سازی شرایط' : 'Router policy'}</span>
            </button>
            <button
              type="button"
              onClick={onClearChat}
              aria-label={isFa ? 'پاک کردن گفتگو' : 'Clear conversation'}
              className="p-1.5 rounded-lg border border-slate-200 dark:border-slate-700 text-slate-500 hover:text-rose-600 dark:hover:text-rose-400 hover:bg-slate-50 dark:hover:bg-slate-800 shrink-0"
            >
              <Trash2 className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>

        {showRouterControls && (
          <div className="pt-3 border-t border-slate-100 dark:border-slate-800 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 text-xs">
            <label className="flex items-center justify-between gap-2 text-slate-700 dark:text-slate-300">
              <span>{isFa ? 'اتصال اینترنت' : 'Internet connected'}</span>
              <input
                type="checkbox"
                checked={settings.internetConnected}
                onChange={(e) => onUpdateSettings({ internetConnected: e.target.checked })}
                className="h-4 w-4 accent-blue-600"
              />
            </label>
            <label className="flex items-center justify-between gap-2 text-slate-700 dark:text-slate-300">
              <span>{isFa ? 'مدل محلی در دسترس' : 'Local model ready'}</span>
              <input
                type="checkbox"
                checked={settings.localModelAvailable}
                onChange={(e) => onUpdateSettings({ localModelAvailable: e.target.checked })}
                className="h-4 w-4 accent-blue-600"
              />
            </label>
            <label className="flex items-center justify-between gap-2 text-slate-700 dark:text-slate-300">
              <span>{isFa ? 'رضایت ارسال داده حساس' : 'Cloud consent (sensitive)'}</span>
              <input
                type="checkbox"
                checked={settings.cloudConsentForSensitive}
                onChange={(e) => onUpdateSettings({ cloudConsentForSensitive: e.target.checked })}
                className="h-4 w-4 accent-blue-600"
              />
            </label>
            <label className="flex flex-col gap-1 text-slate-700 dark:text-slate-300">
              <span className="flex justify-between">
                <span>{isFa ? 'RAM آزاد' : 'Free RAM'}</span>
                <span className="font-mono tabular-nums">{settings.freeRamGb.toFixed(1)} GB</span>
              </span>
              <input
                type="range"
                min={0.8}
                max={8.0}
                step={0.2}
                value={settings.freeRamGb}
                onChange={(e) => onUpdateSettings({ freeRamGb: Number(e.target.value) })}
                className="accent-blue-600"
              />
            </label>
          </div>
        )}
      </div>

      {/* Conversation stream */}
      <div className="flex-1 overflow-y-auto rounded-xl bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 p-5 space-y-5">
        {messages.map((msg) => {
          const isUser = msg.role === 'user';
          const linkedMemories = (msg.retrievedMemoryIds ?? [])
            .map((id) => memories.find((m) => m.id === id))
            .filter(Boolean) as MemoryItem[];

          return (
            <div key={msg.id} className={`flex flex-col ${isUser ? 'items-end' : 'items-start'}`}>
              <div
                className={`max-w-[85%] rounded-xl px-4 py-3 text-sm leading-relaxed ${
                  isUser
                    ? 'bg-slate-900 text-white dark:bg-blue-600'
                    : msg.isError
                      ? 'bg-rose-50 dark:bg-rose-950/40 text-rose-800 dark:text-rose-200 border border-rose-200 dark:border-rose-900'
                      : 'bg-slate-100 dark:bg-slate-800/80 text-slate-900 dark:text-slate-100'
                }`}
              >
                <p className="whitespace-pre-wrap">{msg.text}</p>
              </div>

              <div className="mt-1.5 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-[11px] text-slate-500 dark:text-slate-400">
                <span className="tabular-nums">{formatShortTime(msg.timestamp, settings.locale)}</span>
                {msg.intent && (
                  <>
                    <span aria-hidden="true">·</span>
                    <span className="font-mono">{msg.intent}</span>
                  </>
                )}
                {msg.route && (
                  <>
                    <span aria-hidden="true">·</span>
                    <span>{msg.route.providerLabel}</span>
                    <span aria-hidden="true">·</span>
                    <span>{formatPrivacyPolicy(msg.route.privacyPolicy, settings.locale)}</span>
                    {msg.route.fallbackUsed && (
                      <>
                        <span aria-hidden="true">·</span>
                        <span className="text-amber-700 dark:text-amber-400">
                          {isFa ? 'مسیر جایگزین' : 'Fallback'}
                        </span>
                      </>
                    )}
                  </>
                )}
              </div>

              {linkedMemories.length > 0 && (
                <p className="mt-1 text-[11px] text-slate-500 dark:text-slate-400">
                  {isFa ? 'حافظه بازیابی‌شده: ' : 'Retrieved memory: '}
                  {linkedMemories.map((m) => m.topic).join(' · ')}
                </p>
              )}

              {msg.groundingStatus && (
                <div className="mt-1.5 max-w-[85%] space-y-1 text-[11px]">
                  <p
                    className={
                      msg.groundingStatus === 'grounded'
                        ? 'text-emerald-700 dark:text-emerald-400 font-medium'
                        : msg.groundingStatus === 'ungrounded_explanation'
                          ? 'text-amber-700 dark:text-amber-400 font-medium'
                          : 'text-slate-500 dark:text-slate-400 font-medium'
                    }
                  >
                    {msg.groundingStatus === 'grounded'
                      ? isFa
                        ? 'تحقیق مستند — منابع بازیابی‌شده از وب:'
                        : 'Grounded research — retrieved web sources:'
                      : msg.groundingStatus === 'ungrounded_explanation'
                        ? isFa
                          ? 'توضیح مدل (منبع وب مستقیمی بازیابی نشد — به‌عنوان واقعیت تأییدشده تلقی نشود)'
                          : 'Model explanation (no web sources retrieved — not verified)'
                        : isFa
                          ? 'اطلاعات آنلاین تأییدشده در دسترس نیست'
                          : 'Verified online information unavailable'}
                  </p>
                  {msg.sources && msg.sources.length > 0 && (
                    <ul className="flex flex-wrap gap-x-3 gap-y-1 text-sky-700 dark:text-sky-400">
                      {msg.sources.map((src) => (
                        <li key={src.url} className="truncate max-w-[260px]">
                          <a
                            href={src.url}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="underline underline-offset-2 hover:text-sky-500 dark:hover:text-sky-300"
                          >
                            {src.title ?? src.url}
                          </a>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              )}

              {/* Confirmation Gate for structured tool actions */}
              {msg.proposedAction && (
                <div className="mt-3 w-full max-w-lg rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0B0F17] p-4 space-y-3">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <p className="text-xs text-slate-500 dark:text-slate-400 font-mono">
                        {msg.proposedAction.actionId}
                        <span aria-hidden="true"> · </span>
                        {msg.proposedAction.riskLevel}
                      </p>
                      <h3 className="text-sm font-semibold text-slate-900 dark:text-white mt-0.5">
                        {msg.proposedAction.title}
                      </h3>
                    </div>
                    <span
                      className={`text-xs font-medium whitespace-nowrap shrink-0 ${
                        msg.proposedAction.status === 'executed'
                          ? 'text-emerald-700 dark:text-emerald-400'
                          : msg.proposedAction.status === 'rejected'
                            ? 'text-slate-500 dark:text-slate-400'
                            : msg.proposedAction.riskLevel === 'L4'
                              ? 'text-rose-700 dark:text-rose-400'
                              : 'text-amber-700 dark:text-amber-400'
                      }`}
                    >
                      {msg.proposedAction.status === 'executed'
                        ? isFa
                          ? 'اجرا شد'
                          : 'Executed'
                        : msg.proposedAction.status === 'rejected'
                          ? isFa
                            ? 'لغو شد'
                            : 'Rejected'
                          : isFa
                            ? 'منتظر تأیید'
                            : 'Awaiting approval'}
                    </span>
                  </div>

                  <p className="text-xs text-slate-600 dark:text-slate-300">
                    {msg.proposedAction.description}
                  </p>

                  <pre
                    dir="ltr"
                    className="text-left text-[11px] font-mono bg-white dark:bg-[#111827] border border-slate-200 dark:border-slate-800 rounded-lg p-3 overflow-x-auto text-slate-700 dark:text-slate-300"
                  >
                    {JSON.stringify(
                      {
                        intent: msg.proposedAction.intent,
                        action: msg.proposedAction.actionId,
                        riskLevel: msg.proposedAction.riskLevel,
                        requiresConfirmation: msg.proposedAction.requiresConfirmation,
                        ...msg.proposedAction.arguments,
                      },
                      null,
                      2
                    )}
                  </pre>

                  {msg.proposedAction.resultMessage && (
                    <p className="text-xs text-emerald-700 dark:text-emerald-400">
                      {msg.proposedAction.resultMessage}
                    </p>
                  )}

                  {msg.proposedAction.status === 'pending' && (
                    <div className="flex items-center gap-2 pt-1">
                      <button
                        type="button"
                        onClick={() => onConfirmAction(msg.id, msg.proposedAction!)}
                        className="px-4 py-2 rounded-lg bg-slate-900 dark:bg-blue-600 text-white text-xs font-medium hover:bg-slate-800 dark:hover:bg-blue-500 transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
                      >
                        <Check className="h-3.5 w-3.5" />
                        <span>
                          {msg.proposedAction.riskLevel === 'L4'
                            ? isFa
                              ? 'تأیید صریح L4'
                              : 'Explicitly Approve L4'
                            : isFa
                              ? 'تأیید و اجرا'
                              : 'Approve & Execute'}
                        </span>
                      </button>
                      <button
                        type="button"
                        onClick={() => onRejectAction(msg.id, msg.proposedAction!)}
                        className="px-4 py-2 rounded-lg border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-300 text-xs font-medium hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
                      >
                        <X className="h-3.5 w-3.5" />
                        <span>{isFa ? 'رد کردن' : 'Cancel'}</span>
                      </button>
                    </div>
                  )}
                </div>
              )}
            </div>
          );
        })}

        {isSending && (
          <div className="text-xs text-slate-500 dark:text-slate-400">
            {isFa ? 'در حال پردازش درخواست...' : 'Processing request...'}
          </div>
        )}
        <div ref={endRef} />
      </div>

      {/* Shortcuts & composer */}
      <div className="mt-3 space-y-2.5 shrink-0">
        {voiceNotice && (
          <p className="text-xs text-amber-700 dark:text-amber-400 px-1">{voiceNotice}</p>
        )}

        <div className="flex flex-wrap gap-x-4 gap-y-1.5 text-xs text-slate-500 dark:text-slate-400 px-1">
          {promptShortcuts.map((sc) => (
            <button
              key={sc}
              type="button"
              onClick={() => setInput(sc)}
              className="hover:text-slate-900 dark:hover:text-white underline underline-offset-4 decoration-slate-300 dark:decoration-slate-700 truncate max-w-[260px]"
            >
              {sc}
            </button>
          ))}
        </div>

        <form onSubmit={handleSubmit} className="flex items-center gap-2">
          <button
            type="button"
            onClick={handlePushToTalk}
            aria-label={
              listening
                ? isFa
                  ? 'در حال شنیدن...'
                  : 'Listening...'
                : isFa
                  ? 'فرمان صوتی (Push-to-Talk)'
                  : 'Push-to-Talk voice input'
            }
            className={`min-h-[46px] min-w-[46px] rounded-xl border flex items-center justify-center transition-colors shrink-0 ${
              listening
                ? 'bg-rose-600 border-rose-600 text-white'
                : 'bg-white dark:bg-[#111827] border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800'
            }`}
          >
            {listening ? <MicOff className="h-4 w-4" /> : <Mic className="h-4 w-4" />}
          </button>

          <input
            type="text"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            aria-label={isFa ? 'پیام یا فرمان برای Jarvis' : 'Message or command for Jarvis'}
            placeholder={
              isFa
                ? 'فرمان یا سوال خود را بنویسید...'
                : 'Write a command, schedule request, or question...'
            }
            className="flex-1 min-h-[46px] px-4 rounded-xl border border-slate-300 dark:border-slate-700 bg-white dark:bg-[#111827] text-sm text-slate-900 dark:text-white placeholder:text-slate-400"
          />

          <button
            type="submit"
            disabled={isSending || !input.trim()}
            className="min-h-[46px] px-5 rounded-xl bg-slate-900 dark:bg-blue-600 text-white text-sm font-medium hover:bg-slate-800 dark:hover:bg-blue-500 disabled:opacity-40 transition-colors flex items-center gap-2 whitespace-nowrap shrink-0"
          >
            <Send className="h-4 w-4" />
            <span>{isFa ? 'ارسال' : 'Send'}</span>
          </button>
        </form>
      </div>
    </div>
  );
}
