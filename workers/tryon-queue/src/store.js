// Storage adapters for the try-on semi-auto queue.
//
// Interface (all methods async):
//   get(id)                         -> record | null
//   create(record)                  -> { created: boolean, record }
//                                      Atomic: an existing id is returned
//                                      unchanged, never overwritten.
//   transition(id, fromStates, patch, guard?)
//                                   -> record | null
//                                      Atomic conditional update: applies
//                                      `patch` only if the current status is
//                                      one of `fromStates`; otherwise null.
//                                      This is what makes operator claim
//                                      atomic (exactly one claim wins).
//                                      Optional guard { claimId,
//                                      leaseValidAt } additionally requires
//                                      the stored claimId to match and the
//                                      lease to still be unexpired at
//                                      leaseValidAt, in the same atomic
//                                      update, so a previous claimer whose
//                                      lease expired and was re-claimed by
//                                      someone else can never advance the
//                                      request (stale claimId -> null).
//   listQueued(limit)               -> record[] (oldest first)
//   listSweepCandidates(nowMs, cfg) -> record[] possibly needing expiry /
//                                      lease recovery / pending deletes,
//                                      oldest updatedAt first, capped at
//                                      200. Attempts that make no progress
//                                      bump updatedAt, so a stuck record
//                                      rotates to the back instead of
//                                      permanently hiding newer candidates
//                                      behind the 200 cap.
//   addPendingDeletes(keys, nowMs)  -> record object keys whose deletion
//                                      failed, for scheduled-sweep retry.
//                                      Independent of any request record:
//                                      orphan cleanup (id-conflict uploads,
//                                      half-written creates, lost result
//                                      races) has no record to attach to,
//                                      and those keys must not be dropped.
//                                      Re-adding an existing key bumps its
//                                      last-attempt time (rotation).
//   listPendingDeletes(limit)       -> [{ key, ... }] least recently
//                                      attempted first, capped.
//   removePendingDeletes(keys)      -> drop keys deleted successfully.
//   putObject(key, bytes, contentType)
//   getObject(key)                  -> { bytes: Uint8Array, contentType } | null
//   deleteObject(key)
//   hasObject(key)                  -> boolean (tests / deletion audit)
//
// Record shape:
//   { id, status, createdAt, updatedAt, claimedAt, leaseExpiresAt, claimId,
//     resultReadyAt, meta, inputs: [{index, role, sha256, size, contentType,
//     key}], result: {sha256, size, contentType, key} | null, failReason,
//     contentHash, pendingDeleteKeys: string[] }
// claimId is a fresh random id per claim (claim generation). It is kept on
// the record through result_ready / failed so an idempotent retry by the
// same claimer still matches, and cleared on lease recovery, cancel,
// expiry and ack.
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
    this.pendingDeletes = new Map(); // key -> { key, createdAt, lastAttemptAt, attempts }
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

  // Synchronous critical section, same reasoning as create(). The guard
  // check is inside the same section: status + claimId + unexpired lease
  // must all match at the moment the patch is applied.
  async transition(id, fromStates, patch, guard = null) {
    const current = this.records.get(id);
    if (!current || !fromStates.includes(current.status)) return null;
    if (guard) {
      if (!guard.claimId || current.claimId !== guard.claimId) return null;
      if (current.leaseExpiresAt == null ||
          current.leaseExpiresAt <= guard.leaseValidAt) return null;
    }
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
      // Oldest-updated first + cap, same as D1. A candidate whose sweep
      // attempt made no progress gets updatedAt bumped by the caller, so
      // it rotates behind the others instead of hiding them past the cap.
      .sort((a, b) => a.updatedAt - b.updatedAt || (a.id < b.id ? -1 : 1))
      .slice(0, 200)
      .map(clone);
  }

  async addPendingDeletes(keys, nowMs) {
    for (const key of keys) {
      const existing = this.pendingDeletes.get(key);
      if (existing) {
        existing.lastAttemptAt = nowMs;
        existing.attempts++;
      } else {
        this.pendingDeletes.set(key, {
          key, createdAt: nowMs, lastAttemptAt: nowMs, attempts: 1,
        });
      }
    }
  }

  async listPendingDeletes(limit = 200) {
    return [...this.pendingDeletes.values()]
      .sort((a, b) =>
        a.lastAttemptAt - b.lastAttemptAt ||
        a.createdAt - b.createdAt ||
        (a.key < b.key ? -1 : 1))
      .slice(0, limit)
      .map(clone);
  }

  async removePendingDeletes(keys) {
    for (const key of keys) this.pendingDeletes.delete(key);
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
  claim_id TEXT,
  result_ready_at INTEGER,
  meta_json TEXT NOT NULL,
  inputs_json TEXT NOT NULL,
  result_json TEXT,
  fail_reason TEXT,
  content_hash TEXT NOT NULL,
  pending_delete_keys_json TEXT NOT NULL DEFAULT '[]'
);
CREATE INDEX IF NOT EXISTS idx_tryon_status_created
  ON tryon_requests (status, created_at);
