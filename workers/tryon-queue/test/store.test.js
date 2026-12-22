// Store adapter tests: memory atomicity + D1/R2 adapter against fakes.
// The D1/R2 adapter is NOT verified against real Cloudflare (not deployed);
// these tests pin the SQL shape, especially the conditional UPDATE that
// makes operator claim atomic, and the binding usage (DB / BUCKET).
import { test } from "node:test";
import assert from "node:assert/strict";
import {
  MemoryStore, D1R2Store, buildTransitionSql, CREATE_TABLE_SQL,
} from "../src/store.js";

function record(id = "tryon-00000001", status = "queued") {
  return {
    id, status, createdAt: 1000, updatedAt: 1000, claimedAt: null,
    leaseExpiresAt: null, resultReadyAt: null,
    meta: { outfitId: null, note: null, photos: [{ role: "person", sha256: "a".repeat(64) }] },
    inputs: [], result: null, failReason: null,
    contentHash: "b".repeat(64), pendingDeleteKeys: [],
  };
}

test("memory create is atomic: second create returns existing unchanged", async () => {
  const store = new MemoryStore();
  const first = await store.create(record());
  assert.equal(first.created, true);
  const second = await store.create({ ...record(), status: "claimed" });
  assert.equal(second.created, false);
  assert.equal(second.record.status, "queued");
});

test("memory transition only applies from allowed states", async () => {
  const store = new MemoryStore();
  await store.create(record());
  // Generic transition can never claim; only store.claim can.
  assert.equal(await store.transition("tryon-00000001", ["queued"], {
    status: "claimed", claimId: "x", leaseExpiresAt: 2000, updatedAt: 1500,
  }), null);
  const claimed = await store.claim("tryon-00000001", "claim-1", 1500, 500);
  assert.equal(claimed.status, "claimed");
  assert.equal(claimed.attempts, 1);
  assert.equal(await store.claim("tryon-00000001", "claim-2", 1600, 500),
    null, "second claim loses");
});

test("claim SQL is a conditional UPDATE guarded by status", () => {
  const { sql, params } = buildTransitionSql(["queued"], {
    status: "claimed", claimedAt: 5, leaseExpiresAt: 6, updatedAt: 5,
  });
  assert.match(sql, /^UPDATE tryon_requests SET /);
  assert.match(sql, /WHERE id = \? AND status IN \(\?\)$/);
  assert.deepEqual(params, ["claimed", 5, 6, 5]);
  assert.match(CREATE_TABLE_SQL, /id TEXT PRIMARY KEY/);
});

// Minimal D1 fake: records statements, answers from a script.
class FakeD1 {
  constructor() {
    this.statements = [];
    this.changesQueue = [];
    this.firstRow = null;
    this.allRows = [];
  }
  prepare(sql) {
    const self = this;
    const stmt = {
      sql, params: [],
      bind(...params) { stmt.params = params; return stmt; },
      async run() {
        self.statements.push(stmt);
        return { meta: { changes: self.changesQueue.shift() ?? 1 } };
      },
      async first() { self.statements.push(stmt); return self.firstRow; },
      async all() { self.statements.push(stmt); return { results: self.allRows }; },
    };
    return stmt;
  }
}
class FakeR2 {
  constructor() { this.objects = new Map(); }
  async put(key, bytes, opts) {
    this.objects.set(key, { bytes: new Uint8Array(bytes), opts });
  }
  async get(key) {
    const obj = this.objects.get(key);
    if (!obj) return null;
    return {
      arrayBuffer: async () => obj.bytes.buffer,
      httpMetadata: { contentType: obj.opts.httpMetadata.contentType },
    };
  }
  async delete(key) { this.objects.delete(key); }
  async head(key) { return this.objects.has(key) ? {} : null; }
}

