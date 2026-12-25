import type { MemoryItem, MemoryLayer } from '../types';

export function retrieveRelevantMemories(
  query: string,
  memories: MemoryItem[],
  maxResults = 3
): MemoryItem[] {
  const cleaned = query.trim().toLowerCase();
  if (!cleaned) return [];

  const tokens = cleaned
    .split(/[\s،,.;:!?]+/)
    .map((t) => t.trim())
    .filter((t) => t.length >= 2);

  if (tokens.length === 0) return [];

  const scored = memories
    .filter((m) => m.consentGranted)
    .map((item) => {
      const hayTopic = item.topic.toLowerCase();
      const hayContent = item.content.toLowerCase();
      const hayKeywords = item.keywords.map((k) => k.toLowerCase());

      let score = 0;
      for (const token of tokens) {
        if (hayKeywords.some((kw) => kw.includes(token) || token.includes(kw))) {
          score += 5;
        }
        if (hayTopic.includes(token)) {
          score += 3;
        }
        if (hayContent.includes(token)) {
          score += 2;
        }
      }

      if (item.layer === 'semantic') score += 0.5;
      if (item.layer === 'long_term') score += 0.3;

      return { item, score };
    })
    .filter((entry) => entry.score >= 2)
    .sort((a, b) => b.score - a.score);

  return scored.slice(0, maxResults).map((entry) => entry.item);
}

export function filterMemories(
  memories: MemoryItem[],
  layer: 'all' | MemoryLayer,
  query: string
): MemoryItem[] {
  const q = query.trim().toLowerCase();
  return memories.filter((item) => {
    if (layer !== 'all' && item.layer !== layer) return false;
    if (!q) return true;
    return (
      item.topic.toLowerCase().includes(q) ||
      item.content.toLowerCase().includes(q) ||
      item.keywords.some((kw) => kw.toLowerCase().includes(q))
    );
  });
}
