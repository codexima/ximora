/** The cases in `shared/cases/reducer.json`, also run by `ReducerTest.kt`: the web client and the app read the same events and must reach the same result. */
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { Live, cardsOf } from "../src/engine/reduce.ts";

const STATES = { running: "running", done: "done", failed: "failed", cancelled: "stopped", interrupted: "stopped" }, STEPS = { run: "running", ok: "done", fail: "failed" };
for (const k of JSON.parse(readFileSync(new URL("../../shared/cases/reducer.json", import.meta.url), "utf8"))) test(k.name, () => {
  const rows = k.rows.map(([kind, data], i) => ({ seq: i + 1, at: 1000 + i * 100, turnId: "t1", agentId: "a", gatewayId: "local", chatId: "c", kind, data })), l = new Live("t1"), h = k.expect;
  rows.forEach((r) => l.take(r));
  if (k.repeat) rows.forEach((r) => assert.equal(l.take(r), false));
  const { steps, pages, waits } = l.read();
  assert.equal(l.reply, h.answer); assert.equal(STATES[l.status], h.state); assert.equal(l.aside, !!h.side);
  if (h.steps) assert.deepEqual(steps.map((s) => [s.text, STEPS[s.state], ...(s.detail ? [s.detail] : [])]), h.steps);
  if ("approval" in h) assert.equal(waits ?? null, h.approval);
  if (h.artifact) assert.deepEqual(cardsOf(pages).map((a) => [a.id, a.path]), h.artifact);
});
