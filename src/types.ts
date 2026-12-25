export type Locale = 'fa' | 'en';
export type ThemeMode = 'light' | 'dark';

export type NavSection =
  | 'home'
  | 'conversations'
  | 'capabilities'
  | 'publish'
  | 'calendar'
  | 'memory'
  | 'settings';

export type RouterMode = 'auto' | 'offline' | 'online';
export type PrivacyPolicy = 'local_only' | 'cloud_with_consent' | 'cloud_research';
export type RiskLevel = 'L0' | 'L1' | 'L2' | 'L3' | 'L4';

export type IntentType =
  | 'command'
  | 'publish'
  | 'reminder'
  | 'conversation'
  | 'memory'
  | 'research'
  | 'multi_step';

export type PlatformType = 'instagram' | 'tiktok' | 'youtube_shorts' | 'x_twitter' | 'linkedin';
export type ContentStatus = 'draft' | 'ready' | 'scheduled' | 'published' | 'archived';

export interface MediaAsset {
  id: string;
  contentId: string;
  type: 'image' | 'video' | 'audio';
  uri: string;
  label: string;
}

export interface PublishSchedule {
  id: string;
  contentId: string;
  platform: PlatformType;
  scheduledAt: string; // ISO string
  status: 'pending' | 'scheduled' | 'published' | 'cancelled';
  reminderOffsetMinutes: number;
  notes?: string;
}

export interface Reminder {
  id: string;
  title: string;
  datetime: string; // ISO string
  timezone: string;
  scheduleId?: string;
  completed: boolean;
  source: 'manual' | 'assistant' | 'publish';
  createdAt: string;
}

export interface PublishHistoryEntry {
  id: string;
  contentId: string;
  contentTitle: string;
  platform: PlatformType;
  event: 'created' | 'scheduled' | 'published' | 'archived' | 'restored' | 'cancelled';
  timestamp: string;
  detail: string;
}

export interface ContentItem {
  id: string;
  title: string;
  description: string;
  contentType: 'video_edit' | 'short_reel' | 'article' | 'podcast_clip' | 'design_post';
  tags: string[];
  status: ContentStatus;
  thumbnailUri?: string;
  createdAt: string;
  updatedAt: string;
  archived: boolean;
}

export type MemoryLayer = 'short_term' | 'long_term' | 'episodic' | 'semantic';

export interface MemoryItem {
  id: string;
  layer: MemoryLayer;
  topic: string;
  content: string;
  keywords: string[];
  consentGranted: boolean;
  createdAt: string;
  updatedAt: string;
  sourceConversationId?: string;
}

export interface ProposedAction {
  id: string;
  intent: IntentType;
  actionId: string;
  title: string;
  description: string;
  riskLevel: RiskLevel;
  requiresConfirmation: boolean;
  arguments: Record<string, string | number | boolean | undefined>;
  status: 'pending' | 'approved' | 'rejected' | 'executed';
  resultMessage?: string;
}

export interface RouteDecision {
  engine: 'local_llm' | 'local_rule_engine' | 'cloud_llm' | 'cloud_research';
  providerLabel: string;
  privacyPolicy: PrivacyPolicy;
  reasonFa: string;
  reasonEn: string;
  fallbackUsed: boolean;
}

export type GroundingStatus = 'grounded' | 'ungrounded_explanation' | 'unavailable';

export interface ResearchSource {
  url: string;
  title?: string;
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  timestamp: string;
  language: Locale;
  intent?: IntentType;
  route?: RouteDecision;
  proposedAction?: ProposedAction;
  retrievedMemoryIds?: string[];
  sources?: ResearchSource[];
  groundingStatus?: GroundingStatus;
  isError?: boolean;
}

export interface DevicePermission {
  id: 'accessibility' | 'microphone' | 'notifications' | 'media_projection' | 'storage' | 'shortcuts';
  nameFa: string;
  nameEn: string;
  descriptionFa: string;
  descriptionEn: string;
  granted: boolean;
  riskLevel: RiskLevel;
}

export interface ActionLogEntry {
  id: string;
  actionId: string;
  label: string;
  riskLevel: RiskLevel;
  status: 'allowed' | 'confirmed' | 'denied' | 'blocked';
  timestamp: string;
  verification: string;
}

export interface LocalModelSpec {
  id: string;
  name: string;
  category: 'llm' | 'stt' | 'tts' | 'embedding' | 'wakeword';
  runtime: 'LiteRT-LM' | 'llama.cpp' | 'MLC LLM' | 'sherpa-onnx' | 'ONNX';
  sizeGb: number;
  ramRequiredGb: number;
  persianSupport: 'native' | 'good' | 'partial' | 'n/a';
  quantization: string;
  installed: boolean;
  isDefault: boolean;
  version: string;
  sha256Short: string;
  notesFa: string;
  notesEn: string;
}

export interface BenchmarkTarget {
  device: string;
  soc: string;
  ramGb: number;
  freeStorageGb: number;
  coldStartSec: number;
  firstTokenLatencySec: number;
  generationTokPerSec: number;
  peakRamGb: number;
  thermalStatus: 'nominal' | 'warm' | 'throttled';
  persianScoreNotes: string;
}

export interface VoiceConfig {
  wakeWord: string;
  wakeWordEnabled: boolean;
  sensitivity: number; // 0-100
  sttLanguage: 'auto' | 'fa' | 'en';
  ttsRate: number; // 0.7 - 1.4
  ttsVolume: number; // 0 - 100
  ttsVoice: 'persian_calm' | 'persian_crisp' | 'english_studio';
  continuousMode: boolean;
  pushToTalkPreferred: boolean;
}

export interface AppSettings {
  locale: Locale;
  theme: ThemeMode;
  routerMode: RouterMode;
  internetConnected: boolean;
  localModelAvailable: boolean;
  freeRamGb: number;
  memoryCaptureEnabled: boolean;
  cloudConsentForSensitive: boolean;
  l2AutoConfirm: boolean;
  voice: VoiceConfig;
}

export interface AppState {
  settings: AppSettings;
  contents: ContentItem[];
  schedules: PublishSchedule[];
  reminders: Reminder[];
  history: PublishHistoryEntry[];
  memories: MemoryItem[];
  messages: ChatMessage[];
  permissions: DevicePermission[];
  actionLogs: ActionLogEntry[];
  models: LocalModelSpec[];
  benchmark: BenchmarkTarget;
}