CREATE INDEX IF NOT EXISTS idx_tryon_updated_at
  ON tryon_requests (updated_at);
CREATE TABLE IF NOT EXISTS pending_deletes (
  key TEXT PRIMARY KEY,
  created_at INTEGER NOT NULL,
  last_attempt_at INTEGER NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_pending_deletes_attempt
  ON pending_deletes (last_attempt_at, created_at);`;

const COLUMNS = {
  status: "status",
  updatedAt: "updated_at",
  claimedAt: "claimed_at",
  leaseExpiresAt: "lease_expires_at",
  claimId: "claim_id",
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
    claimId: row.claim_id ?? null,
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
export function buildTransitionSql(fromStates, patch, guard = null) {
  const fields = Object.keys(patch).filter((f) => f in COLUMNS);
  if (fields.length === 0) throw new Error("empty patch");
  const sets = fields.map((f) => `${COLUMNS[f]} = ?`).join(", ");
  const statusGuard = fromStates.map(() => "?").join(", ");
  let sql =
    `UPDATE tryon_requests SET ${sets} ` +
    `WHERE id = ? AND status IN (${statusGuard})`;
  const params = [
    ...fields.map((f) => encodeField(f, patch[f])),
  ];
  // Claim guard, in the same UPDATE: the row only moves if it still
  // belongs to this claim generation and its lease has not expired.
  // `guardParams` are bound after id + fromStates by transition().
  const guardParams = [];
  if (guard) {
    sql += " AND claim_id = ? AND lease_expires_at > ?";
    guardParams.push(guard.claimId, guard.leaseValidAt);
  }
  return { sql, params, fields, guardParams };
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
            claim_id, result_ready_at, meta_json, inputs_json, result_json,
            fail_reason, content_hash, pending_delete_keys_json)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
      )
      .bind(
        record.id,
        record.status,
        record.createdAt,
        record.updatedAt,
        record.claimedAt,
        record.leaseExpiresAt,
        record.claimId ?? null,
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

  async transition(id, fromStates, patch, guard = null) {
    const { sql, params, guardParams } =
      buildTransitionSql(fromStates, patch, guard);
    const res = await this.db
      .prepare(sql)
      .bind(...params, id, ...fromStates, ...guardParams)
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
         ORDER BY updated_at ASC, id ASC LIMIT 200`,
      )
      .bind(queuedTtlMs, nowMs, nowMs, resultTtlMs, nowMs)
      .all();
    return (results ?? []).map(rowToRecord);
  }

  // Upsert: re-adding a key that is already tracked (a sweep retry that
  // failed again) bumps last_attempt_at so it rotates behind keys that
  // have not been attempted recently, instead of blocking the cap.
  async addPendingDeletes(keys, nowMs) {
    for (const key of keys) {
      await this.db
        .prepare(
          `INSERT INTO pending_deletes (key, created_at, last_attempt_at, attempts)
           VALUES (?, ?, ?, 1)
           ON CONFLICT(key) DO UPDATE SET
             last_attempt_at = excluded.last_attempt_at,
             attempts = pending_deletes.attempts + 1`,
        )
        .bind(key, nowMs, nowMs)
        .run();
    }
  }

  async listPendingDeletes(limit = 200) {
    const { results } = await this.db
      .prepare(
        `SELECT key, created_at, last_attempt_at, attempts
         FROM pending_deletes
         ORDER BY last_attempt_at ASC, created_at ASC, key ASC LIMIT ?`,
      )
      .bind(limit)
      .all();
    return (results ?? []).map((row) => ({
      key: row.key,
      createdAt: row.created_at,
      lastAttemptAt: row.last_attempt_at,
      attempts: row.attempts,
    }));
  }

  async removePendingDeletes(keys) {
    if (keys.length === 0) return;
    const placeholders = keys.map(() => "?").join(", ");
    await this.db
      .prepare(`DELETE FROM pending_deletes WHERE key IN (${placeholders})`)
      .bind(...keys)
      .run();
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
