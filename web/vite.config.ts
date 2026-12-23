import { defineConfig } from "vite";

// base relatif: hasil build bisa ditaruh di alamat mana pun, termasuk /paimon/ di alamat Nouride.
export default defineConfig({ base: "./", oxc: { jsx: { runtime: "automatic", importSource: "preact" } }, build: { outDir: "dist", assetsInlineLimit: 0 } });
