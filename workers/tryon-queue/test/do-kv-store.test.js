// DO+KV adapter tests (#261 / #263, no-card path decided 2026-12-20).
//
// The fake Durable Object storage is backed by a real SQLite engine
// (node:sqlite), so the exact SQL strings the DO runs - INSERT OR
// IGNORE ... RETURNING, the conditional claim UPDATE with its guard,
// the pending_deletes upsert, sweep ordering - are executed, not
// pattern-matched. The fake KV is an in-memory map that records put
// options and can simulate a delete that is not yet visible.
//
// NOT verified against real Cloudflare: no account, no deployment, no
// payment method. These tests pin adapter behaviour and binding usage
// (QUEUE_DO / PHOTOS); the real DO/KV semantics (eventual consistency
// propagation, quota errors, migration) still need a deployed demo run.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { DatabaseSync } from "node:sqlite";
import {
  DoKvStore, TryonQueueDO,
  KV_MAX_VALUE_BYTES, KV_INPUT_TTL_SECONDS, KV_RESULT_TTL_SECONDS,
} from "../src/store.js";
import { createHandler, storeFromEnv, sweep, DEFAULTS } from "../src/index.js";

// ------------------------------------------------------------ fake DO
// ctx.storage.sql.exec(sql, ...bindings) -> cursor with toArray().
// ctx.storage.transactionSync(fn) -> BEGIN/COMMIT/ROLLBACK.
class FakeDoStorage {
  constructor() {
    this.db = new DatabaseSync(":memory:");
    this.sql = {
      exec: (query, ...bindings) => {
        // Pin single-statement exec: the DO constructor must not rely
        // on multi-statement scripts (codex review of PR #276, P1).
        if (query.trim().replace(/;$/, "").includes(";"))
          throw new Error("multi-statement exec not allowed in fake DO");
        const stmt = this.db.prepare(query);
        if (/^\s*(SELECT|INSERT|UPDATE|DELETE)[\s\S]*\bRETURNING\b/i.test(query) ||
            /^\s*SELECT/i.test(query)) {
          const rows = stmt.all(...bindings).map((r) => ({ ...r }));
          return { toArray: () => rows, rowsRead: rows.length, rowsWritten: 0 };
        }
        const info = stmt.run(...bindings);
        return {
          toArray: () => [], rowsRead: 0,
          rowsWritten: Number(info.changes),
        };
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
}

class FakeDoNamespace {
  constructor() {
    this.instances = new Map();
    this.names = [];
  }
  idFromName(name) {
    this.names.push(name);
    return { name };
  }
  get(id) {
    if (!this.instances.has(id.name)) {
      const ctx = { storage: new FakeDoStorage() };
      this.instances.set(id.name, new TryonQueueDO(ctx, {}));
    }
    const instance = this.instances.get(id.name);
    return {
      fetch: (url, init) => instance.fetch(new Request(url, init)),
    };
  }
}

// ------------------------------------------------------------ fake KV
class FakeKv {
  constructor() {
    this.objects = new Map(); // key -> { bytes, metadata, options }
    this.puts = [];
    this.deletes = [];
    this.staleListAfterDelete = 0; // list() calls that still show a deleted key
    this.ghostKeys = new Set();
  }
  async put(key, value, options = {}) {
    this.puts.push({ key, value, options });
    const bytes = value instanceof ArrayBuffer
      ? new Uint8Array(value)
      : new Uint8Array(value);
    this.objects.set(key, {
      bytes: new Uint8Array(bytes), metadata: options.metadata ?? null,
    });
  }
  async getWithMetadata(key, options = {}) {
    assert.equal(options.type, "arrayBuffer");
    const obj = this.objects.get(key);
    if (!obj) return { value: null, metadata: null };
    return {
      value: obj.bytes.buffer.slice(
        obj.bytes.byteOffset, obj.bytes.byteOffset + obj.bytes.byteLength),
      metadata: obj.metadata,
    };
  }
  async delete(key) {
    this.deletes.push(key);
    this.objects.delete(key);
    if (this.staleListAfterDelete > 0) this.ghostKeys.add(key);
  }
  async list({ prefix = "", limit = 1000 } = {}) {
    const names = [...this.objects.keys(), ...this.ghostKeys]
      .filter((k) => k.startsWith(prefix))
      .sort()
      .slice(0, limit);
    if (this.staleListAfterDelete > 0) {
      this.staleListAfterDelete--;
      if (this.staleListAfterDelete === 0) this.ghostKeys.clear();
    }
    return { keys: names.map((name) => ({ name })), list_complete: true };
  }
}

function record(id = "tryon-00000001", overrides = {}) {
  return {
    id, status: "queued", createdAt: 1000, updatedAt: 1000,
    claimedAt: null, leaseExpiresAt: null, claimId: null,
    resultReadyAt: null,
    meta: {
      outfitId: null, note: null,
      photos: [{ role: "person", sha256: "a".repeat(64) }],
    },
    inputs: [], result: null, failReason: null,
    contentHash: "b".repeat(64), pendingDeleteKeys: [],
    ...overrides,
  };
}

function setup() {
  const ns = new FakeDoNamespace();
  const kv = new FakeKv();
  return { ns, kv, store: new DoKvStore(ns, kv) };
}

// ---------------------------------------------------------- DO records

test("DO create is atomic: second create returns existing unchanged", async () => {
  const { store } = setup();
  const first = await store.create(record());
  assert.equal(first.created, true);
  assert.equal(first.record.status, "queued");
  const second = await store.create(record("tryon-00000001", {
    status: "claimed", contentHash: "c".repeat(64),
  }));
  assert.equal(second.created, false);
  assert.equal(second.record.status, "queued", "never overwritten");
  assert.equal(second.record.contentHash, "b".repeat(64));
  assert.equal((await store.get("tryon-00000001")).status, "queued");
  assert.equal(await store.get("tryon-00000099"), null);
});

test("DO concurrent claims: exactly one claim wins", async () => {
  const { store } = setup();
  await store.create(record());
  const claim = (claimId) => store.claim("tryon-00000001", claimId, 2000, 3000);
  const [a, b] = await Promise.all([claim("claim-a"), claim("claim-b")]);
  const winners = [a, b].filter(Boolean);
  assert.equal(winners.length, 1, "single DO instance serializes claims");
  assert.equal((await store.get("tryon-00000001")).claimId,
    winners[0].claimId);
});

test("DO transition guard: stale claimId or expired lease cannot advance", async () => {
  const { store } = setup();
  await store.create(record());
  await store.claim("tryon-00000001", "claim-new", 2000, 3000);
  const patch = { status: "result_ready", updatedAt: 3000 };
  assert.equal(await store.transition("tryon-00000001", ["claimed"], patch,
    { claimId: "claim-old", leaseValidAt: 3000 }), null);
  assert.equal(await store.transition("tryon-00000001", ["claimed"], patch,
    { claimId: "claim-new", leaseValidAt: 5000 }), null,
    "lease expired at leaseValidAt");
  assert.equal(await store.transition("tryon-00000001", ["claimed"], patch,
    { claimId: null, leaseValidAt: 3000 }), null);
  const won = await store.transition("tryon-00000001", ["claimed"], patch,
    { claimId: "claim-new", leaseValidAt: 4999 });
  assert.equal(won.status, "result_ready");
  // Terminal-ish states do not move from the wrong fromStates either.
  assert.equal(await store.transition("tryon-00000001", ["queued"], {
    status: "claimed", updatedAt: 4000,
  }), null);
});

test("DO listQueued oldest first; sweep candidates ordered and capped", async () => {
  const { store } = setup();
  await store.create(record("tryon-00000002", { createdAt: 2000, updatedAt: 2000 }));
  await store.create(record("tryon-00000001", { createdAt: 1000, updatedAt: 1000 }));
  await store.create(record("tryon-00000003", {
    createdAt: 500, updatedAt: 500,
  }));
  await store.claim("tryon-00000003", "claim-3", 600, 300);
  assert.deepEqual((await store.listQueued(50)).map((r) => r.id),
    ["tryon-00000001", "tryon-00000002"]);
  assert.deepEqual((await store.listQueued(1)).map((r) => r.id),
    ["tryon-00000001"]);

  for (let i = 0; i < 205; i++) {
    const id = `tryon-${(0x100 + i).toString(16).padStart(8, "0")}`;
    await store.create(record(id, {
      createdAt: 10000, updatedAt: 10000 + i,
    }));
    await store.transition(id, ["queued"], {
      pendingDeleteKeys: [`orphan-${i}`], updatedAt: 10000 + i,
    });
  }
  const candidates = await store.listSweepCandidates(
    20000, { queuedTtlMs: 100, resultTtlMs: 100 });
  assert.equal(candidates.length, 200, "cap holds in the DO too");
  assert.equal(candidates[0].id, "tryon-00000003",
    "oldest updatedAt first (expired lease)");
});

test("DO pending deletes: upsert rotates, list ordered, remove drops", async () => {
  const { store } = setup();
  await store.addPendingDeletes(["k-old"], 1000);
  await store.addPendingDeletes(["k-new"], 2000);
  assert.deepEqual((await store.listPendingDeletes()).map((e) => e.key),
    ["k-old", "k-new"]);
  await store.addPendingDeletes(["k-old"], 3000);
  const listed = await store.listPendingDeletes();
  assert.deepEqual(listed.map((e) => e.key), ["k-new", "k-old"],
    "failed retry rotates behind newer keys");
  assert.equal(listed[1].attempts, 2);
  await store.removePendingDeletes(["k-new", "k-old"]);
  assert.equal((await store.listPendingDeletes()).length, 0);
  await store.addPendingDeletes([], 4000); // no-op, no DO round trip needed
  await store.removePendingDeletes([]);
});

test("DO rejects unknown ops and malformed args without touching records", async () => {
  const { ns, store } = setup();
  await store.create(record());
  const stub = ns.get(ns.idFromName("wenwen-tryon-queue"));
  const bad = await stub.fetch("https://do.internal/op", {
    method: "POST", body: JSON.stringify({ op: "dropEverything", args: {} }),
  });
  assert.equal(bad.status, 400);
  const malformed = await stub.fetch("https://do.internal/op", {
    method: "POST", body: "not json",
  });
  assert.equal(malformed.status, 400);
  await assert.rejects(
    () => store.transition("tryon-00000001", [], { status: "claimed" }),
    /400/);
  assert.equal((await store.get("tryon-00000001")).status, "queued");
});

test("DoKvStore uses one singleton DO instance for the whole queue", async () => {
  const { ns, store } = setup();
  await store.create(record());
  await store.get("tryon-00000001");
  await store.listQueued();
  assert.deepEqual(ns.names, ["wenwen-tryon-queue"],
    "idFromName called once, stub cached");
  assert.equal(ns.instances.size, 1);
});

// ------------------------------------------------------------- KV photos

test("KV round-trips objects with content type and TTL backstop", async () => {
  const { kv, store } = setup();
  const inputKey = `requests/tryon-00000001/inputs/0-${"a".repeat(64)}`;
  const resultKey = `requests/tryon-00000001/result-${"b".repeat(64)}`;
  await store.putObject(inputKey, new Uint8Array([1, 2, 3]), "image/png");
  await store.putObject(resultKey, new Uint8Array([4, 5]), "image/webp");

  assert.equal(kv.puts[0].options.expirationTtl, KV_INPUT_TTL_SECONDS);
  assert.equal(kv.puts[0].options.metadata.contentType, "image/png");
  assert.ok(kv.puts[0].value instanceof ArrayBuffer,
    "KV receives an ArrayBuffer, not a view");
  assert.equal(kv.puts[1].options.expirationTtl, KV_RESULT_TTL_SECONDS);

  const got = await store.getObject(inputKey);
  assert.deepEqual([...got.bytes], [1, 2, 3]);
  assert.equal(got.contentType, "image/png");
  assert.equal(await store.hasObject(resultKey), true);
  assert.equal(await store.getObject("requests/tryon-00000001/result-nope"),
    null);
});

test("KV putObject stores exactly the view bytes, not its backing buffer", async () => {
  const { store } = setup();
  const backing = new Uint8Array([9, 9, 1, 2, 3, 9]);
  await store.putObject("k", backing.subarray(2, 5), "image/png");
  assert.deepEqual([...(await store.getObject("k")).bytes], [1, 2, 3]);
});

test("KV putObject refuses values over the 25 MiB KV limit", async () => {
  const { kv, store } = setup();
  await assert.rejects(
    () => store.putObject("k", new Uint8Array(KV_MAX_VALUE_BYTES + 1),
      "image/png"),
    /25 MiB/);
  assert.equal(kv.puts.length, 0, "rejected before touching KV");
});

test("KV hasObject matches exactly, not by prefix neighbour", async () => {
  const { store } = setup();
  await store.putObject("requests/x/result-abc-extra",
    new Uint8Array([1]), "image/png");
  assert.equal(await store.hasObject("requests/x/result-abc"), false);
  assert.equal(await store.hasObject("requests/x/result-abc-extra"), true);
});

test("KV deleteObject verifies visibility; stale delete throws for sweep retry", async () => {
  const { kv, store } = setup();
  const key = "requests/tryon-00000001/result-abc";
  await store.putObject(key, new Uint8Array([1]), "image/png");
  kv.staleListAfterDelete = 1; // delete issued, still listed once
  await assert.rejects(() => store.deleteObject(key), /not yet visible/);
  assert.equal(await store.hasObject(key), false,
    "object itself is gone; only the listing lagged");
  // A clean delete resolves and the object is unreachable.
  await store.putObject(key, new Uint8Array([1]), "image/png");
  await store.deleteObject(key);
  assert.equal(await store.getObject(key), null);
});

test("sweep retries a KV delete that was not yet visible", async () => {
  const { kv, store } = setup();
  const key = "requests/tryon-00000001/inputs/0-abc";
  await store.putObject(key, new Uint8Array([1]), "image/png");
  kv.staleListAfterDelete = 1;
  await assert.rejects(() => store.deleteObject(key));
  await store.addPendingDeletes([key], 1000);
  const summary = await sweep(store, 2000, DEFAULTS, () => {});
  assert.equal(summary.pendingDeleted, 1);
  assert.equal(summary.pendingRemaining, 0);
  assert.equal((await store.listPendingDeletes()).length, 0);
});

// ------------------------------------------------------- binding wiring

test("DoKvStore refuses missing bindings (fail closed, no memory fallback)", () => {
  const { ns, kv } = setup();
  assert.throws(() => new DoKvStore(null, kv));
  assert.throws(() => new DoKvStore(ns, null));
  assert.throws(() => new DoKvStore({}, kv));
  assert.throws(() => new DoKvStore(ns, {}));
});

test("storeFromEnv prefers DO+KV, keeps D1+R2, rejects half pairs", () => {
  const { ns, kv } = setup();
  const db = { prepare: () => {} };
  const bucket = { put: async () => {} };
  assert.ok(storeFromEnv({ QUEUE_DO: ns, PHOTOS: kv }) instanceof DoKvStore);
  assert.ok(storeFromEnv({
    QUEUE_DO: ns, PHOTOS: kv, DB: db, BUCKET: bucket,
  }) instanceof DoKvStore, "both pairs configured: DO+KV wins");
  assert.equal(storeFromEnv({ DB: db, BUCKET: bucket })?.constructor.name,
    "D1R2Store");
  assert.equal(storeFromEnv({ QUEUE_DO: ns }), null, "half pair fails closed");
  assert.equal(storeFromEnv({ PHOTOS: kv, DB: db }), null,
    "no mixing halves of two adapters");
  assert.equal(storeFromEnv({}), null);
  assert.equal(storeFromEnv(undefined), null);
});

// ------------------------------------------------- full chain on DO+KV

test("full chain on DO+KV: upload, claim, result, ack, objects deleted", async () => {
  const { kv, store } = setup();
  let nowMs = 1_700_000_000_000;
  const handler = createHandler({
    store,
    env: { APP_TOKEN: "app-token", OPERATOR_TOKEN: "operator-token" },
    now: () => nowMs,
    log: () => {},
  });
  const sha = (b) => createHash("sha256").update(b).digest("hex");
  const png = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1]);
  const jpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 2]);
  const webp = new Uint8Array([
    ...new TextEncoder().encode("RIFF"), 0, 0, 0, 0,
    ...new TextEncoder().encode("WEBP"), 3,
  ]);
  const DEVICE = "device-0123456789abcdef";
  const CREDENTIAL = "device-credential-0123456789abcdef";
  const req = (path, { method = "GET", token, body, headers = {} } = {}) =>
    new Request(`https://queue.example.invalid${path}`, {
      method,
      headers: {
        authorization: `Bearer ${token}`,
        ...(token === "app-token"
          ? { "x-device-id": DEVICE, "x-device-credential": CREDENTIAL }
          : {}),
        ...headers,
      },
      body,
    });
  const enrolled = await handler(req("/v1/devices/enroll", {
    method: "POST", token: "app-token",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ deviceId: DEVICE }),
  }));
  assert.equal(enrolled.status, 200, await enrolled.clone().text());

  const form = new FormData();
  form.set("meta", JSON.stringify({
    id: "tryon-00000001", outfitId: "outfit-1", schemaVersion: 2,
    deviceId: DEVICE, consentVersion: 1,
    photos: [
      { field: "photo0", role: "person", sha256: sha(png) },
      { field: "photo1", role: "item", sha256: sha(jpeg) },
    ],
  }));
  form.set("photo0", new Blob([png], { type: "image/png" }), "photo0.png");
  form.set("photo1", new Blob([jpeg], { type: "image/jpeg" }), "photo1.jpg");
  const created = await handler(req("/v1/requests", {
    method: "POST", token: "app-token", body: form,
  }));
  assert.equal(created.status, 201, await created.clone().text());
  assert.equal(kv.objects.size, 2, "inputs in KV");

  const claimed = await (await handler(req(
    "/v1/operator/requests/tryon-00000001/claim",
    { method: "POST", token: "operator-token" }))).json();
  assert.equal(claimed.status, "claimed");
  assert.ok(claimed.claimId);

  const input = await handler(req(
    "/v1/operator/requests/tryon-00000001/inputs/0",
    { token: "operator-token", headers: { "x-claim-id": claimed.claimId } }));
  assert.equal(input.status, 200);
  assert.deepEqual(
    [...new Uint8Array(await input.arrayBuffer())], [...png]);

  const resultForm = new FormData();
  resultForm.set("result", new Blob([webp], { type: "image/webp" }), "r.webp");
  resultForm.set("sha256", sha(webp));
  resultForm.set("claimId", claimed.claimId);
  const uploaded = await handler(req(
    "/v1/operator/requests/tryon-00000001/result",
    { method: "POST", token: "operator-token", body: resultForm }));
  assert.equal(uploaded.status, 200, await uploaded.clone().text());
  assert.equal(kv.objects.size, 1, "inputs deleted, only result remains");

  const result = await handler(req("/v1/requests/tryon-00000001/result",
    { token: "app-token" }));
  assert.equal(result.status, 200);
  assert.deepEqual(
    [...new Uint8Array(await result.arrayBuffer())], [...webp]);

  const acked = await handler(req("/v1/requests/tryon-00000001/ack",
    { method: "POST", token: "app-token" }));
  assert.equal(acked.status, 200);
  assert.equal((await acked.json()).status, "done");
  assert.equal(kv.objects.size, 0, "ack deleted the result object");
  assert.equal((await store.get("tryon-00000001")).status, "done");
});

