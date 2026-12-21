import type { VercelRequest, VercelResponse } from "@vercel/node";
import { clientIp, noStore, readJsonObject, requirePost } from "../_lib/http.js";
import { allowRequest, fingerprint } from "../_lib/security.js";

const PRIMARY_MODEL = "nvidia/nemotron-3.5-super-vl-120b-a12b";
const FALLBACK_MODEL = "nvidia/nemotron-3-ultra-550b-a55b";
const MAX_BODY_BYTES = 24_576;
const MAX_SYSTEM_CHARS = 4_000;
const MAX_USER_CHARS = 12_000;

interface NimChatResponse {
  choices?: Array<{ message?: { content?: unknown } }>;
}

class NimRequestError extends Error {
  constructor(readonly status?: number) {
    super("NVIDIA NIM request failed");
  }
}

async function completeWithModel(
  model: string,
  apiKey: string,
  system: string,
  user: string,
): Promise<string> {
  let upstream: Response;
  try {
    upstream = await fetch("https://integrate.api.nvidia.com/v1/chat/completions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model,
        messages: [
          { role: "system", content: system },
          { role: "user", content: user },
        ],
        max_tokens: 600,
        temperature: 0.5,
      }),
      signal: AbortSignal.timeout(26_000),
    });
  } catch {
    throw new NimRequestError();
  }

  if (!upstream.ok) throw new NimRequestError(upstream.status);

  let payload: NimChatResponse;
  try {
    payload = await upstream.json() as NimChatResponse;
  } catch {
    throw new NimRequestError(upstream.status);
  }
  const content = payload.choices?.[0]?.message?.content;
  if (typeof content !== "string" || !content.trim()) {
    throw new NimRequestError(upstream.status);
  }
  return content.trim().slice(0, 8_000);
}

export default async function handler(request: VercelRequest, response: VercelResponse) {
  noStore(response);
  if (!requirePost(request, response)) return;

  const body = readJsonObject(request, MAX_BODY_BYTES);
  const system = body?.system;
  const user = body?.user;
  if (
    typeof system !== "string" || typeof user !== "string" ||
    !system.trim() || !user.trim() ||
    system.length > MAX_SYSTEM_CHARS || user.length > MAX_USER_CHARS
  ) {
    return response.status(400).json({ error: "invalid_prompt" });
  }

  const apiKey = process.env.NVIDIA_NIM_API_KEY;
  if (!apiKey) return response.status(503).json({ error: "ai_not_configured" });

  try {
    const ipKey = fingerprint(`ip:${clientIp(request)}`);
    const [minuteAllowed, dailyAllowed] = await Promise.all([
      allowRequest("ai-ip-minute", ipKey, 10, "1 m"),
      allowRequest("ai-ip-day", ipKey, 120, "1 d"),
    ]);
    if (!minuteAllowed || !dailyAllowed) {
      return response.status(429).json({ error: "rate_limited" });
    }
  } catch {
    console.error("[ai] rate limiter unavailable");
    return response.status(503).json({ error: "service_unavailable" });
  }

  try {
    const text = await completeWithModel(PRIMARY_MODEL, apiKey, system, user);
    return response.status(200).json({ text, model: PRIMARY_MODEL });
  } catch (primaryError) {
    if (primaryError instanceof NimRequestError && [401, 403].includes(primaryError.status ?? 0)) {
      console.error("[ai] NVIDIA NIM rejected the configured API key");
      return response.status(502).json({ error: "ai_unavailable" });
    }
    console.warn(
      "[ai] primary model failed; trying fallback",
      primaryError instanceof NimRequestError ? primaryError.status ?? "network_error" : "unknown_error",
    );
  }

  try {
    const text = await completeWithModel(FALLBACK_MODEL, apiKey, system, user);
    return response.status(200).json({ text, model: FALLBACK_MODEL });
  } catch (fallbackError) {
    console.error(
      "[ai] fallback model failed",
      fallbackError instanceof NimRequestError ? fallbackError.status ?? "network_error" : "unknown_error",
    );
    return response.status(502).json({ error: "ai_unavailable" });
  }
}
