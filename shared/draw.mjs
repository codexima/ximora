// Every drawing, in one place. What all copies of the app share: the project tiles and the small artifact pictures. What
// belongs to one brand: its mark and its mascot. Run `node shared/draw.mjs` after a change. It writes shared/art/shapes.json,
// which the web client and the app both draw from, and the drawn files under brands/. shared/check.mjs fails when they are
// out of date. A brand of your own doesn't need this file: brands/README.md shows how to use plain image files.
import { writeFileSync } from "node:fs";
import { pathToFileURL } from "node:url";

/* Paths become absolute M, L, C and Z, so a rotated group needs no transform in either client. */
const num = (n) => +n.toFixed(2);
function arc(x1, y1, rx, ry, turn, large, sweep, x2, y2) {
  if (!rx || !ry) return [[x1, y1, x2, y2, x2, y2]];
  const f = (turn * Math.PI) / 180, cos = Math.cos(f), sin = Math.sin(f), dx = (x1 - x2) / 2, dy = (y1 - y2) / 2, px = cos * dx + sin * dy, py = cos * dy - sin * dx;
  const grow = Math.max(1, Math.sqrt((px / rx) ** 2 + (py / ry) ** 2)); rx *= grow; ry *= grow;
  const k = (large === sweep ? -1 : 1) * Math.sqrt(Math.max(0, (rx * rx * ry * ry - rx * rx * py * py - ry * ry * px * px) / (rx * rx * py * py + ry * ry * px * px)));
  const qx = (k * rx * py) / ry, qy = (-k * ry * px) / rx, cx = cos * qx - sin * qy + (x1 + x2) / 2, cy = sin * qx + cos * qy + (y1 + y2) / 2;
  const from = Math.atan2((py - qy) / ry, (px - qx) / rx); let sweepBy = Math.atan2((-py - qy) / ry, (-px - qx) / rx) - from;
  if (sweep && sweepBy < 0) sweepBy += 2 * Math.PI; if (!sweep && sweepBy > 0) sweepBy -= 2 * Math.PI;
  const parts = Math.ceil(Math.abs(sweepBy) / (Math.PI / 2) - 1e-6), step = sweepBy / parts, t = (4 / 3) * Math.tan(step / 4), at = (u, v) => [cx + cos * rx * u - sin * ry * v, cy + sin * rx * u + cos * ry * v];
  return Array.from({ length: parts }, (_, i) => { const a = from + i * step, b = a + step; return [...at(Math.cos(a) - t * Math.sin(a), Math.sin(a) + t * Math.cos(a)), ...at(Math.cos(b) + t * Math.sin(b), Math.sin(b) - t * Math.cos(b)), ...at(Math.cos(b), Math.sin(b))]; });
}
const ARGS = { M: 2, L: 2, H: 1, V: 1, C: 6, Q: 4, A: 7, Z: 0 };
function segments(d) {
  const out = []; let x = 0, y = 0, sx = 0, sy = 0;
  for (const [, letter, rest] of d.matchAll(/([a-zA-Z])([^a-zA-Z]*)/g)) {
    const up = letter.toUpperCase(), rel = letter !== up, n = ARGS[up], v = [];
    // Arc flags may be glued to the next number, so they are read one digit at a time.
    let s = rest; while ((s = s.replace(/^[\s,]+/, ""))) { const flag = up === "A" && [3, 4].includes(v.length % 7), m = flag ? /^[01]/.exec(s) : /^-?(\d+\.?\d*|\.\d+)/.exec(s); if (!m) throw new Error(`cannot read "${s}" in ${d}`); v.push(+m[0]); s = s.slice(m[0].length); }
    if (up === "Z") { out.push(["Z"]); x = sx; y = sy; continue; }
    for (let i = 0; i < v.length; i += n) {
      const a = v.slice(i, i + n), p = (k) => [a[k] + (rel ? x : 0), a[k + 1] + (rel ? y : 0)];
      if (up === "M" && i === 0) { [x, y] = p(0); sx = x; sy = y; out.push(["M", x, y]); }
      else if (up === "M" || up === "L") { [x, y] = p(0); out.push(["L", x, y]); }
      else if (up === "H") { x = a[0] + (rel ? x : 0); out.push(["L", x, y]); }
      else if (up === "V") { y = a[0] + (rel ? y : 0); out.push(["L", x, y]); }
      else if (up === "C") { const c = [...p(0), ...p(2), ...p(4)]; out.push(["C", ...c]); [x, y] = c.slice(4); }
      else if (up === "Q") { const [qx, qy] = p(0), [ex, ey] = p(2); out.push(["C", x + (2 * (qx - x)) / 3, y + (2 * (qy - y)) / 3, ex + (2 * (qx - ex)) / 3, ey + (2 * (qy - ey)) / 3, ex, ey]); x = ex; y = ey; }
      else { const [ex, ey] = p(5); for (const c of arc(x, y, a[0], a[1], a[2], a[3], a[4], ex, ey)) out.push(["C", ...c]); x = ex; y = ey; }
    }
  }
  return out;
}
const write = (list) => list.map(([k, ...v]) => k + v.map(num).join(" ")).join("");
const place = ([a, b, c, d, e, f], list) => list.map(([k, ...v]) => [k, ...v.map((_, i) => (i % 2 ? b * v[i - 1] + d * v[i] + f : a * v[i] + c * v[i + 1] + e))]);
const times = ([a, b, c, d, e, f], [g, h, i, j, k, l]) => [a * g + c * h, b * g + d * h, a * i + c * j, b * i + d * j, a * k + c * l + e, b * k + d * l + f];
export const move = (x, y) => [1, 0, 0, 1, x, y], scale = (s) => [s, 0, 0, s, 0, 0];
export const spin = (deg, x = 0, y = 0) => { const r = (deg * Math.PI) / 180, c = Math.cos(r), s = Math.sin(r); return times(times(move(x, y), [c, s, -s, c, 0, 0]), move(-x, -y)); };
const inside = (m, shapes) => shapes.map((s) => ({ ...s, d: write(place(m, segments(s.d))), ...(s.w ? { w: num(s.w * Math.sqrt(Math.abs(m[0] * m[3] - m[1] * m[2]))) } : {}) }));

