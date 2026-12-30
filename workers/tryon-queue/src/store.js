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
//                                      leaseValidAt, leaseEqualsAt? }
//                                      additionally requires the stored
//                                      claimId to match and the lease to
//                                      still be unexpired at leaseValidAt
//                                      (and, when leaseEqualsAt is given,
//                                      exactly equal to it: the snapshot
//                                      lease generation), in the same
//                                      atomic update, so a previous
//                                      claimer whose lease expired and
//                                      was re-claimed by someone else can
//                                      never advance the request, and a
//                                      stale sweep snapshot cannot recover
//                                      a claim that has since renewed.
//   claim(id, claimId, nowMs, leaseMs, maxAttempts)
//                                   -> record | null (queued + unexpired
//                                      + attempts < maxAttempts only)
//   claimNext(claimId, nowMs, leaseMs, maxAttempts)
//                                   -> record | null (oldest claimable
//                                      queued, same atomic claim)
//   renewLease(id, claimId, nowMs, leaseMs)
//                                   -> record | null (claimed by exactly
//                                      this claimId, lease still valid;
//                                      extends leaseExpiresAt, attempts
//                                      unchanged; never revives expired)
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

// ------------------------------------------------- transition field rules
// Shared by Memory / DO / D1 (the Supabase SQL enforces the same table
// in tryon_transition). Generic transitions may never claim
// (queued -> claimed is tryon_claim / store.claim only, so attempts +
// lease are set atomically), may never rewrite the device binding,
// and same-status patches are limited to pending-delete tracking
// (plus terminal metadata scrub). markerRefs is always derived from
// inputs, never taken from the caller.
const TERMINAL_STATUSES = new Set(["done", "failed", "cancelled", "expired"]);
const TRANSITION_EDGES = {
  // queued -> failed is the attempts-cap system fail (#444 slice A):
  // a queued record already at the cap fails terminally on sweep /
  // lazy recovery instead of waiting out the 7-day TTL. Operator
  // fail still requires holding a claim (handler-enforced).
  queued: new Set(["cancelled", "expired", "failed"]),
  claimed: new Set(["queued", "result_ready", "failed", "cancelled", "expired"]),
  result_ready: new Set(["done", "cancelled", "expired"]),
  done: new Set(), failed: new Set(), cancelled: new Set(), expired: new Set(),
};
export function deriveMarkerRefs(inputs) {
  return [...new Set((inputs ?? []).map((i) => i?.markerId).filter(Boolean))];
}
/** Returns a sanitized patch, or null when the edge/fields are illegal. */
export function validateTransitionPatch(current, patch) {
  if (!current || !patch || typeof patch !== "object") return null;
  const target = patch.status ?? current.status;
  const keys = Object.keys(patch);
  if ("deviceIdHash" in patch && patch.deviceIdHash !== current.deviceIdHash)
    return null;
  if ("jobSecretHash" in patch) return null;
  let allowed;
  if (target === current.status) {
    allowed = TERMINAL_STATUSES.has(current.status)
      ? new Set(["status", "pendingDeleteKeys", "updatedAt", "inputs",
          "result", "meta", "markerRefs", "consentVersion", "claimId",
          "failReason", "leaseExpiresAt"])
      : new Set(["status", "pendingDeleteKeys", "updatedAt"]);
  } else {
    if (!TRANSITION_EDGES[current.status]?.has(target)) return null;
    if (target === "queued")
      allowed = new Set(["status", "claimedAt", "leaseExpiresAt", "claimId", "updatedAt"]);
    else if (target === "result_ready")
      allowed = new Set(["status", "resultReadyAt", "leaseExpiresAt", "inputs", "result", "updatedAt"]);
    else // terminal scrub
      allowed = new Set(["status", "inputs", "result", "meta", "markerRefs",
        "consentVersion", "leaseExpiresAt", "claimId", "failReason", "updatedAt"]);
  }
  if (keys.some((k) => !allowed.has(k))) return null;
  // Claim generation can only be cleared (requeue/terminal), never
  // assigned or rotated by a generic transition.
  if ("claimId" in patch && patch.claimId !== null &&
      patch.claimId !== current.claimId) return null;
  if ("claimedAt" in patch && patch.claimedAt !== null) return null;
  if ("leaseExpiresAt" in patch && patch.leaseExpiresAt !== null) return null;
  const clean = { ...patch };
  delete clean.deviceIdHash;
  if ("inputs" in clean) clean.markerRefs = deriveMarkerRefs(clean.inputs);
  else if ("markerRefs" in clean &&
      JSON.stringify(clean.markerRefs) !== JSON.stringify(deriveMarkerRefs(current.inputs)))
    return null;
  return clean;
}

/** In-memory adapter. Used by tests; also usable for local `wrangler dev`
 *  smoke checks. NOT for production: data dies with the isolate. */
export class MemoryStore {
  constructor() {
    this.records = new Map();
    this.objects = new Map(); // key -> { bytes, contentType }
    this.pendingDeletes = new Map(); // key -> { key, createdAt, lastAttemptAt, attempts }
    // Extended surface (consent / markers / usage / audit), mirroring
    // the Supabase adapter so handler behaviour is testable locally.
    // DO+KV and D1+R2 adapters do not implement these yet; the handler
    // fails closed (503) for marker/consent features on those stores.
    this.devices = new Map(); // deviceIdHash -> { credentialHash, createdAt }
    this.consents = new Map(); // `${deviceIdHash}:${scope}` -> row
    this.markers = new Map(); // markerId -> marker
    this.usage = new Map(); // day -> { jobs, bytes }
    this.audit = [];
    // Config redemption codes (#645): id -> record holding only code
    // HMACs, the AES-GCM ciphertext and lifecycle fields; rate
    // buckets keyed `${kind}:${window}:${bucketStartMs}`.
    this.configCodes = new Map();
    this.configCodeRate = new Map();
    this.configCodeEvents = []; // #680 ledger + attempt log (hashes only)
    this.supportsConsent = true;
    this.supportsMarkers = true;
    this.supportsUsage = true;
    this.supportsAudit = true;
    this.supportsDeviceCredential = true;
    this.supportsConfigCodes = true;
  }

  // Device credential binding (P0): the App generates a random
  // per-device secret and enrolls it once; only its SHA-256 is stored,
  // bound to the deviceId hash. First enrollment wins: re-enrolling
  // the same secret is idempotent, a different secret for an enrolled
  // deviceId is a conflict and never overwrites. Knowing a deviceId
  // (plus the shared APP_TOKEN) is therefore not enough to consent,
  // revoke, use markers or touch jobs for that device.
  async enrollDevice({ deviceIdHash, credentialHash, nowMs }) {
    const existing = this.devices.get(deviceIdHash);
    if (existing)
      return existing.credentialHash === credentialHash
        ? { enrolled: true, conflict: false }
        : { enrolled: false, conflict: true };
    this.devices.set(deviceIdHash, { credentialHash, createdAt: nowMs });
    return { enrolled: true, conflict: false };
  }

  async verifyDeviceCredential({ deviceIdHash, credentialHash }) {
    const existing = this.devices.get(deviceIdHash);
    return !!existing && !!credentialHash &&
      existing.credentialHash === credentialHash;
  }

  credentialOk(deviceIdHash, credentialHash) {
    const existing = this.devices.get(deviceIdHash);
    return !!existing && !!credentialHash &&
      existing.credentialHash === credentialHash;
  }

  async get(id) {
    return clone(this.records.get(id) ?? null);
  }

  consentValid({ deviceIdHash, scope, version, required = true }) {
    const row = this.consents.get(`${deviceIdHash}:${scope}`);
    if (!row) return !required;
    return !row.revokedAt && row.version === version;
  }

