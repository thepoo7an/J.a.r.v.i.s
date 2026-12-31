import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { GoogleGenAI } from '@google/genai';

const PORT = Number(process.env.PORT || 3000);
const ROOT = process.cwd();
const ANDROID_ROOT = path.resolve(ROOT, 'JarvisAndroid');
const INDEX_FILE = path.resolve(ROOT, 'public', 'index.html');

const DEFAULT_MODEL = 'gemini-helium';
const ALLOWED_MODELS = new Set(['gemini-helium', 'gemini-3.5-flash-lite']);
const ALLOWED_ACTION_IDS = new Set([
  'read_answer',
  'read_research',
  'summary_local',
  'open_app',
  'create_reminder',
  'save_memory',
  'schedule_publish',
  'payment_action',
]);
const ALLOWED_RISKS = new Set(['L0', 'L1', 'L2', 'L3', 'L4']);
const MAX_BODY_BYTES = 64 * 1024;
const MAX_IMAGE_BODY_BYTES = 7 * 1024 * 1024;
const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const ALLOWED_IMAGE_MIMES = new Set(['image/jpeg', 'image/png', 'image/webp']);
const ALLOWED_SUGGESTED_KINDS = new Set(['reminder', 'publish_draft', 'memory', 'info']);
const MAX_PROMPT_CHARS = 8000;

const geminiApiKey = process.env.GEMINI_API_KEY?.trim() || '';
const ai = geminiApiKey
  ? new GoogleGenAI({
      apiKey: geminiApiKey,
      httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
    })
  : null;

function countKotlinFiles(dir) {
  if (!fs.existsSync(dir)) return 0;
  let total = 0;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) total += countKotlinFiles(full);
    else if (entry.name.endsWith('.kt')) total += 1;
  }
  return total;
}

function readAndroidVersion() {
  const gradlePath = path.join(ANDROID_ROOT, 'app', 'build.gradle.kts');
  if (!fs.existsSync(gradlePath)) return '0.4.0';
  const match = fs.readFileSync(gradlePath, 'utf8').match(/versionName\s*=\s*"([^"]+)"/);
  return match ? match[1] : '0.4.0';
}

function sendJson(res, status, payload) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
  });
  res.end(JSON.stringify(payload));
}

function readJsonBody(req, maxBytes = MAX_BODY_BYTES) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        const err = new Error('Request payload too large.');
        err.statusCode = 413;
        reject(err);
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      try {
        const raw = Buffer.concat(chunks).toString('utf8');
        resolve(raw ? JSON.parse(raw) : {});
      } catch {
        const err = new Error('Invalid JSON body.');
        err.statusCode = 400;
        reject(err);
      }
    });
    req.on('error', reject);
  });
}

function extractHttpStatus(err) {
  const code = Number(err?.status || err?.statusCode || err?.code);
  if (Number.isInteger(code) && code >= 400 && code <= 599) return code;
  const msg = String(err?.message || '');
  if (/API_KEY_INVALID|400/i.test(msg)) return 400;
  if (/PERMISSION_DENIED|403/i.test(msg)) return 403;
  if (/NOT_FOUND|404/i.test(msg)) return 404;
  if (/RESOURCE_EXHAUSTED|429/i.test(msg)) return 429;
  return 502;
}

function formatGeminiError(status, err) {
  if (status === 400 || status === 403) {
    return 'Gemini API rejected the request. Please verify the API key in Settings > Secrets.';
  }
  if (status === 429) {
    return 'Gemini API quota exceeded (429 RESOURCE_EXHAUSTED). Please retry later or check your quota.';
  }
  if (status === 404) {
    return 'Requested Gemini model was not found (404).';
  }
  const raw = typeof err?.message === 'string' ? err.message.slice(0, 240) : 'Upstream Gemini request failed.';
  return raw;
}

async function createInteractionWithRetry(params) {
  let attempt = 0;
  while (true) {
    try {
      return await ai.interactions.create(params);
    } catch (err) {
      const status = extractHttpStatus(err);
      const transient = status === 502 || status === 503 || status === 504;
      if (!transient || attempt >= 1) throw err;
      attempt += 1;
      await new Promise((r) => setTimeout(r, 450 * attempt));
    }
  }
}

