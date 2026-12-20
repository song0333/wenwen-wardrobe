// Storage adapters for the try-on semi-auto queue.
//
// Interface (all methods async):
//   get(id)                         -> record | null
//   create(record)                  -> { created: boolean, record }
//                                      Atomic: an existing id is returned
//                                      unchanged, never overwritten.
//   transition(id, fromStates, patch)
//                                   -> record | null
//                                      Atomic conditional update: applies
//                                      `patch` only if the current status is
//                                      one of `fromStates`; otherwise null.
//                                      This is what makes operator claim
//                                      atomic (exactly one claim wins).
//   listQueued(limit)               -> record[] (oldest first)
//   listSweepCandidates(nowMs)      -> record[] possibly needing expiry /
//                                      lease recovery / pending deletes
//   putObject(key, bytes, contentType)
//   getObject(key)                  -> { bytes: Uint8Array, contentType } | null
//   deleteObject(key)
//   hasObject(key)                  -> boolean (tests / deletion audit)
//
// Record shape:
//   { id, status, createdAt, updatedAt, claimedAt, leaseExpiresAt,
//     resultReadyAt, meta, inputs: [{index, role, sha256, size, contentType,
//     key}], result: {sha256, size, contentType, key} | null, failReason,
//     contentHash, pendingDeleteKeys: string[] }
// All timestamps are epoch milliseconds. Object keys are content-addressed
// (requests/<id>/inputs/<index>-<sha256>, requests/<id>/result-<sha256>) so
// an idempotent re-upload writes the same key and a conflicting upload can
// never overwrite the stored photos of the original request.

function clone(value) {
  return value == null ? value : JSON.parse(JSON.stringify(value));
}

/** In-memory adapter. Used by tests; also usable for local `wrangler dev`
 *  smoke checks. NOT for production: data dies with the isolate. */
export class MemoryStore {
  constructor() {
    this.records = new Map();
    this.objects = new Map(); // key -> { bytes, contentType }
  }

  async get(id) {
    return clone(this.records.get(id) ?? null);
  }

  // No await between check and set: the critical section is synchronous,
  // so concurrent creates for the same id cannot both win.
  async create(record) {
    const existing = this.records.get(record.id);
    if (existing) return { created: false, record: clone(existing) };
    this.records.set(record.id, clone(record));
    return { created: true, record: clone(record) };
  }

  // Synchronous critical section, same reasoning as create().
  async transition(id, fromStates, patch) {
    const current = this.records.get(id);
    if (!current || !fromStates.includes(current.status)) return null;
    const next = { ...clone(current), ...clone(patch) };
    this.records.set(id, next);
    return clone(next);
  }

  async listQueued(limit = 50) {
    return [...this.records.values()]
      .filter((r) => r.status === "queued")
      .sort((a, b) => a.createdAt - b.createdAt)
      .slice(0, limit)
      .map(clone);
  }

  async listSweepCandidates(nowMs, { queuedTtlMs, resultTtlMs }) {
    return [...this.records.values()]
      .filter(
        (r) =>
          (r.pendingDeleteKeys?.length ?? 0) > 0 ||
          (r.status === "queued" && r.createdAt + queuedTtlMs <= nowMs) ||
          (r.status === "claimed" &&
            r.leaseExpiresAt != null &&
            r.leaseExpiresAt <= nowMs) ||
          (r.status === "result_ready" &&
            r.resultReadyAt != null &&
            r.resultReadyAt + resultTtlMs <= nowMs),
      )
      .map(clone);
  }

  async putObject(key, bytes, contentType) {
    this.objects.set(key, { bytes: new Uint8Array(bytes), contentType });
  }

  async getObject(key) {
    const obj = this.objects.get(key);
    if (!obj) return null;
    return { bytes: new Uint8Array(obj.bytes), contentType: obj.contentType };
  }

  async deleteObject(key) {
    this.objects.delete(key);
  }

  async hasObject(key) {
    return this.objects.has(key);
  }
}

// ---------------------------------------------------------------------------
// Production adapter: D1 for metadata (conditional UPDATE = atomic claim),
// R2 for photo objects. Bindings must be named DB and BUCKET (see
// wrangler.toml.example and schema.sql).
//
// NOT DEPLOYED AND NOT VERIFIED against real Cloudflare D1/R2 as of this
// change. The SQL and binding usage follow the documented D1/R2 APIs and
// are unit-tested against fakes (test/store.test.js); a real deployment
// still needs the #262 contract/cost decision, a domain decision and the
// user's explicit approval before anything is created or billed.
// ---------------------------------------------------------------------------

export const CREATE_TABLE_SQL = `CREATE TABLE IF NOT EXISTS tryon_requests (
  id TEXT PRIMARY KEY,
  status TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  claimed_at INTEGER,
  lease_expires_at INTEGER,
  result_ready_at INTEGER,
  meta_json TEXT NOT NULL,
  inputs_json TEXT NOT NULL,
  result_json TEXT,
  fail_reason TEXT,
  content_hash TEXT NOT NULL,
  pending_delete_keys_json TEXT NOT NULL DEFAULT '[]'
);
CREATE INDEX IF NOT EXISTS idx_tryon_status_created
  ON tryon_requests (status, created_at);`;