  // No await between check and set: the critical section is synchronous,
  // so concurrent creates for the same id cannot both win. Consent and
  // marker references are re-validated inside the same section: a
  // revocation that landed after the handler's pre-check (but before
  // this create) must not leave a live job behind, and a marker that
  // was revoked/expired in between must not be referenced by a new job.
  async create(record) {
    const { consentChecks = [], deviceCredentialHash = null, ...rest } = record;
    // Initial state is forced here (mirrors SQL): a caller-supplied
    // status/claim/lease/result can never create a pre-claimed or
    // pre-finished job, and markerRefs is derived from inputs.
    const stored = {
      ...rest, status: "queued", claimedAt: null, leaseExpiresAt: null,
      claimId: null, resultReadyAt: null, result: null, failReason: null,
      attempts: 0, pendingDeleteKeys: [],
      markerRefs: deriveMarkerRefs(rest.inputs),
    };
    const existing = this.records.get(record.id);
    if (record.deviceIdHash &&
        !this.credentialOk(record.deviceIdHash, deviceCredentialHash))
      return {
        created: false, deviceCredentialRequired: true,
        record: clone(existing ?? null),
      };
    // Consent checks must be complete: exactly the queue check (when
    // a device is bound) plus one required check per marker role in
    // the inputs. An empty/partial list is refused, never waved
    // through (mirrors tryon_create_job deriving the required set).
    const requiredScopes = new Set();
    if (record.deviceIdHash) requiredScopes.add("queue");
    for (const input of stored.inputs ?? [])
      if (input.markerId) requiredScopes.add(`marker_${input.role}`);
    const checkScopes = consentChecks.map((c) => c.scope);
    const checksComplete =
      checkScopes.length === requiredScopes.size &&
      checkScopes.every((scope) => requiredScopes.has(scope)) &&
      consentChecks.every((c) =>
        c.scope === "queue" || c.required === true);
    const consentOk = checksComplete && consentChecks.every((check) =>
      this.consentValid({ deviceIdHash: record.deviceIdHash, ...check }));
    if (existing) {
      const live = ["queued", "claimed", "result_ready"].includes(existing.status);
      if (live && !consentOk)
        return { created: false, consentRequired: true, record: clone(existing) };
      return { created: false, record: clone(existing) };
    }
    if (!consentOk)
      return { created: false, consentRequired: true, record: null };
    for (const input of stored.inputs ?? []) {
      if (!input.markerId) continue;
      const marker = this.markers.get(input.markerId);
      const usable = marker && marker.status === "active" &&
        marker.expiresAt > stored.createdAt &&
        marker.deviceIdHash === stored.deviceIdHash &&
        marker.role === input.role && marker.sha256 === input.sha256;
      if (!usable)
        return { created: false, markerMissing: true, record: null };
    }
    this.records.set(record.id, clone(stored));
    return { created: true, record: clone(stored) };
  }

  // Atomic claim mirroring the Supabase RPC: queued only, attempts
  // increments in the same synchronous section. A queued record whose
  // attempts already reached the cap is never claimed again; sweep /
  // lazy recovery turns it failed instead (see index.js applyTimeRules).
  async claim(id, claimId, nowMs, leaseMs, maxAttempts = 3) {
    const current = this.records.get(id);
    if (!current || current.status !== "queued") return null;
    if (current.createdAt + 7 * 24 * 60 * 60 * 1000 <= nowMs) return null;
    if ((current.attempts ?? 0) >= maxAttempts) return null;
    const next = {
      ...clone(current), status: "claimed", claimedAt: nowMs, claimId,
      leaseExpiresAt: nowMs + leaseMs, updatedAt: nowMs,
      attempts: (current.attempts ?? 0) + 1,
    };
    this.records.set(id, next);
    return clone(next);
  }

  // Atomic claim-next: oldest claimable queued record (FIFO by
  // createdAt, id tiebreak) in the same synchronous section, so two
  // concurrent claim-next calls can never take the same record.
  async claimNext(claimId, nowMs, leaseMs, maxAttempts = 3) {
    const candidate = [...this.records.values()]
      .filter((r) => r.status === "queued" &&
        r.createdAt + 7 * 24 * 60 * 60 * 1000 > nowMs &&
        (r.attempts ?? 0) < maxAttempts)
      .sort((a, b) => a.createdAt - b.createdAt || (a.id < b.id ? -1 : 1))[0];
    if (!candidate) return null;
    return this.claim(candidate.id, claimId, nowMs, leaseMs, maxAttempts);
  }

  // Atomic lease renewal: only the current claim generation with a
  // still-valid lease may extend it. An expired lease is never
  // revived here; recovery (requeue / attempts-exhausted fail) owns it.
  async renewLease(id, claimId, nowMs, leaseMs) {
    const current = this.records.get(id);
    if (!current || current.status !== "claimed" || !claimId ||
        current.claimId !== claimId ||
        current.leaseExpiresAt == null || current.leaseExpiresAt <= nowMs)
      return null;
    const next = {
      ...clone(current),
      leaseExpiresAt: nowMs + leaseMs, updatedAt: nowMs,
    };
    this.records.set(id, next);
    return clone(next);
  }

  // Synchronous critical section, same reasoning as create(). The guard
  // check is inside the same section: status + claimId + unexpired lease
  // must all match at the moment the patch is applied.
  async transition(id, fromStates, patch, guard = null) {
    const current = this.records.get(id);
    if (!current || !fromStates.includes(current.status)) return null;
    const clean = validateTransitionPatch(current, patch);
    if (!clean) return null;
    if (guard) {
      if (!guard.claimId || current.claimId !== guard.claimId) return null;
      if (current.leaseExpiresAt == null ||
          current.leaseExpiresAt <= guard.leaseValidAt) return null;
      if (guard.leaseEqualsAt != null &&
          current.leaseExpiresAt !== guard.leaseEqualsAt) return null;
    }
    const next = { ...clone(current), ...clone(clean) };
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

  async listSweepCandidates(nowMs, { queuedTtlMs, resultTtlMs, maxAttempts = 3 }) {
    return [...this.records.values()]
      .filter(
        (r) =>
          (r.pendingDeleteKeys?.length ?? 0) > 0 ||
          (r.status === "queued" && r.createdAt + queuedTtlMs <= nowMs) ||
          (r.status === "queued" && (r.attempts ?? 0) >= maxAttempts) ||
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
        existing.claimToken = null;
        existing.claimUntil = null;
      } else {
        this.pendingDeletes.set(key, {
          key, createdAt: nowMs, lastAttemptAt: nowMs, attempts: 1,
          claimToken: null, claimUntil: null,
        });
      }
    }
  }

  async listPendingDeletes(limit = 200) {
    const liveMarkerKeys = new Set([...this.markers.values()]
      .filter((m) => m.status === "active").map((m) => m.key));
    return [...this.pendingDeletes.values()]
      .filter((entry) => !liveMarkerKeys.has(entry.key))
      .sort((a, b) =>
        a.lastAttemptAt - b.lastAttemptAt ||
        a.createdAt - b.createdAt ||
        (a.key < b.key ? -1 : 1))
      .slice(0, limit)
      .map(clone);
  }

  async removePendingDeletes(keys, claimToken = null) {
    for (const key of keys) {
      const entry = this.pendingDeletes.get(key);
      // Conditional completion: a stale consumer whose claim expired
      // (and was re-claimed / re-added) cannot complete the new row.
      if (entry && claimToken && entry.claimToken !== claimToken) continue;
      this.pendingDeletes.delete(key);
    }
  }

  /** Atomically claim due pending deletes under a lease token, so two
   *  sweeps never delete the same path concurrently and a stale
   *  consumer cannot complete a re-added row. Object paths are unique
   *  per upload generation, so a claimed path is never re-uploaded. */
  async claimPendingDeletes(limit = 200, nowMs = Date.now(), claimToken, leaseMs = 5 * 60 * 1000) {
    const liveMarkerKeys = new Set([...this.markers.values()]
      .filter((m) => m.status === "active").map((m) => m.key));
    const due = [...this.pendingDeletes.values()]
      .filter((entry) => !liveMarkerKeys.has(entry.key) &&
        (entry.claimUntil == null || entry.claimUntil <= nowMs))
      .sort((a, b) =>
        a.lastAttemptAt - b.lastAttemptAt ||
        a.createdAt - b.createdAt ||
        (a.key < b.key ? -1 : 1))
      .slice(0, limit);
    for (const entry of due) {
      entry.claimToken = claimToken;
      entry.claimUntil = nowMs + leaseMs;
    }
    return due.map(clone);
  }

  // ------------------------------------------------ extended surface
  async listJobsByDevice(deviceIdHash) {
    return [...this.records.values()]
      .filter((r) => r.deviceIdHash === deviceIdHash &&
        ["queued", "claimed", "result_ready"].includes(r.status))
      .sort((a, b) => a.createdAt - b.createdAt)
      .map(clone);
  }

  // Grant/revoke carry the request-start timestamp. A grant that was
  // already in flight when a revocation landed (its timestamp is not
  // newer than the revocation) must not resurrect consent; likewise a
  // stale revocation must not overwrite a newer grant. Revoking a
  // scope with no row writes a tombstone so an older in-flight grant
  // cannot create consent after the revocation.
  async grantConsent({ deviceIdHash, scope, version, nowMs, credentialHash }) {
    if (!this.credentialOk(deviceIdHash, credentialHash)) return false;
    const key = `${deviceIdHash}:${scope}`;
    const existing = this.consents.get(key);
    if (existing?.revokedAt != null && nowMs <= existing.revokedAt) return false;
    if (existing && existing.revokedAt == null && nowMs < existing.grantedAt)
      return false;
    this.consents.set(key, {
      deviceIdHash, scope, version, grantedAt: nowMs, revokedAt: null,
    });
    return true;
  }

