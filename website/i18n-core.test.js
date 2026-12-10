import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { directionForLocale, resolveLocale } from "./i18n-core.js";
import { translations } from "./translations.js";

test("resolves supported regional system locales", () => {
  assert.equal(resolveLocale(null, ["ar-DZ"]), "ar");
  assert.equal(resolveLocale(null, ["en-GB"]), "en");
  assert.equal(resolveLocale(null, ["fr-CA"]), "fr");
});

test("uses the first supported language from the device preferences", () => {
  assert.equal(resolveLocale("auto", ["zh-CN", "ar-DZ", "en-US"]), "ar");
});

test("manual choice takes precedence over system language", () => {
  assert.equal(resolveLocale("en", ["ar-DZ"]), "en");
  assert.equal(resolveLocale("invalid", ["ar-DZ"]), "ar");
});

test("falls back to French and uses RTL only for Arabic", () => {
  assert.equal(resolveLocale(null, ["de-DE"]), "fr");
  assert.equal(directionForLocale("ar"), "rtl");
  assert.equal(directionForLocale("en"), "ltr");
});

test("all pages have complete translations in all three locales", async () => {
  const pages = [
    new URL("./index.html", import.meta.url),
    new URL("./privacy-policy/index.html", import.meta.url),
    new URL("./terms-of-service/index.html", import.meta.url),
  ];
  const html = (await Promise.all(pages.map((url) => readFile(url, "utf8")))).join("\n");
  const referencedKeys = [
    ...html.matchAll(/data-i18n(?:-html|-aria|-content)?="([^"]+)"/g),
  ].map((match) => match[1]);
  const localeKeys = Object.keys(translations.fr).sort();

  for (const locale of ["en", "ar"]) {
    assert.deepEqual(Object.keys(translations[locale]).sort(), localeKeys, `${locale} keys`);
  }
  for (const key of referencedKeys) {
    assert.ok(Object.hasOwn(translations.fr, key), `Missing French translation: ${key}`);
    assert.ok(Object.hasOwn(translations.en, key), `Missing English translation: ${key}`);
    assert.ok(Object.hasOwn(translations.ar, key), `Missing Arabic translation: ${key}`);
  }
});
