import test from 'node:test';
import assert from 'node:assert/strict';
import {
  canCallCloudEndpoint,
  classifyResearchResponse,
  classifyRiskLevel,
  detectLanguage,
  evaluateActionAuthorization,
  extractReminderTitle,
  extractUrlCitations,
  parseUserRequest,
  resolveModelRoute,
  shouldCheckCloudHealth,
} from './orchestrator';
import {
  archiveContentSafely,
  createScheduleWithReminder,
  filterContents,
} from './publish';
import { retrieveRelevantMemories } from './memory';
import { evaluateBenchmarkTargets, evaluateModelCompatibility } from './models';
import type { BenchmarkTarget, ContentItem, LocalModelSpec, MemoryItem, PublishHistoryEntry } from '../types';

test('detectLanguage recognizes Persian and English inputs', () => {
  assert.equal(detectLanguage('فردا ساعت ۹ یادآوری کن'), 'fa');
  assert.equal(detectLanguage('Open Instagram please'), 'en');
});

test('parseUserRequest extracts Persian reminder intent and structured arguments', () => {
  const ref = new Date('2026-12-25T09:00:00Z');
  const parsed = parseUserRequest('فردا ساعت ۹ یادآوری کن و اسمش رو انتشار ادیت بذار', ref);
  assert.equal(parsed.intent, 'reminder');
  assert.equal(parsed.proposedAction?.actionId, 'create_reminder');
  assert.equal(parsed.proposedAction?.arguments.title, 'انتشار ادیت');
  assert.equal(parsed.proposedAction?.requiresConfirmation, true);
  assert.equal(parsed.proposedAction?.riskLevel, 'L2');
});

test('parseUserRequest detects Persian app-open command at L1', () => {
  const parsed = parseUserRequest('اینستاگرام رو باز کن');
  assert.equal(parsed.intent, 'command');
  assert.equal(parsed.proposedAction?.actionId, 'open_app');
  assert.equal(parsed.proposedAction?.riskLevel, 'L1');
  assert.equal(parsed.proposedAction?.arguments.appName, 'اینستاگرام');
});

test('parseUserRequest elevates payment or full delete to L4', () => {
  assert.equal(classifyRiskLevel('payment_action'), 'L4');
  assert.equal(classifyRiskLevel('schedule_publish'), 'L3');
  const parsed = parseUserRequest('پرداخت قبض رو انجام بده');
  assert.equal(parsed.proposedAction?.riskLevel, 'L4');
  assert.equal(parsed.proposedAction?.requiresConfirmation, true);
});

test('resolveModelRoute keeps offline mode local and falls back cleanly without RAM', () => {
  const parsed = parseUserRequest('به نظرت این ایده خوبه؟');
  const normalOffline = resolveModelRoute({
    mode: 'offline',
    internetConnected: true,
    localModelAvailable: true,
    freeRamGb: 4.5,
    cloudConsentForSensitive: true,
    parsed,
  });
  assert.equal(normalOffline.privacyPolicy, 'local_only');
  assert.equal(normalOffline.engine, 'local_llm');

  const lowRamOffline = resolveModelRoute({
    mode: 'offline',
    internetConnected: false,
    localModelAvailable: true,
    freeRamGb: 1.2,
    cloudConsentForSensitive: false,
    parsed,
  });
  assert.equal(lowRamOffline.engine, 'local_rule_engine');
  assert.equal(lowRamOffline.fallbackUsed, true);
});

test('resolveModelRoute never sends sensitive data to cloud without consent in online mode', () => {
  const parsed = parseUserRequest('یادت باشه رمز پروژه جدید محرمانه است');
  const route = resolveModelRoute({
    mode: 'online',
    internetConnected: true,
    localModelAvailable: true,
    freeRamGb: 5,
    cloudConsentForSensitive: false,
    parsed,
  });
  assert.equal(route.privacyPolicy, 'local_only');
  assert.equal(route.fallbackUsed, true);
});

test('resolveModelRoute routes research queries to cloud in Auto mode when online', () => {
  const parsed = parseUserRequest('آخرین نسخه کتابخانه sherpa-onnx چیه؟');
  assert.equal(parsed.intent, 'research');
  const route = resolveModelRoute({
    mode: 'auto',
    internetConnected: true,
    localModelAvailable: true,
    freeRamGb: 5,
    cloudConsentForSensitive: false,
    parsed,
  });
  assert.equal(route.engine, 'cloud_research');
  assert.equal(route.privacyPolicy, 'cloud_research');
});

test('extractReminderTitle cleans English reminder strings', () => {
  assert.equal(extractReminderTitle('Remind me tomorrow at 8 to review edit'), 'review edit');
});

