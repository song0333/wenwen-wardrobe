// Supabase storage adapter for the try-on semi-auto queue.
//
// PostgREST + Storage REST only, with the service_role key held solely
// in a Worker secret (SUPABASE_SERVICE_ROLE_KEY). The key bypasses RLS,
// so this client is deliberately NOT a generic proxy: every table,
// RPC function and storage path it can touch is hard-coded below
// (P0: explicit route/field whitelist). There is no way for a caller
// to name an arbitrary table, column, function or object path.
//
// Atomicity (claim / state transitions / create / usage reservation /
// consent / marker revoke) lives in SQL RPC functions defined in
// supabase/schema.sql; this adapter only invokes them by fixed name.
// Photo objects live in the private bucket `tryon-private`; no public
// or long-lived signed URL is ever minted here.
//
// NOT DEPLOYED AND NOT VERIFIED against a real Supabase project as of
// this change: unit-tested against a fake fetch (test/supabase-store
// .test.js). Creating the project/tables/bucket and running the SQL
// still needs the user's explicit approval.

export const SUPABASE_BUCKET = "tryon-private";

// The complete whitelist of PostgREST tables this adapter may read.
// Writes go through RPC functions only, except audit inserts.
const READABLE_TABLES = new Set(["tryon_jobs", "pending_deletes", "photo_markers", "tryon_consents", "tryon_usage_daily"]);
// tryon_devices is deliberately NOT readable: credential hashes are
// only ever compared inside SQL RPCs, never returned to the Worker.
// tryon_config_codes / tryon_config_code_rate (#645) are likewise
// RPC-only: code HMACs and config ciphertext are never select-able.
const RPC_FUNCTIONS = new Set([
  "tryon_create_job",
  "tryon_transition",
  "tryon_claim",
  "tryon_claim_next",
  "tryon_renew_lease",
  "tryon_upsert_pending_deletes",
  "tryon_claim_pending_deletes",
  "tryon_complete_pending_deletes",
  "tryon_enroll_device",
  "tryon_verify_device",
  "tryon_grant_consent",
  "tryon_revoke_consent",
  "tryon_check_consent",
  "tryon_reserve_usage",
  "tryon_create_marker",
  "tryon_revoke_marker",
  "tryon_expire_marker",
  "tryon_remove_marker_record",
  "tryon_purge_audit",
  "tryon_create_config_code",
  "tryon_redeem_config_code",
  "tryon_reset_config_code_rate",
  "tryon_purge_config_codes",
  "tryon_config_code_status",
  "tryon_log_config_code_event",
]);

// Object paths are server-generated and content-addressed. Anything
// else (traversal, arbitrary buckets/paths) is refused before fetch.
// Object paths carry a per-upload random generation suffix, so a
// path in the delete outbox is never re-uploaded: a stale consumer
// can only ever delete its own generation's object.
const OBJECT_PATH_PATTERN =
  /^(requests\/tryon-[0-9a-f]{8}\/(inputs\/[0-9]+-[0-9a-f]{64}-[0-9a-f]{16}|result-[0-9a-f]{64}-[0-9a-f]{16})|markers\/mk_[A-Za-z0-9_-]{22,64}-[0-9a-f]{64}-[0-9a-f]{16})$/;

export function isAllowedObjectPath(path) {
  return typeof path === "string" && OBJECT_PATH_PATTERN.test(path);
}

/** Config-code HMACs are lowercase hex SHA-256; anything else (in
 *  particular a plaintext code) is refused before it can be sent. */
function assertConfigCodeHash(hash) {
  if (typeof hash !== "string" || !/^[0-9a-f]{64}$/.test(hash))
    throw new Error("config code hash shape");
}

const JOB_COLUMNS =
  "public_id,status,created_at_ms,updated_at_ms,claimed_at_ms,lease_until_ms," +
  "claim_id,result_ready_at_ms,meta,inputs,result,fail_reason,content_hash," +
  "pending_delete_keys,device_id_hash,job_secret_hash,consent_version,marker_refs,attempts";

