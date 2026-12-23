/**
 * Aliran kejadian Nouride (`GET /events/stream?frames=1`), dibaca sendiri lewat `fetch`, bukan `EventSource`.
 * Dua hal tidak bisa dilihat `EventSource`: status yang menolak (gerbang Access atau sesi Nouride yang habis), dan
 * tanda hidup tiap 15 detik yang berupa komentar. Aturannya sama dengan `Aliran.kt` di app Android.
 */
import type { Row } from "./wire";

export interface Block { id?: string; name?: string; data?: string }

/** Memotong teks SSE jadi blok, berapa pun potongan datangnya. Blok yang isinya cuma `id:` juga diberikan: itu memajukan kursor. */
export function sseReader(take: (b: Block) => void): (chunk: string) => void {
  let rest = "", b: Block = {};
  return (chunk) => {
    const lines = (rest + chunk).split("\n");
    rest = lines.pop()!;
    for (const raw of lines) {
      const line = raw.endsWith("\r") ? raw.slice(0, -1) : raw;
      if (!line) { if (b.id !== undefined || b.data !== undefined) take(b); b = {}; continue; }
      if (line[0] === ":") continue;
      const c = line.indexOf(":"), key = c < 0 ? line : line.slice(0, c), value = c < 0 ? "" : line.slice(c + 1).replace(/^ /, "");
      if (key === "id") b.id = value; else if (key === "event") b.name = value; else if (key === "data") b.data = b.data === undefined ? value : `${b.data}\n${value}`;
    }
  };
}

export interface Listener {
  row(row: Row): void;
  /** Frame bernama yang bukan urusan aliran sendiri: `thinking` dan `output`. */
  pulse(d: { turnId: string; text?: string; line?: string }): void;
  /** Tersambung. `major` adalah versi mayor alirannya. */
  up(major: string): void;
  down(): void;
  /** Ada yang terlewat dan tidak akan datang lagi: muat ulang riwayatnya. */
  lost(): void;
  /** Ditolak di pintu. Alirannya berhenti sampai dibuka lagi. */
  refused(res: Response): Promise<void>;
}

const WAIT = (n: number) => { const top = Math.min(30_000, 1000 * 2 ** Math.min(n, 5)); return 500 + Math.random() * (top - 500); };

export function follow(url: string, on: Listener, { silence = 45_000, wait = WAIT }: { silence?: number; wait?: (attempt: number) => number } = {}) {
  let cursor: string | undefined, epoch: string | undefined, closed = false, attempt = 0, heard = 0, current: AbortController | undefined, skip = () => {};

  async function once() {
    const mine = (current = new AbortController());
    let quiet: ReturnType<typeof setTimeout> | undefined;
    const alive = () => { heard = Date.now(); clearTimeout(quiet); quiet = setTimeout(() => mine.abort(), silence); };
    try {
      alive();
      const res = await fetch(url, { signal: mine.signal, credentials: "same-origin", redirect: "manual", cache: "no-store", headers: { accept: "text/event-stream", "x-requested-with": "XMLHttpRequest", ...(cursor !== undefined ? { "last-event-id": cursor } : {}) } });
      if (res.type === "opaqueredirect" || res.status === 401) { closed = true; await on.refused(res); return; }
      if (!res.ok || !res.body) return;
      const text = new TextDecoder(), read = sseReader((b) => {
        if (b.name === undefined) {
          if (b.data === undefined) { cursor = b.id; return; }
          attempt = 0;
          on.row(JSON.parse(b.data) as Row);
          cursor = b.id;
          return;
        }
        const d = JSON.parse(b.data ?? "{}") as Record<string, string>;
        if (b.name === "hello") { const was = epoch; epoch = d.epoch; on.up(String(d.version).split(".")[0]!); if (was !== undefined && was !== epoch) on.lost(); }
        else if (b.name === "reset" || b.name === "gap") on.lost();
        else if (b.name === "thinking" || b.name === "output") on.pulse(d as { turnId: string });
      });
      const body = res.body.getReader();
      for (;;) { const { done, value } = await body.read(); if (done || mine.signal.aborted) break; alive(); read(text.decode(value, { stream: true })); }
    } catch { /* putus: disambung lagi di bawah */ } finally { clearTimeout(quiet); mine.abort(); }
  }
  void (async () => {
    while (!closed) {
      await once();
      if (closed) break;
      on.down();
      await new Promise<void>((go) => { const t = setTimeout(go, wait(attempt++)); skip = () => { clearTimeout(t); go(); }; });
    }
  })();
  return {
    close() { closed = true; current?.abort(); skip(); },
    /** HP baru dibuka lagi, atau internetnya balik: jangan tunggu jedanya, dan jangan percaya sambungan yang lama diam. */
    kick() { attempt = 0; if (Date.now() - heard > 20_000) current?.abort(); skip(); },
  };
}
