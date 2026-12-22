// Unit + integration drills for the notify WS client (#444 slice C).
// Run: node --test scripts/tryon-operator/tryon-notify-client.test.mjs
// All data is synthetic; the only socket touched is a loopback
// upgrade capture proving the Authorization header is really sent.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createServer } from "node:http";
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import {
  createNotifyClient, notifyUrlFromBase, parseNotifyMessage,
  reconnectDelayMs,
} from "./tryon-notify-client.mjs";
import { createWatcher } from "./tryon-watch.mjs";

const TOKEN = "TEST-OPERATOR-TOKEN-DO-NOT-LOG";

class FakeWebSocket {
  static instances = [];
  constructor(url, options) {
    this.url = url;
    this.options = options;
    this.sent = [];
    this.closedWith = null;
    FakeWebSocket.instances.push(this);
  }
  send(data) { this.sent.push(data); }
  close(code) { this.closedWith = code ?? null; }
  open() { this.onopen?.(); }
  message(data) { this.onmessage?.({ data }); }
  drop(code = 1006) { this.onclose?.({ code }); }
}

function fakeTimers() {
  let nextId = 1;
  const timeouts = new Map();
  const intervals = new Map();
  return {
    setTimeoutFn: (fn, ms) => { const id = nextId++; timeouts.set(id, { fn, ms }); return id; },
    clearTimeoutFn: (id) => timeouts.delete(id),
    setIntervalFn: (fn, ms) => { const id = nextId++; intervals.set(id, { fn, ms }); return id; },
    clearIntervalFn: (id) => intervals.delete(id),
    fireTimeouts() {
      const due = [...timeouts.values()];
      timeouts.clear();
      for (const t of due) t.fn();
      return due.map((t) => t.ms);
    },
    fireIntervals() { for (const t of [...intervals.values()]) t.fn(); },
    pendingTimeouts: () => [...timeouts.values()].map((t) => t.ms),
    intervalCount: () => intervals.size,
  };
}

function clientHarness(overrides = {}) {
  FakeWebSocket.instances = [];
  const timers = fakeTimers();
  const logs = [];
  const events = [];
  const health = [];
  let nowMs = 1_700_000_000_000;
  const client = createNotifyClient({
    url: "wss://queue.example.invalid/v1/operator/notify",
    token: TOKEN,
    WebSocketImpl: FakeWebSocket,
    now: () => nowMs,
    rng: () => 0.5, // jitter factor exactly 1.0
    log: (l) => logs.push(l),
    onEvent: (e) => events.push(e),
    onHealthChange: (healthy, state) => health.push([healthy, state]),
    ...timers,
    ...overrides,
  });
  return {
    client, timers, logs, events, health,
    advance: (ms) => { nowMs += ms; },
    now: () => nowMs,
    socket: () => FakeWebSocket.instances.at(-1),
  };
}

const pong = (h) => h.socket().message('{"type":"pong"}');
const work = (h, seq, sentMs) => h.socket().message(JSON.stringify({
  type: "work_available", seq,
  sentAt: new Date(sentMs ?? h.now()).toISOString(),
}));

test("url derivation: https->wss, loopback http->ws, token never in url", () => {
  assert.equal(
    notifyUrlFromBase("https://queue.example.invalid"),
    "wss://queue.example.invalid/v1/operator/notify");
  assert.equal(
    notifyUrlFromBase("http://127.0.0.1:8787"),
    "ws://127.0.0.1:8787/v1/operator/notify");
  assert.throws(() => notifyUrlFromBase("ftp://x"));
});

test("message parsing whitelists fields and ignores junk", () => {
  assert.deepEqual(parseNotifyMessage('{"type":"pong"}'), { type: "pong" });
  const ev = parseNotifyMessage(JSON.stringify({
    type: "work_available", seq: 7, sentAt: "2026-12-22T00:00:00.000Z",
    taskId: "SECRET-TASK", note: "SECRET",
  }));
  assert.equal(ev.seq, 7);
  assert.equal("taskId" in ev, false);
  assert.equal(parseNotifyMessage("not json"), null);
  assert.equal(parseNotifyMessage('{"type":"result_ready"}'), null);
  assert.equal(parseNotifyMessage(42), null);
  assert.equal(parseNotifyMessage('{"type":"work_available","seq":-1}').seq, null);
});