function rowToRecord(row) {
  if (!row) return null;
  return {
    id: row.public_id,
    status: row.status,
    createdAt: Number(row.created_at_ms),
    updatedAt: Number(row.updated_at_ms),
    claimedAt: row.claimed_at_ms == null ? null : Number(row.claimed_at_ms),
    leaseExpiresAt: row.lease_until_ms == null ? null : Number(row.lease_until_ms),
    claimId: row.claim_id ?? null,
    resultReadyAt: row.result_ready_at_ms == null ? null : Number(row.result_ready_at_ms),
    meta: row.meta ?? {},
    inputs: row.inputs ?? [],
    result: row.result ?? null,
    failReason: row.fail_reason ?? null,
    contentHash: row.content_hash,
    pendingDeleteKeys: row.pending_delete_keys ?? [],
    deviceIdHash: row.device_id_hash ?? null,
    jobSecretHash: row.job_secret_hash ?? null,
    consentVersion: row.consent_version ?? null,
    markerRefs: row.marker_refs ?? [],
    attempts: row.attempts ?? 0,
  };
}

function recordToRow(record) {
  return {
    public_id: record.id,
    status: record.status,
    created_at_ms: record.createdAt,
    updated_at_ms: record.updatedAt,
    claimed_at_ms: record.claimedAt,
    lease_until_ms: record.leaseExpiresAt,
    claim_id: record.claimId ?? null,
    result_ready_at_ms: record.resultReadyAt,
    meta: record.meta,
    inputs: record.inputs,
    result: record.result,
    fail_reason: record.failReason,
    content_hash: record.contentHash,
    pending_delete_keys: record.pendingDeleteKeys ?? [],
    device_id_hash: record.deviceIdHash ?? null,
    job_secret_hash: record.jobSecretHash ?? null,
    consent_version: record.consentVersion ?? null,
    marker_refs: record.markerRefs ?? [],
    attempts: record.attempts ?? 0,
  };
}

// Patch fields the transition RPC may apply; anything else is dropped
// here and rejected again inside SQL (defence in depth).
const PATCH_FIELDS = new Set([
  "status", "updatedAt", "claimedAt", "leaseExpiresAt", "claimId",
  "resultReadyAt", "inputs", "result", "failReason", "pendingDeleteKeys",
  // Terminal metadata scrub (note/outfit/photo hashes, marker refs,
  // consent version) on revoke/cancel/done/failed/expired. The device
  // binding is never patchable: terminal jobs stay bound to their
  // device credential for status/ack/cancel.
  "meta", "markerRefs", "consentVersion",
]);

function markerRowToMarker(row) {
  if (!row?.marker_id) return null;
  return {
    markerId: row.marker_id,
    deviceIdHash: row.device_id_hash,
    role: row.role,
    sha256: row.sha256,
    size: Number(row.size_bytes),
    contentType: row.content_type,
    key: row.object_path,
    status: row.status,
    consentVersion: row.consent_version,
    createdAt: Number(row.created_at_ms),
    expiresAt: Number(row.expires_at_ms),
  };
}

export class SupabaseStore {
  /**
   * @param {{url: string, serviceRoleKey: string, fetchImpl?: Function}} opts
   * url/key come from Worker secrets only; never log them.
   */
  constructor({ url, serviceRoleKey, fetchImpl } = {}) {
    if (!url || !serviceRoleKey)
      throw new Error("SupabaseStore requires SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY secrets");
    let parsed;
    try { parsed = new URL(url); } catch { throw new Error("SUPABASE_URL is not a URL"); }
    const isLocal = parsed.hostname === "localhost" || parsed.hostname === "127.0.0.1";
    if (parsed.protocol !== "https:" && !isLocal)
      throw new Error("SUPABASE_URL must be https");
    this.base = url.replace(/\/+$/, "");
    this.key = serviceRoleKey;
    this.fetch = fetchImpl ?? ((...args) => fetch(...args));
    this.supportsConsent = true;
    this.supportsMarkers = true;
    this.supportsUsage = true;
    this.supportsAudit = true;
    this.supportsDeviceCredential = true;
    this.supportsConfigCodes = true;
  }

  headers(extra = {}) {
    return {
      apikey: this.key,
      authorization: `Bearer ${this.key}`,
      ...extra,
    };
  }