test('createScheduleWithReminder links automatic prior reminder and history entry', () => {
  const content: ContentItem = {
    id: 'c1',
    title: 'New Music Edit',
    description: 'Synth reel',
    contentType: 'video_edit',
    tags: ['music'],
    status: 'ready',
    createdAt: '2026-12-25T08:00:00Z',
    updatedAt: '2026-12-25T08:00:00Z',
    archived: false,
  };
  const bundle = createScheduleWithReminder(
    { content, platform: 'instagram', scheduledAt: '2026-12-26T20:00:00.000Z', reminderOffsetMinutes: 30 },
    'test1',
    '2026-12-25T09:00:00Z'
  );
  assert.equal(bundle.schedule.id, bundle.reminder.scheduleId);
  assert.equal(bundle.reminder.datetime, '2026-12-26T19:30:00.000Z');
  assert.equal(bundle.historyEntry.event, 'scheduled');
});

test('archiveContentSafely soft-deletes content while preserving publish history', () => {
  const contents: ContentItem[] = [
    {
      id: 'c1',
      title: 'Keep History Edit',
      description: 'Desc',
      contentType: 'video_edit',
      tags: ['edit'],
      status: 'published',
      createdAt: '2026-12-25T08:00:00Z',
      updatedAt: '2026-12-25T08:00:00Z',
      archived: false,
    },
  ];
  const existingHistory: PublishHistoryEntry[] = [
    {
      id: 'h1',
      contentId: 'c1',
      contentTitle: 'Keep History Edit',
      platform: 'tiktok',
      event: 'published',
      timestamp: '2026-12-24T12:00:00Z',
      detail: 'Published to TikTok',
    },
  ];
  const result = archiveContentSafely(contents, existingHistory, 'c1', '2026-12-25T10:00:00Z');
  assert.equal(result.contents[0].archived, true);
  assert.equal(result.history.length, 2);
  assert.equal(filterContents(result.contents, '', 'active').length, 0);
  assert.equal(filterContents(result.contents, '', 'archived').length, 1);
});

test('retrieveRelevantMemories respects consent flag and caps top results', () => {
  const memories: MemoryItem[] = [
    {
      id: 'm1',
      layer: 'semantic',
      topic: 'Publish Architecture',
      content: 'Offline-first multi-platform scheduling approved',
      keywords: ['publish', 'offline', 'scheduling'],
      consentGranted: true,
      createdAt: '2026-12-20T00:00:00Z',
      updatedAt: '2026-12-20T00:00:00Z',
    },
    {
      id: 'm2',
      layer: 'long_term',
      topic: 'Private Note',
      content: 'Publish secret key should not be retrieved',
      keywords: ['publish'],
      consentGranted: false,
      createdAt: '2026-12-21T00:00:00Z',
      updatedAt: '2026-12-21T00:00:00Z',
    },
  ];
  const retrieved = retrieveRelevantMemories('publish scheduling', memories, 3);
  assert.equal(retrieved.length, 1);
  assert.equal(retrieved[0].id, 'm1');
});

test('evaluateModelCompatibility and benchmark target evaluation match Nothing Phone 2a Plus budget', () => {
  const benchmark: BenchmarkTarget = {
    device: 'Nothing Phone (2a) Plus',
    soc: 'Dimensity 7350 Pro',
    ramGb: 12,
    freeStorageGb: 42,
    coldStartSec: 3.4,
    firstTokenLatencySec: 2.8,
    generationTokPerSec: 11.4,
    peakRamGb: 5.2,
    thermalStatus: 'nominal',
    persianScoreNotes: 'Good',
  };
  const models: LocalModelSpec[] = [
    {
      id: 'q4-4b',
      name: 'Qwen-4B-Instruct Q4',
      category: 'llm',
      runtime: 'llama.cpp',
      sizeGb: 2.8,
      ramRequiredGb: 4.5,
      persianSupport: 'native',
      quantization: 'Q4_K_M',
      installed: false,
      isDefault: false,
      version: '1.0',
      sha256Short: 'abc123',
      notesFa: '',
      notesEn: '',
    },
  ];
  const report = evaluateModelCompatibility(models[0], models, benchmark);
  assert.equal(report.status, 'compatible');
  const checks = evaluateBenchmarkTargets(benchmark);
  assert.equal(checks.latencyMeetsTarget, true);
  assert.equal(checks.speedMeetsTarget, true);
  assert.equal(checks.ramHealthy, true);
});

