// Unit + synthetic drills for the try-on queue watcher (#443).
// Run: node --test scripts/tryon-operator/tryon-watch.test.mjs
// All queue data is synthetic mock; no network, no real token, no photos.
import { test } from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, readFileSync, rmSync, writeFileSync, existsSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import {
  createWatcher, hashId, nextDelayMs, sanitizeQueue,
} from "./tryon-watch.mjs";

const id = (n) => `tryon-${n.toString(16).padStart(8, "0")}`;

function harness({ queue = [], startMs = 1_700_000_000_000 } = {}) {
  const dir = mkdtempSync(join(tmpdir(), "tryon-watch-test-"));
  let nowMs = startMs;
  const logs = [];
  let current = queue;
  let fetchError = null;
  const make = () => createWatcher({
    stateDir: dir,
    fetchQueue: async () => {
      if (fetchError) throw fetchError;
      return { requests: current };
    },
    now: () => nowMs,
    log: (l) => logs.push(l),
    rng: () => 0.5, // jitter factor exactly 1.0
  });
  return {
    dir, logs, make,
    setQueue: (q) => { current = q; },
    setError: (e) => { fetchError = e; },
    advance: (ms) => { nowMs += ms; },
    now: () => nowMs,
    cleanup: () => rmSync(dir, { recursive: true, force: true }),
  };
}

const item = (n, createdMs) => ({
  id: id(n), status: "queued",
  createdAt: new Date(createdMs).toISOString(),
  // Fields the watcher must drop, never log or persist:
  note: "SECRET-NOTE", outfitId: "SECRET-OUTFIT",
  inputs: [{ index: 0, role: "person", sha256: "SECRET-HASH" }],
});

test("sanitizeQueue whitelists id/status/createdAt only", () => {
  const out = sanitizeQueue({ requests: [
    item(1, 1000),
    { id: "bogus", status: "queued" },
    { id: id(2), status: "claimed" },
    null,
  ] });
  assert.equal(out.length, 1);
  assert.deepEqual(Object.keys(out[0]).sort(), ["createdMs", "id"]);
});

test("backoff: exponential, capped, retry-after, auth long", () => {
  const base = { intervalMs: 5000, rng: () => 0.5 };
  assert.equal(nextDelayMs({ ...base, failures: 0 }), 5000);
  assert.equal(nextDelayMs({ ...base, failures: 1 }), 5000);
  assert.equal(nextDelayMs({ ...base, failures: 2 }), 10000);
  assert.equal(nextDelayMs({ ...base, failures: 3 }), 20000);
  assert.equal(nextDelayMs({ ...base, failures: 9 }), 60000);
  assert.equal(nextDelayMs({ ...base, failures: 1, retryAfterMs: 45000 }), 45000);
  assert.equal(nextDelayMs({ ...base, failures: 1, auth: true }), 300000);
});

test("10-order smoke: each discovered once, discovery P95 <= 10s, no dup wake", async () => {
  const h = harness();
  try {
    const w = h.make();
    const discoveries = [];
    let wakes = 0;
    for (let n = 1; n <= 10; n++) {
      // Order created 0-5s before the poll that discovers it (5s interval).
      const created = h.now() - (n % 5) * 1000;
      h.setQueue([item(n, created)]);
      const r = await w.pollOnce();
      assert.equal(r.ok, true);
      assert.equal(r.newCount, 1, `order ${n} discovered`);
      discoveries.push(r.discoveryMs);
      const hook = await w.hookCheck();
      assert.equal(hook.wake, true);
      wakes += 1;
      // Same order still queued on next poll: no new generation, no wake.
      h.advance(5000);
      const again = await w.pollOnce();
      assert.equal(again.newCount, 0);
      assert.equal((await w.hookCheck()).wake, false);
      h.setQueue([]); // claimed + done before next order
      await w.pollOnce();
      h.advance(5000);
    }
    assert.equal(wakes, 10);
    const sorted = [...discoveries].sort((a, b) => a - b);
    const p95 = sorted[Math.ceil(0.95 * sorted.length) - 1];
    assert.ok(p95 <= 10_000, `discovery P95 ${p95}ms`);
    const st = await w.status();
    assert.equal(st.generation, 10);
    assert.equal(st.ackedGeneration, 10);
  } finally { h.cleanup(); }
});

