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
  const claimed = await store.transition("tryon-00000001", ["queued"], {
    status: "claimed", leaseExpiresAt: 2000, updatedAt: 1500,
  });
  assert.equal(claimed.status, "claimed");
  const again = await store.transition("tryon-00000001", ["queued"], {
    status: "claimed", updatedAt: 1600,
  });
  assert.equal(again, null, "second claim loses");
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
  db.changesQueue = [0];
  const lost = await store.transition("tryon-00000001", ["queued"], {
    status: "claimed", updatedAt: 2000,
  });
  assert.equal(lost, null);
  const stmt = db.statements[0];
  assert.match(stmt.sql, /status IN \(\?\)/);
  assert.deepEqual(stmt.params, ["claimed", 2000, "tryon-00000001", "queued"]);

  db.changesQueue = [1];
  db.firstRow = dbRow({ status: "claimed", updated_at: 2000 });
  const won = await store.transition("tryon-00000001", ["queued"], {
    status: "claimed", updatedAt: 2000,
  });
  assert.equal(won.status, "claimed");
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
