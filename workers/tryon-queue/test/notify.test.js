// Work-available notification hub tests (#444 slice B): TryonNotifyDO
// broadcast/heartbeat/alarm semantics with a fake hibernation ctx
// (real SQLite for the seq counter, same pattern as
// do-kv-store.test.js), plus Worker wiring: operator auth scopes,
// NOTIFY_ENABLED default-off, create/requeue triggers, kill switch.
// Run: node --test   (from workers/tryon-queue/)
//
// NOT verified against real Cloudflare: WebSocketPair, hibernation
// auto-response and the 101 upgrade are faked here; the deployed
// handshake still needs a live check after deployment approval.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { DatabaseSync } from "node:sqlite";
import {
  TryonNotifyDO, notifyFromEnv,
  NOTIFY_SINGLETON_NAME, NOTIFY_MAX_CONNECTIONS,
  NOTIFY_PING, NOTIFY_PONG, NOTIFY_IDLE_MS,
} from "../src/notify.js";
import { createHandler, sweep, applyTimeRules, storeFromEnv, DEFAULTS, emitWorkAvailable } from "../src/index.js";
import { MemoryStore } from "../src/store.js";

const APP = "app-token-for-tests";
const OPERATOR = "operator-token-for-tests";
const READ = "operator-read-token-for-tests";
const CLAIM = "operator-claim-token-for-tests";
const RESULT = "operator-result-token-for-tests";
const BASE = "https://queue.example.invalid";
const DEVICE = "device-0123456789abcdef";
const DEVICE_CREDENTIAL = "device-credential-0123456789abcdef";
const sha = (bytes) => createHash("sha256").update(bytes).digest("hex");

// ------------------------------------------------------------- fakes

class FakeDoStorage {
  constructor() {
    this.db = new DatabaseSync(":memory:");
    this.alarms = [];
    this.sql = {
      exec: (query, ...bindings) => {
        if (query.trim().replace(/;$/, "").includes(";"))
          throw new Error("multi-statement exec not allowed in fake DO");
        const stmt = this.db.prepare(query);
        if (/^\s*SELECT/i.test(query)) {
          const rows = stmt.all(...bindings).map((r) => ({ ...r }));
          return { toArray: () => rows, rowsRead: rows.length, rowsWritten: 0 };
        }
        const info = stmt.run(...bindings);
        return { toArray: () => [], rowsRead: 0, rowsWritten: Number(info.changes) };
      },
    };
  }
  transactionSync(fn) {
    this.db.exec("BEGIN");
    try {
      const out = fn();
      this.db.exec("COMMIT");
      return out;
    } catch (e) {
      this.db.exec("ROLLBACK");
      throw e;
    }
  }
  setAlarm(atMs) { this.alarms.push(atMs); }
}

class FakeSocket {
  constructor() {
    this.sent = [];
    this.closed = null;
    this.attachment = undefined;
    this.failSend = false;
  }
  send(data) {
    if (this.failSend) throw new Error("socket dead");
    this.sent.push(data);
  }
  close(code = 1000, reason = "") { this.closed = { code, reason }; }
  serializeAttachment(value) { this.attachment = value; }
  deserializeAttachment() {
    if (this.attachment === "corrupt") throw new Error("bad attachment");
    return this.attachment;
  }
}

class FakeNotifyCtx {
  constructor() {
    this.storage = new FakeDoStorage();
    this.sockets = [];
    this.autoResponse = null;
  }
  acceptWebSocket(ws) { this.sockets.push(ws); }
  getWebSockets() { return this.sockets.filter((ws) => !ws.closed); }
  setWebSocketAutoResponse(pair) { this.autoResponse = pair; }
}

// Node has neither WebSocketPair nor WebSocketRequestResponsePair.
const createdPairs = [];
globalThis.WebSocketPair = function WebSocketPair() {
  const pair = [new FakeSocket(), new FakeSocket()];
  createdPairs.push(pair);
  return pair;
};
globalThis.WebSocketRequestResponsePair = class {
  constructor(request, response) {
    this.request = request;
    this.response = response;
  }
};