test("reconnect backoff: 1s doubling, 60s cap, jitter bounds", () => {
  assert.equal(reconnectDelayMs(1, () => 0.5), 1000);
  assert.equal(reconnectDelayMs(2, () => 0.5), 2000);
  assert.equal(reconnectDelayMs(6, () => 0.5), 32000);
  assert.equal(reconnectDelayMs(9, () => 0.5), 60000);
  assert.equal(reconnectDelayMs(1, () => 0), 800);
  assert.equal(reconnectDelayMs(1, () => 1), 1200);
});

test("connect sends token header only; healthy only after first pong", () => {
  const h = clientHarness();
  assert.equal(h.client.start(), true);
  const ws = h.socket();
  assert.equal(ws.url.includes(TOKEN), false);
  assert.equal(ws.options.headers.authorization, `Bearer ${TOKEN}`);
  assert.equal(h.client.status().healthy, false);
  ws.open();
  assert.deepEqual(ws.sent, ['{"type":"ping"}'], "immediate verbatim ping");
  assert.equal(h.client.status().state, "open");
  assert.equal(h.client.status().healthy, false, "open is not healthy");
  pong(h);
  assert.equal(h.client.status().healthy, true);
  assert.deepEqual(h.health, [[true, "healthy"]]);
  h.client.stop();
  assert.equal(JSON.stringify(h.logs).includes(TOKEN), false);
});

test("events: seq gap is a metric, latency measured, junk ignored", () => {
  const h = clientHarness();
  h.client.start();
  h.socket().open();
  pong(h);
  work(h, 10, h.now() - 300);
  work(h, 13); // seq 11,12 broadcast while away
  h.socket().message('{"type":"work_available","seq":13,"taskId":"SECRET"}');
  h.socket().message("garbage");
  assert.equal(h.events.length, 3);
  assert.equal(h.events[0].gap, 0);
  assert.equal(h.events[0].latencyMs, 300);
  assert.equal(h.events[1].gap, 2);
  assert.equal(h.events[2].gap, 0, "duplicate seq is not a gap");
  assert.equal(JSON.stringify(h.logs).includes("SECRET"), false);
  h.client.stop();
});

test("drop -> backoff -> reconnect; failures reset after pong", () => {
  const h = clientHarness();
  h.client.start();
  h.socket().open();
  pong(h);
  h.socket().drop(1006);
  assert.equal(h.client.status().state, "backoff");
  assert.deepEqual(h.timers.pendingTimeouts(), [1000]);
  assert.deepEqual(h.health.at(-1), [false, "backoff"]);
  h.timers.fireTimeouts();
  assert.equal(FakeWebSocket.instances.length, 2);
  assert.equal(h.client.status().reconnects, 1);
  h.socket().drop(1006); // handshake fails again: backoff grows
  assert.deepEqual(h.timers.pendingTimeouts(), [2000]);
  h.timers.fireTimeouts();
  h.socket().open();
  pong(h);
  assert.equal(h.client.status().failures, 0);
  assert.equal(h.client.status().healthy, true);
  h.client.stop();
  assert.equal(h.timers.intervalCount(), 0, "stop clears ping timer");
  assert.deepEqual(h.timers.pendingTimeouts(), []);
});

test("pong timeout drops and reconnects; stale socket cannot revive", () => {
  const h = clientHarness();
  h.client.start();
  const first = h.socket();
  first.open();
  pong(h);
  h.advance(75_000); // exactly the 75s pong deadline
  h.timers.fireIntervals();
  assert.equal(h.client.status().state, "backoff");
  assert.ok(h.logs.some((l) => l.event === "notify_pong_timeout"));
  first.message('{"type":"pong"}'); // late pong from dead socket
  assert.equal(h.client.status().healthy, false);
  h.timers.fireTimeouts();
  h.socket().open();
  pong(h);
  assert.equal(h.client.status().healthy, true);
  h.client.stop();
});

test("unsupported runtime: no constructor, no throw, stays polling-shaped", () => {
  const h = clientHarness({ WebSocketImpl: null });
  assert.equal(h.client.start(), false);
  assert.equal(h.client.status().state, "unsupported");
  assert.equal(h.client.status().healthy, false);
  h.client.stop();
});

// ---------------------------------------------------------- watcher glue

