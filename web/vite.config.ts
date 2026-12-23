import { defineConfig } from "vite";

// A relative base: the build can be placed at any address, including /paimon/ at Nouride's address.
export default defineConfig({ base: "./", oxc: { jsx: { runtime: "automatic", importSource: "preact" } }, build: { outDir: "dist", assetsInlineLimit: 0 } });
