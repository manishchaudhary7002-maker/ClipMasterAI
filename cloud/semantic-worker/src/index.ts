export interface RateLimitBinding {
  limit(options: { key: string }): Promise<{ success: boolean }>;
}

export interface Env {
  AI: Ai;
  RATE_LIMITER?: RateLimitBinding;
}

const MODEL = "@cf/meta/llama-3.1-8b-instruct";
const MAX_TRANSCRIPT_CHARS = 16000;
const MAX_BODY_BYTES = 256_000;
const MAX_CLIP_SECONDS = 3600;
const ALLOWED_MOODS = new Set(["neutral", "happy", "sad", "tense", "inspiring", "curious"]);

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
    },
  });
}

function cleanText(value: unknown, maxLength: number): string {
  return typeof value === "string" ? value.trim().slice(0, maxLength) : "";
}

function normalizeScenes(rawScenes: unknown, durationSec?: number) {
  if (!Array.isArray(rawScenes)) return [];
  const seen = new Set<string>();
  const scenes: Array<{
    sceneTitle: string;
    visualQuery: string;
    mood: string;
    startSec: number;
    endSec: number;
    reason: string;
    confidence: number;
  }> = [];

  for (const raw of rawScenes.slice(0, 24)) {
    if (!raw || typeof raw !== "object") continue;
    const item = raw as Record<string, unknown>;
    const sceneTitle = cleanText(item.sceneTitle, 80);
    const visualQuery = cleanText(item.visualQuery, 180);
    const reason = cleanText(item.reason, 240);
    const mood = typeof item.mood === "string" && ALLOWED_MOODS.has(item.mood)
      ? item.mood : "neutral";
    const start = Number(item.startSec);
    const end = Number(item.endSec);
    const confidence = Number(item.confidence);
    if (!visualQuery || !Number.isFinite(start) || !Number.isFinite(end) || end <= start) continue;

    const startSec = Math.max(0, Math.min(start, durationSec ?? MAX_CLIP_SECONDS));
    const endSec = Math.max(0, Math.min(end, durationSec ?? MAX_CLIP_SECONDS));
    if (endSec <= startSec) continue;

    const key = visualQuery.toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
    if (!key || seen.has(key)) continue;
    seen.add(key);
    scenes.push({
      sceneTitle: sceneTitle || visualQuery,
      visualQuery,
      mood,
      startSec: Number(startSec.toFixed(2)),
      endSec: Number(endSec.toFixed(2)),
      reason,
      confidence: Number.isFinite(confidence) ? Math.max(0, Math.min(1, confidence)) : 0.5,
    });
    if (scenes.length === 8) break;
  }

  return scenes.sort((a, b) => a.startSec - b.startSec);
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method !== "POST") {
      return json({ error: "Use POST." }, 405);
    }

    // Fail closed if edge rate limiting is not configured or unavailable.
    const clientIp = request.headers.get("cf-connecting-ip");
    if (!env.RATE_LIMITER || !clientIp) {
      return json({ error: "Service protection is not configured." }, 503);
    }
    try {
      const allowed = await env.RATE_LIMITER.limit({ key: clientIp });
      if (!allowed.success) {
        return json({ error: "Too many requests. Please try again later." }, 429);
      }
    } catch {
      return json({ error: "Service protection is temporarily unavailable." }, 503);
    }

    const contentType = request.headers.get("content-type") || "";
    if (!contentType.toLowerCase().includes("application/json")) {
      return json({ error: "Content-Type must be application/json." }, 415);
    }

    const contentLength = Number(request.headers.get("content-length") || 0);
    if (contentLength > MAX_BODY_BYTES) {
      return json({ error: "Request is too large." }, 413);
    }

    let body: { transcript?: unknown; words?: unknown; durationSec?: unknown };
    try {
      const text = await request.text();
      if (new TextEncoder().encode(text).byteLength > MAX_BODY_BYTES) {
        return json({ error: "Request is too large." }, 413);
      }
      body = JSON.parse(text) as typeof body;
    } catch {
      return json({ error: "Invalid JSON request." }, 400);
    }

    const transcript = typeof body.transcript === "string" ? body.transcript.trim() : "";
    if (!transcript) return json({ error: "Transcript is required." }, 400);
    if (transcript.length > MAX_TRANSCRIPT_CHARS) {
      return json({ error: "Transcript is too long. Send a shorter clip." }, 413);
    }

    const suppliedDuration = Number(body.durationSec);
    const durationSec = Number.isFinite(suppliedDuration) && suppliedDuration > 0
      ? Math.min(suppliedDuration, MAX_CLIP_SECONDS) : undefined;
    const words = Array.isArray(body.words) ? body.words.slice(0, 1800).map((word) => {
      if (!word || typeof word !== "object") return null;
      const item = word as Record<string, unknown>;
      const text = cleanText(item.word ?? item.text, 80);
      const start = Number(item.start);
      const end = Number(item.end);
      if (!text || !Number.isFinite(start) || !Number.isFinite(end) || end < start) return null;
      return { word: text, start: Math.max(0, start), end: Math.max(0, end) };
    }).filter(Boolean) : [];

    const system = `You are ClipMaster AI, an expert short-video visual story editor.
Understand Hindi, Roman Hindi, and English by meaning, not by keyword matching.
Break the transcript into up to 8 visually distinct scenes. Select visuals that directly illustrate the spoken meaning.
Avoid repeated, generic, misleading, or unrelated visuals. Prefer concrete searchable photo subjects.
Use supplied word timestamps to align each scene. If timestamps are unavailable, estimate proportionally and set confidence low.
Return only JSON matching the requested schema. Never invent facts or claim a visual depicts a real person unless explicitly stated.`;

    const user = `Analyze this spoken transcript and timestamp data.
TRANSCRIPT:
${transcript}
CLIP DURATION SECONDS: ${durationSec ?? "unknown"}
WORD TIMESTAMPS:
${JSON.stringify(words)}

Return scene objects with:
- sceneTitle: short Hindi or English label
- visualQuery: concise English image-search phrase describing the exact visual
- mood: one of neutral, happy, sad, tense, inspiring, curious
- startSec and endSec: seconds relative to this clip, endSec greater than startSec
- reason: one short explanation of why this visual fits
- confidence: number from 0 to 1
Create distinct scenes only where the meaning changes. No filler scenes.`;

    try {
      const result = await env.AI.run(MODEL, {
        messages: [
          { role: "system", content: system },
          { role: "user", content: user },
        ],
        response_format: {
          type: "json_schema",
          json_schema: {
            type: "object",
            properties: {
              scenes: {
                type: "array",
                items: {
                  type: "object",
                  properties: {
                    sceneTitle: { type: "string" },
                    visualQuery: { type: "string" },
                    mood: { type: "string", enum: ["neutral", "happy", "sad", "tense", "inspiring", "curious"] },
                    startSec: { type: "number" },
                    endSec: { type: "number" },
                    reason: { type: "string" },
                    confidence: { type: "number" },
                  },
                  required: ["sceneTitle", "visualQuery", "mood", "startSec", "endSec", "reason", "confidence"],
                },
              },
            },
            required: ["scenes"],
          },
        },
        max_tokens: 1800,
      }) as { response?: unknown };

      const raw = result?.response;
      if (!raw) return json({ error: "AI returned an empty response." }, 502);
      const parsed = typeof raw === "string" ? JSON.parse(raw) : raw;
      if (!parsed || typeof parsed !== "object" || !Array.isArray((parsed as { scenes?: unknown }).scenes)) {
        return json({ error: "AI response did not contain scenes." }, 502);
      }

      const scenes = normalizeScenes((parsed as { scenes: unknown[] }).scenes, durationSec);
      return json({ scenes, model: MODEL, transcriptOnly: true });
    } catch {
      return json({ error: "Semantic AI is temporarily unavailable. Try again later." }, 503);
    }
  },
};