function watcherHarness({ shadow = false } = {}) {
  FakeWebSocket.instances = [];
  const timers = fakeTimers();
  const dir = mkdtempSync(join(tmpdir(), "tryon-notify-test-"));
  const logs = [];
  let nowMs = 1_700_000_000_000;
  let queue = [];
  let fetches = 0;
  let fetchGate = null;
  const watcher = createWatcher({
    stateDir: dir,
    fetchQueue: async () => {
      fetches += 1;
      if (fetchGate) await fetchGate;
      return { requests: queue };
    },
    now: () => nowMs,
    log: (l) => logs.push(l),
    rng: () => 0.5,
    notify: {
      url: "wss://queue.example.invalid/v1/operator/notify",
      token: TOKEN,
      WebSocketImpl: FakeWebSocket,
      ...timers,
    },
    notifyShadow: shadow,
  });
  const item = (n) => ({
    id: `tryon-${n.toString(16).padStart(8, "0")}`,
    status: "queued",
    createdAt: new Date(nowMs).toISOString(),
    note: "SECRET-NOTE",
  });
  return {
    watcher, timers, logs, dir,
    socket: () => FakeWebSocket.instances.at(-1),
    setQueue: (q) => { queue = q; },
    item,
    fetches: () => fetches,
    gate: () => { let release; fetchGate = new Promise((r) => { release = r; }); return () => { fetchGate = null; release(); }; },
    advance: (ms) => { nowMs += ms; },
    now: () => nowMs,
    cleanup: () => rmSync(dir, { recursive: true, force: true }),
  };
}

const tick = () => new Promise((r) => setImmediate(r));
// Snapshot persists and polls share the marker lock; a contended poll
// retries after 25ms, so wait on the condition, not a tick count.
async function waitFor(fn, label) {
  for (let i = 0; i < 200; i++) {
    if (fn()) return;
    await new Promise((r) => setTimeout(r, 5));
  }
  assert.fail(`timed out waiting: ${label}`);
}

test("cutover: event reconciles through atomic marker, wake once", async () => {
  const h = watcherHarness({ shadow: false });
  try {
    h.watcher.notifyClient.start();
    h.socket().open();
    h.socket().message('{"type":"pong"}'); // healthy -> reconnect reconcile
    await waitFor(() => h.fetches() >= 1, "reconnect reconciliation");
    const baseFetches = h.fetches();
    h.setQueue([h.item(1)]);
    h.socket().message(JSON.stringify({
      type: "work_available", seq: 1,
      sentAt: new Date(h.now()).toISOString(),
    }));
    await waitFor(() => h.fetches() > baseFetches, "event reconcile");
    const hook = await h.watcher.hookCheck();
    assert.equal(hook.wake, true);
    assert.equal((await h.watcher.hookCheck()).wake, false);
    const st = await h.watcher.status();
    assert.equal(st.notifyState, "healthy");
    assert.equal(st.lastNotifySeq, 1);
    assert.equal(st.notifyEvents, 1);
    const persisted = readFileSync(join(h.dir, "watch-state.json"), "utf8");
    assert.equal(persisted.includes(TOKEN), false);
    assert.equal(persisted.includes("SECRET"), false);
    assert.equal(JSON.stringify(h.logs).includes(TOKEN), false);
    h.watcher.notifyClient.stop();
  } finally { h.cleanup(); }
});

test("shadow: events recorded, never trigger, poll shape unchanged", async () => {
  const h = watcherHarness({ shadow: true });
  try {
    h.watcher.notifyClient.start();
    h.socket().open();
    h.socket().message('{"type":"pong"}');
    await tick(); await tick();
    assert.equal(h.fetches(), 0, "shadow reconnect does not reconcile");
    h.setQueue([h.item(2)]);
    h.socket().message(JSON.stringify({
      type: "work_available", seq: 5,
      sentAt: new Date(h.now()).toISOString(),
    }));
    await tick(); await tick();
    assert.equal(h.fetches(), 0, "shadow event does not reconcile");
    assert.equal((await h.watcher.hookCheck()).wake, false);
    const st = await h.watcher.status();
    assert.equal(st.notifyShadow, true);
    assert.equal(st.notifyEvents, 1);
    assert.equal(st.lastNotifySeq, 5);
    // The 5s poll still discovers it, exactly like #443.
    await h.watcher.pollOnce();
    assert.equal((await h.watcher.hookCheck()).wake, true);
    h.watcher.notifyClient.stop();
  } finally { h.cleanup(); }
});