test("restart catch-up: order queued while down is found on startup poll", async () => {
  const h = harness();
  try {
    const w1 = h.make();
    await w1.pollOnce(); // empty queue, state persisted
    h.setQueue([item(7, h.now())]); // arrives while watcher is down
    h.advance(60_000);
    const w2 = h.make(); // restarted process, same state dir
    let polls = 0;
    await w2.watch({
      shouldStop: () => polls >= 1,
      sleepFn: async () => { polls += 1; },
    });
    const hook = await w2.hookCheck();
    assert.equal(hook.wake, true, "missed order wakes after restart");
    assert.equal(hook.pendingCount, 1);
    assert.ok(h.logs.some((l) => l.event === "startup_catchup_done"));
  } finally { h.cleanup(); }
});

test("duplicate wake: repeated/concurrent hook-check wakes once per generation", async () => {
  const h = harness();
  try {
    const w = h.make();
    h.setQueue([item(3, h.now())]);
    await w.pollOnce();
    const results = await Promise.all([w.hookCheck(), w.hookCheck(), w.hookCheck()]);
    assert.equal(results.filter((r) => r.wake).length, 1);
    assert.equal((await w.hookCheck()).wake, false);
  } finally { h.cleanup(); }
});

test("two orders queued: one merged wake, pendingCount 2, FIFO order kept", async () => {
  const h = harness();
  try {
    const w = h.make();
    h.setQueue([item(1, h.now() - 2000), item(2, h.now() - 1000)]);
    const r = await w.pollOnce();
    assert.equal(r.newCount, 2);
    assert.equal(r.pendingCount, 2);
    const hook = await w.hookCheck();
    assert.equal(hook.wake, true);
    assert.equal(hook.pendingCount, 2);
    assert.equal((await w.hookCheck()).wake, false, "merged into one wake");
    // First claimed, second remains: no spurious wake (agent already up),
    // patrol re-arms only after the stale window if still queued.
    h.setQueue([item(2, h.now() - 1000)]);
    await w.pollOnce();
    assert.equal((await w.hookCheck()).wake, false);
    h.advance(181_000);
    const patrol = await w.patrolOnce();
    assert.equal(patrol.rearmed, true, "stale queued work re-armed by patrol");
    assert.equal((await w.hookCheck()).wake, true);
    // Seen hashes preserve queue order (FIFO evidence without storing ids).
    const state = JSON.parse(readFileSync(join(h.dir, "watch-state.json"), "utf8"));
    assert.deepEqual(state.seenHashes, [hashId(id(2))]);
  } finally { h.cleanup(); }
});

test("failure backoff + recovery: 429/500/network classified, then success resets", async () => {
  const h = harness();
  try {
    const w = h.make();
    const err429 = new Error("x"); err429.status = 429; err429.retryAfterMs = 30_000;
    h.setError(err429);
    let r = await w.pollOnce();
    assert.equal(r.ok, false);
    assert.equal(r.delayMs, 30_000);
    const errNet = new Error("x"); errNet.status = 0; errNet.code = "ECONNRESET";
    h.setError(errNet);
    r = await w.pollOnce();
    assert.equal(r.failures, 2);
    assert.equal(r.delayMs, 10_000);
    h.setError(null);
    h.setQueue([item(9, h.now())]);
    r = await w.pollOnce();
    assert.equal(r.ok, true);
    assert.equal((await w.status()).consecutiveFailures, 0);
    assert.equal((await w.hookCheck()).wake, true, "no missed order after outage");
  } finally { h.cleanup(); }
});

test("corrupt marker repaired; queued order rediscovered, not lost", async () => {
  const h = harness();
  try {
    const w = h.make();
    h.setQueue([item(4, h.now())]);
    await w.pollOnce();
    await w.hookCheck();
    writeFileSync(join(h.dir, "watch-state.json"), "{corrupt");
    const r = await w.pollOnce();
    assert.equal(r.ok, true);
    assert.equal(r.newCount, 1, "rediscovered after repair (claim stays atomic)");
    assert.ok(h.logs.some((l) => l.event === "marker_repaired"));
  } finally { h.cleanup(); }
});

test("pause: no poll, no wake; resume restores", async () => {
  const h = harness();
  try {
    const w = h.make();
    h.setQueue([item(5, h.now())]);
    await w.setPaused(true);
    const r = await w.pollOnce();
    assert.equal(r.paused, true);
    assert.equal((await w.hookCheck()).wake, false);
    await w.setPaused(false);
    await w.pollOnce();
    assert.equal((await w.hookCheck()).wake, true);
  } finally { h.cleanup(); }
});

