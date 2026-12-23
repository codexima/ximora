import { useEffect, useLayoutEffect, useMemo, useReducer, useRef, useState } from "preact/hooks";
import type { ComponentChildren } from "preact";
import { marked } from "marked";
import DOMPurify from "dompurify";

export function Mark({ size = 28 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 32 32" aria-hidden="true">
      <path d="M2 12 16 3l14 9v3H2z" fill="#ff8fab" />
      <path d="M4 17h24v12h-4v-5a4 4 0 0 0-8 0v5h0v-5a4 4 0 0 0-8 0v5H4z" fill="currentColor" />
    </svg>
  );
}

const PALETTES = [["#0f3d42", "#ff8fab", "#ffe3b0"], ["#7a1f3d", "#ffc2d1", "#8fd3c8"], ["#1f3a7a", "#ffd166", "#f4f7ff"], ["#5b3a0e", "#ffcf5c", "#fff3d6"], ["#233b1c", "#d8ec8f", "#ff9f7a"]];
const hash = (s: string) => [...s].reduce((h, c) => (h * 31 + c.charCodeAt(0)) >>> 0, 7);

/** Pola tegel, beda untuk tiap proyek dan selalu sama untuk proyek yang sama. */
export function Tile({ seed, scale = 40, className }: { seed: string; scale?: number; className?: string }) {
  const h = seed === "paimon" ? 0 : hash(seed), [a, b, c] = PALETTES[h % PALETTES.length]!, kind = (h >>> 4) % 3, id = `tegel-${seed.replace(/\W/g, "")}-${scale}`;
  return (
    <svg className={className} aria-hidden="true" width="100%" height="100%">
      <pattern id={id} width={scale} height={scale} patternUnits="userSpaceOnUse">
        <g transform={`scale(${scale / 40})`}>
          <rect width="40" height="40" fill={a} />
          {kind === 0 && <><path d="M0 0a20 20 0 0 0 20 20A20 20 0 0 0 0 0M40 0a20 20 0 0 1-20 20A20 20 0 0 1 40 0M0 40a20 20 0 0 1 20-20A20 20 0 0 1 0 40M40 40a20 20 0 0 0-20-20A20 20 0 0 0 40 40" fill={b} /><circle cx="20" cy="20" r="4" fill={c} /></>}
          {kind === 1 && <><path d="M20 2 38 20 20 38 2 20z" fill={b} /><path d="M20 11 29 20 20 29 11 20z" fill={a} /><circle cx="0" cy="0" r="7" fill={c} /><circle cx="40" cy="0" r="7" fill={c} /><circle cx="0" cy="40" r="7" fill={c} /><circle cx="40" cy="40" r="7" fill={c} /></>}
          {kind === 2 && <><circle cx="0" cy="0" r="18" fill={b} /><circle cx="40" cy="40" r="18" fill={b} /><circle cx="0" cy="0" r="9" fill={a} /><circle cx="40" cy="40" r="9" fill={a} /><circle cx="40" cy="0" r="8" fill={c} /><circle cx="0" cy="40" r="8" fill={c} /></>}
        </g>
      </pattern>
      <rect width="100%" height="100%" fill={`url(#${id})`} />
    </svg>
  );
}

/** Kotak isian yang baru muncul langsung siap diketik. */
export const focus = (e: HTMLElement | null) => { e?.focus(); };
/** Menggambar ulang tiap sumbernya berubah. */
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

/** Penanda jujur untuk yang belum bisa dipenuhi Nouride. */
export const Missing = ({ children = "Belum ada di Nouride" }: { children?: ComponentChildren }) => <span className="missing">{children}</span>;

/** Tombol dengan menu yang menutup sendiri saat ditekan di luar atau Escape. */
export function Pop({ label, button, children, className = "", align = "left", up }: { label: string; button: ComponentChildren; children: (close: () => void) => ComponentChildren; className?: string; align?: "left" | "right"; up?: boolean }) {
  const [open, setOpen] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const out = (e: Event) => { if (!box.current?.contains(e.target as Node)) setOpen(false); };
    const key = (e: KeyboardEvent) => { if (e.key === "Escape") { setOpen(false); box.current?.querySelector("button")?.focus(); } };
    const blur = () => setOpen(false); // ketukan di dalam iframe artifact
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
  return [value, (v) => { set(v); try { if (v === first) localStorage.removeItem(key); else localStorage.setItem(key, v); } catch { /* tidak apa-apa */ } }];
}

/** Alamat dalam aplikasi: `obrolan` atau `obrolan--artifact`. Id asli bisa memuat titik dua dan tanda hubung ganda. */
const part = (id: string) => encodeURIComponent(id).replace(/--/g, "%2D%2D");
export const go = (to: string, artifact?: string) => { location.hash = part(to) + (artifact ? `--${part(artifact)}` : ""); };
export const route = (hash: string) => { const read = (x?: string) => { try { return decodeURIComponent(x ?? ""); } catch { return ""; } }; const [a, b] = hash.replace(/^#/, "").split("--"); return { at: read(a), openId: b ? read(b) : undefined }; };

const PLACE = "paimon-tempat";
/** Tanda pagar di alamat hilang waktu melewati login Access, jadi tempat terakhirnya dititipkan dulu. */
export const keepPlace = () => { try { sessionStorage.setItem(PLACE, location.hash); } catch { /* tidak apa-apa */ } };
export const backToPlace = () => { try { const was = sessionStorage.getItem(PLACE); sessionStorage.removeItem(PLACE); if (was && !location.hash) location.replace(was); } catch { /* tidak apa-apa */ } };