function makeDO(env = { NOTIFY_ENABLED: "1" }) {
  const ctx = new FakeNotifyCtx();
  return { ctx, hub: new TryonNotifyDO(ctx, env) };
}

function upgradeReq(headers = {}) {
  return new Request(`${BASE}/v1/operator/notify`, {
    headers: { upgrade: "websocket", ...headers },
  });
}

async function connect(hub) {
  const before = createdPairs.length;
  const res = await hub.fetch(upgradeReq());
  assert.equal(res.status, 101);
  assert.equal(createdPairs.length, before + 1);
  return createdPairs[createdPairs.length - 1][1]; // server side
}

// ---------------------------------------------------------- DO unit

test("broadcast payload is exactly type/seq/sentAt, seq monotonic", async () => {
  const { hub } = makeDO();
  const server = await connect(hub);
  const first = hub.broadcastWorkAvailable(1_700_000_000_000);
  assert.deepEqual(first, { seq: 1, delivered: 1 });
  const payload = JSON.parse(server.sent[0]);
  assert.deepEqual(Object.keys(payload).sort(), ["sentAt", "seq", "type"]);
  assert.equal(payload.type, "work_available");
  assert.equal(payload.seq, 1);
  assert.equal(payload.sentAt, "2023-11-14T22:13:20.000Z");
  assert.ok(!("task_id" in payload) && !("id" in payload));
  // Zero-watcher broadcasts still consume a seq (gap = missed work).
  server.close();
  assert.deepEqual(hub.broadcastWorkAvailable(), { seq: 2, delivered: 0 });
  const seqs = [3, 4, 5].map(() => hub.broadcastWorkAvailable().seq);
  assert.deepEqual(seqs, [3, 4, 5]);
});

test("broadcast send failure closes the dead socket, others still get it", async () => {
  const { hub } = makeDO();
  const bad = await connect(hub);
  const good = await connect(hub);
  bad.failSend = true;
  const out = hub.broadcastWorkAvailable();
  assert.deepEqual(out, { seq: 1, delivered: 1 });
  assert.equal(good.sent.length, 1);
  assert.ok(bad.closed);
  // Next broadcast no longer counts the dead socket.
  assert.deepEqual(hub.broadcastWorkAvailable(), { seq: 2, delivered: 1 });
});

test("accept: disabled 404, missing upgrade 426, connection cap 429", async () => {
  const off = makeDO({});
  assert.equal((await off.hub.fetch(upgradeReq())).status, 404);
  const { ctx, hub } = makeDO();
  const noUpgrade = await hub.fetch(new Request(`${BASE}/v1/operator/notify`));
  assert.equal(noUpgrade.status, 426);
  for (let i = 0; i < NOTIFY_MAX_CONNECTIONS; i++) await connect(hub);
  assert.equal((await hub.fetch(upgradeReq())).status, 429);
  assert.equal(ctx.getWebSockets().length, NOTIFY_MAX_CONNECTIONS);
  // Attachment + alarm were set on accept.
  assert.equal(typeof ctx.sockets[0].attachment.lastSeen, "number");
  assert.ok(ctx.storage.alarms.length >= 1);
});

test("hibernation auto-response is the exact ping/pong pair", () => {
  const { ctx } = makeDO();
  assert.equal(ctx.autoResponse.request, NOTIFY_PING);
  assert.equal(ctx.autoResponse.response, NOTIFY_PONG);
});

test("webSocketMessage answers ping shapes, ignores the rest, refreshes lastSeen", async () => {
  const { hub } = makeDO();
  const server = await connect(hub);
  server.attachment = { lastSeen: 1 };
  hub.webSocketMessage(server, '{ "type": "ping" }'); // non-verbatim spacing
  assert.deepEqual(server.sent, [NOTIFY_PONG]);
  assert.ok(server.attachment.lastSeen > 1);
  hub.webSocketMessage(server, '{"type":"heartbeat"}');
  hub.webSocketMessage(server, "not json");
  hub.webSocketMessage(server, '{"type":"work_available","seq":9}');
  assert.deepEqual(server.sent, [NOTIFY_PONG]); // watchers never publish
});