  async revokeConsent({ deviceIdHash, scope = null, nowMs, credentialHash }) {
    if (!this.credentialOk(deviceIdHash, credentialHash))
      return { revokedScopes: [], staleScopes: [], deviceCredentialRequired: true };
    const scopes = scope ? [scope] : ["queue", "marker_person", "marker_item"];
    const revokedScopes = [];
    const staleScopes = [];
    for (const oneScope of scopes) {
      const key = `${deviceIdHash}:${oneScope}`;
      const row = this.consents.get(key);
      if (!row) {
        this.consents.set(key, {
          deviceIdHash, scope: oneScope, version: 0,
          grantedAt: 0, revokedAt: nowMs,
        });
        revokedScopes.push(oneScope);
      } else if (row.revokedAt != null) {
        if (nowMs > row.revokedAt) row.revokedAt = nowMs;
        revokedScopes.push(oneScope);
      } else if (row.grantedAt > nowMs) {
        staleScopes.push(oneScope);
      } else {
        row.revokedAt = nowMs;
        revokedScopes.push(oneScope);
      }
    }
    return { revokedScopes, staleScopes };
  }

  async checkConsent({ deviceIdHash, scope, version, credentialHash }) {
    if (credentialHash !== undefined &&
        !this.credentialOk(deviceIdHash, credentialHash)) return false;
    const row = this.consents.get(`${deviceIdHash}:${scope}`);
    return !!row && !row.revokedAt && row.version === version;
  }

  // Synchronous check-and-add: concurrent reservations cannot both
  // pass the cap (same critical-section reasoning as create()).
  async reserveUsage({ day, jobs, bytes, maxJobs, maxBytes }) {
    if (!(jobs >= 0) || !(bytes >= 0) || !(maxJobs > 0) || !(maxBytes > 0))
      return false;
    const cur = this.usage.get(day) ?? { jobs: 0, bytes: 0 };
    if (cur.jobs + jobs > maxJobs || cur.bytes + bytes > maxBytes) return false;
    this.usage.set(day, { jobs: cur.jobs + jobs, bytes: cur.bytes + bytes });
    return true;
  }

  /** Read-only daily usage for the health check (#402); never writes. */
  async readUsage(day) {
    const cur = this.usage.get(day) ?? { jobs: 0, bytes: 0 };
    return { jobs: cur.jobs, bytes: cur.bytes };
  }

  // Marker creation validates its namespace consent inside the same
  // synchronous section as the insert/reactivation, so a revocation
  // racing the upload cannot leave a live cached photo behind.
  async createMarker(marker) {
    const { deviceCredentialHash = null, ...markerRest } = marker;
    marker = markerRest;
    const existing = this.markers.get(marker.markerId);
    if (!this.credentialOk(marker.deviceIdHash, deviceCredentialHash))
      return {
        created: false, conflict: false, consentRequired: false,
        deviceCredentialRequired: true, marker: clone(existing ?? null),
      };
    const consentOk = this.consentValid({
      deviceIdHash: marker.deviceIdHash,
      scope: `marker_${marker.role}`,
      version: marker.consentVersion,
      required: true,
    });
    if (!consentOk)
      return {
        created: false, conflict: false, consentRequired: true,
        marker: clone(existing ?? null),
      };
    if (!(marker.expiresAt > marker.createdAt))
      return { created: false, conflict: true, marker: clone(existing ?? null) };
    if (existing) {
      const same = existing.deviceIdHash === marker.deviceIdHash &&
        existing.sha256 === marker.sha256 && existing.role === marker.role;
      if (!same) return { created: false, conflict: true, marker: clone(existing) };
      // A deletion already in flight for this object (pending outbox
      // row) owns the path until the row is removed; reactivating now
      // could let that deletion remove the live object. The caller
      // retries after the sweep finishes.
      if (existing.status !== "active" && this.pendingDeletes.has(existing.key))
        return { created: false, conflict: true, marker: clone(existing) };
      // Re-uploading the same photo bytes under the same marker
      // reactivates an expired/revoked marker and refreshes its TTL:
      // the App re-sends missing photos under the same marker id, and
      // returning the stale expiry would make every later job 422.
      // Mere reference/check never extends TTL; only re-upload does.
      const previousKey = existing.key !== marker.key ? existing.key : null;
      existing.status = "active";
      existing.expiresAt = marker.expiresAt;
      existing.key = marker.key;
      existing.size = marker.size;
      existing.contentType = marker.contentType;
      existing.consentVersion = marker.consentVersion;
      delete existing.revokedAt;
      this.pendingDeletes.delete(existing.key);
      return {
        created: false, conflict: false, marker: clone(existing), previousKey,
      };
    }
    this.pendingDeletes.delete(marker.key);
    const stored = { ...clone(marker), status: "active" };
    this.markers.set(marker.markerId, stored);
    return { created: true, conflict: false, marker: clone(stored) };
  }

  async getMarker(markerId) {
    return clone(this.markers.get(markerId) ?? null);
  }

  async listMarkersByDevice(deviceIdHash) {
    return [...this.markers.values()]
      .filter((m) => m.deviceIdHash === deviceIdHash && m.status === "active")
      .map(clone);
  }

  async listExpiredMarkers(nowMs, limit = 200) {
    return [...this.markers.values()]
      .filter((m) => m.status === "revoked" || m.status === "expired" ||
        (m.status === "active" && m.expiresAt <= nowMs))
      .sort((a, b) => a.expiresAt - b.expiresAt)
      .slice(0, limit)
      .map(clone);
  }

  markerReferencedByLiveJob(markerId) {
    return [...this.records.values()].some((r) =>
      ["queued", "claimed", "result_ready"].includes(r.status) &&
      (r.markerRefs ?? []).includes(markerId));
  }

  // The pending-delete outbox row is written in the same section that
  // makes the object deletable, and the marker row is kept until the
  // caller confirms the object is gone (removeMarkerRecord). Deleting
  // the row first would orphan the object if the process died or the
  // object delete and its tracking both failed.
  trackMarkerDelete(key, nowMs) {
    const existing = this.pendingDeletes.get(key);
    if (existing) {
      existing.lastAttemptAt = nowMs;
    } else {
      this.pendingDeletes.set(key, {
        key, createdAt: nowMs, lastAttemptAt: nowMs, attempts: 1,
      });
    }
  }

  async revokeMarker(markerId, deviceIdHash, nowMs) {
    const marker = this.markers.get(markerId);
    if (!marker) return null;
    if (deviceIdHash && marker.deviceIdHash !== deviceIdHash) return null;
    marker.status = "revoked";
    marker.revokedAt = nowMs;
    const deletablePath = this.markerReferencedByLiveJob(markerId) ? null : marker.key;
    if (deletablePath) this.trackMarkerDelete(deletablePath, nowMs);
    return { marker: clone(marker), deletablePath };
  }

  async expireMarker(markerId, nowMs) {
    const marker = this.markers.get(markerId);
    if (!marker) return null;
    // Re-check expiry under the same section: a marker reactivated
    // after the sweep listed it must not be expired by that stale list.
    if (marker.status === "active" && marker.expiresAt > nowMs)
      return { marker: clone(marker), deletablePath: null };
    if (marker.status === "active") marker.status = "expired";
    const deletablePath = this.markerReferencedByLiveJob(markerId) ? null : marker.key;
    if (deletablePath) this.trackMarkerDelete(deletablePath, nowMs);
    return { marker: clone(marker), deletablePath };
  }

  async removeMarkerRecord(markerId) {
    const marker = this.markers.get(markerId);
    if (!marker || marker.status === "active") return false;
    this.pendingDeletes.delete(marker.key);
    this.markers.delete(markerId);
    return true;
  }

  async addAudit(entry) {
    this.audit.push(clone(entry));
  }

  async purgeAudit(beforeMs) {
    const before = this.audit.length;
    this.audit = this.audit.filter((a) => a.nowMs >= beforeMs);
    return before - this.audit.length;
  }

  // ------------------------------------------------- config codes (#645)
  // Synchronous critical sections (no await between check and set),
  // mirroring the Supabase RPC transactions: create revokes every
  // previous record and inserts the new one atomically; redeem
  // counts the global rate buckets and advances the record state in
  // the same section, so concurrent redeems linearize and only the
  // first (plus same-idempotency-key retries) succeeds. Only HMACs
  // and ciphertext are stored, never a plaintext code or config.