  async rest(path, init = {}) {
    const res = await this.fetch(`${this.base}/rest/v1/${path}`, {
      ...init,
      headers: this.headers({ "content-type": "application/json", ...(init.headers ?? {}) }),
    });
    if (!res.ok) {
      // Status only: response bodies may echo row data, never surface.
      throw new Error(`supabase rest ${res.status}`);
    }
    if (res.status === 204) return null;
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  }

  async rpc(fn, args) {
    if (!RPC_FUNCTIONS.has(fn)) throw new Error(`rpc not whitelisted: ${fn}`);
    return this.rest(`rpc/${fn}`, { method: "POST", body: JSON.stringify(args) });
  }

  async select(table, query) {
    if (!READABLE_TABLES.has(table)) throw new Error(`table not whitelisted: ${table}`);
    return this.rest(`${table}?${query}`, { method: "GET" });
  }

  // ------------------------------------------------------------ jobs
  async get(id) {
    const rows = await this.select(
      "tryon_jobs",
      `select=${JOB_COLUMNS}&public_id=eq.${encodeURIComponent(id)}&limit=1`,
    );
    return rowToRecord(rows?.[0] ?? null);
  }

  async create(record) {
    // No silent default: a create without the complete consent-check
    // set and the device credential hash is refused here, and SQL
    // derives/re-validates the required set again inside the RPC.
    if (!Array.isArray(record.consentChecks) || !record.deviceCredentialHash)
      throw new Error("create requires consentChecks and deviceCredentialHash");
    const out = await this.rpc("tryon_create_job", {
      p_row: {
        ...recordToRow(record),
        consent_checks: record.consentChecks,
        device_credential_hash: record.deviceCredentialHash,
      },
    });
    // RPC returns { created, consent_required?, marker_missing?,
    // device_credential_required?, job }
    return {
      created: out?.created === true,
      consentRequired: out?.consent_required === true,
      markerMissing: out?.marker_missing === true,
      deviceCredentialRequired: out?.device_credential_required === true,
      record: rowToRecord(out?.job ?? null),
    };
  }

  // --------------------------------------------------- device binding
  async enrollDevice({ deviceIdHash, credentialHash, nowMs }) {
    const out = await this.rpc("tryon_enroll_device", {
      p_device_id_hash: deviceIdHash, p_credential_hash: credentialHash,
      p_now_ms: nowMs,
    });
    return {
      enrolled: out?.enrolled === true,
      conflict: out?.conflict === true,
    };
  }

  async verifyDeviceCredential({ deviceIdHash, credentialHash }) {
    if (!credentialHash) return false;
    const out = await this.rpc("tryon_verify_device", {
      p_device_id_hash: deviceIdHash, p_credential_hash: credentialHash,
    });
    return out === true;
  }

  async transition(id, fromStates, patch, guard = null) {
    const cleanPatch = {};
    for (const [k, v] of Object.entries(patch))
      if (PATCH_FIELDS.has(k)) cleanPatch[k] = v;
    if (Object.keys(cleanPatch).length === 0) throw new Error("empty patch");
    const row = await this.rpc("tryon_transition", {
      p_public_id: id,
      p_from: fromStates,
      p_patch: cleanPatch,
      p_claim_id: guard?.claimId ?? null,
      p_lease_valid_at_ms: guard?.leaseValidAt ?? null,
      p_lease_equals_at_ms: guard?.leaseEqualsAt ?? null,
    });
    return rowToRecord(row ?? null);
  }

  /** Atomic claim via dedicated RPC (queued + unexpired +
   *  attempts below the cap only). */
  async claim(id, claimId, nowMs, leaseMs, maxAttempts = 3) {
    const row = await this.rpc("tryon_claim", {
      p_public_id: id,
      p_claim_id: claimId,
      p_now_ms: nowMs,
      p_lease_ms: leaseMs,
      p_max_attempts: maxAttempts,
    });
    return rowToRecord(row ?? null);
  }

  /** Atomic claim-next via dedicated RPC: oldest claimable queued
   *  record, or null when the queue has nothing claimable. */
  async claimNext(claimId, nowMs, leaseMs, maxAttempts = 3) {
    const row = await this.rpc("tryon_claim_next", {
      p_claim_id: claimId,
      p_now_ms: nowMs,
      p_lease_ms: leaseMs,
      p_max_attempts: maxAttempts,
    });
    return rowToRecord(row ?? null);
  }