test("alarm reaps missing/corrupt/idle attachments, keeps fresh, reschedules", async () => {
  const { ctx, hub } = makeDO();
  const fresh = await connect(hub);
  const idle = await connect(hub);
  const missing = await connect(hub);
  const corrupt = await connect(hub);
  const nowMs = Date.now();
  fresh.attachment = { lastSeen: nowMs };
  idle.attachment = { lastSeen: nowMs - NOTIFY_IDLE_MS - 1 };
  missing.attachment = undefined;
  corrupt.attachment = "corrupt";
  const alarmsBefore = ctx.storage.alarms.length;
  await hub.alarm(nowMs);
  assert.equal(fresh.closed, null);
  assert.ok(idle.closed && missing.closed && corrupt.closed);
  assert.equal(ctx.storage.alarms.length, alarmsBefore + 1);
  // Nothing left: no reschedule.
  fresh.close();
  await hub.alarm(nowMs);
  assert.equal(ctx.storage.alarms.length, alarmsBefore + 1);
});

test("internal broadcast path is pinned to work_available, else 400/404", async () => {
  const { hub } = makeDO();
  const post = (body) => hub.fetch(new Request("https://notify.internal/internal/broadcast", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: typeof body === "string" ? body : JSON.stringify(body),
  }));
  assert.equal((await post({ type: "work_available" })).status, 200);
  assert.equal((await post({ type: "work_available", task_id: "tryon-1" })).status, 400);
  assert.equal((await post({ type: "result_ready" })).status, 400);
  assert.equal((await post("not json")).status, 400);
  assert.equal((await hub.fetch(new Request("https://notify.internal/internal/broadcast"))).status, 404);
  assert.equal((await hub.fetch(new Request(`${BASE}/v1/operator/queue`))).status, 404);
});

test("notifyFromEnv: off or unbound is null; bound strips auth, pins singleton", async () => {
  assert.equal(notifyFromEnv({}), null);
  assert.equal(notifyFromEnv({ NOTIFY_ENABLED: "1" }), null);
  assert.equal(notifyFromEnv({ NOTIFY_DO: {} }), null);
  const seen = { names: [], requests: [] };
  const binding = {
    idFromName(name) { seen.names.push(name); return { name }; },
    get() {
      return {
        fetch: async (request) => {
          seen.requests.push(request);
          return new Response(JSON.stringify({ seq: 7, delivered: 1 }), { status: 200 });
        },
      };
    },
  };
  const notify = notifyFromEnv({ NOTIFY_ENABLED: "1", NOTIFY_DO: binding });
  assert.deepEqual(seen.names, [NOTIFY_SINGLETON_NAME]);
  await notify.upgrade(new Request(
    `${BASE}/v1/operator/notify?token=${OPERATOR}`, {
      headers: { upgrade: "websocket", authorization: `Bearer ${OPERATOR}` },
    }));
  assert.equal(seen.requests[0].headers.get("authorization"), null);
  assert.equal(new URL(seen.requests[0].url).search, "",
    "query string (and any smuggled token) never reaches the DO");
  assert.equal(seen.requests[0].headers.get("upgrade"), "websocket");
  assert.deepEqual(await notify.broadcast(), { seq: 7, delivered: 1 });
  assert.equal(new URL(seen.requests[1].url).pathname, "/internal/broadcast");
  assert.deepEqual(await seen.requests[1].json(), { type: "work_available" });
  // Non-ok broadcast surfaces as an error for emitWorkAvailable to log.
  const failing = notifyFromEnv({
    NOTIFY_ENABLED: "1",
    NOTIFY_DO: {
      idFromName: (name) => ({ name }),
      get: () => ({ fetch: async () => new Response("no", { status: 500 }) }),
    },
  });
  await assert.rejects(() => failing.broadcast());
});

test("NOTIFY_DO never acts as the storage switch", () => {
  assert.equal(storeFromEnv({ NOTIFY_DO: {}, NOTIFY_ENABLED: "1" }), null);
});

// ------------------------------------------------------- Worker wiring

