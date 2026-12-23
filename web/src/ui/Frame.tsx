import { useEffect, useMemo, useRef } from "preact/hooks";
import type { Artifact } from "../engine/types";
import { Tile } from "./bits";

export type FrameMode = "view" | "edit" | "point";
const SCRIPT = /<script\b[\s\S]*?<\/script>/gi;

/**
 * Halaman artifact, di kotak pasir tanpa origin. Di Nouride alamat bingkainya datang dari POST /artifacts/view atau
 * /artifacts/edit-view; di prototipe isinya ditaruh langsung. Aturan ubah-langsungnya ditiru dari Nouride: skrip halaman
 * tidak jalan selama diubah, jadi yang diubah hanya kata-kata yang memang tertulis di filenya.
 */
const BRIDGE = `<script data-bridge>(()=>{let mode='MODE';const say=m=>parent.postMessage({paimon:1,...m},'*');
const css=document.createElement('style');css.dataset.bridge='';css.textContent='[data-hit]{outline:3px solid #c92f5f!important;outline-offset:2px;cursor:pointer!important}[contenteditable]{outline:2px dashed #c92f5f88;outline-offset:3px;min-width:1ch}[contenteditable]:focus{outline:2px solid #c92f5f}';document.head.append(css);
const label=e=>{const l=e.closest('[data-label]');return (l&&l.dataset.label)||(e.textContent||e.tagName).trim().slice(0,50)};let hit;
const mark=e=>{hit&&hit.removeAttribute('data-hit');hit=e&&(e.closest('[data-label]')||e);hit&&hit!==document.body&&hit.setAttribute('data-hit','')};
addEventListener('pointerover',e=>mode==='point'&&mark(e.target));
addEventListener('click',e=>{if(mode==='point'){e.preventDefault();e.stopPropagation();say({point:label(e.target)});mark(null);return}
const a=e.target.closest&&e.target.closest('a[href]');if(!a)return;const h=a.getAttribute('href');if(mode==='edit'){e.preventDefault();return}if(/^[\\w./-]+\\.html$/.test(h)){e.preventDefault();say({go:h})}},true);
if(mode==='edit')document.querySelectorAll('body *').forEach(e=>{if(!/^(SCRIPT|STYLE|INPUT|SELECT|OPTION|BUTTON|SVG)$/i.test(e.tagName)&&[...e.childNodes].some(n=>n.nodeType===3&&n.data.trim())&&!e.parentElement.closest('[contenteditable]'))e.setAttribute('contenteditable','plaintext-only')});
addEventListener('input',()=>mode==='edit'&&say({dirty:1}));
addEventListener('message',e=>{if(e.source!==parent||!e.data)return;if(e.data.mode){mode=e.data.mode;mark(null)}if(e.data.read){const c=document.documentElement.cloneNode(true);c.querySelectorAll('[data-bridge]').forEach(x=>x.remove());c.querySelectorAll('[contenteditable]').forEach(x=>x.removeAttribute('contenteditable'));say({html:'<!DOCTYPE html>'+c.outerHTML})}});})()</script>`;

export function pageFor(html: string, mode: FrameMode) {
  const body = mode === "edit" ? html.replace(SCRIPT, "") : html;
  const bridge = BRIDGE.replace("MODE", mode);
  return body.includes("</body>") ? body.replace("</body>", () => `${bridge}</body>`) : body + bridge;
}
/** Skrip yang dicabut selama mengubah, dikembalikan ke akhir halamannya. */
const withScripts = (edited: string, original: string) => edited.replace("</body>", () => `${(original.match(SCRIPT) ?? []).join("")}</body>`);

export interface FrameHandle { read(): void }

export function Frame({ html, title, mode, onGo, onPoint, onDirty, onHtml, handle }: {
  html: string; title: string; mode: FrameMode;
  onGo(path: string): void; onPoint(label: string): void; onDirty(): void; onHtml(html: string): void;
  handle: { current: FrameHandle | null };
}) {
  const ref = useRef<HTMLIFrameElement>(null);
  const editing = mode === "edit";
  const doc = useMemo(() => pageFor(html, editing ? "edit" : "view"), [html, editing]);
  const on = useRef({ onGo, onPoint, onDirty, onHtml, html });
  on.current = { onGo, onPoint, onDirty, onHtml, html };
  const tell = (m: object) => ref.current?.contentWindow?.postMessage(m, "*");

  useEffect(() => {
    const hear = (e: MessageEvent) => {
      if (e.source !== ref.current?.contentWindow || !e.data?.paimon) return;
      const { go, point, dirty, html: read } = e.data as Record<string, unknown>;
      if (typeof go === "string") on.current.onGo(go);
      if (typeof point === "string") on.current.onPoint(point);
      if (dirty) on.current.onDirty();
      if (typeof read === "string") on.current.onHtml(withScripts(read, on.current.html));
    };
    window.addEventListener("message", hear);
    return () => window.removeEventListener("message", hear);
  }, []);
  useEffect(() => { if (!editing) tell({ mode }); }, [mode, editing, doc]);
  useEffect(() => { handle.current = { read: () => tell({ read: 1 }) }; return () => { handle.current = null; }; }, [handle]);

  return <iframe ref={ref} className="frame" title={title} sandbox="allow-scripts" srcdoc={doc} onLoad={() => { if (!editing) tell({ mode }); }} />;
}

/** Gambar kecil di kartu. Di Nouride ini preview.png lewat GET /artifacts/picture. */
export const Thumb = ({ a, html }: { a: Artifact; html?: string }) => (
  <span className="thumb" aria-hidden="true">{html !== undefined ? <iframe tabIndex={-1} title="" sandbox="allow-scripts" scrolling="no" srcdoc={html} loading="lazy" /> : a.remote?.picture ? <img src={a.remote.picture} alt="" loading="lazy" /> : <Tile seed={a.id} />}</span>
);
