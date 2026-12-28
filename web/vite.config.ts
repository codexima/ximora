import { defineConfig } from "vite";

// A relative base: the build can be placed at any address, including /ximora/ at Nouride's address.
// The files of the default brand land next to index.html. Whoever deploys it can put their own over them, without another build.
export default defineConfig({ base: "./", publicDir: `../brands/${process.env.BRAND ?? "ximora"}/files`, oxc: { jsx: { runtime: "automatic", importSource: "preact" } }, build: { outDir: "dist", assetsInlineLimit: 0 } });