async function handleGeminiChat(req, res) {
  if (req.method !== 'POST') {
    sendJson(res, 405, { error: 'Method not allowed. Use POST.' });
    return;
  }

  let body;
  try {
    body = await readJsonBody(req);
  } catch (err) {
    sendJson(res, err.statusCode || 400, { error: err.message || 'Invalid request body.' });
    return;
  }

  const mode = typeof body.mode === 'string' ? body.mode.toUpperCase() : 'AUTO';
  if (mode === 'OFFLINE') {
    sendJson(res, 403, { error: 'Cloud requests are disabled while Icy is in Offline mode.' });
    return;
  }

  if (!ai) {
    sendJson(res, 503, {
      error: 'GEMINI_API_KEY is not configured on the server. Add it in Settings > Secrets.',
    });
    return;
  }

  const prompt = typeof body.prompt === 'string' ? body.prompt.trim() : '';
  if (!prompt) {
    sendJson(res, 400, { error: 'Prompt must be a non-empty string.' });
    return;
  }
  if (prompt.length > MAX_PROMPT_CHARS) {
    sendJson(res, 400, { error: `Prompt exceeds maximum length (${MAX_PROMPT_CHARS} chars).` });
    return;
  }

  const locale = body.locale === 'en' ? 'en' : 'fa';
  const requestedModel = typeof body.model === 'string' ? body.model.trim() : DEFAULT_MODEL;
  const model = ALLOWED_MODELS.has(requestedModel) ? requestedModel : DEFAULT_MODEL;

  const memories = Array.isArray(body.memories)
    ? body.memories
        .slice(0, 5)
        .filter((m) => m && typeof m.topic === 'string' && typeof m.content === 'string')
        .map((m) => ({
          topic: m.topic.trim().slice(0, 80),
          content: m.content.trim().slice(0, 320),
        }))
        .filter((m) => m.topic && m.content)
    : [];

  const memoryBlock = memories.length
    ? `\nConsented user memories:\n${memories.map((m) => `- ${m.topic}: ${m.content}`).join('\n')}`
    : '';

  const TONE_INSTRUCTIONS = {
    CONCISE: {
      fa: 'پاسخ‌ها را کوتاه، رسمی، دقیق و مستقیم بنویس (در صورت امکان ۱ تا ۳ جمله کوتاه).',
      en: 'Keep answers crisp, formal, and straight to the point (1-3 short sentences when possible).',
    },
    FRIENDLY: {
      fa: 'لحن گرم، صمیمی، دلگرم‌کننده و روان داشته باش و در عین حال دقیق و کاربردی بمان.',
      en: 'Use a warm, encouraging, conversational tone while staying helpful and accurate.',
    },
    ANALYTICAL: {
      fa: 'پاسخ را با ساختار تحلیلی، نکات کلیدی، مقایسه مزایا/معایب و قدم بعدی عملی ارائه بده.',
      en: 'Give structured reasoning with clear trade-offs, bullet points, and practical next steps.',
    },
  };
  const requestedTone = typeof body.tone === 'string' ? body.tone.toUpperCase() : 'CONCISE';
  const tonePack = TONE_INSTRUCTIONS[requestedTone] || TONE_INSTRUCTIONS.CONCISE;

  const systemInstruction =
    locale === 'fa'
      ? [
          'تو آیسی (Icy) دستیار هوشمند شخصی و امن اندروید هستی.',
          tonePack.fa,
          'در آرایه steps فقط مراحل عملیاتی مرتبط با درخواست کاربر را قرار بده (حداکثر ۵ مرحله).',
          'برای اقدامات حساس (زمان‌بندی انتشار = L3، پرداخت/حذف کامل = L4) همیشه سطح ریسک واقعی را اعلام کن.',
          'فقط actionId مجاز استفاده کن: read_answer, read_research, summary_local, open_app, create_reminder, save_memory, schedule_publish, payment_action.',
        ].join(' ')
      : [
          'You are Icy, a privacy-first personal Android AI assistant.',
          tonePack.en,
          'Populate steps only with concrete actionable steps for the user goal (max 5).',
          'Always report honest riskLevel (schedule_publish = L3, payment/full delete = L4).',
          'Allowed actionId values: read_answer, read_research, summary_local, open_app, create_reminder, save_memory, schedule_publish, payment_action.',
        ].join(' ');

  try {
    const interaction = await createInteractionWithRetry({
      model,
      system_instruction: systemInstruction,
      input: `${prompt}${memoryBlock}`,
      generation_config: { thinking_level: 'low' },
      store: false,
      response_format: {
        type: 'text',
        mime_type: 'application/json',
        schema: {
          type: 'object',
          properties: {
            reply: {
              type: 'string',
              description: 'Helpful concise response to the user in their selected language.',
            },
            steps: {
              type: 'array',
              description: 'Ordered task steps (0 to 5 items) extracted from the user request.',
              items: {
                type: 'object',
                properties: {
                  title: { type: 'string', description: 'Short step description.' },
                  actionId: {
                    type: 'string',
                    description:
                      'One of: read_answer, read_research, summary_local, open_app, create_reminder, save_memory, schedule_publish, payment_action',
                  },
                  riskLevel: {
                    type: 'string',
                    description: 'One of: L0, L1, L2, L3, L4',
                  },
                },
                required: ['title', 'actionId', 'riskLevel'],
              },
            },
          },
          required: ['reply', 'steps'],
        },
      },
    });

    const rawText = (interaction.output_text || '').trim();
    if (!rawText) {
      sendJson(res, 502, { error: 'Gemini returned an empty response.' });
      return;
    }

    let parsed;
    try {
      parsed = JSON.parse(rawText);
    } catch {
      parsed = { reply: rawText, steps: [] };
    }

    const reply =
      typeof parsed?.reply === 'string' && parsed.reply.trim()
        ? parsed.reply.trim().slice(0, 6000)
        : rawText.slice(0, 6000);

    const steps = Array.isArray(parsed?.steps)
      ? parsed.steps
          .slice(0, 5)
          .filter((s) => s && typeof s.title === 'string' && s.title.trim())
          .map((s) => ({
            title: s.title.trim().slice(0, 160),
            actionId: ALLOWED_ACTION_IDS.has(s.actionId) ? s.actionId : 'read_answer',
            riskLevel: ALLOWED_RISKS.has(s.riskLevel) ? s.riskLevel : 'L0',
          }))
      : [];

    sendJson(res, 200, {
      model,
      reply,
      steps,
    });
  } catch (err) {
    const status = extractHttpStatus(err);
    console.error(`[gemini] HTTP ${status}:`, err?.message || err);
    sendJson(res, status, { error: formatGeminiError(status, err) });
  }
}

