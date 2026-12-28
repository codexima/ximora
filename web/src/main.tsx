import { render } from "preact";
import "@fontsource-variable/plus-jakarta-sans/index.css";
import "./styles.css";
import { brand, loadBrand, shownAgents } from "./brand";
import { startLanguage } from "./words";
import { App } from "./ui/App";
import { backToPlace } from "./ui/bits";
import { mockEngine } from "./engine/mock";
import { nourideEngine } from "./engine/nouride";

backToPlace();
// The only place an engine is chosen: `npm run build:nouride` for the VPS, `npm run build` for the prototype.
const brandReady = loadBrand();
const engine = import.meta.env.MODE === "nouride" ? nourideEngine(brandReady.then(shownAgents)) : mockEngine();
await brandReady;
startLanguage(brand.language);
const root = document.getElementById("root")!;
root.textContent = "";
render(<App engine={engine} />, root);