  async createConfigCode({ id, qrHash, shortHash, ciphertext,
      cryptoKeyVersion, createdAtMs, expiresAtMs }) {
    for (const record of this.configCodes.values())
      if (record.qrHash === qrHash || record.shortHash === shortHash)
        return { status: "conflict" };
    let revokedCount = 0;
    for (const record of this.configCodes.values()) {
      if (record.revokedAtMs === null) {
        record.revokedAtMs = createdAtMs;
        record.ciphertext = null; // revoked: ciphertext deleted now
        revokedCount++;
        this.configCodeEvents.push({ eventType: "revoked", kind: null,
          recordId: record.id, outcome: "revoked", reason: "superseded",
          atMs: createdAtMs });
      }
    }
    this.configCodes.set(id, {
      id, qrHash, shortHash, ciphertext, cryptoKeyVersion,
      createdAtMs, expiresAtMs, redeemedAtMs: null, redeemCount: 0,
      revokedAtMs: null, idempotencyHash: null,
    });
    this.configCodeEvents.push({ eventType: "issued", kind: null,
      recordId: id, outcome: "created", reason: null, atMs: createdAtMs,
      expiresAtMs, revokedCount });
    return { status: "created", id, expiresAtMs, revokedCount };
  }

  async redeemConfigCode({ kind, codeHashes, idempotencyHashes, nowMs,
      minuteBucketMs, dayBucketMs, minuteLimit, dayLimit,
      retryWindowMs, maxRedeemCount }) {
    // Global buckets count every well-formed attempt, including the
    // ones that trip the limit; the operator reset clears them.
    const minuteKey = `${kind}:minute:${minuteBucketMs}`;
    const dayKey = `${kind}:day:${dayBucketMs}`;
    const minuteCount = (this.configCodeRate.get(minuteKey) ?? 0) + 1;
    const dayCount = (this.configCodeRate.get(dayKey) ?? 0) + 1;
    this.configCodeRate.set(minuteKey, minuteCount);
    this.configCodeRate.set(dayKey, dayCount);
    const logAttempt = (outcome, reason, recordId = null) =>
      this.configCodeEvents.push({ eventType: "redeem_attempt", kind,
        recordId, outcome, reason, atMs: nowMs });
    if (minuteCount > minuteLimit || dayCount > dayLimit) {
      logAttempt("failed", "rate_limited");
      return { status: "rate_limited" };
    }
    const hashField = kind === "qr" ? "qrHash" : "shortHash";
    // Candidate hashes span key versions; prefer the unrevoked,
    // newest match (same short code reissued after a rotation).
    const record = [...this.configCodes.values()]
      .filter((candidate) => codeHashes.includes(candidate[hashField]))
      .sort((a, b) =>
        (a.revokedAtMs !== null) - (b.revokedAtMs !== null) ||
        b.createdAtMs - a.createdAtMs)[0] ?? null;
    if (!record) { logAttempt("failed", "wrong_code"); return { status: "not_found" }; }
    if (record.revokedAtMs !== null || nowMs >= record.expiresAtMs ||
        record.ciphertext === null) {
      const reason = record.revokedAtMs !== null ? "revoked"
        : nowMs >= record.expiresAtMs ? "expired" : "already_redeemed";
      record.ciphertext = null;
      logAttempt("failed", reason, record.id);
      return { status: "not_found" };
    }
    const idempotencyHash =
      idempotencyHashes[String(record.cryptoKeyVersion)] ?? null;
    if (idempotencyHash === null) {
      logAttempt("failed", "wrong_idempotency", record.id);
      return { status: "not_found" };
    }
    if (record.redeemedAtMs === null) {
      record.redeemedAtMs = nowMs;
      record.redeemCount = 1;
      record.idempotencyHash = idempotencyHash;
    } else if (nowMs <= record.redeemedAtMs + retryWindowMs &&
        record.redeemCount < maxRedeemCount &&
        record.idempotencyHash === idempotencyHash) {
      record.redeemCount++;
    } else {
      const reason = record.idempotencyHash !== idempotencyHash
        ? "wrong_idempotency" : "already_redeemed";
      if (nowMs > record.redeemedAtMs + retryWindowMs)
        record.ciphertext = null; // retry window over: delete ciphertext
      logAttempt("failed", reason, record.id);
      return { status: "not_found" };
    }
    logAttempt("ok", null, record.id);
    return {
      status: "ok", recordId: record.id, ciphertext: record.ciphertext,
      cryptoKeyVersion: record.cryptoKeyVersion,
      redeemCount: record.redeemCount,
    };
  }

  async logConfigCodeEvent({ eventType, kind, recordId, outcome, reason, atMs }) {
    this.configCodeEvents.push({ eventType, kind, recordId, outcome, reason, atMs });
  }

  /** Operator-only status (#680): classify a code without redeeming
   *  it. Never returns ciphertext or plaintext. */
  async statusConfigCode({ kind, codeHashes, nowMs }) {
    const hashField = kind === "qr" ? "qrHash" : "shortHash";
    const record = [...this.configCodes.values()]
      .filter((c) => codeHashes.includes(c[hashField]))
      .sort((a, b) => (a.revokedAtMs !== null) - (b.revokedAtMs !== null) ||
        b.createdAtMs - a.createdAtMs)[0] ?? null;
    if (!record) return { status: "not_found" };
    const state = record.revokedAtMs !== null ? "revoked"
      : nowMs >= record.expiresAtMs ? "expired"
      : record.redeemedAtMs !== null ? "redeemed" : "active";
    return { status: "ok", state, recordId: record.id,
      createdAtMs: record.createdAtMs, expiresAtMs: record.expiresAtMs,
      redeemedAtMs: record.redeemedAtMs, revokedAtMs: record.revokedAtMs,
      redeemCount: record.redeemCount };
  }

  /** Operator quota reset: clear the current minute/day buckets for
   *  one kind (or both), so an exhausted short-code day quota caused
   *  by guessing spam can be recovered without waiting for midnight. */
  async resetConfigCodeRate({ kind, minuteBucketMs, dayBucketMs }) {
    let deleted = 0;
    for (const k of kind === "all" ? ["qr", "short"] : [kind]) {
      if (this.configCodeRate.delete(`${k}:minute:${minuteBucketMs}`)) deleted++;
      if (this.configCodeRate.delete(`${k}:day:${dayBucketMs}`)) deleted++;
    }
    return { status: "reset", deleted };
  }

  /** Delete ciphertexts whose record is revoked, expired, or past
   *  the retry window; drop rate buckets older than two days. Audit
   *  metadata (hashes, times, counts) is retained. */
  async purgeConfigCodes({ nowMs, retryWindowMs }) {
    let purged = 0;
    for (const record of this.configCodes.values()) {
      const done = record.revokedAtMs !== null ||
        nowMs >= record.expiresAtMs ||
        (record.redeemedAtMs !== null &&
          nowMs > record.redeemedAtMs + retryWindowMs);
      if (done && record.ciphertext !== null) {
        record.ciphertext = null;
        purged++;
      }
    }
    this.configCodeEvents = this.configCodeEvents.filter(
      (e) => e.atMs >= nowMs - 90 * 24 * 60 * 60 * 1000);
    for (const key of this.configCodeRate.keys()) {
      const bucket = Number(key.split(":")[2]);
      if (bucket < nowMs - 2 * 24 * 60 * 60 * 1000)
        this.configCodeRate.delete(key);
    }
    return purged;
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

export const CREATE_TABLE_STATEMENTS = [
`CREATE TABLE IF NOT EXISTS tryon_requests (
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
  pending_delete_keys_json TEXT NOT NULL DEFAULT '[]',
  device_id_hash TEXT,
  job_secret_hash TEXT,
  consent_version INTEGER,
  marker_refs_json TEXT NOT NULL DEFAULT '[]',
  attempts INTEGER NOT NULL DEFAULT 0
)`,
`CREATE INDEX IF NOT EXISTS idx_tryon_status_created
  ON tryon_requests (status, created_at)`,
`CREATE INDEX IF NOT EXISTS idx_tryon_updated_at
  ON tryon_requests (updated_at)`,
`CREATE TABLE IF NOT EXISTS pending_deletes (
  key TEXT PRIMARY KEY,
  created_at INTEGER NOT NULL,
  last_attempt_at INTEGER NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 1,
  claim_token TEXT,
  claim_until INTEGER
)`,
`CREATE TABLE IF NOT EXISTS tryon_devices (
  device_id_hash TEXT PRIMARY KEY,
  credential_hash TEXT NOT NULL,
  created_at INTEGER NOT NULL
)`,
`CREATE TABLE IF NOT EXISTS tryon_usage_daily (
  day TEXT PRIMARY KEY,
  jobs INTEGER NOT NULL DEFAULT 0,
  bytes INTEGER NOT NULL DEFAULT 0
)`,
`CREATE INDEX IF NOT EXISTS idx_pending_deletes_attempt
  ON pending_deletes (last_attempt_at, created_at)`,
];
// Joined form kept for schema-parity checks; the DO executes the
// statements one by one (see TryonQueueDO constructor).
export const CREATE_TABLE_SQL = CREATE_TABLE_STATEMENTS.join(";\n") + ";";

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
  markerRefs: "marker_refs_json",
  consentVersion: "consent_version",
};
const JSON_FIELDS = new Set(["meta", "inputs", "result", "pendingDeleteKeys", "markerRefs"]);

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
    deviceIdHash: row.device_id_hash ?? null,
    jobSecretHash: row.job_secret_hash ?? null,
    consentVersion: row.consent_version ?? null,
    markerRefs: JSON.parse(row.marker_refs_json || "[]"),
    attempts: row.attempts ?? 0,
  };
}