  /** Atomic lease renewal via dedicated RPC: current claim
   *  generation + still-valid lease only, never revives expired. */
  async renewLease(id, claimId, nowMs, leaseMs) {
    const row = await this.rpc("tryon_renew_lease", {
      p_public_id: id,
      p_claim_id: claimId,
      p_now_ms: nowMs,
      p_lease_ms: leaseMs,
    });
    return rowToRecord(row ?? null);
  }

  async listQueued(limit = 50) {
    const rows = await this.select(
      "tryon_jobs",
      `select=${JOB_COLUMNS}&status=eq.queued&order=created_at_ms.asc&limit=${Math.min(limit, 50)}`,
    );
    return (rows ?? []).map(rowToRecord);
  }

  async listSweepCandidates(nowMs, { queuedTtlMs, resultTtlMs, maxAttempts = 3 }) {
    // Bounded, oldest-updated first; exact time rules re-checked by
    // the handler per record. PostgREST or-filter mirrors the SQL
    // adapters' sweep predicate.
    const or = [
      `pending_delete_keys.neq.[]`,
      `and(status.eq.queued,created_at_ms.lte.${nowMs - queuedTtlMs})`,
      `and(status.eq.queued,attempts.gte.${maxAttempts})`,
      `and(status.eq.claimed,lease_until_ms.lte.${nowMs})`,
      `and(status.eq.result_ready,result_ready_at_ms.lte.${nowMs - resultTtlMs})`,
    ].join(",");
    const rows = await this.select(
      "tryon_jobs",
      `select=${JOB_COLUMNS}&or=(${encodeURIComponent(or)})&order=updated_at_ms.asc,public_id.asc&limit=200`,
    );
    return (rows ?? []).map(rowToRecord);
  }

  async listJobsByDevice(deviceIdHash) {
    const rows = await this.select(
      "tryon_jobs",
      `select=${JOB_COLUMNS}&device_id_hash=eq.${encodeURIComponent(deviceIdHash)}` +
        `&status=in.(queued,claimed,result_ready)&order=created_at_ms.asc&limit=50`,
    );
    return (rows ?? []).map(rowToRecord);
  }

  // -------------------------------------------------- pending deletes
  async addPendingDeletes(keys, nowMs, reason = "delete_failed") {
    if (keys.length === 0) return;
    for (const key of keys)
      if (!isAllowedObjectPath(key)) throw new Error("pending delete path not whitelisted");
    await this.rpc("tryon_upsert_pending_deletes", {
      p_paths: keys, p_now_ms: nowMs, p_reason: reason,
    });
  }

  async listPendingDeletes(limit = 200) {
    // Read-only peek for tests/audits via claim with an immediate
    // lease is NOT safe; the sweep uses claimPendingDeletes. This
    // legacy shape is kept only as a claim with a fresh token.
    return this.claimPendingDeletes(limit, Date.now(), crypto.randomUUID());
  }

  /** Atomically claim due pending deletes under a lease token. */
  async claimPendingDeletes(limit = 200, nowMs = Date.now(), claimToken, leaseMs = 5 * 60 * 1000) {
    const rows = await this.rpc("tryon_claim_pending_deletes", {
      p_limit: Math.min(limit, 200), p_now_ms: nowMs,
      p_claim_token: claimToken, p_lease_ms: leaseMs,
    });
    return (rows ?? []).map((r) => ({
      key: r.path,
      createdAt: Number(r.created_at_ms),
      lastAttemptAt: Number(r.last_attempt_at_ms),
      attempts: r.attempts,
      nextRetryAt: r.next_retry_at_ms == null ? null : Number(r.next_retry_at_ms),
    }));
  }

  async removePendingDeletes(keys, claimToken = null) {
    if (keys.length === 0) return;
    await this.rpc("tryon_complete_pending_deletes", {
      p_paths: keys, p_claim_token: claimToken, p_now_ms: Date.now(),
    });
  }

