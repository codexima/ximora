import { Check, Languages } from "lucide-preact";
import { LANGUAGES, languageChoice, setLanguage, t, type LanguageChoice } from "../words";
import { Pop } from "./bits";

/** The interface's language. A language is always listed under its own name, so it can be found from the wrong one. */
export function LanguageButton() {
  const options: [LanguageChoice, string][] = [...LANGUAGES, ["device", t("Follow device")]], now = languageChoice();
  return (
    <Pop label={t("Language")} className="icon" align="right" button={<Languages size={20} />}>
      {(close) => options.map(([id, name]) => <button key={id} type="button" className="row" lang={id === "device" ? undefined : id} aria-pressed={id === now} onClick={() => { setLanguage(id); close(); }}><span><b>{name}</b></span>{id === now && <Check size={18} />}</button>)}
    </Pop>
  );
}