// SQL shared by the D1 adapter and the Durable Object adapter: both run
// SQLite with the same tables, so the statements (and therefore the
// atomicity semantics) are literally the same strings. The DO adapter
// appends RETURNING * where it needs the affected row back.
// Initial state is forced in SQL (queued, no claim/lease/result), so a
// caller-supplied status or claim field can never create a
// pre-claimed job on the SQLite paths either.
const INSERT_RECORD_SQL = `INSERT OR IGNORE INTO tryon_requests
           (id, status, created_at, updated_at, claimed_at, lease_expires_at,
            claim_id, result_ready_at, meta_json, inputs_json, result_json,
            fail_reason, content_hash, pending_delete_keys_json,
            device_id_hash, job_secret_hash, consent_version,
            marker_refs_json, attempts)
         VALUES (?, 'queued', ?, ?, NULL, NULL, NULL, NULL, ?, ?, NULL,
            NULL, ?, '[]', ?, ?, ?, ?, 0)`;
const CLAIM_SQL = `UPDATE tryon_requests
           SET status = 'claimed', claimed_at = ?, claim_id = ?,
               lease_expires_at = ? + ?, attempts = attempts + 1,
               updated_at = ?
         WHERE id = ? AND status = 'queued'
           AND created_at + 604800000 > ? AND attempts < ?`;
// Claim-next picks the oldest claimable queued row inside the same
// conditional UPDATE, so concurrent callers serialize on the row:
// exactly one wins each record, FIFO by created_at with id tiebreak.
// Params: claimed_at, claim_id, lease base, leaseMs, updated_at,
// nowMs, maxAttempts. Queued TTL is the contract-fixed 7 days, same
// constant as CLAIM_SQL.
const CLAIM_NEXT_SQL = `UPDATE tryon_requests
           SET status = 'claimed', claimed_at = ?, claim_id = ?,
               lease_expires_at = ? + ?, attempts = attempts + 1,
               updated_at = ?
         WHERE id = (SELECT id FROM tryon_requests
                      WHERE status = 'queued'
                        AND created_at + 604800000 > ? AND attempts < ?
                      ORDER BY created_at ASC, id ASC LIMIT 1)
           AND status = 'queued'`;
// Lease renewal: current claim generation + still-valid lease only,
// in one conditional UPDATE. Params: lease base, leaseMs, updated_at,
// id, claimId, nowMs.
const RENEW_LEASE_SQL = `UPDATE tryon_requests
           SET lease_expires_at = ? + ?, updated_at = ?
         WHERE id = ? AND status = 'claimed'
           AND claim_id = ? AND lease_expires_at > ?`;
const ENROLL_DEVICE_SQL = `INSERT OR IGNORE INTO tryon_devices
           (device_id_hash, credential_hash, created_at) VALUES (?, ?, ?)`;
const SELECT_DEVICE_SQL = `SELECT credential_hash FROM tryon_devices
         WHERE device_id_hash = ?`;
// Atomic daily hard stop (params: day, jobs, bytes, jobs, maxJobs,
// bytes, maxBytes, maxJobs, maxBytes). The SELECT guard stops a
// first-of-day reservation that alone exceeds a cap; the upsert
// WHERE stops concurrent reservations from jointly exceeding it.
// changes = 1 iff the whole reservation fit.
const RESERVE_USAGE_SQL = `INSERT INTO tryon_usage_daily (day, jobs, bytes)
           SELECT ?, ?, ? WHERE ? <= ? AND ? <= ?
         ON CONFLICT(day) DO UPDATE SET
           jobs = tryon_usage_daily.jobs + excluded.jobs,
           bytes = tryon_usage_daily.bytes + excluded.bytes
         WHERE tryon_usage_daily.jobs + excluded.jobs <= ?
           AND tryon_usage_daily.bytes + excluded.bytes <= ?`;
const CLAIM_PENDING_DELETES_SQL = `UPDATE pending_deletes
           SET claim_token = ?, claim_until = ? + ?
         WHERE key IN (SELECT key FROM pending_deletes
           WHERE claim_until IS NULL OR claim_until <= ?
           ORDER BY last_attempt_at ASC, created_at ASC, key ASC LIMIT ?)
         RETURNING key, created_at, last_attempt_at, attempts`;
const LIST_QUEUED_SQL = `SELECT * FROM tryon_requests WHERE status = 'queued'
         ORDER BY created_at ASC LIMIT ?`;
const LIST_SWEEP_SQL = `SELECT * FROM tryon_requests WHERE
           pending_delete_keys_json != '[]'
           OR (status = 'queued' AND created_at + ? <= ?)
           OR (status = 'queued' AND attempts >= ?)
           OR (status = 'claimed' AND lease_expires_at IS NOT NULL
               AND lease_expires_at <= ?)
           OR (status = 'result_ready' AND result_ready_at IS NOT NULL
               AND result_ready_at + ? <= ?)
         ORDER BY updated_at ASC, id ASC LIMIT 200`;
const UPSERT_PENDING_DELETE_SQL = `INSERT INTO pending_deletes (key, created_at, last_attempt_at, attempts)
           VALUES (?, ?, ?, 1)
           ON CONFLICT(key) DO UPDATE SET
             last_attempt_at = excluded.last_attempt_at,
             attempts = pending_deletes.attempts + 1,
             claim_token = NULL, claim_until = NULL`;
const LIST_PENDING_DELETES_SQL = `SELECT key, created_at, last_attempt_at, attempts
         FROM pending_deletes
         ORDER BY last_attempt_at ASC, created_at ASC, key ASC LIMIT ?`;

function recordParams(record) {
  return [
    record.id,
    record.createdAt,
    record.updatedAt,
    JSON.stringify(record.meta),
    JSON.stringify(record.inputs),
    record.contentHash,
    record.deviceIdHash ?? null,
    record.jobSecretHash ?? null,
    record.consentVersion ?? null,
    JSON.stringify(deriveMarkerRefs(record.inputs)),
  ];
}

function pendingRowToEntry(row) {
  return {
    key: row.key,
    createdAt: row.created_at,
    lastAttemptAt: row.last_attempt_at,
    attempts: row.attempts,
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
    if (guard.leaseEqualsAt != null) {
      sql += " AND lease_expires_at = ?";
      guardParams.push(guard.leaseEqualsAt);
    }
  }
  return { sql, params, fields, guardParams };
}

export class D1R2Store {
  /** @param db D1Database binding (DB) @param bucket R2Bucket binding (BUCKET) */
  constructor(db, bucket) {
    if (!db || !bucket) throw new Error("D1R2Store requires DB and BUCKET bindings");
    this.db = db;
    this.bucket = bucket;
    // Shared atomic usage reservation + device credential binding via
    // conditional SQL (same statements as the DO). Server consent /
    // marker cache remain Supabase-only and fail closed here.
    this.supportsUsage = true;
    this.supportsDeviceCredential = true;
    // Config codes (#645) are Supabase-only; handler answers 503.
    this.supportsConfigCodes = false;
  }

  async enrollDevice({ deviceIdHash, credentialHash, nowMs }) {
    await this.db.prepare(ENROLL_DEVICE_SQL)
      .bind(deviceIdHash, credentialHash, nowMs).run();
    const row = await this.db.prepare(SELECT_DEVICE_SQL)
      .bind(deviceIdHash).first();
    return row?.credential_hash === credentialHash
      ? { enrolled: true, conflict: false }
      : { enrolled: false, conflict: true };
  }

  async verifyDeviceCredential({ deviceIdHash, credentialHash }) {
    if (!credentialHash) return false;
    const row = await this.db.prepare(SELECT_DEVICE_SQL)
      .bind(deviceIdHash).first();
    return row?.credential_hash === credentialHash;
  }