  // ---------------------------------------------------------- consent
  /** False when the grant is stale (not newer than a revocation). */
  async grantConsent({ deviceIdHash, scope, version, nowMs, credentialHash }) {
    const out = await this.rpc("tryon_grant_consent", {
      p_device_id_hash: deviceIdHash, p_scope: scope,
      p_version: version, p_now_ms: nowMs, p_credential_hash: credentialHash,
    });
    return out === true;
  }

  /** { revokedScopes, staleScopes }: a stale revocation (older than
   *  the current grant) revokes nothing and must not trigger cleanup. */
  async revokeConsent({ deviceIdHash, scope = null, nowMs, credentialHash }) {
    const out = await this.rpc("tryon_revoke_consent", {
      p_device_id_hash: deviceIdHash, p_scope: scope, p_now_ms: nowMs,
      p_credential_hash: credentialHash,
    });
    return {
      revokedScopes: out?.revoked_scopes ?? [],
      staleScopes: out?.stale_scopes ?? [],
      deviceCredentialRequired: out?.device_credential_required === true,
    };
  }

  async checkConsent({ deviceIdHash, scope, version, credentialHash }) {
    const out = await this.rpc("tryon_check_consent", {
      p_device_id_hash: deviceIdHash, p_scope: scope, p_version: version,
      p_credential_hash: credentialHash ?? null,
    });
    return out === true;
  }

  // ------------------------------------------------------------ usage
  /** Atomic daily hard-stop reservation; false means over the cap. */
  async reserveUsage({ day, jobs, bytes, maxJobs, maxBytes }) {
    const out = await this.rpc("tryon_reserve_usage", {
      p_day: day, p_jobs: jobs, p_bytes: bytes,
      p_max_jobs: maxJobs, p_max_bytes: maxBytes,
    });
    return out === true;
  }

  /** Read-only daily usage for the health check (#402); never writes. */
  async readUsage(day) {
    const rows = await this.select(
      "tryon_usage_daily",
      `select=jobs,bytes&day=eq.${encodeURIComponent(day)}&limit=1`,
    );
    const row = rows?.[0] ?? null;
    return { jobs: Number(row?.jobs ?? 0), bytes: Number(row?.bytes ?? 0) };
  }

  // ----------------------------------------------------------- markers
  async createMarker(marker) {
    if (!isAllowedObjectPath(marker.key)) throw new Error("marker path not whitelisted");
    const out = await this.rpc("tryon_create_marker", {
      p_marker: {
        marker_id: marker.markerId,
        device_id_hash: marker.deviceIdHash,
        role: marker.role,
        sha256: marker.sha256,
        size_bytes: marker.size,
        content_type: marker.contentType,
        object_path: marker.key,
        consent_version: marker.consentVersion,
        created_at_ms: marker.createdAt,
        expires_at_ms: marker.expiresAt,
        device_credential_hash: marker.deviceCredentialHash ?? null,
      },
    });
    return {
      created: out?.created === true,
      conflict: out?.conflict === true,
      consentRequired: out?.consent_required === true,
      deviceCredentialRequired: out?.device_credential_required === true,
      previousKey: out?.previous_path ?? null,
      marker: markerRowToMarker(out?.marker ?? null),
    };
  }

  async getMarker(markerId) {
    const rows = await this.select(
      "photo_markers",
      `select=marker_id,device_id_hash,role,sha256,size_bytes,content_type,object_path,status,consent_version,created_at_ms,expires_at_ms` +
        `&marker_id=eq.${encodeURIComponent(markerId)}&limit=1`,
    );
    return markerRowToMarker(rows?.[0] ?? null);
  }

  async listMarkersByDevice(deviceIdHash) {
    const rows = await this.select(
      "photo_markers",
      `select=marker_id,device_id_hash,role,sha256,size_bytes,content_type,object_path,status,consent_version,created_at_ms,expires_at_ms` +
        `&device_id_hash=eq.${encodeURIComponent(deviceIdHash)}&status=eq.active&limit=200`,
    );
    return (rows ?? []).map(markerRowToMarker);
  }