function sanitizeHttpUrl(raw) {
  if (typeof raw !== 'string' || !raw.trim()) return null;
  try {
    const parsed = new URL(raw.trim());
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') return null;
    return parsed.toString();
  } catch {
    return null;
  }
}

function extractUrlCitations(interaction) {
  const byUrl = new Map();
  for (const step of interaction?.steps || []) {
    if (step?.type !== 'model_output') continue;
    for (const block of step?.content || []) {
      if (block?.type !== 'text') continue;
      for (const ann of block?.annotations || []) {
        if (ann?.type === 'url_citation' && ann?.url) {
          const safeUrl = sanitizeHttpUrl(ann.url);
          if (safeUrl && !byUrl.has(safeUrl)) {
            const title = typeof ann.title === 'string' ? ann.title.trim().slice(0, 140) : '';
            byUrl.set(safeUrl, { url: safeUrl, title: title || new URL(safeUrl).hostname });
          }
        }
      }
    }
  }
  return [...byUrl.values()].slice(0, 10);
}

async function handleGeminiResearch(req, res) {
  if (req.method !== 'POST') {
    sendJson(res, 405, { error: 'Method not allowed. Use POST.' });
    return;
  }

  let body;
  try {
    body = await readJsonBody(req);
  } catch (err) {
    sendJson(res, err.statusCode || 400, { error: err.message || 'Invalid request body.' });
    return;
  }

  const mode = typeof body.mode === 'string' ? body.mode.toUpperCase() : 'AUTO';
  if (mode === 'OFFLINE') {
    sendJson(res, 403, { error: 'Web research is disabled while Icy is in Offline mode.' });
    return;
  }
  if (!ai) {
    sendJson(res, 503, { error: 'GEMINI_API_KEY is not configured on the server.' });
    return;
  }

  const prompt = typeof body.prompt === 'string' ? body.prompt.trim() : '';
  if (!prompt) {
    sendJson(res, 400, { error: 'Prompt must be a non-empty string.' });
    return;
  }
  if (prompt.length > MAX_PROMPT_CHARS) {
    sendJson(res, 400, { error: `Prompt exceeds maximum length (${MAX_PROMPT_CHARS} chars).` });
    return;
  }

  const locale = body.locale === 'en' ? 'en' : 'fa';
  const requestedModel = typeof body.model === 'string' ? body.model.trim() : DEFAULT_MODEL;
  const model = ALLOWED_MODELS.has(requestedModel) ? requestedModel : DEFAULT_MODEL;

  const researchTone = typeof body.tone === 'string' ? body.tone.toUpperCase() : 'CONCISE';
  const researchToneHint =
    researchTone === 'FRIENDLY'
      ? (locale === 'fa' ? ' لحن پاسخ گرم و صمیمی باشد.' : ' Use a warm, conversational tone.')
      : researchTone === 'ANALYTICAL'
        ? (locale === 'fa' ? ' نکات کلیدی را با ساختار تحلیلی و مقایسه کوتاه بیان کن.' : ' Present structured key findings and trade-offs.')
        : (locale === 'fa' ? ' پاسخ کوتاه، رسمی و دقیق باشد.' : ' Keep the response crisp and formal.');

  const systemInstruction =
    (locale === 'fa'
      ? 'تو آیسی (Icy) هستی. با جستجوی زنده وب، پاسخ دقیق، خلاصه و به‌روز به زبان فارسی بده و به اطلاعات واقعی و تأییدشده استناد کن.'
      : 'You are Icy. Use live web search grounding to give a concise, accurate, up-to-date English summary citing verified sources.') +
    researchToneHint;

  try {
    const interaction = await createInteractionWithRetry({
      model,
      system_instruction: systemInstruction,
      input: prompt,
      tools: [{ type: 'google_search' }],
      generation_config: { thinking_level: 'low' },
      store: false,
    });

    const reply = (interaction.output_text || '').trim();
    if (!reply) {
      sendJson(res, 502, { error: 'Gemini returned an empty research response.' });
      return;
    }

    const sources = extractUrlCitations(interaction);
    sendJson(res, 200, {
      model,
      reply: reply.slice(0, 6000),
      sources,
      groundingStatus: sources.length > 0 ? 'GROUNDED' : 'UNGROUNDED_EXPLANATION',
    });
  } catch (err) {
    const status = extractHttpStatus(err);
    console.error(`[gemini-research] HTTP ${status}:`, err?.message || err);
    sendJson(res, status, { error: formatGeminiError(status, err) });
  }
}