function dbRow(overrides = {}) {
  return {
    id: "tryon-00000001", status: "queued", created_at: 1000,
    updated_at: 1000, claimed_at: null, lease_expires_at: null,
    result_ready_at: null, meta_json: JSON.stringify(record().meta),
    inputs_json: "[]", result_json: null, fail_reason: null,
    content_hash: "b".repeat(64), pending_delete_keys_json: "[]",
    ...overrides,
  };
}

test("D1 create uses INSERT OR IGNORE and reports conflicts", async () => {
  const db = new FakeD1();
  const store = new D1R2Store(db, new FakeR2());
  db.changesQueue = [1];
  assert.equal((await store.create(record())).created, true);
  assert.match(db.statements[0].sql, /INSERT OR IGNORE INTO tryon_requests/);

  db.changesQueue = [0];
  db.firstRow = dbRow();
  const conflict = await store.create(record());
  assert.equal(conflict.created, false);
  assert.equal(conflict.record.id, "tryon-00000001");
});

test("D1 transition: changes=0 means the race was lost -> null", async () => {
  const db = new FakeD1();
  const store = new D1R2Store(db, new FakeR2());
  db.firstRow = dbRow({ status: "queued" });
  db.changesQueue = [0];
  const lost = await store.transition("tryon-00000001", ["queued"], {
    status: "cancelled", updatedAt: 2000,
  });
  assert.equal(lost, null);
  const stmt = db.statements[1];
  assert.match(stmt.sql, /status IN \(\?\)/);
  assert.deepEqual(stmt.params, ["cancelled", 2000, "tryon-00000001", "queued"]);

  db.changesQueue = [1];
  db.firstRow = dbRow({ status: "queued", updated_at: 2000 });
  const won = await store.transition("tryon-00000001", ["queued"], {
    status: "cancelled", updatedAt: 2000,
  });
  // get() after the update returns the scripted row.
  assert.equal(won.status, "queued");
});

test("R2 adapter round-trips objects with content type", async () => {
  const bucket = new FakeR2();
  const store = new D1R2Store(new FakeD1(), bucket);
  await store.putObject("requests/tryon-00000001/result-abc", new Uint8Array([1, 2]), "image/png");
  assert.equal(await store.hasObject("requests/tryon-00000001/result-abc"), true);
  const got = await store.getObject("requests/tryon-00000001/result-abc");
  assert.deepEqual([...got.bytes], [1, 2]);
  assert.equal(got.contentType, "image/png");
  await store.deleteObject("requests/tryon-00000001/result-abc");
  assert.equal(await store.hasObject("requests/tryon-00000001/result-abc"), false);
  assert.equal(await store.getObject("requests/tryon-00000001/result-abc"), null);
});

test("D1R2Store refuses missing bindings (fail closed, no memory fallback)", () => {
  assert.throws(() => new D1R2Store(null, new FakeR2()));
  assert.throws(() => new D1R2Store(new FakeD1(), null));
});

// ------------------------------------------------ P1-1: claim guard

test("memory transition guard: stale claimId or expired lease cannot advance", async () => {
  const store = new MemoryStore();
  await store.create({ ...record(), claimId: null });
  const claimed = await store.claim("tryon-00000001", "claim-new", 2000, 3000);
  assert.equal(claimed.claimId, "claim-new");
  const patch = { status: "result_ready", updatedAt: 3000 };
  assert.equal(
    await store.transition("tryon-00000001", ["claimed"], patch,
      { claimId: "claim-old", leaseValidAt: 3000 }),
    null, "stale claim generation rejected atomically");
  assert.equal(
    await store.transition("tryon-00000001", ["claimed"], patch,
      { claimId: "claim-new", leaseValidAt: 5000 }),
    null, "lease expired at leaseValidAt rejected");
  assert.equal(
    await store.transition("tryon-00000001", ["claimed"], patch,
      { claimId: null, leaseValidAt: 3000 }),
    null, "missing claimId rejected");
  const won = await store.transition("tryon-00000001", ["claimed"], patch,
    { claimId: "claim-new", leaseValidAt: 4999 });
  assert.equal(won.status, "result_ready");
});