function setup({ env = {}, notify, config = {} } = {}) {
  const store = new MemoryStore();
  store.devices.set(sha(new TextEncoder().encode(DEVICE)), {
    credentialHash: sha(new TextEncoder().encode(DEVICE_CREDENTIAL)),
    createdAt: 0,
  });
  let nowMs = 1_700_000_000_000;
  const handler = createHandler({
    store,
    env: {
      APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR,
      OPERATOR_READ_TOKEN: READ, OPERATOR_CLAIM_TOKEN: CLAIM,
      OPERATOR_RESULT_TOKEN: RESULT, ...env,
    },
    now: () => nowMs,
    log: () => {},
    config,
    notify,
  });
  return { store, handler, advance: (ms) => { nowMs += ms; }, now: () => nowMs };
}

function req(path, { method = "GET", token, body, headers = {} } = {}) {
  const init = { method, headers: { ...headers } };
  if (token) init.headers.authorization = `Bearer ${token}`;
  if (token === APP) {
    init.headers["x-device-id"] ??= DEVICE;
    init.headers["x-device-credential"] ??= DEVICE_CREDENTIAL;
  }
  if (body !== undefined) init.body = body;
  return new Request(BASE + path, init);
}

function pngBytes() {
  return new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1, 2, 3]);
}
function jpegBytes() {
  return new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);
}

async function createOk(handler, id, expectedStatus = 201) {
  const person = pngBytes();
  const item = jpegBytes();
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id, outfitId: "outfit-1", schemaVersion: 2,
    deviceId: DEVICE, consentVersion: 1,
    photos: [
      { field: "photo0", role: "person", sha256: sha(person) },
      { field: "photo1", role: "item", sha256: sha(item) },
    ],
  }));
  form.set("photo0", new Blob([person], { type: "image/png" }), "photo0.png");
  form.set("photo1", new Blob([item], { type: "image/jpeg" }), "photo1.jpg");
  const res = await handler(req("/v1/requests", { method: "POST", token: APP, body: form }));
  assert.equal(res.status, expectedStatus, await res.clone().text());
  return res.json();
}

function fakeNotifier() {
  return {
    broadcasts: 0,
    upgrades: [],
    async broadcast() { this.broadcasts++; },
    async upgrade(request) {
      this.upgrades.push(request);
      return new Response(JSON.stringify({ upgraded: true }), { status: 200 });
    },
  };
}

const notifyReq = (handler, token) => handler(req("/v1/operator/notify", {
  token, headers: { upgrade: "websocket" },
}));
const claimNext = (handler) =>
  handler(req("/v1/operator/claim-next", { method: "POST", token: OPERATOR }));
const listQueue = (handler) => handler(req("/v1/operator/queue", { token: OPERATOR }));

test("notify endpoint auth: claim/master only, read/result/app refused", async () => {
  const notify = fakeNotifier();
  const { handler } = setup({ notify });
  assert.equal((await notifyReq(handler, undefined)).status, 401);
  assert.equal((await notifyReq(handler, "wrong-token")).status, 401);
  assert.equal((await notifyReq(handler, APP)).status, 403);
  assert.equal((await notifyReq(handler, READ)).status, 403);
  assert.equal((await notifyReq(handler, RESULT)).status, 403);
  assert.equal(notify.upgrades.length, 0);
  assert.equal((await notifyReq(handler, CLAIM)).status, 200);
  assert.equal((await notifyReq(handler, OPERATOR)).status, 200);
  assert.equal(notify.upgrades.length, 2);
});

test("NOTIFY_ENABLED off: endpoint 404 and create broadcasts nothing", async () => {
  // Binding present but switch off: notifyFromEnv must stay null.
  const { ctx, hub } = makeDO({});
  const binding = {
    idFromName: (name) => ({ name }),
    get: () => ({ fetch: (request) => hub.fetch(request) }),
  };
  const { handler } = setup({ env: { NOTIFY_DO: binding } });
  assert.equal((await notifyReq(handler, OPERATOR)).status, 404);
  await createOk(handler, "tryon-00000001");
  assert.equal(ctx.sockets.length, 0);
  const rows = ctx.storage.sql.exec("SELECT seq FROM notify_meta WHERE id = 1").toArray();
  assert.equal(rows[0].seq, 0);
});

