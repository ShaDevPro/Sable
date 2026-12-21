import type { VercelRequest, VercelResponse } from "@vercel/node";

export function noStore(response: VercelResponse): void {
  response.setHeader("Cache-Control", "no-store, max-age=0");
  response.setHeader("Pragma", "no-cache");
}

export function readJsonObject(
  request: VercelRequest,
  maxBytes = 8_192,
): Record<string, unknown> | null {
  const contentLength = request.headers["content-length"];
  const declaredLength = Array.isArray(contentLength) ? contentLength[0] : contentLength;
  if (declaredLength && Number(declaredLength) > maxBytes) return null;
  const body = request.body;
  if (typeof body === "string") {
    if (Buffer.byteLength(body, "utf8") > maxBytes) return null;
    try {
      const parsed: unknown = JSON.parse(body);
      return parsed !== null && typeof parsed === "object" && !Array.isArray(parsed)
        ? parsed as Record<string, unknown>
        : null;
    } catch {
      return null;
    }
  }
  if (body !== null && typeof body === "object" && !Array.isArray(body)) {
    try {
      if (Buffer.byteLength(JSON.stringify(body), "utf8") <= maxBytes) {
        return body as Record<string, unknown>;
      }
    } catch {
      return null;
    }
  }
  return null;
}

export function requirePost(request: VercelRequest, response: VercelResponse): boolean {
  if (request.method === "POST") return true;
  response.setHeader("Allow", "POST");
  response.status(405).json({ error: "method_not_allowed" });
  return false;
}

export function clientIp(request: VercelRequest): string {
  const forwarded = request.headers["x-forwarded-for"];
  const value = Array.isArray(forwarded) ? forwarded[0] : forwarded;
  return value?.split(",")[0]?.trim().slice(0, 64) || "unknown";
}