test("claim-guard SQL matches status + claim_id + unexpired lease in one UPDATE", () => {
  const { sql, params, guardParams } = buildTransitionSql(
    ["claimed"],
    { status: "result_ready", updatedAt: 3000 },
    { claimId: "claim-new", leaseValidAt: 3000 },
  );
  assert.match(sql, /WHERE id = \? AND status IN \(\?\) AND claim_id = \? AND lease_expires_at > \?$/);
  assert.deepEqual(params, ["result_ready", 3000]);
  assert.deepEqual(guardParams, ["claim-new", 3000]);
  assert.match(CREATE_TABLE_SQL, /claim_id TEXT/);
  assert.match(CREATE_TABLE_SQL, /CREATE TABLE IF NOT EXISTS pending_deletes/);
});

test("D1 transition binds guard params after id and fromStates", async () => {
  const db = new FakeD1();
  const store = new D1R2Store(db, new FakeR2());
  db.firstRow = dbRow({ status: "claimed", claim_id: "claim-new" });
  db.changesQueue = [0];
  const lost = await store.transition("tryon-00000001", ["claimed"],
    { status: "failed", updatedAt: 3000 },
    { claimId: "claim-old", leaseValidAt: 3000 });
  assert.equal(lost, null, "stale claimer loses the conditional update");
  assert.deepEqual(db.statements[1].params,
    ["failed", 3000, "tryon-00000001", "claimed", "claim-old", 3000]);
});

// ------------------------------------------------ P1-2: pending deletes

test("memory pending deletes: re-adding rotates behind newer keys", async () => {
  const store = new MemoryStore();
  await store.addPendingDeletes(["k-old"], 1000);
  await store.addPendingDeletes(["k-new"], 2000);
  assert.deepEqual(
    (await store.listPendingDeletes()).map((e) => e.key), ["k-old", "k-new"]);
  // A failed retry bumps lastAttemptAt: k-old rotates to the back.
  await store.addPendingDeletes(["k-old"], 3000);
  const listed = await store.listPendingDeletes();
  assert.deepEqual(listed.map((e) => e.key), ["k-new", "k-old"]);
  assert.equal(listed[1].attempts, 2);
  await store.removePendingDeletes(["k-new", "k-old"]);
  assert.equal((await store.listPendingDeletes()).length, 0);
});

test("D1 pending deletes: upsert bumps attempt, list ordered, remove by key", async () => {
  const db = new FakeD1();
  const store = new D1R2Store(db, new FakeR2());
  await store.addPendingDeletes(["requests/tryon-00000001/inputs/0-abc"], 1000);
  assert.match(db.statements[0].sql, /INSERT INTO pending_deletes/);
  assert.match(db.statements[0].sql, /ON CONFLICT\(key\) DO UPDATE SET/);
  assert.match(db.statements[0].sql, /last_attempt_at = excluded\.last_attempt_at/);

  db.allRows = [{
    key: "k1", created_at: 1000, last_attempt_at: 2000, attempts: 2,
  }];
  const listed = await store.listPendingDeletes(200);
  assert.deepEqual(listed, [{
    key: "k1", createdAt: 1000, lastAttemptAt: 2000, attempts: 2,
  }]);
  assert.match(db.statements[1].sql,
    /FROM pending_deletes\s+ORDER BY last_attempt_at ASC, created_at ASC, key ASC LIMIT \?/);

  await store.removePendingDeletes(["k1", "k2"]);
  assert.match(db.statements[2].sql,
    /DELETE FROM pending_deletes WHERE key IN \(\?, \?\)/);
  assert.deepEqual(db.statements[2].params, ["k1", "k2"]);
});

// ------------------------------------------------ P2: sweep ordering