test('evaluateActionAuthorization enforces l2AutoConfirm without ever bypassing L3 or L4', () => {
  const l2Allowed = evaluateActionAuthorization(
    { actionId: 'create_reminder', riskLevel: 'L2' },
    { l2AutoConfirm: true, memoryCaptureEnabled: true }
  );
  assert.equal(l2Allowed.allowedToExecuteImmediately, true);
  assert.equal(l2Allowed.requiresConfirmation, false);
  assert.equal(l2Allowed.blocked, false);

  const l2Manual = evaluateActionAuthorization(
    { actionId: 'create_reminder', riskLevel: 'L2' },
    { l2AutoConfirm: false, memoryCaptureEnabled: true }
  );
  assert.equal(l2Manual.allowedToExecuteImmediately, false);
  assert.equal(l2Manual.requiresConfirmation, true);

  // Even with l2AutoConfirm ON and a spoofed lower riskLevel, L3 and L4 stay authoritative and require confirmation.
  const l3Spoofed = evaluateActionAuthorization(
    { actionId: 'schedule_publish', riskLevel: 'L2' },
    { l2AutoConfirm: true, memoryCaptureEnabled: true }
  );
  assert.equal(l3Spoofed.authoritativeRiskLevel, 'L3');
  assert.equal(l3Spoofed.allowedToExecuteImmediately, false);
  assert.equal(l3Spoofed.requiresConfirmation, true);

  const l4Spoofed = evaluateActionAuthorization(
    { actionId: 'payment_action', riskLevel: 'L1' },
    { l2AutoConfirm: true, memoryCaptureEnabled: true }
  );
  assert.equal(l4Spoofed.authoritativeRiskLevel, 'L4');
  assert.equal(l4Spoofed.allowedToExecuteImmediately, false);
  assert.equal(l4Spoofed.requiresConfirmation, true);
});

test('evaluateActionAuthorization blocks save_memory when memoryCaptureEnabled is false', () => {
  const blocked = evaluateActionAuthorization(
    { actionId: 'save_memory', riskLevel: 'L2' },
    { l2AutoConfirm: true, memoryCaptureEnabled: false }
  );
  assert.equal(blocked.blocked, true);
  assert.equal(blocked.allowedToExecuteImmediately, false);
  assert.equal(blocked.requiresConfirmation, false);

  const allowedWhenEnabled = evaluateActionAuthorization(
    { actionId: 'save_memory', riskLevel: 'L2' },
    { l2AutoConfirm: false, memoryCaptureEnabled: true }
  );
  assert.equal(allowedWhenEnabled.blocked, false);
  assert.equal(allowedWhenEnabled.requiresConfirmation, true);
});

test('evaluateActionAuthorization blocks ui_click when accessibility permission is revoked', () => {
  const decision = evaluateActionAuthorization(
    { actionId: 'ui_click', riskLevel: 'L2' },
    { l2AutoConfirm: true, memoryCaptureEnabled: true, accessibilityGranted: false }
  );
  assert.equal(decision.blocked, true);
  assert.equal(decision.allowedToExecuteImmediately, false);
});

test('offline mode blocks health checks, cloud requests, and research fallback to cloud', () => {
  assert.equal(shouldCheckCloudHealth({ routerMode: 'offline', internetConnected: true }), false);
  assert.equal(shouldCheckCloudHealth({ routerMode: 'auto', internetConnected: false }), false);
  assert.equal(shouldCheckCloudHealth({ routerMode: 'auto', internetConnected: true }), true);
  assert.equal(shouldCheckCloudHealth({ routerMode: 'online', internetConnected: true }), true);

  const parsedResearch = parseUserRequest('latest version of sherpa-onnx');
  const offlineRoute = resolveModelRoute({
    mode: 'offline',
    internetConnected: true,
    localModelAvailable: true,
    freeRamGb: 6,
    cloudConsentForSensitive: true,
    parsed: parsedResearch,
  });
  assert.equal(offlineRoute.privacyPolicy, 'local_only');
  assert.notEqual(offlineRoute.engine, 'cloud_research');
  assert.notEqual(offlineRoute.engine, 'cloud_llm');
  assert.equal(
    canCallCloudEndpoint(
      { ...offlineRoute, engine: 'cloud_research' },
      { routerMode: 'offline', internetConnected: true },
      false
    ),
    false
  );
  assert.equal(
    canCallCloudEndpoint(
      { ...offlineRoute, engine: 'cloud_research' },
      { routerMode: 'auto', internetConnected: true },
      false
    ),
    true
  );
});

test('extractUrlCitations and classifyResearchResponse enforce real sources before marking grounded', () => {
  const steps = [
    {
      type: 'model_output',
      content: [
        {
          type: 'text',
          text: 'Example',
          annotations: [
            { type: 'url_citation', url: 'https://github.com/k2-fsa/sherpa-onnx', title: 'sherpa-onnx' },
            { type: 'url_citation', url: 'https://github.com/k2-fsa/sherpa-onnx', title: 'duplicate' },
            { type: 'url_citation', url: 'javascript:alert(1)', title: 'unsafe' },
          ],
        },
      ],
    },
  ];
  const extracted = extractUrlCitations(steps);
  assert.equal(extracted.length, 1);
  assert.equal(extracted[0].url, 'https://github.com/k2-fsa/sherpa-onnx');
  assert.equal(extracted[0].title, 'sherpa-onnx');

  assert.equal(classifyResearchResponse('Verified fact', extracted), 'grounded');
  assert.equal(classifyResearchResponse('General explanation without web hits', []), 'ungrounded_explanation');
  assert.equal(classifyResearchResponse('   ', extracted), 'unavailable');
});

