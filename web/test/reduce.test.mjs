import test from "node:test";
import assert from "node:assert/strict";
import { approvalOf, artifactId, artifactOfPage, greetingIn, turnOf } from "../src/engine/reduce.ts";
import { isChatApp, newProjectId, showsAgent } from "../src/engine/shown.ts";
import { say, t, tell } from "../src/words.ts";

test("artifact addresses", () => {
  assert.deepEqual(artifactOfPage("/artifacts/nova/artifacts/new%20menu/index.html"), { agent: "nova", path: "artifacts/new menu/index.html" });
  assert.equal(artifactOfPage("/automations/x"), null);
  assert.equal(artifactId("nova", "artifacts/menu/recap.html"), "nova:menu");
  assert.equal(artifactId("nova", "artifacts/one.html"), "nova:artifacts/one.html");
});
test("the greeting line in the shapes people write it", () => {
  for (const [text, expected] of [["- **Greeting:** Halo: apa kabar?", "Halo: apa kabar?"], ["greeting : Hi", "Hi"], ["* __Greeting__: Hey", "Hey"], ["Greeting:", ""], ["- **Headline:** Greeting: no", ""], ["Greetings from Bio", ""], ["", ""]]) assert.equal(greetingIn(`# IDENTITY\r\n\r\n- **Name:** A\r\n${text}\r\n`), expected, text);
  assert.equal(greetingIn(`Greeting: ${"a".repeat(400)}`).length, 120); assert.equal(greetingIn(undefined), "");
});
test("history: one card per folder, files get addresses, self-started turns have no bubble", () => {
  const page = (f) => `/artifacts/nova/artifacts/menu/${f}`;
  const t = turnOf({ id: "t", system: true, status: "done", prompt: "job done", reply: "ok", startedAt: 1, endedAt: 2, attachments: [{ name: "a.pdf", direction: "out", url: "turns/t/files/0" }], steps: [{ seq: 1, at: 1, kind: "tool_done", text: "x", page: page("index.html") }, { seq: 2, at: 2, kind: "tool_done", text: "y", page: page("recap.html") }] }, (u) => `/x/${u}`);
  assert.deepEqual(t.artifacts, [{ id: "nova:menu" }]); assert.equal(t.out[0].url, "/x/turns/t/files/0"); assert.equal(t.prompt, ""); assert.equal(t.auto, true);
});
test("approvals: commands, file changes, and those that cannot be allowed always", () => {
  assert.equal(approvalOf({ id: "1", tool: "exec", preview: { kind: "command", command: "rm x" } }).command, "rm x");
  assert.equal(approvalOf({ id: "1", tool: "edit", preview: { kind: "edit", path: "a", hunk: [{ sign: "-", text: "b" }, { sign: "+", text: "c" }] } }).command, "- b\n+ c");
  assert.equal(approvalOf({ id: "1", tool: "x", grantable: false }).grantable, false);
});
test("approval titles are kept as keys, so they change with the language", () => {
  assert.deepEqual(approvalOf({ id: "1", tool: "edit", preview: { kind: "edit", path: "a" } }).title, ["Wants to change {path}", { path: "a" }]);
  assert.equal(say(approvalOf({ id: "1", tool: "calendar" }).title), "Wants to use calendar");
});
test("words: singulars, names inside names, and text that has no translation", () => {
  assert.equal(t("{n} steps", { n: 1 }), "1 step"); assert.equal(t("{n} steps", { n: 2 }), "2 steps");
  assert.equal(say(tell("Failed: {reason}", { reason: tell("Nouride answered {code}.", { code: 500 }) })), "Failed: Nouride answered 500.");
  assert.equal(say("Straight from Nouride {as is}"), "Straight from Nouride {as is}"); assert.equal(t("no such key"), "no such key");
});
test("which agents and chats show", () => {
  const shown = (listed) => ["main", "ximora-shop", "library", "ximora"].filter((a) => showsAgent(a, "main", listed));
  assert.deepEqual(shown([]), ["main", "ximora-shop"]); assert.deepEqual(shown(["library", "gone"]), ["main", "ximora-shop", "library"]);
  assert.deepEqual(["telegram:main", "discord:x", "whatsapp:y", "local:web", "web:dashboard", "telegraph:z"].filter(isChatApp), ["telegram:main", "discord:x", "whatsapp:y"]);
});
test("the id of a new project", () => {
  const taken = new Set(["ximora-shop", "ximora-shop-2"]);
  for (const [name, id] of [["Shop", "ximora-shop-3"], ["Shop!", "ximora-shop-3"], ["3 Kopi & Teh", "ximora-3-kopi-teh"], ["한국어", "ximora-project"], ["é", "ximora-e"], ["a".repeat(60), `ximora-${"a".repeat(21)}`]]) { const made = newProjectId(name, taken); assert.equal(made, id); assert.match(made, /^[a-z][a-z0-9-]{1,31}$/); }
});
