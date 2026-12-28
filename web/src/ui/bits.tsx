import { useEffect, useLayoutEffect, useMemo, useReducer, useRef, useState } from "preact/hooks";
import type { ComponentChildren } from "preact";
import { marked } from "marked";
import DOMPurify from "dompurify";
import drawings from "../../../shared/art/shapes.json";
import type { Artifact, Chat } from "../engine/types";
import { art, brand, light, type MascotState, type Shape } from "../brand";
import { locale, t, word } from "../words";

const { tiles, pictures, busy } = drawings as unknown as {
  tiles: { colors: string[][]; patterns: Shape[][] }; pictures: Record<"page" | "text" | "table" | "picture", Shape[]>; busy: { box: number[]; shapes: Shape[] };
};
const tileColors = () => (brand.tileColors?.length === 4 ? brand.tileColors : tiles.colors);
/** Line settings go in `style`: as attributes, Preact would write their names in camel case, which SVG ignores. */
const Shapes = ({ of, color }: { of: Shape[]; color(role: string): string }) => <>{of.map((s, i) => (
  <path key={i} d={s.d} className={s.hop === undefined ? undefined : "hop"} opacity={s.alpha} style={{
    ...(s.w ? { fill: "none", stroke: color(s.c), strokeWidth: s.w, strokeLinecap: s.dash ? "butt" : "round", strokeLinejoin: "round", strokeDasharray: s.dash?.join(" ") } : { fill: color(s.c) }),
    ...(s.hop === undefined ? {} : { "--turn": s.hop }),
  }} />
))}</>;

/** The logo: a drawing, an image file, or the first letter of the name. */
export function Mark({ size = 28 }: { size?: number }) {
  if (brand.logo) return <picture className="mark"><source media="(prefers-color-scheme: dark)" srcSet={brand.logoDark ?? brand.logo} /><img src={brand.logo} width={size} height={size} alt="" /></picture>;
  if (!art.mark) return <svg width={size} height={size} viewBox="0 0 28 28" aria-hidden="true"><rect width="28" height="28" rx="8" fill="var(--accent)" /><text x="14" y="20" style={{ textAnchor: "middle", fontSize: "17px", fontWeight: 700, fill: "var(--on)" }}>{[...brand.name][0]!.toUpperCase()}</text></svg>;
  return <svg width={size} height={size} viewBox={art.mark.box.join(" ")} aria-hidden="true"><Shapes of={size < 32 ? art.mark.small : art.mark.shapes} color={(c) => (c === "main" ? "currentColor" : c === "you" ? "var(--roof)" : "var(--accent)")} /></svg>;
}

/** The mascot, if the brand has one. It only decorates: the words next to it always say the same thing. Without one, the logo greets and three dots work. */
export function Mascot({ is, size }: { is: MascotState; size: number }) {
  const m = art.mascot, picture = brand.mascot?.[is];
  if (picture) return <img className="mascot" src={picture} width={size} alt="" />;
  if (m) return <svg className="mascot" width={size} height={Math.round((size * m.box[3]!) / m.box[2]!)} viewBox={m.box.join(" ")} aria-hidden="true"><Shapes of={m[is]} color={(c) => `light-dark(${m.colors[c]!.join(",")})`} /></svg>;
  if (is === "working") return <svg className="mascot" width={36} height={15} viewBox={busy.box.join(" ")} aria-hidden="true"><Shapes of={busy.shapes} color={() => "var(--accent)"} /></svg>;
  return is === "asking" || (is === "offline" && size < 80) ? null : <Mark size={Math.round(size * 0.66)} />;
}

const hash = (s: string) => [...s].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7);

/** The tile pattern, different for each project and always the same for the same one. */
export function Tile({ seed, scale = 40, className }: { seed: string; scale?: number; className?: string }) {
  const h = hash(seed), own = seed === "main" ? brand.cover ?? { colors: 0, pattern: 0 } : { colors: h % 4, pattern: (h >>> 4) % 4 }, [a, b, c] = tileColors()[own.colors % 4]!, id = `tile-${seed.replace(/\W/g, "")}-${scale}`;
  return (
    <svg className={className} aria-hidden="true" width="100%" height="100%">
      <pattern id={id} width={scale} height={scale} patternUnits="userSpaceOnUse"><g transform={`scale(${scale / 40})`}><rect width="40" height="40" fill={a} /><Shapes of={tiles.patterns[own.pattern % 4]!} color={(r) => (r === "b" ? b! : c!)} /></g></pattern>
      <rect width="100%" height="100%" fill={`url(#${id})`} />
    </svg>
  );
}

/** The picture for an artifact without a preview: its project's tile, and a sketch of its kind. `kind` is Nouride's own word for it. */
export const Sketch = ({ seed, kind }: { seed: string; kind: string }) => (
  <svg viewBox="0 0 96 72" preserveAspectRatio="xMidYMid slice" width="100%" height="100%" aria-hidden="true"><rect width="96" height="72" fill="#fff" /><svg width="24" height="72"><Tile seed={seed} scale={24} /></svg>
    <Shapes of={pictures[kind === "table" ? "table" : kind === "markdown" || kind === "pdf" ? "text" : kind === "picture" || kind === "video" ? "picture" : "page"]} color={(c) => (c === "soft" ? light("hairline") : c === "lead" ? light("accent") : c === "loud" ? light("roof") : tileColors()[2]![0]!)} /></svg>
);

