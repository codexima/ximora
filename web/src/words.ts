/**
 * The interface's own words. The English text in the code is the key, and shared/words/id.json holds the Indonesian one,
 * for the app too. What the agent writes, and what Nouride reports, is never translated here.
 */
import id from "../../shared/words/id.json" with { type: "json" };
import one from "../../shared/words/one.json" with { type: "json" };

export type Language = "id" | "en";
/** `device`: whatever the browser uses, Indonesian or else English. */
export type LanguageChoice = Language | "device";
export const LANGUAGES: [Language, string][] = [["id", "Indonesia"], ["en", "English"]];
type Args = Record<string, string | number | Said>;
/** Text that is kept for later: a plain string stays as it is, `[key, args]` is translated when it is shown. */
export type Said = string | readonly [string, Args?];
/** Marks a key that is translated somewhere else, so shared/check.mjs can find it. */
export const word = (key: string) => key;
export const tell = (key: string, args?: Args): Said => (args ? [key, args] : [key]);

const KEY = "ximora-language", subs = new Set<() => void>(), WORDS: Record<Language, Record<string, string>> = { id, en: {} };
const known = (v: unknown): v is LanguageChoice => v === "id" || v === "en" || v === "device";
const device = (): Language => (/^(id|in)\b/i.test(globalThis.navigator?.language ?? "") ? "id" : "en");
let choice: LanguageChoice = "device", now: Language = device();

export const language = () => now, languageChoice = () => choice, locale = () => (now === "id" ? "id-ID" : "en");
export const onLanguage = (f: () => void) => { subs.add(f); return () => { subs.delete(f); }; };
function use(next: LanguageChoice) {
  choice = next; now = next === "device" ? device() : next;
  document.documentElement.lang = now;
  subs.forEach((f) => f());
}
export function setLanguage(next: LanguageChoice) { try { localStorage.setItem(KEY, next); } catch { /* that's fine */ } use(next); }
/** The choice made here, or else the one the brand starts with. */
export function startLanguage(first?: unknown) {
  let kept: unknown;
  try { kept = localStorage.getItem(KEY); } catch { /* that's fine */ }
  use(known(kept) ? kept : known(first) ? first : "device");
  addEventListener("languagechange", () => { if (choice === "device") use(choice); });
}

/** Translates a key and fills in its `{names}`. `{n}` being 1 picks the singular, where a language has one. */
export function t(key: string, args?: Args): string {
  const text = (now === "en" && args?.n === 1 ? (one as Record<string, string>)[key] : WORDS[now][key]) ?? key;
  return args ? text.replace(/\{(\w+)\}/g, (all, name: string) => { const v = args[name]; return v === undefined ? all : typeof v === "object" ? say(v) : String(v); }) : text;
}
export const say = (s: Said): string => (typeof s === "string" ? s : t(...(s as [string, Args?])));
