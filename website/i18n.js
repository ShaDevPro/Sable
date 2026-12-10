import { directionForLocale, resolveLocale } from "./i18n-core.js";
import { translations } from "./translations.js";

const STORAGE_KEY = "sable-site-language";
const languageSelect = document.querySelector("#language-select");

function readPreference() {
  try {
    return window.localStorage.getItem(STORAGE_KEY);
  } catch (error) {
    console.warn("[Sable site] Could not read the saved language preference.", error);
    return null;
  }
}

function savePreference(value) {
  try {
    if (value) {
      window.localStorage.setItem(STORAGE_KEY, value);
    } else {
      window.localStorage.removeItem(STORAGE_KEY);
    }
  } catch (error) {
    console.warn("[Sable site] Could not save the language preference.", error);
  }
}

function getSystemLanguages() {
  return navigator.languages?.length ? Array.from(navigator.languages) : [navigator.language];
}

function applyLocale(locale) {
  const messages = translations[locale];
  if (!messages) {
    console.error(`[Sable site] No translations are configured for "${locale}".`);
    return;
  }

  document.documentElement.lang = locale;
  document.documentElement.dir = directionForLocale(locale);

  for (const element of document.querySelectorAll("[data-i18n]")) {
    const key = element.dataset.i18n;
    const message = messages[key];
    if (message === undefined) {
      console.error(`[Sable site] Missing "${key}" in the ${locale} translations.`);
      continue;
    }
    element.textContent = message;
  }

  for (const element of document.querySelectorAll("[data-i18n-html]")) {
    const key = element.dataset.i18nHtml;
    const message = messages[key];
    if (message === undefined) {
      console.error(`[Sable site] Missing "${key}" in the ${locale} translations.`);
      continue;
    }
    element.innerHTML = message;
  }

  for (const element of document.querySelectorAll("[data-i18n-aria]")) {
    const key = element.dataset.i18nAria;
    const message = messages[key];
    if (message === undefined) {
      console.error(`[Sable site] Missing "${key}" in the ${locale} translations.`);
      continue;
    }
    element.setAttribute("aria-label", message);
  }

  for (const element of document.querySelectorAll("[data-i18n-content]")) {
    const key = element.dataset.i18nContent;
    const message = messages[key];
    if (message === undefined) {
      console.error(`[Sable site] Missing "${key}" in the ${locale} translations.`);
      continue;
    }
    element.setAttribute("content", message);
  }

  document.dispatchEvent(new CustomEvent("sable:localechange", { detail: { locale } }));
}

let preference = readPreference();
let activeLocale = resolveLocale(preference, getSystemLanguages());
applyLocale(activeLocale);

if (languageSelect) {
  languageSelect.value = preference || "auto";
  languageSelect.addEventListener("change", () => {
    preference = languageSelect.value;
    savePreference(preference === "auto" ? "auto" : preference);
    activeLocale = resolveLocale(preference, getSystemLanguages());
    applyLocale(activeLocale);
  });
}

window.addEventListener("languagechange", () => {
  if (!preference || preference === "auto") {
    activeLocale = resolveLocale(null, getSystemLanguages());
    applyLocale(activeLocale);
  }
});