  async reserveUsage({ day, jobs, bytes, maxJobs, maxBytes }) {
    if (!(jobs >= 0) || !(bytes >= 0) || !(maxJobs > 0) || !(maxBytes > 0))
      return false;
    const res = await this.db.prepare(RESERVE_USAGE_SQL)
      .bind(day, jobs, bytes, jobs, maxJobs, bytes, maxBytes, maxJobs, maxBytes)
      .run();
    return (res?.meta?.changes ?? 0) === 1;
  }

  /** Read-only daily usage for the health check (#402); never writes. */
  async readUsage(day) {
    const row = await this.db
      .prepare("SELECT jobs, bytes FROM tryon_usage_daily WHERE day = ?")
      .bind(day)
      .first();
    return { jobs: Number(row?.jobs ?? 0), bytes: Number(row?.bytes ?? 0) };
  }

  async claim(id, claimId, nowMs, leaseMs, maxAttempts = 3) {
    const res = await this.db.prepare(CLAIM_SQL)
      .bind(nowMs, claimId, nowMs, leaseMs, nowMs, id, nowMs, maxAttempts).run();
    if ((res?.meta?.changes ?? 0) !== 1) return null;
    return this.get(id);
  }

  async claimNext(claimId, nowMs, leaseMs, maxAttempts = 3) {
    const row = await this.db.prepare(`${CLAIM_NEXT_SQL} RETURNING *`)
      .bind(nowMs, claimId, nowMs, leaseMs, nowMs, nowMs, maxAttempts)
      .first();
    return rowToRecord(row ?? null);
  }

  async renewLease(id, claimId, nowMs, leaseMs) {
    const row = await this.db.prepare(`${RENEW_LEASE_SQL} RETURNING *`)
      .bind(nowMs, leaseMs, nowMs, id, claimId, nowMs)
      .first();
    return rowToRecord(row ?? null);
  }

  async get(id) {
    const row = await this.db
      .prepare("SELECT * FROM tryon_requests WHERE id = ?")
      .bind(id)
      .first();
    return rowToRecord(row);
  }

  async create(record) {
    if (record.deviceIdHash && !(await this.verifyDeviceCredential({
      deviceIdHash: record.deviceIdHash,
      credentialHash: record.deviceCredentialHash,
    }))) {
      return {
        created: false, deviceCredentialRequired: true,
        record: await this.get(record.id),
      };
    }
    const res = await this.db
      .prepare(INSERT_RECORD_SQL)
      .bind(...recordParams(record))
      .run();
    const created = (res?.meta?.changes ?? 0) === 1;
    const stored = created
      ? { ...clone(record), status: "queued", claimId: null,
          leaseExpiresAt: null, claimedAt: null, resultReadyAt: null,
          result: null, failReason: null, attempts: 0,
          pendingDeleteKeys: [],
          markerRefs: deriveMarkerRefs(record.inputs) }
      : await this.get(record.id);
    delete stored?.deviceCredentialHash;
    delete stored?.consentChecks;
    return { created, record: stored };
  }

  async transition(id, fromStates, patch, guard = null) {
    const current = await this.get(id);
    if (!current || !fromStates.includes(current.status)) return null;
    const clean = validateTransitionPatch(current, patch);
    if (!clean) return null;
    const { sql, params, guardParams } =
      buildTransitionSql(fromStates, clean, guard);
    const res = await this.db
      .prepare(sql)
      .bind(...params, id, ...fromStates, ...guardParams)
      .run();
    if ((res?.meta?.changes ?? 0) !== 1) return null;
    return this.get(id);
  }

  async listQueued(limit = 50) {
    const { results } = await this.db
      .prepare(LIST_QUEUED_SQL)
      .bind(limit)
      .all();
    return (results ?? []).map(rowToRecord);
  }

  async listSweepCandidates(nowMs, { queuedTtlMs, resultTtlMs, maxAttempts = 3 }) {
    const { results } = await this.db
      .prepare(LIST_SWEEP_SQL)
      .bind(queuedTtlMs, nowMs, maxAttempts, nowMs, resultTtlMs, nowMs)
      .all();
    return (results ?? []).map(rowToRecord);
  }

  // Upsert: re-adding a key that is already tracked (a sweep retry that
  // failed again) bumps last_attempt_at so it rotates behind keys that
  // have not been attempted recently, instead of blocking the cap.
  async addPendingDeletes(keys, nowMs) {
    for (const key of keys) {
      await this.db
        .prepare(UPSERT_PENDING_DELETE_SQL)
        .bind(key, nowMs, nowMs)
        .run();
    }
  }

  async listPendingDeletes(limit = 200) {
    const { results } = await this.db
      .prepare(LIST_PENDING_DELETES_SQL)
      .bind(limit)
      .all();
    return (results ?? []).map(pendingRowToEntry);
  }

  async removePendingDeletes(keys, claimToken = null) {
    if (keys.length === 0) return;
    const placeholders = keys.map(() => "?").join(", ");
    const sql = claimToken
      ? `DELETE FROM pending_deletes WHERE key IN (${placeholders}) AND claim_token = ?`
      : `DELETE FROM pending_deletes WHERE key IN (${placeholders})`;
    await this.db.prepare(sql)
      .bind(...keys, ...(claimToken ? [claimToken] : [])).run();
  }

