export type AppId = "sable" | "dualphone";

export interface AppUpdateMetadata {
  version: string;
  assetName: string;
  sha256: string;
}

const APP_UPDATES: Record<AppId, AppUpdateMetadata> = {
  sable: {
    version: "1.0.50",
    assetName: "Sable.apk",
    sha256: "9beed4f4bc709a357c31e68d7360b15eb9bf2ad23ecbc7c90c55437eba00a03e",
  },
  dualphone: {
    version: "1.0.44",
    assetName: "DualPhone.apk",
    sha256: "53d713fb578350f3ad044ed93b91f4fa215b092b1b908d6254b9ea1dd8f41c0b",
  },
};

export function isAppId(value: unknown): value is AppId {
  return value === "sable" || value === "dualphone";
}

export function getAppUpdateMetadata(appId: AppId): AppUpdateMetadata {
  return APP_UPDATES[appId];
}