test("event during in-flight poll: exactly one follow-up reconcile", async () => {
  const h = watcherHarness({ shadow: false });
  try {
    h.watcher.notifyClient.start();
    h.socket().open();
    h.socket().message('{"type":"pong"}');
    await waitFor(() => h.fetches() >= 1, "reconnect reconciliation");
    await tick();
    const release = h.gate();
    const first = h.watcher.requestReconcile("poll");
    await tick();
    const duringFetches = h.fetches();
    // Three events while the poll is in flight merge into one pending.
    for (let seq = 1; seq <= 3; seq++) {
      h.socket().message(JSON.stringify({
        type: "work_available", seq,
        sentAt: new Date(h.now()).toISOString(),
      }));
    }
    await tick();
    assert.equal(h.fetches(), duringFetches, "no concurrent fetch storm");
    h.setQueue([h.item(3)]);
    release();
    await first;
    await waitFor(() => h.fetches() >= duringFetches + 1, "follow-up");
    await new Promise((r) => setTimeout(r, 60));
    assert.equal(h.fetches(), duringFetches + 1, "one follow-up reconcile");
    assert.equal((await h.watcher.hookCheck()).wake, true);
    h.watcher.notifyClient.stop();
  } finally { h.cleanup(); }
});

test("v1 marker migrates: generation and ack survive, notify defaults", async () => {
  const dir = mkdtempSync(join(tmpdir(), "tryon-notify-v1-"));
  try {
    writeFileSync(join(dir, "watch-state.json"), JSON.stringify({
      version: 1, generation: 4, ackedGeneration: 4, pendingCount: 0,
      seenHashes: [], firstSeenAt: null, lastPollAt: null,
      lastSuccessAt: null, lastWakeAt: 123, consecutiveFailures: 0,
      pollDay: null, pollCountDay: 0, budgetWarnedDay: null,
      patrolTriggers: 0, pollSeq: 9, committedPollSeq: 9, updatedAt: 1,
    }));
    const watcher = createWatcher({
      stateDir: dir,
      fetchQueue: async () => ({ requests: [] }),
      log: () => {},
    });
    const st = await watcher.status();
    assert.equal(st.version, 2);
    assert.equal(st.generation, 4);
    assert.equal(st.ackedGeneration, 4);
    assert.equal(st.notifyState, "disabled");
    assert.equal((await watcher.hookCheck()).wake, false, "no re-wake");
  } finally { rmSync(dir, { recursive: true, force: true }); }
});

test("real loopback upgrade carries Authorization header (Node 22+)", async (t) => {
  if (typeof globalThis.WebSocket !== "function") {
    t.skip("global WebSocket unavailable in this Node");
    return;
  }
  const seen = new Promise((resolve) => {
    const server = createServer((req, res) => res.end("x"));
    server.on("upgrade", (req, socket) => {
      resolve({ headers: req.headers, url: req.url, server, socket });
    });
    server.listen(0, "127.0.0.1", () => {
      const port = server.address().port;
      const client = createNotifyClient({
        url: `ws://127.0.0.1:${port}/v1/operator/notify`,
        token: TOKEN,
        log: () => {},
      });
      client.start();
      setTimeout(() => client.stop(), 500).unref();
    });
  });
  const { headers, url, server, socket } = await seen;
  assert.equal(headers.authorization, `Bearer ${TOKEN}`);
  assert.equal(url.includes(TOKEN), false);
  socket.destroy();
  server.close();
});

test("watch cadence: healthy cutover relaxes to 60s, drop restores 5s", async () => {
  const h = watcherHarness({ shadow: false });
  try {
    let stopAt = h.now() + 130_000;
    let released = false;
    const running = h.watcher.watch({
      shouldStop: () => h.now() >= stopAt,
      // Hold simulated time until the socket is healthy, otherwise
      // the loop races 130s ahead at the 5s cadence before the test
      // can open the socket.
      sleepFn: async (ms) => {
        while (!released) await new Promise((r) => setTimeout(r, 1));
        h.advance(ms);
      },
    });
    await waitFor(() => FakeWebSocket.instances.length >= 1, "socket created");
    h.socket().open();
    h.socket().message('{"type":"pong"}');
    await waitFor(() => h.fetches() >= 1, "reconnect reconcile");
    released = true;
    await running;
    const healthyFetches = h.fetches();
    // Startup/reconnect reconcile + ~60s fallback ticks over 130s,
    // far below the 27 fetches a 5s cadence would make.
    assert.ok(healthyFetches <= 5, `healthy fetches=${healthyFetches}`);
    h.socket().drop(1006);
    stopAt = h.now() + 16_000;
    const before = h.fetches();
    await h.watcher.watch({
      shouldStop: () => h.now() >= stopAt,
      sleepFn: async (ms) => { h.advance(ms); },
    });
    assert.ok(h.fetches() - before >= 3,
      `dropped cadence fetches=${h.fetches() - before}`);
  } finally { h.cleanup(); }
});