/** An input that has just appeared is ready to type in. */
export const focus = (e: HTMLElement | null) => { e?.focus(); };
/** Redraws whenever its source changes. */
export function useStore<T>(subscribe: (f: () => void) => () => void, get: () => T): T {
  const [, again] = useReducer((n: number) => n + 1, 0), seen = useRef(get());
  seen.current = get();
  useLayoutEffect(() => { const check = () => { if (seen.current !== get()) again(0); }; check(); return subscribe(check); }, [subscribe]);
  return seen.current;
}

marked.setOptions({ breaks: true, gfm: true });
export function Markdown({ text }: { text: string }) {
  const html = useMemo(() => DOMPurify.sanitize(marked.parse(text, { async: false }), { FORBID_TAGS: ["style", "form", "input", "button"], FORBID_ATTR: ["style"] }), [text]);
  return <div className="md" dangerouslySetInnerHTML={{ __html: html }} />;
}

export function ago(at: number, now = Date.now()) {
  const m = Math.round((now - at) / 60_000);
  if (m < 1) return t("just now");
  if (m < 60) return t("{n} minutes ago", { n: m });
  if (m < 24 * 60) return t("{n} hours ago", { n: Math.round(m / 60) });
  const d = Math.round(m / 1440);
  return d < 7 ? t("{n} days ago", { n: d }) : new Date(at).toLocaleDateString(locale(), { day: "numeric", month: "short" });
}
export const seconds = (ms: number) => (ms < 60_000 ? t("{n} seconds", { n: Math.max(1, Math.round(ms / 1000)) }) : t("{m} min {s} sec", { m: Math.floor(ms / 60_000), s: Math.round((ms % 60_000) / 1000) }));
export const size = (b: number) => (b < 1024 * 1024 ? `${Math.max(1, Math.round(b / 1024))} KB` : `${(b / 1024 / 1024).toLocaleString(locale(), { minimumFractionDigits: 1, maximumFractionDigits: 1 })} MB`);

const KINDS: Record<string, string> = { html: word("Page"), markdown: word("Document"), table: word("Table"), pdf: word("PDF"), picture: word("Picture"), video: word("Video"), audio: word("Audio") };
/** What an artifact is, in words. Nouride keeps it as `html`, `table` and so on. */
export function kindOf(a: Artifact) {
  const kind = KINDS[a.kind] ? t(KINDS[a.kind]!) : a.kind, n = a.versions.at(-1)?.pages.length ?? a.remote?.pages.length ?? 1;
  return n > 1 ? t("{kind}, {n} pages", { kind, n }) : kind;
}
/** A chat gets its title from Nouride after the first answer. */
export const titleOf = (c: Chat) => c.title || t("New chat");

/** An honest marker for what Nouride can't supply yet. */
export const Missing = ({ children }: { children?: ComponentChildren }) => <span className="missing">{children ?? t("Not in Nouride yet")}</span>;

/** A button with a menu that closes by itself on a press outside it or on Escape. */
export function Pop({ label, button, children, className = "", align = "left", up }: { label: string; button: ComponentChildren; children: (close: () => void) => ComponentChildren; className?: string; align?: "left" | "right"; up?: boolean }) {
  const [open, setOpen] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const out = (e: Event) => { if (!box.current?.contains(e.target as Node)) setOpen(false); };
    const key = (e: KeyboardEvent) => { if (e.key === "Escape") { setOpen(false); box.current?.querySelector("button")?.focus(); } };
    const blur = () => setOpen(false); // a tap inside the artifact iframe
    document.addEventListener("pointerdown", out); document.addEventListener("keydown", key); window.addEventListener("blur", blur);
    return () => { document.removeEventListener("pointerdown", out); document.removeEventListener("keydown", key); window.removeEventListener("blur", blur); };
  }, [open]);
  return (
    <div className="pop" ref={box}>
      <button type="button" className={className} aria-label={label} title={label} aria-expanded={open} onClick={() => setOpen(!open)}>{button}</button>
      {open && <div className={`menu ${align} ${up ? "up" : ""}`}>{children(() => setOpen(false))}</div>}
    </div>
  );
}

export function useKept(key: string, first: string): [string, (v: string) => void] {
  const read = () => { try { return localStorage.getItem(key) ?? first; } catch { return first; } };
  const [value, set] = useState(read);
  const at = useRef(key);
  if (at.current !== key) { at.current = key; set(read()); }
  return [value, (v) => { set(v); try { if (v === first) localStorage.removeItem(key); else localStorage.setItem(key, v); } catch { /* that's fine */ } }];
}

/** Addresses inside the app: `chat` or `chat--artifact`. Real ids may contain colons and double hyphens. */
const part = (id: string) => encodeURIComponent(id).replace(/--/g, "%2D%2D");
export const go = (to: string, artifact?: string) => { location.hash = part(to) + (artifact ? `--${part(artifact)}` : ""); };
export const route = (hash: string) => { const read = (x?: string) => { try { return decodeURIComponent(x ?? ""); } catch { return ""; } }; const [a, b] = hash.replace(/^#/, "").split("--"); return { at: read(a), openId: b ? read(b) : undefined }; };

const PLACE = "ximora-place";
/** The hash in the address is lost when passing the Access login, so the last place is stored first. */
export const keepPlace = () => { try { sessionStorage.setItem(PLACE, location.hash); } catch { /* that's fine */ } };
export const backToPlace = () => { try { const was = sessionStorage.getItem(PLACE); sessionStorage.removeItem(PLACE); if (was && !location.hash) location.replace(was); } catch { /* that's fine */ } };
