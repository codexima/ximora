/** Which of Nouride's agents and chats belong on screen. The Android app has the same rules in Shown.kt. */

/** The id of every project made here starts with this. Nouride shows ids in its agent list, so both clients know their own projects without a store of their own. */
export const PREFIX = "ximora-";
export const showsAgent = (agent: string, main: string, listed: string[]) => agent === main || agent.startsWith(PREFIX) || listed.includes(agent);
/** Chats that live in a chat app stay there. A gateway id is `platform:name`. */
export const isChatApp = (gateway: string) => /^(telegram|discord|whatsapp):/.test(gateway);
/** Lowercase letters, digits and hyphens, at most the 32 characters that Nouride allows, without clashing with an existing one. */
export function newProjectId(name: string, taken: Set<string>): string {
  const slug = name.toLowerCase().normalize("NFKD").replace(/[^a-z0-9]+/g, "-").replace(/^-+/, "").slice(0, 21).replace(/-+$/, "") || "project", base = PREFIX + slug;
  let id = base;
  for (let n = 2; taken.has(id); n++) id = `${base}-${n}`;
  return id;
}
