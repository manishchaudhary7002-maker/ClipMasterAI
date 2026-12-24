export interface Env {
  AI: Ai;
}

const MODEL = "@cf/meta/llama-3.1-8b-instruct";
const MAX_TRANSCRIPT_CHARS = 16000;

const headers = {
  "content-type": "application/json; charset=utf-8",
  "cache-control": "no-store",
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "POST, OPTIONS",
  "access-control-allow-headers": "Content-Type",
};

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), { status, headers });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers });
    if (request.method !== "POST") return json({ error: "Use POST." }, 405);

    let body: { transcript?: unknown; words?: unknown };
    try {
      body = await request.json() as typeof body;
    } catch {
      return json({ error: "Invalid JSON request." }, 400);
    }

    const transcript = typeof body.transcript === "string" ? body.transcript.trim() : "";
    if (!transcript) return json({ error: "Transcript is required." }, 400);
    if (transcript.length > MAX_TRANSCRIPT_CHARS) {
      return json({ error: "Transcript is too long. Send a shorter clip." }, 413);
    }

    const words = Array.isArray(body.words) ? body.words.slice(0, 1800) : [];
    const system = `You are ClipMaster AI, an expert short-video visual story editor.
Understand Hindi, Roman Hindi, and English by meaning, not by keyword matching.
Break the transcript into up to 8 visually distinct scenes. Select visuals that directly illustrate the spoken meaning.
Avoid repeated, generic, misleading, or unrelated visuals. Prefer concrete searchable photo subjects.
Use the supplied word timestamps to align each scene. If timestamps are unavailable, estimate proportionally and set confidence low.
Return ONLY valid JSON matching the requested schema. Never invent facts or claim a visual depicts a real person unless explicitly stated.`;

    const user = `Analyze this spoken transcript and timestamp data.
TRANSCRIPT:
${transcript}
WORD TIMESTAMPS (may be empty):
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
      }) as { response?: string };

      const raw = result?.response;
      if (!raw) return json({ error: "AI returned an empty response." }, 502);
      const parsed = typeof raw === "string" ? JSON.parse(raw) : raw;
      if (!parsed || !Array.isArray(parsed.scenes)) {
        return json({ error: "AI response did not contain scenes." }, 502);
      }

      const scenes = parsed.scenes.slice(0, 8).filter((scene: any) =>
        scene && typeof scene.visualQuery === "string" &&
        Number.isFinite(scene.startSec) && Number.isFinite(scene.endSec) &&
        scene.endSec > scene.startSec
      );
      return json({ scenes, model: MODEL, transcriptOnly: true });
    } catch {
      return json({ error: "Semantic AI is temporarily unavailable. Try again later." }, 503);
    }
  },
};