  async listExpiredMarkers(nowMs, limit = 200) {
    const rows = await this.select(
      "photo_markers",
      `select=marker_id,device_id_hash,role,sha256,size_bytes,content_type,object_path,status,consent_version,created_at_ms,expires_at_ms` +
        `&or=(status.in.(revoked,expired),and(status.eq.active,expires_at_ms.lte.${nowMs}))` +
        `&order=expires_at_ms.asc&limit=${Math.min(limit, 200)}`,
    );
    return (rows ?? []).map(markerRowToMarker);
  }

  /** Revoke (device-checked when deviceIdHash given). Returns
   *  { marker, deletablePath } - deletablePath is set only when no
   *  non-terminal job still references the marker. */
  async revokeMarker(markerId, deviceIdHash, nowMs) {
    const out = await this.rpc("tryon_revoke_marker", {
      p_marker_id: markerId, p_device_id_hash: deviceIdHash, p_now_ms: nowMs,
    });
    if (!out?.marker) return null;
    return { marker: markerRowToMarker(out.marker), deletablePath: out.deletable_path ?? null };
  }

  async expireMarker(markerId, nowMs) {
    const out = await this.rpc("tryon_expire_marker", {
      p_marker_id: markerId, p_now_ms: nowMs,
    });
    if (!out?.marker) return null;
    return { marker: markerRowToMarker(out.marker), deletablePath: out.deletable_path ?? null };
  }

  async removeMarkerRecord(markerId) {
    // Only after the caller confirmed the object is gone. The RPC
    // refuses active markers and clears the pending-delete row for
    // the marker path in the same transaction, so marker metadata
    // (device hash, photo hash, object path) does not outlive the
    // cached photo.
    const out = await this.rpc("tryon_remove_marker_record", {
      p_marker_id: markerId,
    });
    return out === true;
  }

  // ------------------------------------------- config codes (#645)
  // Only HMACs and AES-GCM ciphertext cross this boundary; plaintext
  // codes and plaintext config never reach Supabase. Atomicity
  // (revoke-old + insert, rate counting + redeem state) lives in
  // the RPC transactions in supabase/schema.sql.
  async createConfigCode({ id, qrHash, shortHash, ciphertext,
      cryptoKeyVersion, createdAtMs, expiresAtMs }) {
    assertConfigCodeHash(qrHash);
    assertConfigCodeHash(shortHash);
    if (typeof ciphertext !== "string" || ciphertext.length === 0 ||
        ciphertext.length > 128 * 1024)
      throw new Error("config ciphertext shape");
    const out = await this.rpc("tryon_create_config_code", {
      p_id: id, p_qr_hash: qrHash, p_short_hash: shortHash,
      p_ciphertext: ciphertext, p_crypto_key_version: cryptoKeyVersion,
      p_created_ms: createdAtMs, p_expires_ms: expiresAtMs,
    });
    return {
      status: out?.status ?? "error",
      id: out?.id ?? null,
      expiresAtMs: out?.expires_at_ms == null ? null : Number(out.expires_at_ms),
      revokedCount: out?.revoked_count ?? 0,
    };
  }

  async redeemConfigCode({ kind, codeHashes, idempotencyHashes, nowMs,
      minuteBucketMs, dayBucketMs, minuteLimit, dayLimit,
      retryWindowMs, maxRedeemCount }) {
    if (kind !== "qr" && kind !== "short") throw new Error("config code kind");
    for (const hash of codeHashes) assertConfigCodeHash(hash);
    for (const hash of Object.values(idempotencyHashes))
      assertConfigCodeHash(hash);
    const out = await this.rpc("tryon_redeem_config_code", {
      p_kind: kind, p_code_hashes: codeHashes,
      p_idempotency_hashes: idempotencyHashes, p_now_ms: nowMs,
      p_minute_bucket_ms: minuteBucketMs, p_day_bucket_ms: dayBucketMs,
      p_minute_limit: minuteLimit, p_day_limit: dayLimit,
      p_retry_window_ms: retryWindowMs, p_max_redeem_count: maxRedeemCount,
    });
    return {
      status: out?.status ?? "error",
      recordId: out?.record_id ?? null,
      ciphertext: out?.ciphertext ?? null,
      cryptoKeyVersion: out?.crypto_key_version ?? null,
      redeemCount: out?.redeem_count ?? null,
    };
  }