/* A shape is { c: color role or hex, d: path, w: line width when it is a line }. Lines have round ends, dashes have flat ones. */
const fill = (c, d, more) => ({ c, d: write(segments(d)), ...more }), line = (c, d, w, more) => ({ c, d: write(segments(d)), w, ...more });
const oval = (c, x, y, rx, ry = rx, more) => fill(c, `M${x - rx} ${y}A${rx} ${ry} 0 1 1 ${x + rx} ${y}A${rx} ${ry} 0 1 1 ${x - rx} ${y}Z`, more);
const ring = (c, x, y, r, w, more) => { const { d } = oval(c, x, y, r); return { c, d, w, ...more }; };
const box = (c, x, y, w, h, r) => fill(c, `M${x + r} ${y}h${w - 2 * r}a${r} ${r} 0 0 1 ${r} ${r}v${h - 2 * r}a${r} ${r} 0 0 1-${r} ${r}h${2 * r - w}a${r} ${r} 0 0 1-${r}-${r}v${2 * r - h}a${r} ${r} 0 0 1 ${r}-${r}z`);
const dots = (c, r, at) => at.map(([x, y]) => oval(c, x, y, r));

/* The mark of the ximora brand, Silang: two lines that cross in an X. Where they meet is you, and the dots are the agents. */
const silang = (small) => {
  // Each curve runs from a corner to the middle. It stops short of the dot, so the mark also works in one color.
  const cut = ([a, b, c, d], t) => { const mix = (p, q) => p.map((v, i) => v + (q[i] - v) * t), ab = mix(a, b), bc = mix(b, c), cd = mix(c, d), abc = mix(ab, bc), bcd = mix(bc, cd); return [a, ab, abc, mix(abc, bcd)]; };
  const arm = cut([[30, 30], [43, 30], [44, 43], [54, 54]], small ? 0.68 : 0.7);
  return [...[[1, 1], [-1, 1], [1, -1], [-1, -1]].map(([sx, sy]) => { const [m, ...c] = arm.map(([x, y]) => [54 + (x - 54) * sx, 54 + (y - 54) * sy]); return line("main", `M${m.join(" ")}C${c.flat().join(" ")}`, small ? 8 : 7.2); }), oval("you", 54, 54, small ? 7.2 : 6.6), ...dots("agents", 5, [[54, 31.5], [54, 76.5]])];
};

/* The mark of the paimon brand, Pusaran: one line that becomes a P. The dot in the middle is you, the growing spiral is memory, the row at the foot is the agents. */
const pusaran = (small) => [line("main", "M64 47a6.5 6.5 0 0 0-13 0a13 13 0 0 0 26 0a19.5 19.5 0 0 0-39 0V76.5", small ? 7.4 : 6.8), oval("you", 64, 47, small ? 6 : 5.4), ...dots("agents", 4.9, [[54, 75.4], [69.6, 75.4]])];