test("logs and state never contain note/outfit/hash/token-shaped fields", async () => {
  const h = harness();
  try {
    const w = h.make();
    h.setQueue([item(6, h.now())]);
    await w.pollOnce();
    await w.hookCheck();
    const blob = JSON.stringify(h.logs) +
      readFileSync(join(h.dir, "watch-state.json"), "utf8") +
      (existsSync(join(h.dir, "events.jsonl"))
        ? readFileSync(join(h.dir, "events.jsonl"), "utf8") : "");
    for (const secret of ["SECRET-NOTE", "SECRET-OUTFIT", "SECRET-HASH", id(6)])
      assert.ok(!blob.includes(secret), `leaked ${secret}`);
  } finally { h.cleanup(); }
});

test("daily budget: persisted cap stops polling, patrol still allowed", async () => {
  const h = harness();
  try {
    const dir = h.dir;
    const w = createWatcher({
      stateDir: dir, fetchQueue: async () => ({ requests: [] }),
      now: h.now, log: (l) => h.logs.push(l), dailyBudget: 2, rng: () => 0.5,
    });
    assert.equal((await w.pollOnce()).ok, true);
    assert.equal((await w.pollOnce()).ok, true);
    const hit = await w.pollOnce();
    assert.equal(hit.budgetHit, true);
    assert.equal(hit.delayMs, 60_000);
    assert.equal((await w.patrolOnce()).ok, true, "1-min patrol exempt");
    assert.ok(h.logs.some((l) => l.event === "daily_budget_reached"));
  } finally { h.cleanup(); }
});

test("state dir inside git worktree refused", () => {
  assert.throws(
    () => createWatcher({ stateDir: process.cwd(), fetchQueue: async () => ({}) }),
    /git/);
});

test("concurrent watch+patrol interleaving: stale response cannot overwrite or re-wake", async () => {
  const h = harness();
  try {
    // Two watcher instances on one state dir simulate watch + patrol
    // processes fetching concurrently; newer response commits first.
    const resolvers = [];
    const mk = () => createWatcher({
      stateDir: h.dir,
      fetchQueue: () => new Promise((res) => resolvers.push(res)),
      now: h.now, log: (l) => h.logs.push(l), rng: () => 0.5,
    });
    const watch = mk(); const patrol = mk();
    const p1 = watch.pollOnce();
    await new Promise((r) => setImmediate(r));
    const p2 = patrol.patrolOnce();
    await new Promise((r) => setImmediate(r));
    assert.equal(resolvers.length, 2);
    resolvers[1]({ requests: [item(1, h.now())] }); // newer: order present
    await new Promise((r) => setImmediate(r));
    resolvers[0]({ requests: [] }); // older stale: empty, must be discarded
    const [r1] = await Promise.all([p1, p2]);
    assert.equal(r1.stale, true);
    const st = await watch.status();
    assert.equal(st.pendingCount, 1, "stale empty response did not overwrite");
    assert.equal(st.generation, 1);
    assert.equal((await watch.hookCheck()).wake, true);
    // Next poll sees same order: no fresh generation, no duplicate wake.
    h.setQueue([item(1, h.now())]);
    const w3 = h.make();
    const r3 = await w3.pollOnce();
    assert.equal(r3.newCount, 0);
    assert.equal((await w3.hookCheck()).wake, false);
    assert.ok(h.logs.some((l) => l.event === "poll_stale_discarded"));
  } finally { h.cleanup(); }
});

test("older poll finishing while newer is in flight is discarded, newer commits", async () => {
  const h = harness();
  try {
    const resolvers = [];
    const mk = () => createWatcher({
      stateDir: h.dir,
      fetchQueue: () => new Promise((res) => resolvers.push(res)),
      now: h.now, log: (l) => h.logs.push(l), rng: () => 0.5,
    });
    const watch = mk(); const patrol = mk();
    const p1 = watch.pollOnce();
    await new Promise((r) => setImmediate(r));
    const p2 = patrol.patrolOnce();
    await new Promise((r) => setImmediate(r));
    resolvers[0]({ requests: [item(1, h.now())] }); // older finishes first
    const r1 = await p1;
    assert.equal(r1.stale, true, "older response discarded while newer in flight");
    assert.equal((await watch.hookCheck()).wake, false, "no wake from stale poll");
    resolvers[1]({ requests: [item(1, h.now())] }); // newer commits
    await p2;
    assert.equal((await watch.hookCheck()).wake, true, "newer poll discovers once");
    assert.equal((await watch.status()).generation, 1);
  } finally { h.cleanup(); }
});