async function handleGeminiBrief(req, res) {
  if (req.method !== 'POST') {
    sendJson(res, 405, { error: 'Method not allowed. Use POST.' });
    return;
  }

  let body;
  try {
    body = await readJsonBody(req);
  } catch (err) {
    sendJson(res, err.statusCode || 400, { error: err.message || 'Invalid request body.' });
    return;
  }

  const mode = typeof body.mode === 'string' ? body.mode.toUpperCase() : 'AUTO';
  if (mode === 'OFFLINE') {
    sendJson(res, 403, { error: 'Smart Daily Brief cloud analysis is disabled in Offline mode.' });
    return;
  }
  if (!ai) {
    sendJson(res, 503, { error: 'GEMINI_API_KEY is not configured on the server.' });
    return;
  }

  const locale = body.locale === 'en' ? 'en' : 'fa';
  const sanitizeList = (arr, limit, maxLen) =>
    Array.isArray(arr)
      ? arr
          .slice(0, limit)
          .filter((item) => typeof item === 'string' && item.trim())
          .map((item) => item.trim().slice(0, maxLen))
      : [];

  const reminders = sanitizeList(body.reminders, 10, 120);
  const schedules = sanitizeList(body.schedules, 10, 120);
  const memories = sanitizeList(body.memories, 5, 160);

  const contextLines = [
    `Active reminders (next 24h): ${reminders.length ? reminders.join('; ') : 'none'}`,
    `Upcoming Publish schedules: ${schedules.length ? schedules.join('; ') : 'none'}`,
    `Recent consented memories: ${memories.length ? memories.join('; ') : 'none'}`,
  ].join('\n');

  const briefTone = typeof body.tone === 'string' ? body.tone.toUpperCase() : 'CONCISE';
  const briefToneHint =
    briefTone === 'FRIENDLY'
      ? (locale === 'fa' ? ' با لحن گرم و انگیزه‌بخش.' : ' Use a warm, energizing tone.')
      : briefTone === 'ANALYTICAL'
        ? (locale === 'fa' ? ' با اولویت‌بندی تحلیلی و منطقی.' : ' Use analytical prioritization.')
        : '';

  const systemInstruction =
    (locale === 'fa'
      ? 'تو آیسی هستی. یک گزارش روزانه خیلی کوتاه، پرانرژی و عملی در حداکثر ۳ خط کوتاه به فارسی بنویس که اولویت‌های امروز کاربر را مشخص کند.'
      : 'You are Icy. Write an ultra-concise, actionable daily brief in at most 3 short bullets in English prioritizing the user’s day.') +
    briefToneHint;

  try {
    const interaction = await createInteractionWithRetry({
      model: DEFAULT_MODEL,
      system_instruction: systemInstruction,
      input: contextLines,
      generation_config: { thinking_level: 'low' },
      store: false,
    });
    const brief = (interaction.output_text || '').trim();
    if (!brief) {
      sendJson(res, 502, { error: 'Gemini returned an empty brief.' });
      return;
    }
    sendJson(res, 200, { model: DEFAULT_MODEL, brief: brief.slice(0, 1800) });
  } catch (err) {
    const status = extractHttpStatus(err);
    console.error(`[gemini-brief] HTTP ${status}:`, err?.message || err);
    sendJson(res, status, { error: formatGeminiError(status, err) });
  }
}