  async logConfigCodeEvent({ eventType, kind, recordId, outcome, reason, atMs }) {
    await this.rpc("tryon_log_config_code_event", {
      p_event_type: eventType, p_kind: kind, p_record_id: recordId,
      p_outcome: outcome, p_reason: reason, p_at_ms: atMs,
    });
  }

  async statusConfigCode({ kind, codeHashes, nowMs }) {
    if (kind !== "qr" && kind !== "short") throw new Error("config code kind");
    for (const hash of codeHashes) assertConfigCodeHash(hash);
    const out = await this.rpc("tryon_config_code_status",
  "tryon_log_config_code_event", {
      p_kind: kind, p_code_hashes: codeHashes, p_now_ms: nowMs,
    });
    const num = (v) => (v == null ? null : Number(v));
    return {
      status: out?.status ?? "error", state: out?.state ?? null,
      recordId: out?.record_id ?? null,
      createdAtMs: num(out?.created_at_ms), expiresAtMs: num(out?.expires_at_ms),
      redeemedAtMs: num(out?.redeemed_at_ms), revokedAtMs: num(out?.revoked_at_ms),
      redeemCount: out?.redeem_count ?? null,
    };
  }

  async resetConfigCodeRate({ kind, minuteBucketMs, dayBucketMs }) {
    if (!["qr", "short", "all"].includes(kind))
      throw new Error("config code kind");
    const out = await this.rpc("tryon_reset_config_code_rate", {
      p_kind: kind, p_minute_bucket_ms: minuteBucketMs,
      p_day_bucket_ms: dayBucketMs,
    });
    return { status: out?.status ?? "error", deleted: out?.deleted ?? 0 };
  }

  async purgeConfigCodes({ nowMs, retryWindowMs }) {
    const out = await this.rpc("tryon_purge_config_codes", {
      p_now_ms: nowMs, p_retry_window_ms: retryWindowMs,
    });
    return typeof out === "number" ? out : 0;
  }

  // ------------------------------------------------------------- audit
  async addAudit({ action, jobId = null, actorRole, nowMs }) {
    // Explicit single-table insert; audit rows carry no paths, no
    // marker ids, no tokens, no photo metadata.
    await this.rest("tryon_audit", {
      method: "POST",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({
        action, job_public_id: jobId, actor_role: actorRole, created_at_ms: nowMs,
      }),
    });
  }

  async purgeAudit(beforeMs) {
    const out = await this.rpc("tryon_purge_audit", { p_before_ms: beforeMs });
    return typeof out === "number" ? out : 0;
  }

  // ----------------------------------------------------------- objects
  objectUrl(path) {
    if (!isAllowedObjectPath(path)) throw new Error("object path not whitelisted");
    return `${this.base}/storage/v1/object/${SUPABASE_BUCKET}/${path}`;
  }

  async putObject(key, bytes, contentType) {
    const res = await this.fetch(this.objectUrl(key), {
      method: "POST",
      headers: this.headers({
        "content-type": contentType,
        "x-upsert": "true", // content-addressed key: same bytes, idempotent
        "cache-control": "no-store",
      }),
      body: bytes,
    });
    if (!res.ok) throw new Error(`supabase storage put ${res.status}`);
  }

  async getObject(key) {
    const res = await this.fetch(this.objectUrl(key), {
      method: "GET",
      headers: this.headers(),
    });
    if (res.status === 404) return null;
    if (!res.ok) throw new Error(`supabase storage get ${res.status}`);
    return {
      bytes: new Uint8Array(await res.arrayBuffer()),
      contentType: res.headers.get("content-type") ?? "application/octet-stream",
    };
  }

  async deleteObject(key) {
    const res = await this.fetch(this.objectUrl(key), {
      method: "DELETE",
      headers: this.headers(),
    });
    if (res.status === 404) return; // already gone: deletion goal met
    if (!res.ok) throw new Error(`supabase storage delete ${res.status}`);
  }

  async hasObject(key) {
    const res = await this.fetch(this.objectUrl(key), {
      method: "HEAD",
      headers: this.headers(),
    });
    if (res.status === 404) return false;
    if (!res.ok) throw new Error(`supabase storage head ${res.status}`);
    return true;
  }
}