test("DO claimNext FIFO + renewLease guards execute real SQL (#444)", async () => {
  const { store } = setup();
  await store.create(record("tryon-00000002", { createdAt: 2000, updatedAt: 2000 }));
  await store.create(record("tryon-00000001", { createdAt: 1000, updatedAt: 1000 }));
  const first = await store.claimNext("claim-a", 3000, 600_000, 3);
  assert.equal(first.id, "tryon-00000001", "oldest queued first");
  assert.equal(first.attempts, 1);
  assert.equal(first.leaseExpiresAt, 603_000);
  const second = await store.claimNext("claim-b", 3000, 600_000, 3);
  assert.equal(second.id, "tryon-00000002");
  assert.equal(await store.claimNext("claim-c", 3000, 600_000, 3), null,
    "empty claimable queue");
  assert.equal(await store.renewLease(first.id, "claim-b", 4000, 600_000), null,
    "wrong claim generation cannot renew");
  const renewed = await store.renewLease(first.id, "claim-a", 4000, 600_000);
  assert.equal(renewed.leaseExpiresAt, 604_000);
  assert.equal(renewed.attempts, 1, "renewal does not count as an attempt");
  assert.equal(await store.renewLease(first.id, "claim-a", 604_000, 600_000),
    null, "expired lease never revived");
  // Attempts cap: claim by id and claim-next both refuse at-cap rows.
  await store.transition(second.id, ["claimed"], {
    status: "queued", claimedAt: null, leaseExpiresAt: null,
    claimId: null, updatedAt: 5000,
  });
  assert.equal(await store.claim(second.id, "claim-d", 6000, 600_000, 1), null,
    "attempts 1 at cap 1 cannot claim again");
  assert.equal(await store.claimNext("claim-d", 6000, 600_000, 1), null);
  const candidates = await store.listSweepCandidates(
    6000, { queuedTtlMs: 7 * 24 * 60 * 60 * 1000, resultTtlMs: 100, maxAttempts: 1 });
  assert.ok(candidates.some((r) => r.id === second.id),
    "queued at-cap record is a sweep candidate");
});
