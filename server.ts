import express from 'express';
import dotenv from 'dotenv';
import path from 'path';
import { fileURLToPath } from 'url';
import { GoogleGenAI } from '@google/genai';
import { createServer as createViteServer } from 'vite';
import { classifyResearchResponse, extractUrlCitations } from './src/domain/orchestrator.ts';

dotenv.config();

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT ?? 3000);
const isProduction = process.env.NODE_ENV === 'production';

const ai = process.env.GEMINI_API_KEY
  ? new GoogleGenAI({
      apiKey: process.env.GEMINI_API_KEY,
      httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
    })
  : null;

interface AssistantRequestBody {
  message?: string;
  locale?: 'fa' | 'en';
  intent?: string;
  memories?: Array<{ topic: string; content: string }>;
  history?: Array<{ role: 'user' | 'assistant'; text: string }>;
  routeEngine?: string;
}

const app = express();
app.use(express.json({ limit: '1mb' }));

app.get('/api/health', (_req, res) => {
  res.json({
    ok: true,
    cloudConfigured: Boolean(ai),
  });
});

app.post('/api/assistant/chat', async (req, res) => {
  const body = req.body as AssistantRequestBody;
  const message = typeof body.message === 'string' ? body.message.trim() : '';

  if (!message) {
    res.status(400).json({ error: 'Message text is required.' });
    return;
  }

  if (!ai) {
    res.status(503).json({
      error: 'Cloud Gemini provider is not configured on this server. Switch to Offline/Local mode to continue locally.',
      code: 'CLOUD_UNCONFIGURED',
    });
    return;
  }

  const locale = body.locale === 'en' ? 'en' : 'fa';
  const memoryContext =
    Array.isArray(body.memories) && body.memories.length > 0
      ? body.memories
          .slice(0, 3)
          .map((m) => `- ${m.topic}: ${m.content}`)
          .join('\n')
      : 'None retrieved.';

  const conversationContext =
    Array.isArray(body.history) && body.history.length > 0
      ? body.history
          .slice(-6)
          .map((h) => `${h.role === 'user' ? 'User' : 'Jarvis'}: ${h.text}`)
          .join('\n')
      : '';

  const isResearch = body.intent === 'research' || body.routeEngine === 'cloud_research';

  const systemInstruction = isResearch
    ? `You are Jarvis, an offline-first, privacy-first personal AI assistant (Publish is one integrated module among others).
Respond concisely in ${locale === 'fa' ? 'clear, natural Persian (فارسی)' : 'clear, concise English'}.
Use retrieved web search results to verify factual claims.
Strictly distinguish between: (1) facts directly supported by retrieved sources, (2) model-generated explanations, and (3) information that is unavailable or unverified.
Never fabricate citations, URLs, version numbers, or research results. If web search returns no verifiable source, explicitly state that verified online information is unavailable.
Keep replies practical, structured, and focused (under 220 words).`
    : `You are Jarvis, an offline-first, privacy-first personal AI assistant (Publish is one integrated module among others).
Respond concisely in ${locale === 'fa' ? 'clear, natural Persian (فارسی)' : 'clear, concise English'}.
Respect the architectural rule: never claim you directly modified the database or published a post; you only suggest validated actions requiring user confirmation.
Keep replies practical, structured, and focused (under 180 words).`;

  const promptText = [
    `Detected intent: ${body.intent ?? 'conversation'}`,
    `Routing path: ${body.routeEngine ?? 'cloud_llm'}`,
    `Relevant consented memory:\n${memoryContext}`,
    conversationContext ? `Recent turns:\n${conversationContext}` : '',
    `User request: ${message}`,
  ]
    .filter(Boolean)
    .join('\n\n');

  try {
    const interaction = await ai.interactions.create({
      model: 'gemini-helium',
      input: promptText,
      system_instruction: systemInstruction,
      ...(isResearch ? { tools: [{ type: 'google_search' as const }] } : {}),
      generation_config: {
        thinking_level: 'low',
      },
      store: false,
    });

    const replyText = interaction.output_text?.trim() ?? '';
    const sources = isResearch
      ? extractUrlCitations((interaction as { steps?: unknown }).steps)
      : [];
    const groundingStatus = isResearch ? classifyResearchResponse(replyText, sources) : undefined;

    if (!replyText) {
      res.status(502).json({
        error: 'Cloud model returned an empty response.',
        groundingStatus: isResearch ? 'unavailable' : undefined,
        sources: [],
      });
      return;
    }

    res.json({
      reply: replyText,
      model: 'gemini-helium',
      sources,
      groundingStatus,
    });
  } catch (err: unknown) {
    const errMessage = err instanceof Error ? err.message : 'Cloud assistant request failed.';
    const status = errMessage.includes('429')
      ? 429
      : errMessage.includes('403') || errMessage.includes('API_KEY')
        ? 403
        : 500;
    res.status(status).json({
      error: errMessage,
    });
  }
});

async function startServer() {
  if (!isProduction) {
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(__dirname, 'dist');
    app.use(express.static(distPath));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Jarvis server running on http://localhost:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
