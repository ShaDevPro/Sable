import { createHmac } from "node:crypto";
import { Ratelimit } from "@upstash/ratelimit";
import { Redis } from "@upstash/redis";

let redis: Redis | undefined;
const limiters = new Map<string, Ratelimit>();

/**
 * Secret used to hash rate-limit identifiers (IPs, device ids) before they are
 * used as Redis keys, so no raw IP/device value is ever stored. The environment
 * variable name is kept for backward compatibility with existing deployments.
 */
function hmacSecret(): string {
  const secret = process.env.CALLER_ID_CHALLENGE_SECRET;
  if (!secret || secret.length < 32) {
    throw new Error("CALLER_ID_CHALLENGE_SECRET is not configured");
  }
  return secret;
}

export function fingerprint(value: string): string {
  return createHmac("sha256", hmacSecret()).update(value).digest("hex");
}

export async function allowRequest(
  scope: string,
  key: string,
  limit: number,
  window: `${number} ${"s" | "m" | "h" | "d"}`,
): Promise<boolean> {
  redis ??= Redis.fromEnv();
  const limiterKey = `${scope}:${limit}:${window}`;
  let limiter = limiters.get(limiterKey);
  if (!limiter) {
    limiter = new Ratelimit({
      redis,
      limiter: Ratelimit.slidingWindow(limit, window),
      analytics: false,
      prefix: `sable-api:${scope}`,
    });
    limiters.set(limiterKey, limiter);
  }
  return (await limiter.limit(key)).success;
}