test("memory sweep candidates: oldest updatedAt first, capped at 200", async () => {
  const store = new MemoryStore();
  for (let i = 0; i < 205; i++) {
    const id = `tryon-${i.toString(16).padStart(8, "0")}`;
    await store.create({
      ...record(id), claimId: null,
      createdAt: 1000, updatedAt: 1000 + i,
      pendingDeleteKeys: [`orphan-${i}`],
    });
  }
  const candidates = await store.listSweepCandidates(
    2000, { queuedTtlMs: 100, resultTtlMs: 100 });
  assert.equal(candidates.length, 200);
  assert.equal(candidates[0].updatedAt, 1000);
  assert.equal(candidates[199].updatedAt, 1199);
});

test("D1 sweep candidates SQL orders by updated_at before the 200 cap", async () => {
  const db = new FakeD1();
  const store = new D1R2Store(db, new FakeR2());
  db.allRows = [];
  await store.listSweepCandidates(5000, { queuedTtlMs: 100, resultTtlMs: 200 });
  assert.match(db.statements[0].sql, /ORDER BY updated_at ASC, id ASC LIMIT 200/);
});

test("D1 claimNext/renewLease SQL is conditional and returns the row (#444)", async () => {
  const db = new FakeD1();
  const store = new D1R2Store(db, new FakeR2());
  db.firstRow = dbRow({ status: "claimed", claim_id: "claim-a", attempts: 1 });
  const claimed = await store.claimNext("claim-a", 3000, 600_000, 3);
  assert.equal(claimed.status, "claimed");
  assert.match(db.statements[0].sql,
    /WHERE id = \(SELECT id FROM tryon_requests[\s\S]*ORDER BY created_at ASC, id ASC LIMIT 1\)/);
  assert.match(db.statements[0].sql, /attempts < \?/);
  assert.match(db.statements[0].sql, /RETURNING \*$/);
  assert.deepEqual(db.statements[0].params,
    [3000, "claim-a", 3000, 600_000, 3000, 3000, 3]);

  db.firstRow = null;
  assert.equal(await store.renewLease("tryon-00000001", "claim-a", 4000, 600_000),
    null, "no row back means stale/expired claim");
  assert.match(db.statements[1].sql,
    /status = 'claimed'\s+AND claim_id = \? AND lease_expires_at > \?/);
  assert.deepEqual(db.statements[1].params,
    [4000, 600_000, 4000, "tryon-00000001", "claim-a", 4000]);

  // claim by id carries the attempts cap in the same UPDATE.
  db.changesQueue = [0];
  assert.equal(await store.claim("tryon-00000001", "claim-b", 5000, 600_000, 3), null);
  assert.match(db.statements[2].sql, /attempts < \?$/);
  assert.equal(db.statements[2].params.at(-1), 3);
});

test("transition guard leaseEqualsAt pins the snapshot lease generation", async () => {
  const store = new MemoryStore();
  await store.create(record());
  await store.claim("tryon-00000001", "claim-a", 2000, 3000); // lease 5000
  await store.renewLease("tryon-00000001", "claim-a", 3000, 3000); // lease 6000
  const patch = {
    status: "queued", claimedAt: null, leaseExpiresAt: null,
    claimId: null, updatedAt: 5500,
  };
  assert.equal(await store.transition("tryon-00000001", ["claimed"], patch,
    { claimId: "claim-a", leaseValidAt: 4999, leaseEqualsAt: 5000 }), null,
    "pre-renew snapshot cannot recover the renewed claim");
  const won = await store.transition("tryon-00000001", ["claimed"], patch,
    { claimId: "claim-a", leaseValidAt: 5999, leaseEqualsAt: 6000 });
  assert.equal(won.status, "queued", "current lease generation still recovers");
  const { sql, guardParams } = buildTransitionSql(["claimed"], patch,
    { claimId: "claim-a", leaseValidAt: 5999, leaseEqualsAt: 6000 });
  assert.match(sql, /AND claim_id = \? AND lease_expires_at > \? AND lease_expires_at = \?$/);
  assert.deepEqual(guardParams, ["claim-a", 5999, 6000]);
});
