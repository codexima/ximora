import test from "node:test";
import assert from "node:assert/strict";
import { approvalOf, artifactId, artifactOfPage, turnOf } from "../src/engine/reduce.ts";

test("artifact addresses", () => {
  assert.deepEqual(artifactOfPage("/artifacts/nova/artifacts/new%20menu/index.html"), { agent: "nova", path: "artifacts/new menu/index.html" });
  assert.equal(artifactOfPage("/automations/x"), null);
  assert.equal(artifactId("nova", "artifacts/menu/recap.html"), "nova:menu");
  assert.equal(artifactId("nova", "artifacts/one.html"), "nova:artifacts/one.html");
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
