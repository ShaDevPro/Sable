export const SITE_LOCALES = ["fr", "en", "ar"];

function normalizeLocale(value) {
  if (typeof value !== "string") return null;
  const language = value.trim().toLowerCase().split(/[-_]/, 1)[0];
  return SITE_LOCALES.includes(language) ? language : null;
}

export function resolveLocale(preference, systemLanguages = []) {
  const selected = normalizeLocale(preference);
  if (selected) return selected;

  for (const language of systemLanguages) {
    const detected = normalizeLocale(language);
    if (detected) return detected;
  }

  return "fr";
}

export function directionForLocale(locale) {
  return locale === "ar" ? "rtl" : "ltr";
}