async function handleGeminiVision(req, res) {
  if (req.method !== 'POST') {
    sendJson(res, 405, { error: 'Method not allowed. Use POST.' });
    return;
  }

  let body;
  try {
    body = await readJsonBody(req, MAX_IMAGE_BODY_BYTES);
  } catch (err) {
    sendJson(res, err.statusCode || 400, { error: err.message || 'Invalid request body.' });
    return;
  }

  const mode = typeof body.mode === 'string' ? body.mode.toUpperCase() : 'AUTO';
  if (mode === 'OFFLINE') {
    sendJson(res, 403, { error: 'Image analysis is disabled while Icy is in Offline mode.' });
    return;
  }
  if (!ai) {
    sendJson(res, 503, { error: 'GEMINI_API_KEY is not configured on the server.' });
    return;
  }

  const mimeType = typeof body.mimeType === 'string' ? body.mimeType.trim().toLowerCase() : '';
  if (!ALLOWED_IMAGE_MIMES.has(mimeType)) {
    sendJson(res, 400, { error: 'Unsupported image type. Use JPEG, PNG, or WebP.' });
    return;
  }

  let rawBase64 = typeof body.imageBase64 === 'string' ? body.imageBase64.trim() : '';
  const dataPrefixIdx = rawBase64.indexOf(';base64,');
  if (rawBase64.startsWith('data:') && dataPrefixIdx > 0) {
    rawBase64 = rawBase64.slice(dataPrefixIdx + 8);
  }
  rawBase64 = rawBase64.replace(/\s+/g, '');
  if (!rawBase64 || !/^[A-Za-z0-9+/=]+$/.test(rawBase64)) {
    sendJson(res, 400, { error: 'Invalid base64 image data.' });
    return;
  }

  const estimatedBytes = Math.floor((rawBase64.length * 3) / 4);
  if (estimatedBytes <= 0 || estimatedBytes > MAX_IMAGE_BYTES) {
    sendJson(res, 413, { error: 'Image exceeds maximum allowed size (5 MB).' });
    return;
  }

  const locale = body.locale === 'en' ? 'en' : 'fa';
  const requestedModel = typeof body.model === 'string' ? body.model.trim() : DEFAULT_MODEL;
  const model = ALLOWED_MODELS.has(requestedModel) ? requestedModel : DEFAULT_MODEL;
  const userPrompt = typeof body.prompt === 'string' ? body.prompt.trim().slice(0, MAX_PROMPT_CHARS) : '';
  const effectivePrompt = userPrompt || (
    locale === 'fa'
      ? 'این تصویر را دقیق تحلیل کن. متن‌های مهم، تاریخ/ساعت، مبلغ یا نکته‌های کلیدی را خلاصه استخراج کن و بهترین اقدام بعدی را پیشنهاد بده.'
      : 'Analyze this image carefully. Extract key text, dates/times, amounts, or details concisely, and suggest the best next action.'
  );

  const systemInstruction =
    locale === 'fa'
      ? 'تو آیسی (Icy) هستی. تصویر ارسال‌شده را دقیق و امن تحلیل کن و پاسخ کوتاه و کاربردی به زبان فارسی برگردان. در فیلد suggestedKind فقط یکی از reminder، publish_draft، memory یا info را قرار بده.'
      : 'You are Icy. Analyze the attached image accurately and return a concise, actionable English summary. For suggestedKind use only one of: reminder, publish_draft, memory, or info.';

  try {
    const interaction = await createInteractionWithRetry({
      model,
      system_instruction: systemInstruction,
      input: [
        {
          type: 'image',
          mime_type: mimeType,
          data: rawBase64,
        },
        {
          type: 'text',
          text: effectivePrompt,
        },
      ],
      generation_config: { thinking_level: 'low' },
      store: false,
      response_format: {
        type: 'text',
        mime_type: 'application/json',
        schema: {
          type: 'object',
          properties: {
            reply: { type: 'string', description: 'Concise analysis of the image in the user language.' },
            suggestedTitle: { type: 'string', description: 'Short 3-8 word title for saving as reminder/draft/memory.' },
            suggestedKind: { type: 'string', description: 'One of: reminder, publish_draft, memory, info' },
          },
          required: ['reply', 'suggestedTitle', 'suggestedKind'],
        },
      },
    });

    const rawText = (interaction.output_text || '').trim();
    if (!rawText) {
      sendJson(res, 502, { error: 'Gemini returned an empty vision response.' });
      return;
    }

    let parsed;
    try {
      parsed = JSON.parse(rawText);
    } catch {
      parsed = { reply: rawText, suggestedTitle: '', suggestedKind: 'info' };
    }

    const reply =
      typeof parsed?.reply === 'string' && parsed.reply.trim()
        ? parsed.reply.trim().slice(0, 6000)
        : rawText.slice(0, 6000);
    const suggestedTitle =
      typeof parsed?.suggestedTitle === 'string' ? parsed.suggestedTitle.trim().slice(0, 80) : '';
    const suggestedKind = ALLOWED_SUGGESTED_KINDS.has(parsed?.suggestedKind) ? parsed.suggestedKind : 'info';

    sendJson(res, 200, {
      model,
      reply,
      suggestedTitle,
      suggestedKind,
    });
  } catch (err) {
    const status = extractHttpStatus(err);
    console.error(`[gemini-vision] HTTP ${status}:`, err?.message || err);
    sendJson(res, status, { error: formatGeminiError(status, err) });
  }
}

