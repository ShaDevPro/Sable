import type { VercelRequest, VercelResponse } from "@vercel/node";
import { getAppUpdateMetadata, isAppId } from "./_lib/app-updates.js";
import { noStore } from "./_lib/http.js";

const DOWNLOAD_BASE = "https://sable-back.vercel.app/apk/";

export default function handler(request: VercelRequest, response: VercelResponse) {
  if (request.method !== "GET") {
    noStore(response);
    response.setHeader("Allow", "GET");
    return response.status(405).json({ error: "method_not_allowed" });
  }

  const app = request.query.app;
  if (!isAppId(app)) {
    noStore(response);
    return response.status(400).json({ error: "invalid_update_request" });
  }

  const update = getAppUpdateMetadata(app);
  if (!/^[a-f0-9]{64}$/.test(update.sha256)) {
    noStore(response);
    console.error("[app-update] APK checksum is not configured", app);
    return response.status(503).json({ error: "update_unavailable" });
  }

  response.setHeader("Cache-Control", "public, max-age=60, s-maxage=60, stale-while-revalidate=300");
  return response.status(200).json({
    app,
    latestVersion: update.version,
    assetName: update.assetName,
    downloadUrl: `${DOWNLOAD_BASE}${update.assetName}`,
    sha256: update.sha256,
  });
}