/* Tiles repeat every 40 units. a: ground, b: shape, c: dots. */
const CORNERS = [[0, 0], [40, 0], [0, 40], [40, 40]];
const patterns = [
  [line("b", "M23 20a3 3 0 0 0-6 0a6.5 6.5 0 0 0 13 0a10 10 0 0 0-20 0a13.5 13.5 0 0 0 27 0", 4), oval("c", 23, 20, 2.6), ...dots("b", 4, CORNERS)],
  [...CORNERS.flatMap(([x, y]) => [ring("b", x, y, 20, 4), ring("b", x, y, 12, 4)]), ...dots("c", 4.4, CORNERS)],
  [...[4, 24].map((y) => line("b", `M-10 ${y}a10 10 0 0 0 20 0a10 10 0 0 1 20 0a10 10 0 0 0 20 0`, 5)), ...dots("c", 2.6, [[20, 9], [0, 19], [40, 19], [20, 29], [0, 39], [40, 39], [0, -1], [40, -1]])],
  [line("b", "M0 10h14a8 8 0 0 1 8 8v4a8 8 0 0 0 8 8h10M0 30h8M32 10h8", 5), ...dots("c", 5, [[8, 30], [32, 10]])],
];
const tileColors = [["#b9def5", "#0a6591", "#c41e4a"], ["#c41e4a", "#ffd6dc", "#ffffff"], ["#0d3b5c", "#7fcdf5", "#ffd6dc"], ["#0a6591", "#b9def5", "#ffffff"]];

/* The picture on an artifact without a preview, by kind. 96 x 72; the project's tile fills the first 24. */
const SOFT = "soft", LEAD = "lead", DARK = "dark", LOUD = "loud"; // Each client takes these from its brand's light colors.
const pictures = {
  page: [box(LEAD, 34, 12, 34, 7, 3), box(SOFT, 34, 26, 52, 8, 3), box(SOFT, 34, 38, 52, 8, 3), box(LOUD, 34, 51, 28, 11, 5.5)],
  text: [box(DARK, 34, 12, 40, 8, 3), ...[[27, 52], [36, 46], [45, 52], [54, 30]].map(([y, w]) => box(SOFT, 34, y, w, 5, 2.5))],
  table: [box(LEAD, 34, 12, 52, 11, 3), ...[28, 40, 52].flatMap((y, i) => [box(SOFT, 34, y, 30, 7, 2.5), box(i === 1 ? LOUD : SOFT, 69, y, 17, 7, 2.5)])],
  picture: [oval(LOUD, 76, 23, 7), fill(LEAD, "M24 72V56L44 32L62 54L70 45L96 72z"), fill(DARK, "M24 72V66L44 50L66 72z")],
};

/* Pakis, the mascot of the paimon brand: a fern shoot in the shape of its mark. The two agents change with the state, so it can be read without color. */
const pakis = (state) => {
  const face = 5.2, eye = (x, side) => {
    const y = 50, r = face, thin = r * 0.62;
    if (state === "hello") return [line("lid", `M${x - r * 0.95} ${y + r * 0.35}q${r * 0.95} ${-r * 1.5} ${r * 1.9} 0`, thin)];
    if (state === "empty") return [line("lid", `M${x - r * 0.95} ${y}q${r * 0.95} ${r * 1.1} ${r * 1.9} 0`, thin)];
    const [dx, dy] = { working: [0, r * 0.38], asking: [r * 0.3, -r * 0.22], offline: [-r * 0.1, r * 0.3] }[state];
    return [oval("white", x, y, r), oval("pupil", x + dx, y + dy, r * 0.56), ...(state === "offline" ? [line("lid", `M${x + side * r * 0.95} ${y - r * 1.35}L${x - side * r * 0.65} ${y - r * 1.95}`, thin)] : [])];
  };
  const leaf = (x, y, turn, size) => inside(times(times(move(x, y), spin(turn)), scale(size)), [fill("leaf", "M0 0C3-11 15-14 24-9C20 1 9 6 0 0z"), line("body", "M3-.8C9-5 14-7 19-7.6", 1.6)]);
  const [lx, ly, la, ls] = { hello: [33, 72, 196, 1.05], empty: [33, 82, 138, 1], offline: [33, 82, 138, 1] }[state] ?? [33, 80, 168, 1];
  const [rx, ry, ra, rs] = { asking: [39, 88, 8, 0.95], hello: [39, 90, 14, 0.9] }[state] ?? [39, 90, 24, 0.9];
  const plant = [...leaf(lx, ly, la, ls), line("body", "M36 106V48a31 31 0 0 1 62 0a27 27 0 0 1-27 27", 12), oval("body", 67, 52, 21.5), ...eye(59, -1), ...eye(77, 1), oval("you", 68, 59.5, 4.6), ...leaf(rx, ry, ra, rs)];
  const agents = state === "asking" ? [oval("leaf", 60, 104, 6)]
    : [[64, 104], [84, 104]].map(([x, y], i) => state === "offline" ? ring("leaf", x, y, 5.1, 1.8, { dash: [2.6, 2.4] }) : state === "empty" ? oval("leaf", x, y, 4.3, 4.3, { alpha: 0.45 }) : oval("leaf", x, y, 6, 6, state === "working" ? { hop: i } : {}));
  const extra = state === "asking" ? inside(times(move(84, 98), scale(0.9)), [box("you", -12, -13, 24, 26, 6), line("white", "M-4.4-4a4.5 4.5 0 1 1 6.6 4c-1.7 1-2.2 1.8-2.2 3", 3.2), oval("white", 0, 7.8, 1.9)])
    : state === "empty" ? [line("leaf", "M106 20h7l-7 8h7", 2.8), line("leaf", "M116 9h5l-5 6h5", 2.3)] : [];
  return [...inside(spin({ offline: 5, empty: 7 }[state] ?? 0, 36, 108), plant), ...agents, ...extra];
};

