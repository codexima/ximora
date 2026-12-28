/**
 * What this copy is called and what it looks like. Read from `brand.json` next to index.html when the page opens, so whoever
 * deploys it can change the name, logo, mascot and colors without building again. brands/README.md lists every setting.
 */
import base from "../../shared/colors.json";
import cssNames from "../../shared/css-names.json";

/** Drawn by shared/draw.mjs, and used by the app too. `w` makes a shape a line; `hop` is a dot's turn to jump. */
export interface Shape { c: string; d: string; w?: number; dash?: number[]; alpha?: number; hop?: number }
export type MascotState = "hello" | "working" | "asking" | "offline" | "empty";
type Token = keyof typeof base;
interface Art { mark?: { box: number[]; shapes: Shape[]; small: Shape[] }; mascot?: Record<MascotState, Shape[]> & { box: number[]; colors: Record<string, [string, string]> } }
interface Settings {
  name: string; /** Nouride agents to show besides the main one and the projects made here. */ agents?: string[]; language?: string; icon?: string; art?: string; logo?: string; logoDark?: string; mascot?: Partial<Record<MascotState, string>>;
  colors?: Partial<Record<Token, [string, string]>>; tileColors?: [string, string, string][]; cover?: { colors: number; pattern: number };
}

export let brand: Settings = { name: "Ximora" };
export let art: Art = {};
const HEX = /^#[0-9a-f]{6}$/i;
/** A brand color in light mode. The small artifact pictures always sit on white. */
export const light = (token: Token) => brand.colors?.[token]?.[0] ?? base[token][0]!;

/** Anything that isn't a list of ids counts as none, so a typing mistake never shows more than was asked for. */
export const shownAgents = () => (Array.isArray(brand.agents) ? brand.agents.filter((a) => typeof a === "string") : []);

export async function loadBrand() {
  const read = async (file: string) => { const r = await fetch(file, { cache: "no-cache" }); if (!r.ok) throw new Error(`${file}: ${r.status}`); return r.json() as Promise<unknown>; };
  try {
    const own = await read("brand.json") as Settings, name = typeof own.name === "string" && own.name.trim();
    brand = { ...own, name: name || brand.name };
    if (own.art) art = await read(own.art) as Art;
  } catch (e) { console.error("The brand files can't be read, so the default name is used.", e); }
  document.title = brand.name;
  if (brand.icon) document.querySelector("link[rel=icon]")?.setAttribute("href", brand.icon);
  const colors = Object.fromEntries(Object.entries(brand.colors ?? {}).filter(([k, v]) => k in base && v?.length === 2 && v.every((c) => HEX.test(c)))) as NonNullable<Settings["colors"]>;
  brand.colors = colors;
  const set = (css: string, pair?: [string, string]) => pair && document.documentElement.style.setProperty(`--${css}`, `light-dark(${pair.join(",")})`);
  for (const [token, pair] of Object.entries(colors)) set(cssNames[token as Token], pair);
  // Three that only the web client has. They follow their nearest color.
  set("pop", colors.accent); set("on-pop", colors.onAccent); set("edge", colors.muted);
  if (colors.drawer) document.querySelectorAll("meta[name=theme-color]").forEach((m, i) => m.setAttribute("content", colors.drawer![i]!));
}