test("enabled but NOTIFY_DO unbound: endpoint 503, create still 201", async () => {
  const { handler } = setup({ env: { NOTIFY_ENABLED: "1" } });
  const res = await notifyReq(handler, OPERATOR);
  assert.equal(res.status, 503);
  assert.equal((await res.json()).error.code, "notify_unavailable");
  await createOk(handler, "tryon-00000001");
});

test("create broadcasts once; idempotent retry and broadcast failure keep 201", async () => {
  const notify = fakeNotifier();
  const { handler } = setup({ notify });
  await createOk(handler, "tryon-00000001");
  assert.equal(notify.broadcasts, 1);
  await createOk(handler, "tryon-00000001", 200); // same id + content retry
  assert.equal(notify.broadcasts, 1);
  const failing = {
    broadcasts: 0,
    async broadcast() { this.broadcasts++; throw new Error("DO down"); },
    async upgrade() { return new Response(null, { status: 200 }); },
  };
  const second = setup({ notify: failing });
  await createOk(second.handler, "tryon-00000002");
  assert.equal(failing.broadcasts, 1);
});

test("lease requeue broadcasts exactly once via list and via claim-next", async () => {
  const notify = fakeNotifier();
  const { handler, advance } = setup({ notify });
  await createOk(handler, "tryon-00000001");
  assert.equal((await claimNext(handler)).status, 200);
  notify.broadcasts = 0;
  advance(DEFAULTS.leaseMs + 1);
  assert.equal((await listQueue(handler)).status, 200);
  assert.equal(notify.broadcasts, 1);
  await listQueue(handler); // already queued: no repeat
  assert.equal(notify.broadcasts, 1);
  // Claim again, expire again, claim-next sweeps + reclaims.
  assert.equal((await claimNext(handler)).status, 200);
  advance(DEFAULTS.leaseMs + 1);
  const reclaimed = await claimNext(handler);
  assert.equal(reclaimed.status, 200);
  assert.equal((await reclaimed.json()).id, "tryon-00000001");
  assert.equal(notify.broadcasts, 2);
});

test("lazy recovery on App status poll broadcasts once", async () => {
  const notify = fakeNotifier();
  const { handler, advance } = setup({ notify });
  await createOk(handler, "tryon-00000001");
  assert.equal((await claimNext(handler)).status, 200);
  notify.broadcasts = 0;
  advance(DEFAULTS.leaseMs + 1);
  const res = await handler(req("/v1/requests/tryon-00000001", { token: APP }));
  assert.equal(res.status, 200);
  assert.equal((await res.json()).status, "queued");
  assert.equal(notify.broadcasts, 1);
});

test("scheduled sweep path broadcasts; kill switch requeues silently", async () => {
  const notify = fakeNotifier();
  const { store, handler, advance, now } = setup({ notify });
  await createOk(handler, "tryon-00000001");
  assert.equal((await claimNext(handler)).status, 200);
  notify.broadcasts = 0;
  advance(DEFAULTS.leaseMs + 1);
  const summary = await sweep(store, now(), { ...DEFAULTS }, () => {}, notify);
  assert.equal(summary.requeued, 1);
  assert.equal(notify.broadcasts, 1);
  // Claim again and expire under the kill switch: state recovers,
  // no wake-up is sent while the queue is paused.
  assert.equal((await claimNext(handler)).status, 200);
  advance(DEFAULTS.leaseMs + 1);
  const paused = await sweep(
    store, now(), { ...DEFAULTS, killSwitch: true }, () => {}, notify);
  assert.equal(paused.requeued, 1);
  assert.equal(notify.broadcasts, 1);
});

test("attempts-exhausted fail does not broadcast", async () => {
  const notify = fakeNotifier();
  const { handler, advance } = setup({ notify, config: { maxAttempts: 1 } });
  await createOk(handler, "tryon-00000001");
  assert.equal((await claimNext(handler)).status, 200);
  notify.broadcasts = 0;
  advance(DEFAULTS.leaseMs + 1);
  const res = await listQueue(handler);
  assert.equal(res.status, 200);
  assert.deepEqual((await res.json()).requests, []);
  assert.equal(notify.broadcasts, 0);
});

