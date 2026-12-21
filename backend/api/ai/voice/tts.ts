import type { VercelRequest, VercelResponse } from "@vercel/node";
import { clientIp, noStore, readJsonObject, requirePost } from "../../_lib/http.js";
import { allowRequest, fingerprint } from "../../_lib/security.js";

/**
 * Voix cloud de l'assistant (texte → parole) sur la clé serveur Cartesia.
 *
 * API `POST /tts/bytes` (modèle sonic, en-tête Cartesia-Version épinglé) :
 * réponse WAV 16 bits mono 24 kHz retransmise telle quelle. Le modèle liste
 * l'arabe mais son tokenizer rejette le script arabe (« transcript empty ») —
 * validé empiriquement sur sonic-2/sonic-latest/sonic-3.6 — donc une demande
 * en arabe reçoit `arabic_unsupported` et l'app affiche son popup i18n.
 *
 * Les clés personnelles ne passent JAMAIS ici : l'app appelle Cartesia
 * directement depuis le téléphone quand le user apporte sa propre clé.
 * Ce proxy ne sert que le parcours « clé serveur » sous quota par appareil.
 */

const DEFAULT_MODEL = "sonic-latest";
const DEFAULT_VOICE = "a0e99841-438c-4a64-b679-ae501e7d6091";
const CARTESIA_VERSION = "2025-04-16";
const LANGUAGES = new Set([
  "fr", "en", "es", "de", "it", "pt", "nl", "pl", "tr", "ru", "cs", "da",
  "fi", "no", "sv", "el", "hu", "ro", "sk", "hr", "bg", "uk", "zh", "ja",
  "ko", "hi", "vi", "th", "id", "ms", "he", "bn", "ta", "te", "gu", "mr",
  "ml", "kn", "pa", "or", "ka", "tl", "ur", "yue",
]);
const MAX_TEXT_CHARS = 1_500;

export default async function handler(request: VercelRequest, response: VercelResponse) {
  noStore(response);
  if (!requirePost(request, response)) return;

  const body = readJsonObject(request, 8_192);
  const text = body?.text;
  if (!body || typeof text !== "string" || !text.trim() || text.length > MAX_TEXT_CHARS) {
    return response.status(400).json({ error: "invalid_text" });
  }

  // Langue demandée pour la lecture : l'arabe est connu comme non lisible
  // par le tokenizer Cartesia — on court-circuite avec un code dédié que
  // l'app transforme en popup informatif i18n.
  let language = "fr";
  if (typeof body.language === "string" && body.language.trim()) {
    const candidate = body.language.trim().slice(0, 8).toLowerCase();
    if (candidate === "ar") {
      return response.status(422).json({ error: "arabic_unsupported" });
    }
    if (!LANGUAGES.has(candidate)) {
      return response.status(400).json({ error: "invalid_language" });
    }
    language = candidate;
  }

  const apiKey = process.env.CARTESIA_API_KEY;
  if (!apiKey) return response.status(503).json({ error: "tts_not_configured" });

  const model = (process.env.CARTESIA_TTS_MODEL || DEFAULT_MODEL).trim().slice(0, 32);
  const voice = (process.env.CARTESIA_TTS_VOICE || DEFAULT_VOICE).trim().slice(0, 64);

  // Quota par appareil + garde-fou IP : la synthèse est le parcours coûteux.
  const deviceId = typeof body.deviceId === "string" ? body.deviceId.slice(0, 128) : "";
  const deviceKey = deviceId ? fingerprint(`device:${deviceId}`) : "";
  const ipKey = fingerprint(`ip:${clientIp(request)}`);
  try {
    const checks: Array<Promise<boolean>> = [
      allowRequest("tts-ip-minute", ipKey, 30, "1 m"),
      allowRequest("tts-ip-day", ipKey, 400, "1 d"),
    ];
    if (deviceKey) {
      checks.push(allowRequest("tts-device-minute", deviceKey, 6, "1 m"));
      checks.push(allowRequest("tts-device-day", deviceKey, 100, "1 d"));
    }
    const allowed = await Promise.all(checks);
    if (allowed.some((ok) => !ok)) {
      return response.status(429).json({ error: "rate_limited" });
    }
  } catch {
    console.error("[ai-tts] rate limiter unavailable");
    return response.status(503).json({ error: "service_unavailable" });
  }

  let upstream: Response;
  try {
    upstream = await fetch("https://api.cartesia.ai/tts/bytes", {
      method: "POST",
      headers: {
        "X-API-Key": apiKey,
        "Cartesia-Version": CARTESIA_VERSION,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model_id: model,
        transcript: text,
        voice: { mode: "id", id: voice },
        output_format: { container: "wav", encoding: "pcm_s16le", sample_rate: 24_000 },
        language,
      }),
      signal: AbortSignal.timeout(45_000),
    });
  } catch {
    return response.status(502).json({ error: "tts_unavailable" });
  }

  if (!upstream.ok) {
    console.error("[ai-tts] Cartesia synthesis failed", upstream.status);
    // Statut propagé pour diagnostic (401/403 = clé refusée, 422 = paramètre).
    return response.status(502).json({ error: "tts_unavailable", upstream: upstream.status });
  }

  const audio = await upstream.arrayBuffer();
  if (!audio.byteLength || audio.byteLength > 6_000_000) {
    return response.status(502).json({ error: "tts_invalid_audio" });
  }

  response.setHeader("Content-Type", "audio/wav");
  response.setHeader("Content-Length", String(audio.byteLength));
  return response.status(200).send(Buffer.from(audio));
}