const server = http.createServer(async (req, res) => {
  const urlPath = (req.url || '/').split('?')[0];

  if (urlPath === '/api/health') {
    sendJson(res, 200, {
      ok: true,
      mode: 'android-preview',
      kotlinFiles: countKotlinFiles(ANDROID_ROOT),
      version: readAndroidVersion(),
      geminiConfigured: Boolean(ai),
      defaultModel: DEFAULT_MODEL,
      routes: ['assistant', 'conversations', 'capabilities', 'publish', 'calendar', 'memory', 'settings'],
    });
    return;
  }

  if (urlPath === '/api/gemini/chat') {
    await handleGeminiChat(req, res);
    return;
  }

  if (urlPath === '/api/gemini/research') {
    await handleGeminiResearch(req, res);
    return;
  }

  if (urlPath === '/api/gemini/brief') {
    await handleGeminiBrief(req, res);
    return;
  }

  if (urlPath === '/api/gemini/vision') {
    await handleGeminiVision(req, res);
    return;
  }

  if (urlPath === '/' || urlPath === '/index.html') {
    if (fs.existsSync(INDEX_FILE)) {
      res.writeHead(200, {
        'Content-Type': 'text/html; charset=utf-8',
        'X-Content-Type-Options': 'nosniff',
      });
      res.end(fs.readFileSync(INDEX_FILE));
      return;
    }
  }

  res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
  res.end('Not found');
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Icy preview server listening on port ${PORT} (Gemini configured: ${Boolean(ai)})`);
});