/* Three dots that jump in turn, for a brand without a mascot. */
const busy = [0, 1, 2].map((i) => oval("leaf", 10 + i * 18, 20, 6, 6, { hop: i }));
const shapes = { tiles: { colors: tileColors, patterns }, pictures, busy: { box: [0, 6, 56, 24], shapes: busy } };

const NAVY = "#0d3b5c", BLUE = "#0a6591", RED = "#c41e4a", MARK_BOX = [19, 19, 70, 70];
/** The brands drawn here. Every other file in a brand's folder is written by hand. */
const brands = {
  ximora: { mark: silang },
  paimon: {
    mark: pusaran,
    mascot: {
      box: [2, 0, 124, 114],
      // Light, dark.
      colors: { body: [NAVY, "#7fcdf5"], leaf: [BLUE, "#3f9fd0"], you: [RED, "#d62a56"], white: ["#ffffff", "#ffffff"], pupil: ["#0b2233", "#06293c"], lid: ["#ffffff", "#06293c"] },
      ...Object.fromEntries(["hello", "working", "asking", "offline", "empty"].map((s) => [s, pakis(s)])),
    },
  },
};

const xml = (list, colors) => `<?xml version="1.0" encoding="utf-8"?>
<!-- Written by shared/draw.mjs. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
${list.map((s) => `    <path ${s.w ? `android:strokeColor="${colors[s.c]}" android:strokeWidth="${s.w}" android:strokeLineCap="round" android:strokeLineJoin="round"` : `android:fillColor="${colors[s.c]}"`} android:pathData="${s.d}" />`).join("\n")}
</vector>
`;
const tab = (list) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${MARK_BOX.join(" ")}"><style>.main{stroke:${NAVY}}.you{fill:${RED}}.agents{fill:${BLUE}}@media(prefers-color-scheme:dark){.main{stroke:#e4f1f8}.you{fill:#ff8fa3}.agents{fill:#7fcdf5}}</style>${list.map((s) => `<path class="${s.c}" d="${s.d}"${s.w ? ` fill="none" stroke-width="${s.w}" stroke-linecap="round"` : ""}/>`).join("")}</svg>\n`;
const json = (v) => JSON.stringify(v).replace(/\{"c"/g, '\n{"c"') + "\n";
/** Every file that comes from this one, by its place next to it. */
export const files = {
  "art/shapes.json": json(shapes),
  ...Object.fromEntries(Object.entries(brands).flatMap(([id, { mark, mascot }]) => {
    const at = `../brands/${id}`;
    return [
      [`${at}/files/art.json`, json({ mark: { box: MARK_BOX, shapes: mark(false), small: mark(true) }, ...(mascot ? { mascot } : {}) })],
      [`${at}/files/icon.svg`, tab(mark(true))],
      [`${at}/android/drawable/app_icon_foreground.xml`, xml(mark(false), { main: NAVY, you: RED, agents: BLUE })],
      [`${at}/android/drawable/app_icon_one_color.xml`, xml(mark(false), { main: "#000000", you: "#000000", agents: "#000000" })],
    ];
  })),
};
if (import.meta.url === pathToFileURL(process.argv[1]).href) for (const [name, text] of Object.entries(files)) writeFileSync(new URL(name, import.meta.url), text);