const COLUMNS = {
  status: "status",
  updatedAt: "updated_at",
  claimedAt: "claimed_at",
  leaseExpiresAt: "lease_expires_at",
  resultReadyAt: "result_ready_at",
  meta: "meta_json",
  inputs: "inputs_json",
  result: "result_json",
  failReason: "fail_reason",
  pendingDeleteKeys: "pending_delete_keys_json",
};
const JSON_FIELDS = new Set(["meta", "inputs", "result", "pendingDeleteKeys"]);

function encodeField(field, value) {
  if (value == null) return null;
  return JSON_FIELDS.has(field) ? JSON.stringify(value) : value;
}

function rowToRecord(row) {
  if (!row) return null;
  return {
    id: row.id,
    status: row.status,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
    claimedAt: row.claimed_at,
    leaseExpiresAt: row.lease_expires_at,
    resultReadyAt: row.result_ready_at,
    meta: JSON.parse(row.meta_json),
    inputs: JSON.parse(row.inputs_json),
    result: row.result_json ? JSON.parse(row.result_json) : null,
    failReason: row.fail_reason,
    contentHash: row.content_hash,
    pendingDeleteKeys: JSON.parse(row.pending_delete_keys_json || "[]"),
  };
}

/** Build the conditional UPDATE used by transition(). Exported for tests:
 *  the `status IN (...)` guard is the atomic-claim mechanism on D1. */
export function buildTransitionSql(fromStates, patch) {
  const fields = Object.keys(patch).filter((f) => f in COLUMNS);
  if (fields.length === 0) throw new Error("empty patch");
  const sets = fields.map((f) => `${COLUMNS[f]} = ?`).join(", ");
  const guard = fromStates.map(() => "?").join(", ");
  const sql =
    `UPDATE tryon_requests SET ${sets} ` +
    `WHERE id = ? AND status IN (${guard})`;
  const params = [
    ...fields.map((f) => encodeField(f, patch[f])),
  ];
  return { sql, params, fields };
}

export class D1R2Store {
  /** @param db D1Database binding (DB) @param bucket R2Bucket binding (BUCKET) */
  constructor(db, bucket) {
    if (!db || !bucket) throw new Error("D1R2Store requires DB and BUCKET bindings");
    this.db = db;
    this.bucket = bucket;
  }

  async get(id) {
    const row = await this.db
      .prepare("SELECT * FROM tryon_requests WHERE id = ?")
      .bind(id)
      .first();
    return rowToRecord(row);
  }

  async create(record) {
    const res = await this.db
      .prepare(
        `INSERT OR IGNORE INTO tryon_requests
           (id, status, created_at, updated_at, claimed_at, lease_expires_at,
            result_ready_at, meta_json, inputs_json, result_json, fail_reason,
            content_hash, pending_delete_keys_json)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      )
      .bind(
        record.id,
        record.status,
        record.createdAt,
        record.updatedAt,
        record.claimedAt,
        record.leaseExpiresAt,
        record.resultReadyAt,
        JSON.stringify(record.meta),
        JSON.stringify(record.inputs),
        record.result ? JSON.stringify(record.result) : null,
        record.failReason,
        record.contentHash,
        JSON.stringify(record.pendingDeleteKeys ?? []),
      )
      .run();
    const created = (res?.meta?.changes ?? 0) === 1;
    return { created, record: created ? clone(record) : await this.get(record.id) };
  }

  async transition(id, fromStates, patch) {
    const { sql, params } = buildTransitionSql(fromStates, patch);
    const res = await this.db
      .prepare(sql)
      .bind(...params, id, ...fromStates)
      .run();
    if ((res?.meta?.changes ?? 0) !== 1) return null;
    return this.get(id);
  }

  async listQueued(limit = 50) {
    const { results } = await this.db
      .prepare(
        `SELECT * FROM tryon_requests WHERE status = 'queued'
         ORDER BY created_at ASC LIMIT ?`,
      )
      .bind(limit)
      .all();
    return (results ?? []).map(rowToRecord);
  }

  async listSweepCandidates(nowMs, { queuedTtlMs, resultTtlMs }) {
    const { results } = await this.db
      .prepare(
        `SELECT * FROM tryon_requests WHERE
           pending_delete_keys_json != '[]'
           OR (status = 'queued' AND created_at + ? <= ?)
           OR (status = 'claimed' AND lease_expires_at IS NOT NULL
               AND lease_expires_at <= ?)
           OR (status = 'result_ready' AND result_ready_at IS NOT NULL
               AND result_ready_at + ? <= ?)
         LIMIT 200`,
      )
      .bind(queuedTtlMs, nowMs, nowMs, resultTtlMs, nowMs)
      .all();
    return (results ?? []).map(rowToRecord);
  }

  async putObject(key, bytes, contentType) {
    await this.bucket.put(key, bytes, {
      httpMetadata: { contentType },
    });
  }

  async getObject(key) {
    const obj = await this.bucket.get(key);
    if (!obj) return null;
    return {
      bytes: new Uint8Array(await obj.arrayBuffer()),
      contentType: obj.httpMetadata?.contentType ?? "application/octet-stream",
    };
  }

  async deleteObject(key) {
    await this.bucket.delete(key);
  }

  async hasObject(key) {
    return (await this.bucket.head(key)) != null;
  }
}