  async claimPendingDeletes(limit = 200, nowMs = Date.now(), claimToken, leaseMs = 5 * 60 * 1000) {
    const { results } = await this.db.prepare(CLAIM_PENDING_DELETES_SQL)
      .bind(claimToken, nowMs, leaseMs, nowMs, Math.min(limit, 200)).all();
    return (results ?? []).map(pendingRowToEntry);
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

// ---------------------------------------------------------------------------
// No-card adapter (user decision 2026-12-20: validate DO+KV before any
// payment method is bound): a single SQLite-backed Durable Object holds
// every request record and the pending_deletes table, Workers KV holds
// the photo objects. Bindings must be named QUEUE_DO and PHOTOS (see
// wrangler.toml.example). The D1/R2 adapter above is kept, not deleted;
// exactly one adapter pair is configured at deployment time.
//
// Why this split is safe despite KV being eventually consistent:
//   * All state lives in the DO. One global instance (idFromName) means
//     every create / transition / claim is serialized in one place and
//     runs as synchronous SQL inside transactionSync, so the atomicity
//     guarantees match the D1 conditional UPDATE: exactly one claim
//     wins, the claim guard (status + claimId + unexpired lease) is
//     checked in the same UPDATE, and a duplicate create never
//     overwrites the stored record.
//   * Photo keys are content-addressed and immutable (see header), so a
//     stale KV read can only return the same bytes or a miss, never
//     different bytes. A miss surfaces as a retryable 409 in the
//     handler, not as wrong data.
//   * Every download is gated on the DO record status first. Once a
//     request reaches a terminal state in the DO, a KV object that is
//     still propagating its deletion is unreachable through the Worker
//     even if some edge location can still read it for a while.
//   * KV values are capped at 25 MiB; the contract caps are 5 MB per
//     input photo, 15 MB total, 8 MB result, so one photo is always
//     one KV value, never chunked. putObject still refuses anything
//     over 25 MiB instead of letting KV reject it opaquely.
//   * Every object also gets an expirationTtl backstop (inputs 8 days,
//     result 4 days, just past the 7-day queued / 3-day result TTLs):
//     if every explicit delete and every sweep retry somehow failed,
//     KV still drops the photo on its own. Explicit deletes stay the
//     primary mechanism; the TTL is only a floor under them.
//
// Known KV limits that shape behaviour (free tier, contract doc 9.1):
// writes, deletes and lists are each 1,000/day, reads 100,000/day,
// storage 1 GB, and the same key accepts at most one write per second
// (a same-second idempotent re-upload of identical photos can get a
// 429 from KV and surface as a 500; the App retry backoff covers it).
// At the contract estimate (~40 requests/month, <=7 puts and <=7
// deletes per request) this is far from binding; it is a hard stop,
// not a billing ramp, when exceeded: operations error and the App
// falls back to the manual queue. Nothing here auto-upgrades.
//
// NOT DEPLOYED AND NOT VERIFIED against real Cloudflare DO/KV as of
// this change. The class, migration and binding usage follow the
// documented APIs and are unit-tested against fakes backed by a real
// SQLite engine (test/do-kv-store.test.js); deployment still needs the
// user's explicit approval, a domain decision, and a demo-photo run
// that verifies deletion before any real photo is uploaded.
// ---------------------------------------------------------------------------

export const QUEUE_DO_SINGLETON_NAME = "wenwen-tryon-queue";
export const KV_MAX_VALUE_BYTES = 25 * 1024 * 1024;
export const KV_INPUT_TTL_SECONDS = 8 * 24 * 60 * 60;
export const KV_RESULT_TTL_SECONDS = 4 * 24 * 60 * 60;

function kvTtlSecondsForKey(key) {
  // Result objects get the shorter backstop (3-day result TTL + 1 day);
  // inputs and anything unexpected get the longer one (7-day queued
  // TTL + 1 day). No key this queue writes may live past 8 days.
  return key.includes("/result-")
    ? KV_RESULT_TTL_SECONDS
    : KV_INPUT_TTL_SECONDS;
}

/** Durable Object class. Exported from the Worker entry (src/index.js
 *  re-exports it) and created as a SQLite-backed class via the
 *  new_sqlite_classes migration in wrangler.toml.example; the free
 *  tier only allows SQLite-backed objects, never new_classes.
 *
 *  The class speaks a tiny internal JSON protocol over fetch(): the
 *  adapter POSTs { op, args } and gets { result } back. The stub is
 *  only reachable from inside this Worker, never from the network.
 *  After the body is parsed, dispatch is fully synchronous SQL with
 *  no await in between, and mutations run inside transactionSync, so
 *  two operations can never interleave halfway: that is what makes
 *  create / transition / claim atomic here. */
export class TryonQueueDO {
  constructor(ctx, _env) {
    this.ctx = ctx;
    this.sql = ctx.storage.sql;
    // Same tables as D1 (schema.sql); the DO creates them itself, so
    // there is no separate schema step at deployment time. One
    // statement per exec: Cloudflare documents multi-statement exec
    // as supported, but single statements remove any doubt about
    // bindings/cursor semantics and let the fake in tests pin it.
    for (const statement of CREATE_TABLE_STATEMENTS)
      this.sql.exec(statement);
    // Columns added after the first DO schema: CREATE TABLE IF NOT
    // EXISTS does not add them to an existing database, so migrate
    // idempotently (duplicate-column errors are expected and ignored).
    for (const alter of [
      "ALTER TABLE tryon_requests ADD COLUMN device_id_hash TEXT",
      "ALTER TABLE tryon_requests ADD COLUMN job_secret_hash TEXT",
      "ALTER TABLE tryon_requests ADD COLUMN consent_version INTEGER",
      "ALTER TABLE tryon_requests ADD COLUMN marker_refs_json TEXT NOT NULL DEFAULT '[]'",
      "ALTER TABLE tryon_requests ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0",
      "ALTER TABLE pending_deletes ADD COLUMN claim_token TEXT",
      "ALTER TABLE pending_deletes ADD COLUMN claim_until INTEGER",
    ]) {
      try { this.sql.exec(alter); } catch { /* already migrated */ }
    }
  }

  async fetch(request) {
    let payload;
    try {
      payload = await request.json();
    } catch {
      return Response.json({ error: "invalid_json" }, { status: 400 });
    }
    const { op, args } = payload ?? {};
    try {
      // No await from here to the response: the whole operation is one
      // synchronous critical section on this single instance.
      const result = this.dispatch(op, args ?? {});
      return Response.json({ result: result ?? null });
    } catch (e) {
      if (e instanceof TypeError)
        return Response.json({ error: "invalid_op" }, { status: 400 });
      // Internal detail stays inside the DO; the adapter only needs to
      // know the operation failed so the handler can fail closed.
      return Response.json({ error: "do_error" }, { status: 500 });
    }
  }

  dispatch(op, args) {
    switch (op) {
      case "get": return this.opGet(args);
      case "create": return this.opCreate(args);
      case "transition": return this.opTransition(args);
      case "listQueued": return this.opListQueued(args);
      case "listSweepCandidates": return this.opListSweepCandidates(args);
      case "addPendingDeletes": return this.opAddPendingDeletes(args);
      case "listPendingDeletes": return this.opListPendingDeletes(args);
      case "removePendingDeletes": return this.opRemovePendingDeletes(args);
      case "enrollDevice": return this.opEnrollDevice(args);
      case "verifyDeviceCredential": return this.opVerifyDeviceCredential(args);
      case "reserveUsage": return this.opReserveUsage(args);
      case "readUsage": return this.opReadUsage(args);
      case "claim": return this.opClaim(args);
      case "claimNext": return this.opClaimNext(args);
      case "renewLease": return this.opRenewLease(args);
      case "claimPendingDeletes": return this.opClaimPendingDeletes(args);
      default: throw new TypeError(`unknown op: ${op}`);
    }
  }

  rows(sql, ...params) {
    return this.sql.exec(sql, ...params).toArray();
  }

  opGet({ id }) {
    if (typeof id !== "string") throw new TypeError("id must be a string");
    const [row] = this.rows(
      "SELECT * FROM tryon_requests WHERE id = ?", id);
    return rowToRecord(row ?? null);
  }

  opEnrollDevice({ deviceIdHash, credentialHash, nowMs }) {
    return this.ctx.storage.transactionSync(() => {
      this.sql.exec(ENROLL_DEVICE_SQL, deviceIdHash, credentialHash, nowMs);
      const [row] = this.rows(SELECT_DEVICE_SQL, deviceIdHash);
      return row?.credential_hash === credentialHash
        ? { enrolled: true, conflict: false }
        : { enrolled: false, conflict: true };
    });
  }

  opVerifyDeviceCredential({ deviceIdHash, credentialHash }) {
    if (!credentialHash) return false;
    const [row] = this.rows(SELECT_DEVICE_SQL, deviceIdHash);
    return row?.credential_hash === credentialHash;
  }

  opReserveUsage({ day, jobs, bytes, maxJobs, maxBytes }) {
    if (!(jobs >= 0) || !(bytes >= 0) || !(maxJobs > 0) || !(maxBytes > 0))
      return false;
    return this.ctx.storage.transactionSync(() => {
      const cursor = this.sql.exec(RESERVE_USAGE_SQL,
        day, jobs, bytes, jobs, maxJobs, bytes, maxBytes, maxJobs, maxBytes);
      return cursor.rowsWritten === 1;
    });
  }

  opReadUsage({ day }) {
    if (typeof day !== "string") throw new TypeError("day must be a string");
    const row = this.rows(
      "SELECT jobs, bytes FROM tryon_usage_daily WHERE day = ?", day)[0];
    return { jobs: Number(row?.jobs ?? 0), bytes: Number(row?.bytes ?? 0) };
  }

  opClaim({ id, claimId, nowMs, leaseMs, maxAttempts = 3 }) {
    return this.ctx.storage.transactionSync(() => {
      const [updated] = this.rows(
        `${CLAIM_SQL} RETURNING *`,
        nowMs, claimId, nowMs, leaseMs, nowMs, id, nowMs, maxAttempts);
      return updated ? rowToRecord(updated) : null;
    });
  }

  opClaimNext({ claimId, nowMs, leaseMs, maxAttempts = 3 }) {
    return this.ctx.storage.transactionSync(() => {
      const [updated] = this.rows(
        `${CLAIM_NEXT_SQL} RETURNING *`,
        nowMs, claimId, nowMs, leaseMs, nowMs, nowMs, maxAttempts);
      return updated ? rowToRecord(updated) : null;
    });
  }

  opRenewLease({ id, claimId, nowMs, leaseMs }) {
    return this.ctx.storage.transactionSync(() => {
      const [updated] = this.rows(
        `${RENEW_LEASE_SQL} RETURNING *`,
        nowMs, leaseMs, nowMs, id, claimId, nowMs);
      return updated ? rowToRecord(updated) : null;
    });
  }

  opClaimPendingDeletes({ limit = 200, nowMs, claimToken, leaseMs = 300000 }) {
    return this.ctx.storage.transactionSync(() =>
      this.rows(CLAIM_PENDING_DELETES_SQL,
        claimToken, nowMs, leaseMs, nowMs, Math.min(limit, 200))
        .map(pendingRowToEntry));
  }

  opCreate({ record }) {
    if (!record || typeof record.id !== "string")
      throw new TypeError("record.id must be a string");
    return this.ctx.storage.transactionSync(() => {
      if (record.deviceIdHash && !this.opVerifyDeviceCredential({
        deviceIdHash: record.deviceIdHash,
        credentialHash: record.deviceCredentialHash,
      })) {
        const [existing] = this.rows(
          "SELECT * FROM tryon_requests WHERE id = ?", record.id);
        return {
          created: false, deviceCredentialRequired: true,
          record: rowToRecord(existing ?? null),
        };
      }
      // INSERT OR IGNORE ... RETURNING: a row comes back only when this
      // create actually inserted, so created/conflict is decided by
      // the same statement that writes, never by a racy pre-read.
      const [inserted] = this.rows(
        `${INSERT_RECORD_SQL} RETURNING *`, ...recordParams(record));
      if (inserted) return { created: true, record: rowToRecord(inserted) };
      const [existing] = this.rows(
        "SELECT * FROM tryon_requests WHERE id = ?", record.id);
      return { created: false, record: rowToRecord(existing ?? null) };
    });
  }

  opTransition({ id, fromStates, patch, guard = null }) {
    if (typeof id !== "string" ||
        !Array.isArray(fromStates) || fromStates.length === 0 ||
        !fromStates.every((s) => typeof s === "string") ||
        !patch || typeof patch !== "object")
      throw new TypeError("invalid transition args");
    return this.ctx.storage.transactionSync(() => {
      const current = this.opGet({ id });
      if (!current || !fromStates.includes(current.status)) return null;
      const clean = validateTransitionPatch(current, patch);
      if (!clean) return null;
      const { sql, params, guardParams } =
        buildTransitionSql(fromStates, clean, guard);
      // Same conditional UPDATE as D1, plus RETURNING: no row back
      // means the race was lost (wrong status, stale claimId, or the
      // lease had already expired at guard time) and nothing changed.
      const [updated] = this.rows(
        `${sql} RETURNING *`, ...params, id, ...fromStates, ...guardParams);
      return updated ? rowToRecord(updated) : null;
    });
  }

  opListQueued({ limit = 50 }) {
    return this.rows(LIST_QUEUED_SQL, limit).map(rowToRecord);
  }

  opListSweepCandidates({ nowMs, queuedTtlMs, resultTtlMs, maxAttempts = 3 }) {
    return this.rows(
      LIST_SWEEP_SQL, queuedTtlMs, nowMs, maxAttempts, nowMs,
      resultTtlMs, nowMs,
    ).map(rowToRecord);
  }

  opAddPendingDeletes({ keys, nowMs }) {
    if (!Array.isArray(keys)) throw new TypeError("keys must be an array");
    this.ctx.storage.transactionSync(() => {
      for (const key of keys)
        this.sql.exec(UPSERT_PENDING_DELETE_SQL, key, nowMs, nowMs);
    });
    return null;
  }

  opListPendingDeletes({ limit = 200 }) {
    return this.rows(LIST_PENDING_DELETES_SQL, limit).map(pendingRowToEntry);
  }

  opRemovePendingDeletes({ keys, claimToken = null }) {
    if (!Array.isArray(keys)) throw new TypeError("keys must be an array");
    if (keys.length === 0) return null;
    const placeholders = keys.map(() => "?").join(", ");
    this.ctx.storage.transactionSync(() => {
      if (claimToken)
        this.sql.exec(
          `DELETE FROM pending_deletes WHERE key IN (${placeholders}) AND claim_token = ?`,
          ...keys, claimToken);
      else
        this.sql.exec(
          `DELETE FROM pending_deletes WHERE key IN (${placeholders})`, ...keys);
    });
    return null;
  }
}

export class DoKvStore {
  /** @param doNamespace DurableObjectNamespace binding (QUEUE_DO)
   *  @param kv KVNamespace binding (PHOTOS) */
  constructor(doNamespace, kv) {
    if (!doNamespace || typeof doNamespace.idFromName !== "function" ||
        typeof doNamespace.get !== "function" ||
        !kv || typeof kv.put !== "function" ||
        typeof kv.getWithMetadata !== "function" ||
        typeof kv.delete !== "function" || typeof kv.list !== "function")
      throw new Error("DoKvStore requires QUEUE_DO and PHOTOS bindings");
    this.doNamespace = doNamespace;
    this.kv = kv;
    this.stub = null;
    // The single DO instance serializes usage reservations and
    // device enrollment, so both are deployment-wide hard guarantees,
    // not per-isolate counters. Consent/markers stay Supabase-only.
    this.supportsUsage = true;
    this.supportsDeviceCredential = true;
    // Config codes (#645) are Supabase-only; handler answers 503.
    this.supportsConfigCodes = false;
  }

  async enrollDevice(args) { return this.rpc("enrollDevice", args); }
  async verifyDeviceCredential(args) {
    return (await this.rpc("verifyDeviceCredential", args)) === true;
  }
  async reserveUsage(args) {
    return (await this.rpc("reserveUsage", args)) === true;
  }
  async readUsage(day) { return this.rpc("readUsage", { day }); }
  async claim(id, claimId, nowMs, leaseMs, maxAttempts = 3) {
    return this.rpc("claim", { id, claimId, nowMs, leaseMs, maxAttempts });
  }
  async claimNext(claimId, nowMs, leaseMs, maxAttempts = 3) {
    return this.rpc("claimNext", { claimId, nowMs, leaseMs, maxAttempts });
  }
  async renewLease(id, claimId, nowMs, leaseMs) {
    return this.rpc("renewLease", { id, claimId, nowMs, leaseMs });
  }
  async claimPendingDeletes(limit, nowMs, claimToken, leaseMs) {
    return this.rpc("claimPendingDeletes", { limit, nowMs, claimToken, leaseMs });
  }

  queueStub() {
    // One global instance for the whole queue: listQueued ordering,
    // sweep candidates and claim atomicity all assume a single
    // serialization point. Per-request objects would need a second
    // index to list the queue and would reintroduce the races this
    // adapter exists to remove. Low frequency by design (contract
    // estimate ~40 requests/month), so the single instance is not a
    // throughput concern.
    if (!this.stub)
      this.stub = this.doNamespace.get(
        this.doNamespace.idFromName(QUEUE_DO_SINGLETON_NAME));
    return this.stub;
  }

  async rpc(op, args) {
    const res = await this.queueStub().fetch(
      "https://tryon-queue-do.internal/op",
      {
        method: "POST",
        headers: { "content-type": "application/json" },
        body: JSON.stringify({ op, args }),
      },
    );
    if (!res.ok) throw new Error(`queue DO ${op} failed: ${res.status}`);
    const { result } = await res.json();
    return result ?? null;
  }

  async get(id) {
    return this.rpc("get", { id });
  }

  async create(record) {
    return this.rpc("create", { record });
  }

  async transition(id, fromStates, patch, guard = null) {
    return this.rpc("transition", { id, fromStates, patch, guard });
  }

  async listQueued(limit = 50) {
    return this.rpc("listQueued", { limit });
  }

  async listSweepCandidates(nowMs, { queuedTtlMs, resultTtlMs, maxAttempts = 3 }) {
    return this.rpc("listSweepCandidates",
      { nowMs, queuedTtlMs, resultTtlMs, maxAttempts });
  }

  async addPendingDeletes(keys, nowMs) {
    if (keys.length === 0) return;
    await this.rpc("addPendingDeletes", { keys, nowMs });
  }

  async listPendingDeletes(limit = 200) {
    return this.rpc("listPendingDeletes", { limit });
  }

  async removePendingDeletes(keys, claimToken = null) {
    if (keys.length === 0) return;
    await this.rpc("removePendingDeletes", { keys, claimToken });
  }

  async putObject(key, bytes, contentType) {
    const view = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
    if (view.byteLength > KV_MAX_VALUE_BYTES)
      throw new Error(
        `object exceeds the 25 MiB KV value limit: ${view.byteLength} bytes`);
    // KV takes an ArrayBuffer; copy out of the view so a subarray can
    // never leak neighbouring bytes into the stored value.
    const buffer = view.buffer.slice(
      view.byteOffset, view.byteOffset + view.byteLength);
    await this.kv.put(key, buffer, {
      metadata: { contentType },
      expirationTtl: kvTtlSecondsForKey(key),
    });
  }

  async getObject(key) {
    const { value, metadata } = await this.kv.getWithMetadata(key, {
      type: "arrayBuffer",
    });
    if (value == null) return null;
    return {
      bytes: new Uint8Array(value),
      contentType: metadata?.contentType ?? "application/octet-stream",
    };
  }

  async deleteObject(key) {
    await this.kv.delete(key);
    // Confirm the delete is at least visible where it was issued. KV
    // deletes propagate globally over up to ~60 seconds, so this
    // cannot prove every edge location has dropped the value; what it
    // does prove is the delete landed. If the key is still listed
    // here, throw so the caller records it in pending_deletes and the
    // scheduled sweep retries, instead of reporting a deletion that
    // has not happened. Terminal DO status already blocks downloads
    // in the meantime (see the adapter header).
    if (await this.hasObject(key))
      throw new Error("KV delete not yet visible, will retry via sweep");
  }

  async hasObject(key) {
    // KV has no head(); list with the key as prefix and match exactly.
    // The exact key sorts before any longer key it prefixes, so a
    // small limit cannot hide it behind neighbours.
    const { keys } = await this.kv.list({ prefix: key, limit: 10 });
    return (keys ?? []).some((entry) => entry.name === key);
  }
}