test("end to end through the real DO: watcher gets create + requeue events", async () => {
  const { hub } = makeDO();
  const binding = {
    idFromName: (name) => ({ name }),
    get: () => ({ fetch: (request) => hub.fetch(request) }),
  };
  const { handler, advance } = setup({
    env: { NOTIFY_ENABLED: "1", NOTIFY_DO: binding },
  });
  const res = await notifyReq(handler, CLAIM);
  assert.equal(res.status, 101);
  const server = createdPairs[createdPairs.length - 1][1];
  await createOk(handler, "tryon-00000001");
  assert.equal(server.sent.length, 1);
  const created = JSON.parse(server.sent[0]);
  assert.deepEqual(Object.keys(created).sort(), ["sentAt", "seq", "type"]);
  assert.equal(created.seq, 1);
  assert.equal((await claimNext(handler)).status, 200);
  advance(DEFAULTS.leaseMs + 1);
  await listQueue(handler);
  assert.equal(server.sent.length, 2);
  assert.equal(JSON.parse(server.sent[1]).seq, 2);
});

test("requeue race loser broadcasts nothing; claim-by-id lazy recovery does", async () => {
  const notify = fakeNotifier();
  const nowMs = 1_700_000_000_000;
  const claimed = {
    id: "tryon-00000001", status: "claimed", createdAt: nowMs - 60_000,
    updatedAt: nowMs - 60_000, claimedAt: nowMs - 60_000,
    leaseExpiresAt: nowMs - 1, claimId: "claim-1", attempts: 1,
    inputs: [], result: null, meta: {}, markerRefs: [], pendingDeleteKeys: [],
  };
  // Transition loses the race (another path already moved the
  // record): applyTimeRules must not broadcast for work it did not
  // actually re-queue.
  const losingStore = {
    transition: async () => null,
    get: async () => ({ ...claimed, status: "queued", claimId: null }),
  };
  const after = await applyTimeRules(
    losingStore, claimed, nowMs, { ...DEFAULTS }, () => {}, notify);
  assert.equal(after.status, "queued");
  assert.equal(notify.broadcasts, 0);
  // Direct claim(id) also lazy-recovers an expired lease first and
  // broadcasts exactly once for that recovery.
  const second = setup({ notify });
  await createOk(second.handler, "tryon-00000001");
  assert.equal((await claimNext(second.handler)).status, 200);
  notify.broadcasts = 0;
  second.advance(DEFAULTS.leaseMs + 1);
  const reclaimed = await second.handler(req(
    "/v1/operator/requests/tryon-00000001/claim",
    { method: "POST", token: OPERATOR }));
  assert.equal(reclaimed.status, 200);
  assert.equal(notify.broadcasts, 1);
});

test("consent revocation racing create broadcasts nothing", async () => {
  const notify = fakeNotifier();
  const { store, handler, now } = setup({
    notify, config: { requireServerConsent: true },
  });
  const grant = await handler(req("/v1/consent", {
    method: "POST", token: APP,
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ deviceId: DEVICE, scopes: ["queue"], version: 1 }),
  }));
  assert.equal(grant.status, 200, await grant.clone().text());
  const deviceIdHash = [...store.consents.values()][0].deviceIdHash;
  const credentialHash = sha(new TextEncoder().encode(DEVICE_CREDENTIAL));
  const origCreate = store.create.bind(store);
  store.create = async (record) => {
    await store.revokeConsent({
      deviceIdHash, scope: "queue", nowMs: now() + 1, credentialHash,
    });
    return origCreate(record);
  };
  const person = pngBytes();
  const item = jpegBytes();
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id: "tryon-00000001", outfitId: "outfit-1", schemaVersion: 2,
    deviceId: DEVICE, consentVersion: 1,
    photos: [
      { field: "photo0", role: "person", sha256: sha(person) },
      { field: "photo1", role: "item", sha256: sha(item) },
    ],
  }));
  form.set("photo0", new Blob([person], { type: "image/png" }), "photo0.png");
  form.set("photo1", new Blob([item], { type: "image/jpeg" }), "photo1.jpg");
  const res = await handler(req("/v1/requests", { method: "POST", token: APP, body: form }));
  assert.equal(res.status, 403);
  assert.equal(notify.broadcasts, 0);
  assert.equal(store.records.size, 0);
});

