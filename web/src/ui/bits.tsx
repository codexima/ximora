import { useEffect, useLayoutEffect, useMemo, useReducer, useRef, useState } from "preact/hooks";
import type { ComponentChildren } from "preact";
import { marked } from "marked";
import DOMPurify from "dompurify";
import drawings from "../../../shared/art/shapes.json";

/** Drawn by shared/draw.mjs, and used by the app too. `w` makes a shape a line; `hop` is a dot's turn to jump. */
interface Shape { c: string; d: string; w?: number; dash?: number[]; alpha?: number; hop?: number }
const { mark, tiles, pictures, pakis } = drawings as unknown as {
  mark: { box: number[]; shapes: Shape[]; small: Shape[] }; tiles: { colors: string[][]; patterns: Shape[][] };
  pictures: Record<"page" | "text" | "table" | "picture", Shape[]>; pakis: Record<PakisState, Shape[]> & { box: number[]; colors: Record<string, [string, string]> };
};
const Shapes = ({ of, color }: { of: Shape[]; color(role: string): string }) => <>{of.map((s, i) => (
  <path key={i} d={s.d} className={s.hop === undefined ? undefined : "hop"} style={{ ...(s.w ? { fill: "none", stroke: color(s.c), strokeWidth: s.w } : { fill: color(s.c) }), ...(s.hop === undefined ? {} : { "--turn": s.hop }) }} strokeLinecap={s.dash ? "butt" : "round"} strokeLinejoin="round" strokeDasharray={s.dash?.join(" ")} opacity={s.alpha} />
))}</>;

/** The logo. Its dot is you, its spiral is memory, and the row at its foot is the agents. */
export const Mark = ({ size = 28 }: { size?: number }) => (
  <svg width={size} height={size} viewBox={mark.box.join(" ")} aria-hidden="true"><Shapes of={size < 32 ? mark.small : mark.shapes} color={(c) => (c === "main" ? "currentColor" : c === "you" ? "var(--roof)" : "var(--accent)")} /></svg>
);

export type PakisState = "hello" | "working" | "asking" | "offline" | "empty";
/** Pakis, the mascot. It only decorates: the words next to it always say the same thing. */
export const Pakis = ({ is, size }: { is: PakisState; size: number }) => (
  <svg className="pakis" width={size} height={Math.round((size * pakis.box[3]!) / pakis.box[2]!)} viewBox={pakis.box.join(" ")} aria-hidden="true"><Shapes of={pakis[is]} color={(c) => `light-dark(${pakis.colors[c]!.join(",")})`} /></svg>
);

const hash = (s: string) => [...s].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7);

/** The tile pattern, different for each project and always the same for the same one. */
export function Tile({ seed, scale = 40, className }: { seed: string; scale?: number; className?: string }) {
  const h = seed === "paimon" ? 0 : hash(seed), [a, b, c] = tiles.colors[h % 4]!, id = `tile-${seed.replace(/\W/g, "")}-${scale}`;
  return (
    <svg className={className} aria-hidden="true" width="100%" height="100%">
      <pattern id={id} width={scale} height={scale} patternUnits="userSpaceOnUse"><g transform={`scale(${scale / 40})`}><rect width="40" height="40" fill={a} /><Shapes of={tiles.patterns[(h >>> 4) % 4]!} color={(r) => (r === "b" ? b! : c!)} /></g></pattern>
      <rect width="100%" height="100%" fill={`url(#${id})`} />
    </svg>
  );
}

/** The picture for an artifact without a preview: its project's tile, and a sketch of its kind. `kind` is the word on the card. */
export const Sketch = ({ seed, kind }: { seed: string; kind: string }) => (
  <svg viewBox="0 0 96 72" preserveAspectRatio="xMidYMid slice" width="100%" height="100%" aria-hidden="true"><rect width="96" height="72" fill="#fff" /><svg width="24" height="72"><Tile seed={seed} scale={24} /></svg>
    <Shapes of={pictures[/^Tabel/.test(kind) ? "table" : /^(Tulisan|PDF)/.test(kind) ? "text" : /^(Gambar|Video)/.test(kind) ? "picture" : "page"]} color={(c) => c} /></svg>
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
  if (m < 1) return "baru saja";
  if (m < 60) return `${m} menit lalu`;
  if (m < 24 * 60) return `${Math.round(m / 60)} jam lalu`;
  const d = Math.round(m / 1440);
  return d < 7 ? `${d} hari lalu` : new Date(at).toLocaleDateString("id-ID", { day: "numeric", month: "short" });
}
export const seconds = (ms: number) => (ms < 60_000 ? `${Math.max(1, Math.round(ms / 1000))} detik` : `${Math.floor(ms / 60_000)} menit ${Math.round((ms % 60_000) / 1000)} detik`);
export const size = (b: number) => (b < 1024 * 1024 ? `${Math.max(1, Math.round(b / 1024))} KB` : `${(b / 1024 / 1024).toFixed(1).replace(".", ",")} MB`);

/** An honest marker for what Nouride can't supply yet. */
export const Missing = ({ children = "Belum ada di Nouride" }: { children?: ComponentChildren }) => <span className="missing">{children}</span>;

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

const PLACE = "paimon-place";
/** The hash in the address is lost when passing the Access login, so the last place is stored first. */
export const keepPlace = () => { try { sessionStorage.setItem(PLACE, location.hash); } catch { /* that's fine */ } };
export const backToPlace = () => { try { const was = sessionStorage.getItem(PLACE); sessionStorage.removeItem(PLACE); if (was && !location.hash) location.replace(was); } catch { /* that's fine */ } };