test("result, fail and cancel transitions do not broadcast", async () => {
  const notify = fakeNotifier();
  const { handler } = setup({ notify });
  await createOk(handler, "tryon-00000001");
  const claimed = await (await claimNext(handler)).json();
  notify.broadcasts = 0;
  const form = new FormData();
  form.set("result", new Blob([pngBytes()], { type: "image/png" }), "result.png");
  form.set("claimId", claimed.claimId);
  const uploaded = await handler(req(
    "/v1/operator/requests/tryon-00000001/result",
    { method: "POST", token: OPERATOR, body: form }));
  assert.equal(uploaded.status, 200, await uploaded.clone().text());
  assert.equal(notify.broadcasts, 0);
  await createOk(handler, "tryon-00000002");
  const claimed2 = await (await claimNext(handler)).json();
  notify.broadcasts = 0;
  const failed = await handler(req(
    "/v1/operator/requests/tryon-00000002/fail", {
      method: "POST", token: OPERATOR,
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ reason: "生成失败", claimId: claimed2.claimId }),
    }));
  assert.equal(failed.status, 200, await failed.clone().text());
  assert.equal(notify.broadcasts, 0);
  await createOk(handler, "tryon-00000003");
  notify.broadcasts = 0;
  const cancelled = await handler(req(
    "/v1/requests/tryon-00000003/cancel", { method: "POST", token: APP }));
  assert.equal(cancelled.status, 200, await cancelled.clone().text());
  assert.equal(notify.broadcasts, 0);
});


// ------------------------------------------------- #497 regression

test("upgrade forwards from the original request, preserving WS headers", async () => {
  const seen = [];
  const notify = notifyFromEnv({
    NOTIFY_ENABLED: "1",
    NOTIFY_DO: {
      idFromName: (name) => ({ name }),
      get: () => ({ fetch: async (req) => { seen.push(req); return new Response(null, { status: 200 }); } }),
    },
  });
  await notify.upgrade(new Request(`${BASE}/v1/operator/notify?token=smuggled#frag`, {
    headers: {
      upgrade: "websocket",
      connection: "Upgrade",
      "sec-websocket-key": "dGhlIHNhbXBsZSBub25jZQ==",
      "sec-websocket-version": "13",
      authorization: `Bearer ${OPERATOR}`,
    },
  }));
  const fwd = seen[0];
  assert.equal(fwd.method, "GET");
  assert.equal(fwd.headers.get("upgrade"), "websocket");
  assert.equal(fwd.headers.get("sec-websocket-key"), "dGhlIHNhbXBsZSBub25jZQ==");
  assert.equal(fwd.headers.get("sec-websocket-version"), "13");
  assert.equal(fwd.headers.get("authorization"), null, "credential never reaches the DO");
  assert.equal(new URL(fwd.url).search, "");
  assert.equal(new URL(fwd.url).hash, "");
});

test("emitWorkAvailable with ctx hands broadcast to waitUntil, returns at once", async () => {
  let release;
  const hanging = { broadcast: () => new Promise((r) => { release = r; }) };
  const waited = [];
  const ctx = { waitUntil: (p) => waited.push(p) };
  const started = Date.now();
  await emitWorkAvailable(hanging, {}, started, ctx);
  assert.ok(Date.now() - started < 200, "must not await the broadcast");
  assert.equal(waited.length, 1);
  release();
  await waited[0];
});

test("emitWorkAvailable without ctx caps the wait on a hung broadcast", async () => {
  const hanging = { broadcast: () => new Promise(() => {}) };
  const started = Date.now();
  await emitWorkAvailable(hanging, {}, started);
  const elapsed = Date.now() - started;
  assert.ok(elapsed >= 900 && elapsed < 2500, `capped wait, got ${elapsed}ms`);
});
