// Try-on semi-auto queue Worker (#261 / #263).
//
// The queue only moves photos: the App uploads a request, Marley claims it
// from the side chat, generates the try-on image there (no image API is
// called from here, no Bailian/DashScope), uploads the result, and the App
// downloads it and acks. Photos are deleted at every terminal step.
//
// Contract source of truth is #262 (docs/TRYON-SEMI-AUTO-QUEUE.md, written
// in parallel); if this file and #262 disagree, #262 wins and this file
// must be fixed. NOT DEPLOYED: no domain, no bindings, no billing yet.
//
// Claim generations: every claim mints a fresh claimId and returns it to
// the claimer only. Downloading inputs, uploading the result and marking
// failed must present that claimId while the lease is still valid; the
// store checks status + claimId + unexpired lease in one atomic update.
// A previous claimer whose lease expired (and who may have been replaced
// by a new claim) gets 409 and cannot advance the request. Lease checks
// re-read the clock at the moment of the actual operation, never the
// request-start time: a slow body/object transfer that crosses the lease
// deadline does not extend the lease.
//
// Auth: two separate bearer tokens from Worker secrets.
//   APP_TOKEN       - App side routes  (/v1/requests...)
//   OPERATOR_TOKEN  - side-chat routes (/v1/operator/...)
// Wrong/missing token -> 401. Valid token on the other side's routes -> 403.
// Tokens are compared by SHA-256 hash with a constant-time compare, never
// logged, and never accepted in a URL (so no public download links exist;
// result download is token + status check, and ack deletes the object,
// which is what makes the download effectively one-time).
//
// Device binding (P0): APP_TOKEN is shared, so it cannot prove which
// device is calling. Each device generates its own random credential,
// enrolls it once (POST /v1/devices/enroll; only its SHA-256 is stored,
// bound to the deviceId hash, first enrollment wins), and presents it
// as x-device-credential (+ x-device-id) on every App route. Consent
// grant/revoke, marker check/upload/revoke, job create and job
// status/result/ack/cancel all verify the credential against the
// enrolled binding; knowing another device's id is not enough.

import { D1R2Store, DoKvStore } from "./store.js";
import { SupabaseStore } from "./supabase.js";
import { notifyFromEnv } from "./notify.js";
import {
  CONFIG_CODE_LIMITS, ConfigValidationError, IDEMPOTENCY_KEY_PATTERN,
  LONG_CODE_PATTERN, SHORT_CODE_PATTERN, TRUSTED_CONFIG_PUBLIC_KEYS,
  configCodeHmacHex, decryptConfig, deriveConfigCodeKeys, encryptConfig,
  generateLongCode, generateShortCode, parseJsonObjectStrict,
  verifySignedConfig,
} from "./config-codes.js";

// The Durable Object classes must be exported from the Worker entry
// for their bindings (SQLite-backed, see wrangler.toml.example).
// QUEUE_DO is the storage adapter; NOTIFY_DO is the separate
// work-available notification hub (#444 slice B, notify.js). The two
// binding names must never be swapped or reused for each other.
export { TryonQueueDO } from "./store.js";
export { TryonNotifyDO } from "./notify.js";

export const ID_PATTERN = /^tryon-[0-9a-f]{8}$/;
export const STATUSES = [
  "queued",
  "claimed",
  "result_ready",
  "done",
  "failed",
  "cancelled",
  "expired",
];
export const TERMINAL = new Set(["done", "failed", "cancelled", "expired"]);

export const DEFAULTS = {
  maxPhotos: 6,
  maxPhotoBytes: 5 * 1024 * 1024,
  maxTotalBytes: 15 * 1024 * 1024,
  maxResultBytes: 8 * 1024 * 1024,
  // Whole-request-body caps, enforced by bounded streaming reads BEFORE
  // formData parsing (see readFormBounded), so an oversize or
  // Content-Length-less upload is rejected 413 without being buffered
  // whole or stored. Slightly above the photo totals to leave room for
  // multipart framing and meta.
  maxCreateBodyBytes: 16 * 1024 * 1024,
  maxResultBodyBytes: 9 * 1024 * 1024,
  // Claim lease (#444 slice A): 10 minutes by default, renewable via
  // POST /v1/operator/requests/:id/renew (generation takes ~1 minute;
  // renew at ~1/3 of the lease). LEASE_MS overrides per deployment:
  // the rollout keeps 7200000 (2h) until the generation side renews,
  // then drops to the default. Expired lease -> back to queued, or
  // failed once attempts reaches maxAttempts.
  leaseMs: 10 * 60 * 1000,
  maxAttempts: 3, // claims per request before system fail (MAX_ATTEMPTS)
  queuedTtlMs: 7 * 24 * 60 * 60 * 1000, // queued 7d -> expired
  resultTtlMs: 3 * 24 * 60 * 60 * 1000, // result_ready 3d -> expired
  rateLimitPerMinute: 120,
  // Photo marker cache: optional, OFF by default. When enabled a
  // marker references an already-uploaded photo version so repeat
  // try-ons upload only a manifest; TTL is hard-capped at 7 days.
  markerCacheEnabled: false,
  markerTtlMs: 7 * 24 * 60 * 60 * 1000,
  // Server-checkable consent (P0). The Supabase production wiring
  // turns it on unless explicitly disabled; DO+KV / D1+R2 have no
  // server consent store, so requiring it there refuses writes
  // (fail closed) instead of silently downgrading. Marker cache
  // always requires its own separate consent scopes. Device
  // credential binding and the daily hard stop apply on every path.
  requireServerConsent: false,
  consentVersion: 1,
  markerConsentVersion: 2,
  // Daily hard-stop caps, set below platform quotas (P0). Over the
  // cap: 503 queue_unavailable, App falls back to manual queue.
  maxJobsPerDay: 20,
  maxBytesPerDay: 200 * 1024 * 1024,
  killSwitch: false,
  // Work-available push (#444 slice B): OFF unless the deployment
  // sets NOTIFY_ENABLED=1 and binds NOTIFY_DO. Off means the notify
  // endpoint 404s and nothing is broadcast; queue behaviour is then
  // exactly the pre-push behaviour. This is also the rollback.
  notifyEnabled: false,
};

// ---------------------------------------------------------------- utilities

const encoder = new TextEncoder();

async function sha256Hex(bytes) {
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return [...new Uint8Array(digest)]
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function constantTimeEqual(a, b) {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}

/** Compare a presented token with the configured one via hashes, so the
 *  comparison time does not depend on where the strings first differ. */
async function tokenMatches(presented, expected) {
  if (!presented || !expected) return false;
  const [a, b] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(presented)),
    crypto.subtle.digest("SHA-256", encoder.encode(expected)),
  ]);
  return constantTimeEqual(new Uint8Array(a), new Uint8Array(b));
}

/** Detect image type from magic bytes; returns content type or null. */
export function detectImageType(bytes) {
  if (
    bytes.length >= 8 &&
    bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e &&
    bytes[3] === 0x47 && bytes[4] === 0x0d && bytes[5] === 0x0a &&
    bytes[6] === 0x1a && bytes[7] === 0x0a
  ) return "image/png";
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff)
    return "image/jpeg";
  if (
    bytes.length >= 12 &&
    String.fromCharCode(...bytes.slice(0, 4)) === "RIFF" &&
    String.fromCharCode(...bytes.slice(8, 12)) === "WEBP"
  ) return "image/webp";
  return null;
}

class ApiError extends Error {
  constructor(status, code, message, retryAfter = null) {
    super(message);
    this.status = status;
    this.code = code;
    this.retryAfter = retryAfter;
  }
}
export const MARKER_ID_PATTERN = /^mk_[A-Za-z0-9_-]{22,64}$/;
export const DEVICE_ID_PATTERN = /^[A-Za-z0-9_-]{16,64}$/;
const err = {
  unauthorized: () => new ApiError(401, "unauthorized", "令牌无效或缺失"),
  forbidden: () => new ApiError(403, "forbidden", "该令牌无权调用此接口"),
  notFound: () => new ApiError(404, "not_found", "请求不存在"),
  invalid: (msg) => new ApiError(400, "invalid_request", msg),
  invalidMeta: (msg) => new ApiError(400, "invalid_meta", msg),
  checksum: () => new ApiError(400, "checksum_mismatch", "照片校验和不一致"),
  idConflict: () =>
    new ApiError(409, "id_conflict", "同一请求 id 已存在且内容不同"),
  stateConflict: (msg = "当前状态不允许此操作") =>
    new ApiError(409, "state_conflict", msg),
  tooLarge: (msg) => new ApiError(413, "payload_too_large", msg),
  unsupported: () =>
    new ApiError(415, "unsupported_media_type", "只接受 webp/jpeg/png 图片"),
  rateLimited: () => new ApiError(429, "rate_limited", "请求过于频繁", 60),
  queueUnavailable: (msg = "队列暂不可用，请改走手动转发") =>
    new ApiError(503, "queue_unavailable", msg),
  consentRequired: () =>
    new ApiError(403, "consent_required", "尚未取得服务端同意记录，不能上传"),
  consentStale: () =>
    new ApiError(409, "consent_stale", "同意状态已被更新的操作覆盖，请刷新后重试"),
  deviceCredential: () =>
    new ApiError(403, "device_credential_required",
      "设备凭据缺失、未登记或与设备不匹配"),
  deviceConflict: () =>
    new ApiError(409, "device_credential_conflict",
      "该设备标识已绑定其他设备凭据"),
};

function jsonResponse(status, body) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", "cache-control": "no-store" },
  });
}
function errorResponse(e) {
  const res = jsonResponse(e.status, { error: { code: e.code, message: e.message } });
  if (e.retryAfter) res.headers.set("retry-after", String(e.retryAfter));
  return res;
}

function publicView(record, { operator = false, includeClaimId = false } = {}) {
  const view = {
    id: record.id,
    status: record.status,
    state: record.status, // contract alias (#262); status kept for App compat
    deletionPending: (record.pendingDeleteKeys?.length ?? 0) > 0,
    createdAt: new Date(record.createdAt).toISOString(),
    updatedAt: new Date(record.updatedAt).toISOString(),
    photoCount: record.meta?.photoCount ?? record.meta?.photos?.length ?? record.inputs.length,
  };
  if (record.claimedAt) view.claimedAt = new Date(record.claimedAt).toISOString();
  if (record.leaseExpiresAt && record.status === "claimed")
    view.leaseExpiresAt = new Date(record.leaseExpiresAt).toISOString();
  if (record.resultReadyAt)
    view.resultReadyAt = new Date(record.resultReadyAt).toISOString();
  if (record.status === "failed" && record.failReason)
    view.failReason = record.failReason;
  if (operator) {
    // claimId is returned to the claimer in the claim response only; it
    // is never listed in the queue or shown to the App, so a stale
    // claimer cannot learn the current generation from a listing.
    if (includeClaimId) view.claimId = record.claimId ?? null;
    view.attempts = record.attempts ?? 0;
    view.outfitId = record.meta?.outfitId ?? null;
    view.note = record.meta?.note ?? null;
    // markerId is a locator, not shown to the operator; only that
    // the input is served from the marker cache.
    view.inputs = record.inputs.map(({ index, role, sha256, size, contentType, markerId }) => ({
      index, role, sha256, size, contentType, cached: !!markerId,
    }));
  }
  return view;
}

// ------------------------------------------------------------- meta schema
// Minimal allowlist. Unknown fields (name, location, contacts, ...) are
// rejected rather than stored: the queue must never become a place where
// personal data accumulates.

const META_KEYS = new Set(["id", "outfitId", "note", "photos", "schemaVersion", "deviceId", "consentVersion", "jobSecretHash"]);
const PHOTO_KEYS = new Set(["field", "role", "sha256", "markerId"]);

function validateMeta(raw) {
  let meta;
  try {
    meta = JSON.parse(raw);
  } catch {
    throw err.invalidMeta("meta 不是合法 JSON");
  }
  if (!meta || typeof meta !== "object" || Array.isArray(meta))
    throw err.invalidMeta("meta 必须是对象");
  for (const key of Object.keys(meta))
    if (!META_KEYS.has(key)) throw err.invalidMeta(`meta 含不允许的字段: ${key}`);
  if (!ID_PATTERN.test(meta.id ?? ""))
    throw err.invalidMeta("id 格式必须是 tryon- 加 8 位十六进制");
  if (
    meta.outfitId !== undefined &&
    (typeof meta.outfitId !== "string" ||
      !/^[A-Za-z0-9_-]{1,64}$/.test(meta.outfitId))
  ) throw err.invalidMeta("outfitId 不合法");
  if (
    meta.note !== undefined &&
    (typeof meta.note !== "string" || meta.note.length > 200)
  ) throw err.invalidMeta("note 最多 200 字");
  // Contract fields are required, never caller-optional: schema
  // version, the device identity the credential binds to, and the
  // consent text version the user agreed to.
  if (meta.schemaVersion !== 2)
    throw err.invalidMeta("schemaVersion 必须是 2");
  if (!DEVICE_ID_PATTERN.test(meta.deviceId ?? ""))
    throw err.invalidMeta("deviceId 必填且格式不合法");
  if (!Number.isInteger(meta.consentVersion) || meta.consentVersion < 1)
    throw err.invalidMeta("consentVersion 必填且不合法");
  if (meta.jobSecretHash !== undefined &&
      !/^[0-9a-f]{64}$/.test(meta.jobSecretHash ?? ""))
    throw err.invalidMeta("jobSecretHash 必须是 64 位十六进制");
  if (!Array.isArray(meta.photos) || meta.photos.length === 0)
    throw err.invalidMeta("photos 不能为空");
  const fields = new Set();
  let persons = 0;
  let items = 0;
  for (const photo of meta.photos) {
    if (!photo || typeof photo !== "object" || Array.isArray(photo))
      throw err.invalidMeta("photos 每项必须是对象");
    for (const key of Object.keys(photo))
      if (!PHOTO_KEYS.has(key))
        throw err.invalidMeta(`photos 含不允许的字段: ${key}`);
    // Each photo is either an uploaded file (field) or a reference
    // to a cached marker (markerId), never both, never neither.
    const hasField = photo.field !== undefined;
    const hasMarker = photo.markerId !== undefined;
    if (hasField === hasMarker)
      throw err.invalidMeta("photos 每项必须恰好带 field 或 markerId 之一");
    if (hasField) {
      if (!/^photo[0-9]+$/.test(photo.field ?? "") || fields.has(photo.field))
        throw err.invalidMeta("photos.field 必须是互不重复的 photoN");
      fields.add(photo.field);
    } else if (!MARKER_ID_PATTERN.test(photo.markerId ?? "")) {
      throw err.invalidMeta("photos.markerId 格式不合法");
    }
    if (photo.role === "person") persons++;
    else if (photo.role === "item") items++;
    else throw err.invalidMeta("photos.role 只能是 person 或 item");
    if (
      photo.sha256 !== undefined &&
      !/^[0-9a-f]{64}$/.test(photo.sha256)
    ) throw err.invalidMeta("photos.sha256 必须是 64 位十六进制");
  }
  if (persons === 0 || items === 0)
    throw err.invalidMeta("至少需要一张人物照和一张单品照");
  return meta;
}

async function readImage(file, { maxBytes, label }) {
  if (!file || typeof file.arrayBuffer !== "function")
    throw err.invalid(`${label} 缺失`);
  if (file.size === 0) throw err.invalid(`${label} 是空文件`);
  if (file.size > maxBytes) throw err.tooLarge(`${label} 超过大小上限`);
  const bytes = new Uint8Array(await file.arrayBuffer());
  const contentType = detectImageType(bytes);
  if (!contentType) throw err.unsupported();
  if (file.type && file.type !== "application/octet-stream" && file.type !== contentType)
    throw err.unsupported();
  return { bytes, contentType, size: bytes.length, sha256: await sha256Hex(bytes) };
}

/** Read a request body with a hard byte cap, streaming chunk by chunk
 *  into a single bounded buffer (capacity grows geometrically, never
 *  past the cap; the returned view shares that one buffer, there is no
 *  chunk list and no final copy). Content-Length is never consulted:
 *  the running total of bytes actually streamed decides, and the stream
 *  is cancelled as soon as it passes the cap, whatever the client
 *  declares or sends. Peak memory of this read itself: the buffer
 *  (<= cap) plus the one incoming chunk, and briefly old + new buffer
 *  (<= 2x cap) while growing; callers that then parse the body (form
 *  data) make their own copies on top of the retained buffer.
 *  Throws 413 over the cap. Exported for tests. */
export async function readBodyBounded(request, maxBytes) {
  // Content-Length is ignored entirely (absent, understated and
  // overstated values all occur): only the bytes actually streamed count.
  if (!request.body) return new Uint8Array(0);
  const reader = request.body.getReader();
  let buffer = new Uint8Array(Math.min(maxBytes, 64 * 1024));
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    if (total + value.byteLength > maxBytes) {
      await reader.cancel().catch(() => {});
      throw err.tooLarge("请求体超过大小上限");
    }
    if (total + value.byteLength > buffer.length) {
      const grown = new Uint8Array(Math.min(
        maxBytes,
        Math.max(total + value.byteLength, buffer.length * 2),
      ));
      grown.set(buffer.subarray(0, total));
      buffer = grown;
    }
    buffer.set(value, total);
    total += value.byteLength;
  }
  return buffer.subarray(0, total);
}

/** Bounded-read the body, then parse it as multipart form data. The cap
 *  is enforced before any form parsing or storage happens. */
async function readFormBounded(request, maxBytes) {
  const bytes = await readBodyBounded(request, maxBytes);
  const headers = new Headers(request.headers);
  headers.delete("content-length"); // measured body wins over any claim
  const replay = new Request(request.url, {
    method: "POST",
    headers,
    body: bytes,
  });
  try {
    return await replay.formData();
  } catch {
    throw err.invalid("请求必须是 multipart/form-data");
  }
}

/** The claimId a claimer presents, or null. Missing/malformed is treated
 *  the same as a stale one: 409, no state advance. */
function presentedClaimId(value) {
  return typeof value === "string" && value.length > 0 && value.length <= 128
    ? value
    : null;
}
const staleClaim = () =>
  err.stateConflict("领取已失效或 claimId 不匹配，请重新领取");

// ------------------------------------------------------------------- sweep
// Expiry / lease recovery / pending-delete retry. Runs from the scheduled
// handler and lazily before reads, so a missed cron never leaves photos
// sitting past their deadline. Logs carry id + status + time only.

async function deleteKeys(store, keys, record, nowMs) {
  const remaining = [];
  for (const key of keys) {
    try {
      await store.deleteObject(key);
    } catch {
      remaining.push(key);
    }
  }
  if (remaining.length) {
    // A failed deletion is never dropped, including orphan cleanup with
    // no record to attach to (id-conflict upload, half-written create,
    // lost result race): the keys go to the independent pending_deletes
    // tracking, which the scheduled sweep retries. If that write itself
    // fails and a record exists, fall back to the record's
    // pendingDeleteKeys; if both fail, surface the error instead of
    // silently losing track of a photo object.
    try {
      await store.addPendingDeletes(remaining, nowMs);
    } catch (trackingError) {
      if (!record) throw trackingError;
      const attached = await store.transition(record.id, [record.status], {
        pendingDeleteKeys: [...new Set([...(record.pendingDeleteKeys ?? []), ...remaining])],
        updatedAt: nowMs,
      }).catch(() => null);
      if (!attached) throw trackingError;
    }
  }
  return remaining;
}

function allKeys(record, { includeMarkers = false } = {}) {
  const keys = record.inputs
    .filter((i) => includeMarkers || !i.markerId)
    .map((i) => i.key).filter(Boolean);
  if (record.result?.key) keys.push(record.result.key);
  return keys;
}

/** Patch for a terminal transition. Photo objects are deleted by the
 *  caller; the metadata that described them (note, outfit id, photo
 *  hashes/roles, marker ids, device hash, consent version) is scrubbed
 *  in the same transition so a revoked/cancelled/finished job does not
 *  keep personal metadata indefinitely. Only the photo count (for the
 *  App status view), status/times, content hash (idempotency) and the
 *  job-secret hash (status auth) survive. */
function terminalPatch(record, status, nowMs, extra = {}) {
  return {
    status,
    inputs: [],
    result: record.result ? { ...record.result, key: null } : null,
    meta: {
      photoCount: record.meta?.photoCount ??
        record.meta?.photos?.length ?? record.inputs?.length ?? 0,
    },
    markerRefs: [],
    // deviceIdHash survives terminal scrub: it is the binding the
    // device credential is checked against for status/ack/cancel,
    // and it is a hash of a random id, not personal data.
    consentVersion: null,
    leaseExpiresAt: null,
    claimId: null,
    updatedAt: nowMs,
    ...extra,
  };
}

/** Best-effort work_available broadcast (#444 slice B). The queue
 *  record is already committed when this runs; a failed or absent
 *  notifier must never roll the business transition back, because
 *  the watcher reconciles against the queue and the patrol fallback
 *  still discovers the job. Kill switch suppresses the wake-up too:
 *  paused means no new claims, so waking the watcher would only
 *  churn. Logs carry the event name and time only. */
export const NOTIFY_BROADCAST_TIMEOUT_MS = 1000;

export async function emitWorkAvailable(notify, cfg, nowMs, ctx = null) {
  if (!notify || cfg?.killSwitch) return;
  const task = (async () => {
    try {
      await notify.broadcast();
    } catch {
      console.log(JSON.stringify({
        event: "notify_broadcast_failed",
        at: new Date(nowMs).toISOString(),
      }));
    }
  })();
  // Non-blocking (#497): the broadcast is only a wake-up signal, so
  // a slow or hung DO must never delay the business response (the
  // 2026-12-23 cutover measured 3.4-6.7s creates while awaiting
  // it). With an execution context, hand the task to waitUntil and
  // return at once; without one (sweep/tests), cap the wait — the
  // task keeps running in the background and the patrol fallback
  // covers a lost event.
  if (ctx && typeof ctx.waitUntil === "function") {
    try {
      ctx.waitUntil(task);
      return;
    } catch { /* stale ctx: fall through to the capped wait */ }
  }
  let timer;
  const cap = new Promise((resolve) => {
    timer = setTimeout(resolve, NOTIFY_BROADCAST_TIMEOUT_MS);
  });
  await Promise.race([task, cap]);
  clearTimeout(timer);
}

/** Apply time-based transitions to one record. Returns the fresh record.
 *  `notify` (optional) receives one work_available broadcast when a
 *  claimed record's lease recovery actually lands it back in queued;
 *  attempts-exhausted and expiry transitions never broadcast. */
export async function applyTimeRules(store, record, nowMs, cfg, log, notify = null, ctx = null) {
  if (!record) return record;
  let current = record;

  if (current.pendingDeleteKeys?.length) {
    const remaining = [];
    for (const key of current.pendingDeleteKeys) {
      try { await store.deleteObject(key); } catch { remaining.push(key); }
    }
    // Always write back with a fresh updatedAt, even when nothing could
    // be deleted: sweep candidates are ordered by updatedAt, so a record
    // whose deletes keep failing rotates to the back of the 200-cap
    // window instead of hiding newer candidates behind it forever.
    const updated = await store.transition(current.id, [current.status], {
      pendingDeleteKeys: remaining,
      updatedAt: nowMs,
    });
    if (updated) current = updated;
  }

  // Legacy terminal records (created before metadata scrubbing) are
  // scrubbed on first touch; pending-delete keys are preserved.
  if (TERMINAL.has(current.status) &&
      (current.meta?.outfitId || current.meta?.note || current.meta?.photos ||
       (current.markerRefs?.length ?? 0) > 0)) {
    const scrubbed = await store.transition(
      current.id, [current.status],
      terminalPatch(current, current.status, nowMs, {
        claimId: current.claimId ?? null,
        failReason: current.failReason ?? null,
      })).catch(() => null);
    if (scrubbed) current = scrubbed;
  }

  // Generation guard for claimed-record recovery: the transition
  // only lands if the record still belongs to the claim generation
  // AND lease generation this snapshot saw. claimId alone is not
  // enough: renewal keeps the claimId and moves leaseExpiresAt, so
  // a stale snapshot held across a renew would otherwise recover a
  // live claim (codex终审 P1, PR #464). leaseEqualsAt pins the exact
  // snapshot lease; leaseValidAt (snapshot minus 1ms) satisfies the
  // guard's still-valid check for exactly that lease value.
  const claimGuard = current.status === "claimed" && current.claimId &&
      current.leaseExpiresAt != null
    ? {
        claimId: current.claimId,
        leaseValidAt: current.leaseExpiresAt - 1,
        leaseEqualsAt: current.leaseExpiresAt,
      }
    : null;

  const queuedExpired = current.createdAt + cfg.queuedTtlMs <= nowMs;
  if (
    (current.status === "queued" && queuedExpired) ||
    (current.status === "claimed" && queuedExpired &&
      current.leaseExpiresAt != null && current.leaseExpiresAt <= nowMs)
  ) {
    const keys = allKeys(current);
    const updated = await store.transition(
      current.id, [current.status], terminalPatch(current, "expired", nowMs),
      claimGuard);
    if (updated) {
      log("expired", updated, nowMs);
      await deleteKeys(store, keys, updated, nowMs);
      return (await store.get(current.id)) ?? updated;
    }
    return (await store.get(current.id)) ?? current;
  }

  // Attempts cap (#444 slice A): a claimed record whose lease
  // expired after its last allowed claim, or a queued record already
  // at the cap (cap lowered, or legacy), fails terminally instead of
  // re-queueing forever. Input photos are deleted like any terminal
  // transition; the App shows the existing failed state and the user
  // retries with a new request. The reason is user-readable and
  // carries no internal detail.
  const maxAttempts = cfg.maxAttempts ?? DEFAULTS.maxAttempts;
  if (
    (current.attempts ?? 0) >= maxAttempts &&
    ((current.status === "claimed" &&
      current.leaseExpiresAt != null &&
      current.leaseExpiresAt <= nowMs) ||
     current.status === "queued")
  ) {
    const keys = allKeys(current);
    const updated = await store.transition(
      current.id, [current.status],
      terminalPatch(current, "failed", nowMs, {
        failReason: "生成多次未完成，请重试",
      }),
      claimGuard);
    if (updated) {
      log("attempts_exhausted", updated, nowMs);
      await deleteKeys(store, keys, updated, nowMs);
      return (await store.get(current.id)) ?? updated;
    }
    return (await store.get(current.id)) ?? current;
  }

  if (
    current.status === "claimed" &&
    current.leaseExpiresAt != null &&
    current.leaseExpiresAt <= nowMs
  ) {
    const updated = await store.transition(current.id, ["claimed"], {
      status: "queued", claimedAt: null, leaseExpiresAt: null,
      claimId: null, updatedAt: nowMs,
    }, claimGuard);
    if (updated) {
      log("lease_expired_requeued", updated, nowMs);
      // Only the transition that truly re-queued broadcasts, so
      // lazy recovery, list, claim-next and the scheduled sweep all
      // emit exactly once per recovered job and race losers emit
      // nothing.
      await emitWorkAvailable(notify, cfg, nowMs, ctx);
      return updated;
    }
    return (await store.get(current.id)) ?? current;
  }

  if (
    current.status === "result_ready" &&
    current.resultReadyAt != null &&
    current.resultReadyAt + cfg.resultTtlMs <= nowMs
  ) {
    const keys = allKeys(current);
    const updated = await store.transition(
      current.id, ["result_ready"], terminalPatch(current, "expired", nowMs));
    if (updated) {
      log("expired", updated, nowMs);
      await deleteKeys(store, keys, updated, nowMs);
      return (await store.get(current.id)) ?? updated;
    }
    return (await store.get(current.id)) ?? current;
  }

  return current;
}

export async function sweep(store, nowMs, cfg = DEFAULTS, log = defaultLog, notify = null, ctx = null) {
  const summary = {
    scanned: 0, expired: 0, requeued: 0, attemptsExhausted: 0,
    pendingDeleted: 0, pendingRemaining: 0,
    markersExpired: 0, auditPurged: 0,
  };
  // Independent pending deletes first (orphan cleanup failures etc.).
  // Least-recently-attempted first; a key that fails again is re-added,
  // which bumps its last-attempt time and rotates it behind the rest, so
  // 200 permanently failing keys cannot starve newer ones.
  // Atomically claim due outbox rows under a lease token: concurrent
  // sweeps split the work instead of double-deleting, completion is
  // conditional on the token, and object paths are unique per upload
  // generation so a claimed path is never a live re-upload.
  const claimToken = crypto.randomUUID();
  const pending = typeof store.claimPendingDeletes === "function"
    ? await store.claimPendingDeletes(200, nowMs, claimToken)
    : await store.listPendingDeletes(200);
  const deleted = [];
  const stillFailing = [];
  for (const entry of pending) {
    try {
      await store.deleteObject(entry.key);
      deleted.push(entry.key);
    } catch {
      stillFailing.push(entry.key);
    }
  }
  if (deleted.length) await store.removePendingDeletes(deleted, claimToken);
  if (stillFailing.length) await store.addPendingDeletes(stillFailing, nowMs);
  summary.pendingDeleted = deleted.length;
  summary.pendingRemaining = stillFailing.length;

  // Expired/revoked markers: delete the cached object once no live
  // job references it; a referenced marker stays revoked/expired
  // (unusable for new jobs) until the referencing job ends, then a
  // later sweep finishes the deletion. Failures go to the outbox.
  if (store.supportsMarkers && typeof store.listExpiredMarkers === "function") {
    const expiredMarkers = await store.listExpiredMarkers(nowMs, 200);
    for (const marker of expiredMarkers) {
      const out = await store.expireMarker(marker.markerId, nowMs).catch(() => null);
      if (out?.deletablePath) {
        summary.markersExpired++;
        // expireMarker already wrote the pending-delete outbox row and
        // kept the marker row. Only a confirmed object deletion may
        // remove the row (and its metadata); a failed deletion keeps
        // both rows so a later sweep retries instead of orphaning the
        // object with no tracking record.
        const remaining = await deleteKeys(
          store, [out.deletablePath], null, nowMs).catch(() => [out.deletablePath]);
        if (remaining.length === 0)
          await store.removeMarkerRecord?.(marker.markerId).catch(() => {});
      }
    }
  }
  if (store.supportsAudit && typeof store.purgeAudit === "function") {
    summary.auditPurged = await store
      .purgeAudit(nowMs - 30 * 24 * 60 * 60 * 1000).catch(() => 0);
  }
  // Config codes (#645): delete ciphertexts of revoked/expired/
  // retry-window-passed records; metadata rows stay for audit.
  if (store.supportsConfigCodes &&
      typeof store.purgeConfigCodes === "function") {
    summary.configCodesPurged = await store.purgeConfigCodes({
      nowMs, retryWindowMs: CONFIG_CODE_LIMITS.retryWindowMs,
    }).catch(() => 0);
  }

  const candidates = await store.listSweepCandidates(nowMs, cfg);
  summary.scanned = candidates.length;
  for (const candidate of candidates) {
    const after = await applyTimeRules(store, candidate, nowMs, cfg, log, notify, ctx);
    if (after.status === "expired" && candidate.status !== "expired") summary.expired++;
    if (after.status === "queued" && candidate.status === "claimed") summary.requeued++;
    if (after.status === "failed" && candidate.status !== "failed")
      summary.attemptsExhausted++;
  }
  return summary;
}

/** LEASE_MS / MAX_ATTEMPTS deployment overrides (#444 slice A).
 *  Out-of-range values are ignored (defaults stand) rather than
 *  bricking the queue: lease 1 minute..24 hours, attempts 1..100. */
export function applyLeaseEnvConfig(cfg, env) {
  if (env?.LEASE_MS) {
    const v = Number(env.LEASE_MS);
    if (Number.isFinite(v) && v >= 60 * 1000 && v <= 24 * 60 * 60 * 1000)
      cfg.leaseMs = Math.floor(v);
  }
  if (env?.MAX_ATTEMPTS) {
    const v = Number(env.MAX_ATTEMPTS);
    if (Number.isInteger(v) && v >= 1 && v <= 100)
      cfg.maxAttempts = v;
  }
  return cfg;
}

function defaultLog(event, record, nowMs) {
  // id, status, time only. Never tokens, never photo content or meta.
  console.log(JSON.stringify({
    event, id: record.id, status: record.status,
    at: new Date(nowMs).toISOString(),
  }));
}

// ------------------------------------------------------------------ handler

export function createHandler({ store, env = {}, now = () => Date.now(), log = defaultLog, config = {}, notify }) {
  // Notify hub (#444 slice B): derived from env unless a notifier is
  // injected (tests). An injected notifier counts as enabled; env
  // NOTIFY_ENABLED=1 without the NOTIFY_DO binding leaves the
  // notifier null so the endpoint can answer 503 instead of
  // pretending push works.
  const notifier = notify !== undefined ? notify : notifyFromEnv(env);
  if (env.NOTIFY_ENABLED === "1" || notifier) config = { ...config, notifyEnabled: true };
  const cfg = applyLeaseEnvConfig({ ...DEFAULTS, ...config }, env);
  if (env.RATE_LIMIT_PER_MINUTE) {
    const parsed = Number(env.RATE_LIMIT_PER_MINUTE);
    if (Number.isFinite(parsed) && parsed > 0) cfg.rateLimitPerMinute = parsed;
  }
  // Marker cache is opt-in per deployment and additionally needs
  // per-device marker consent; TTL can only shrink below 7 days.
  if (env.MARKER_CACHE_ENABLED === "1") cfg.markerCacheEnabled = true;
  if (env.MARKER_TTL_DAYS) {
    const days = Number(env.MARKER_TTL_DAYS);
    if (Number.isFinite(days) && days > 0)
      cfg.markerTtlMs = Math.min(days, 7) * 24 * 60 * 60 * 1000;
  }
  cfg.markerTtlMs = Math.min(cfg.markerTtlMs, 7 * 24 * 60 * 60 * 1000);
  if (env.REQUIRE_SERVER_CONSENT === "1") cfg.requireServerConsent = true;
  if (env.REQUIRE_SERVER_CONSENT === "0") cfg.requireServerConsent = false;
  if (env.MAX_JOBS_PER_DAY) {
    const v = Number(env.MAX_JOBS_PER_DAY);
    if (Number.isFinite(v) && v > 0) cfg.maxJobsPerDay = v;
  }
  if (env.MAX_BYTES_PER_DAY) {
    const v = Number(env.MAX_BYTES_PER_DAY);
    if (Number.isFinite(v) && v > 0) cfg.maxBytesPerDay = v;
  }
  // One-key kill switch (P0): blocks new uploads/claims/results,
  // still allows cancel/ack/download so photos can be withdrawn.
  if (env.QUEUE_KILL_SWITCH === "1" || env.QUEUE_ENABLED === "0")
    cfg.killSwitch = true;
  const revokedDeviceHashes = new Set(
    String(env.REVOKED_DEVICE_HASHES ?? "").split(",").map((x) => x.trim()).filter(Boolean),
  );
  // Simple per-token minute window. In production each Worker isolate has
  // its own counter, so this is a soft abuse brake, not a hard quota;
  // README states this limitation plainly.
  const rateBuckets = new Map();

  function checkRateLimit(role, nowMs, routeClass = "general", deviceKey = "") {
    const windowStart = Math.floor(nowMs / 60000);
    // Global per-role bucket plus a per-route-class/per-device
    // bucket: either one tripping returns 429 + Retry-After.
    // Health probing is capped tighter (30/min, #402). Buckets are
    // per-isolate memory, a soft abuse brake, not a hard quota.
    const buckets = [
      [`${role}:all::${windowStart}`, cfg.rateLimitPerMinute],
      [`${role}:${routeClass}:${deviceKey}:${windowStart}`,
        routeClass === "health"
          ? Math.min(30, cfg.rateLimitPerMinute)
          : cfg.rateLimitPerMinute],
    ];
    let limited = false;
    for (const [key, limit] of buckets) {
      const next = (rateBuckets.get(key) ?? 0) + 1;
      rateBuckets.set(key, next);
      if (next > limit) limited = true;
    }
    if (rateBuckets.size > 5000) {
      for (const k of rateBuckets.keys())
        if (!k.endsWith(`:${windowStart}`)) rateBuckets.delete(k);
    }
    if (limited) throw err.rateLimited();
  }

  async function authenticate(request, requiredRole, action = "general") {
    const header = request.headers.get("authorization") ?? "";
    const presented = header.startsWith("Bearer ") ? header.slice(7) : "";
    const appToken = env.APP_TOKEN;
    const operatorToken = env.OPERATOR_TOKEN;
    if (!appToken || !operatorToken || appToken === operatorToken)
      throw new ApiError(500, "internal_error", "队列未配置");
    // Rotation window: *_NEXT tokens are accepted alongside the
    // current ones so a holder can switch before the old token is
    // revoked. Scoped operator tokens (read/claim/result) limit a
    // leaked operator credential to one action class; the master
    // OPERATOR_TOKEN still covers all operator actions.
    const scoped = {
      read: env.OPERATOR_READ_TOKEN,
      claim: env.OPERATOR_CLAIM_TOKEN,
      result: env.OPERATOR_RESULT_TOKEN,
    };
    let role = null;
    let scope = null;
    if (await tokenMatches(presented, appToken) ||
        (env.APP_TOKEN_NEXT && await tokenMatches(presented, env.APP_TOKEN_NEXT)))
      role = "app";
    else if (await tokenMatches(presented, operatorToken) ||
        (env.OPERATOR_TOKEN_NEXT && await tokenMatches(presented, env.OPERATOR_TOKEN_NEXT))) {
      role = "operator"; scope = "all";
    } else {
      for (const [name, token] of Object.entries(scoped)) {
        if (token && await tokenMatches(presented, token)) {
          role = "operator"; scope = name; break;
        }
      }
    }
    if (!role) throw err.unauthorized();
    if (role !== requiredRole) throw err.forbidden();
    // action is one scope name, or a list of acceptable scopes (the
    // notify endpoint takes claim-or-master, never read). The master
    // OPERATOR_TOKEN (scope "all") always passes.
    const allowedActions = Array.isArray(action) ? action : [action];
    if (role === "operator" && scope !== "all" && !allowedActions.includes(scope))
      throw err.forbidden();
    // Token hash only, for rate-limit bucketing (#402 health). The
    // raw token never leaves this function and is never logged.
    const tokenHash = await sha256Hex(encoder.encode(presented));
    return { role, tokenHash };
  }

  async function audit(action, jobId, actorRole, nowMs) {
    if (!store.supportsAudit || typeof store.addAudit !== "function") return;
    // Best-effort: audit carries action/id/time only, never paths,
    // marker ids or tokens. A failed audit write is logged by event
    // name only and does not resurrect deleted photos.
    await store.addAudit({ action, jobId, actorRole, nowMs }).catch(() => {});
  }

  async function deviceHashOf(deviceId) {
    if (!deviceId || !DEVICE_ID_PATTERN.test(deviceId)) return null;
    const hash = await sha256Hex(encoder.encode(deviceId));
    if (revokedDeviceHashes.has(hash)) throw err.forbidden();
    return hash;
  }

  const DEVICE_CREDENTIAL_PATTERN = /^[A-Za-z0-9_-]{32,128}$/;
  async function presentedCredentialHash(request) {
    const presented = request.headers.get("x-device-credential") ?? "";
    if (!DEVICE_CREDENTIAL_PATTERN.test(presented)) return null;
    return sha256Hex(encoder.encode(presented));
  }

  /** Verify the presented device credential against the enrolled
   *  binding for this deviceId. This is what makes consent/marker/job
   *  operations attributable to the device itself rather than to any
   *  holder of the shared APP_TOKEN who knows a deviceId. Stores
   *  without the capability refuse the write (fail closed). */
  async function requireDeviceCredential(request, deviceId) {
    const deviceIdHash = await deviceHashOf(deviceId);
    if (!deviceIdHash) throw err.deviceCredential();
    if (!store.supportsDeviceCredential ||
        typeof store.verifyDeviceCredential !== "function")
      throw err.queueUnavailable("设备凭据绑定不可用，请改走手动转发");
    const credentialHash = await presentedCredentialHash(request);
    if (!credentialHash) throw err.deviceCredential();
    const ok = await store.verifyDeviceCredential(
      { deviceIdHash, credentialHash });
    if (!ok) throw err.deviceCredential();
    return { deviceIdHash, credentialHash };
  }

  /** Job access binding: the caller must present the credential of
   *  the device that created the job (x-device-id + credential). */
  async function requireDeviceForRecord(request, record) {
    if (!record.deviceIdHash) throw err.deviceCredential();
    const { deviceIdHash } = await requireDeviceCredential(
      request, request.headers.get("x-device-id") ?? "");
    if (deviceIdHash !== record.deviceIdHash) throw err.deviceCredential();
  }

  async function enrollDevice(request, nowMs) {
    if (!store.supportsDeviceCredential ||
        typeof store.enrollDevice !== "function")
      throw err.queueUnavailable("设备凭据绑定不可用，请改走手动转发");
    const body = await readJsonBody(request);
    rejectUnknownKeys(body, new Set(["deviceId"]));
    const deviceIdHash = await deviceHashOf(body.deviceId);
    if (!deviceIdHash) throw err.invalid("deviceId 不合法");
    const credentialHash = await presentedCredentialHash(request);
    if (!credentialHash) throw err.deviceCredential();
    const out = await store.enrollDevice(
      { deviceIdHash, credentialHash, nowMs });
    if (out?.conflict) throw err.deviceConflict();
    if (!out?.enrolled) throw err.deviceCredential();
    await audit("device_enrolled", null, "app", nowMs);
    return jsonResponse(200, { enrolled: true });
  }

  async function requireConsent(deviceIdHash, scope, version, credentialHash) {
    if (!store.supportsConsent || typeof store.checkConsent !== "function")
      throw err.queueUnavailable("服务端同意不可用，请改走手动转发");
    if (!deviceIdHash) throw err.consentRequired();
    const ok = await store.checkConsent(
      { deviceIdHash, scope, version, credentialHash });
    if (!ok) throw err.consentRequired();
  }

  /** Consent re-check after a write lands: a revocation that raced
   * the upload must not leave a live job or marker behind. Returns
   * false only on a definite consent_required; other failures keep
   * the already-stored record (revoke sweep will still clean it). */
  async function consentStillValid(deviceIdHash, checks, credentialHash) {
    for (const [scope, version] of checks) {
      try {
        await requireConsent(deviceIdHash, scope, version, credentialHash);
      } catch (e) {
        if (e instanceof ApiError && e.code === "consent_required")
          return false;
      }
    }
    return true;
  }

  /** Revoke one marker and delete its object; remove the marker row
   *  (metadata) only once the object deletion is confirmed. Returns
   *  true when nothing is left pending. */
  async function revokeMarkerFully(markerId, deviceIdHash, nowMs) {
    let out;
    try {
      out = await store.revokeMarker(markerId, deviceIdHash, nowMs);
    } catch {
      return false; // not tracked as done: caller reports pending
    }
    if (!out) return true; // already gone / not this device's marker
    if (!out.deletablePath) return false;
    const remaining = await deleteKeys(store, [out.deletablePath], null, nowMs)
      .catch(() => [out.deletablePath]);
    if (remaining.length > 0) return false;
    await store.removeMarkerRecord?.(markerId).catch(() => {});
    return true;
  }

  /** Daily hard stop (P0). Counting口径: a new job counts 1 job +
   *  its inline-uploaded bytes (marker-referenced bytes were counted
   *  at marker upload); a marker upload counts its bytes; a result
   *  upload counts its bytes. Idempotent retries of an already-stored
   *  job/result count nothing. Every production store reserves
   *  atomically in shared storage (Supabase RPC row, single DO
   *  SQLite, D1 conditional upsert); a store without that capability
   *  refuses the write instead of degrading to a per-isolate soft
   *  counter that cannot guarantee the cap. */
  async function reserveUsage(nowMs, jobs, bytes) {
    if (!store.supportsUsage || typeof store.reserveUsage !== "function")
      throw err.queueUnavailable(
        "每日额度硬停不可用，拒绝写入，请改走手动转发");
    const day = new Date(nowMs).toISOString().slice(0, 10);
    const ok = await store.reserveUsage({
      day, jobs, bytes,
      maxJobs: cfg.maxJobsPerDay, maxBytes: cfg.maxBytesPerDay,
    });
    if (!ok) throw err.queueUnavailable("今日队列额度已用完，请改走手动转发");
  }

  /** Per-upload object generation suffix: paths are never reused, so
   *  delete-outbox rows can never point at a later live upload. */
  function objectGeneration() {
    return crypto.randomUUID().replace(/-/g, "").slice(0, 16);
  }

  function requireQueueOpen() {
    if (cfg.killSwitch) throw err.queueUnavailable("队列已暂停，请改走手动转发");
  }

  async function requireJobSecret(request, record) {
    if (!record.jobSecretHash) return;
    const presented = request.headers.get("x-job-secret") ?? "";
    const hash = presented ? await sha256Hex(encoder.encode(presented)) : "";
    const a = encoder.encode(hash);
    const b = encoder.encode(record.jobSecretHash);
    if (!presented || !constantTimeEqual(a, b)) throw err.forbidden();
  }

  async function getFresh(id, nowMs, ctx = null) {
    if (!ID_PATTERN.test(id)) throw err.notFound();
    const record = await store.get(id);
    if (!record) throw err.notFound();
    return applyTimeRules(store, record, nowMs, cfg, log, notifier, ctx);
  }

  // ------------------------------------------------------------ App routes

  async function createRequest(request, nowMs, ctx = null) {
    requireQueueOpen();
    // Bounded streaming read before form parsing: ~16MB cap, enforced on
    // the actual bytes, not on a (possibly absent) Content-Length.
    const form = await readFormBounded(request, cfg.maxCreateBodyBytes);
    const metaRaw = form.get("meta");
    if (typeof metaRaw !== "string") throw err.invalidMeta("缺少 meta 字段");
    const meta = validateMeta(metaRaw);
    if (meta.photos.length > cfg.maxPhotos)
      throw err.tooLarge(`最多 ${cfg.maxPhotos} 张照片`);

    const declaredFields = new Set(
      meta.photos.map((p) => p.field).filter(Boolean));
    for (const key of form.keys()) {
      if (key !== "meta" && !declaredFields.has(key))
        throw err.invalid(`不允许的表单字段: ${key}`);
    }

    // The job is bound to the enrolled device credential, not to a
    // self-reported deviceId under the shared APP_TOKEN.
    const { deviceIdHash, credentialHash } =
      await requireDeviceCredential(request, meta.deviceId);
    const usesMarkers = meta.photos.some((p) => p.markerId);
    if (usesMarkers && !cfg.markerCacheEnabled)
      throw err.queueUnavailable("照片标记缓存未启用，请上传照片或改走手动转发");
    if (meta.consentVersion !== cfg.consentVersion)
      throw err.consentRequired();
    if (cfg.requireServerConsent)
      await requireConsent(deviceIdHash, "queue", cfg.consentVersion, credentialHash);

    // Validate everything before anything is stored: a rejected upload
    // must leave no objects behind. Marker references resolve to the
    // cached object only after ownership, role, hash, expiry and the
    // separate marker consent all check out; a marker id alone is a
    // locator, never a credential, and misses do not reveal whether
    // another device owns that marker.
    const inputs = [];
    let total = 0;
    let uploadedBytes = 0;
    for (let index = 0; index < meta.photos.length; index++) {
      const photo = meta.photos[index];
      if (photo.markerId) {
        if (!store.supportsMarkers || typeof store.getMarker !== "function")
          throw err.queueUnavailable("照片标记缓存不可用，请上传照片或改走手动转发");
        const marker = await store.getMarker(photo.markerId);
        const usable = marker && marker.status === "active" &&
          marker.expiresAt > nowMs && deviceIdHash &&
          marker.deviceIdHash === deviceIdHash && marker.role === photo.role &&
          (!photo.sha256 || photo.sha256 === marker.sha256);
        if (!usable)
          throw new ApiError(422, "marker_missing", "标记照片已过期或不可用，请重新上传");
        await requireConsent(
          deviceIdHash, `marker_${photo.role}`, cfg.markerConsentVersion,
          credentialHash);
        total += marker.size;
        if (total > cfg.maxTotalBytes) throw err.tooLarge("上传总大小超过上限");
        inputs.push({
          index, role: photo.role, sha256: marker.sha256, size: marker.size,
          contentType: marker.contentType, key: marker.key,
          markerId: marker.markerId, bytes: null,
        });
        continue;
      }
      const image = await readImage(form.get(photo.field), {
        maxBytes: cfg.maxPhotoBytes, label: photo.field,
      });
      if (photo.sha256 && photo.sha256 !== image.sha256) throw err.checksum();
      total += image.size;
      uploadedBytes += image.size;
      if (total > cfg.maxTotalBytes) throw err.tooLarge("上传总大小超过上限");
      inputs.push({
        index, role: photo.role, sha256: image.sha256, size: image.size,
        contentType: image.contentType,
        key: `requests/${meta.id}/inputs/${index}-${image.sha256}-${objectGeneration()}`,
        markerId: null, bytes: image.bytes,
      });
    }

    const contentHash = await sha256Hex(encoder.encode(JSON.stringify({
      id: meta.id, outfitId: meta.outfitId ?? null, note: meta.note ?? null,
      photos: inputs.map(({ role, sha256, markerId }) => ({ role, sha256, markerId })),
    })));

    // Daily hard stop, reserved before objects land. An idempotent
    // retry of an already-stored identical request does not consume
    // quota again.
    const prior = await store.get(meta.id).catch(() => null);
    if (prior && prior.deviceIdHash !== deviceIdHash)
      throw err.idConflict();
    if (!prior || prior.contentHash !== contentHash)
      await reserveUsage(nowMs, 1, uploadedBytes);

    // Write uploaded objects (marker objects already exist), tracking
    // what landed: if a write fails halfway, the objects already
    // written are cleaned up (and tracked in pending_deletes if that
    // cleanup deletion also fails), never left as untracked orphans.
    const writtenKeys = [];
    try {
      for (const input of inputs) {
        if (!input.bytes) continue;
        await store.putObject(input.key, input.bytes, input.contentType);
        writtenKeys.push(input.key);
      }
    } catch (writeError) {
      const existing = await store.get(meta.id).catch(() => null);
      const kept = new Set(existing ? allKeys(existing, { includeMarkers: true }) : []);
      await deleteKeys(
        store, writtenKeys.filter((k) => !kept.has(k)), null, nowMs,
      );
      throw writeError;
    }

    const record = {
      id: meta.id, status: "queued",
      createdAt: nowMs, updatedAt: nowMs,
      claimedAt: null, leaseExpiresAt: null, claimId: null, resultReadyAt: null,
      meta: {
        outfitId: meta.outfitId ?? null, note: meta.note ?? null,
        photos: inputs.map(({ role, sha256, markerId }) => ({ role, sha256, markerId })),
      },
      inputs: inputs.map(({ bytes, ...rest }) => rest),
      result: null, failReason: null, contentHash, pendingDeleteKeys: [],
      deviceIdHash, deviceCredentialHash: credentialHash,
      jobSecretHash: meta.jobSecretHash ?? null,
      consentVersion: meta.consentVersion,
      markerRefs: inputs.map((i) => i.markerId).filter(Boolean),
      attempts: 0,
      // Re-validated atomically by the store at insert time (Memory:
      // same synchronous section; Supabase: consent/marker rows locked
      // FOR SHARE inside tryon_create_job). The handler pre-checks
      // above are only an early rejection; this is what closes the
      // revocation race. Queue consent is required when configured,
      // and enforced whenever a consent row exists (a revocation
      // tombstone must block new jobs even in demo opt-out mode).
      consentChecks: [
        ...(store.supportsConsent ? [{
          scope: "queue", version: cfg.consentVersion,
          required: cfg.requireServerConsent,
        }] : []),
        ...[...new Set(inputs.filter((i) => i.markerId).map((i) => i.role))]
          .map((role) => ({
            scope: `marker_${role}`, version: cfg.markerConsentVersion,
            required: true,
          })),
      ],
    };
    let created;
    let stored;
    let consentRequired = false;
    let markerMissing = false;
    let deviceCredentialRequired = false;
    try {
      ({ created, record: stored, consentRequired, markerMissing,
         deviceCredentialRequired } = await store.create(record));
    } catch (createError) {
      const existing = await store.get(meta.id).catch(() => null);
      const kept = new Set(existing ? allKeys(existing, { includeMarkers: true }) : []);
      await deleteKeys(
        store, writtenKeys.filter((k) => !kept.has(k)), null, nowMs,
      );
      throw createError;
    }
    if (!created && deviceCredentialRequired) {
      const kept = new Set(stored ? allKeys(stored, { includeMarkers: true }) : []);
      await deleteKeys(
        store, writtenKeys.filter((k) => !kept.has(k)), null, nowMs,
      ).catch(() => {});
      throw err.deviceCredential();
    }
    if (!created && (consentRequired || markerMissing)) {
      // A revocation (or marker expiry/revoke) landed between the
      // pre-checks and the atomic create. Nothing new was stored;
      // delete the objects this request wrote, and if an earlier
      // identical job is still live, cancel + scrub it instead of
      // returning it as a successful idempotent retry.
      const kept = new Set(stored && !consentRequired
        ? allKeys(stored, { includeMarkers: true }) : []);
      await deleteKeys(
        store, writtenKeys.filter((k) => !kept.has(k)), null, nowMs,
      ).catch(() => {});
      if (stored && consentRequired &&
          ["queued", "claimed", "result_ready"].includes(stored.status)) {
        const keys = allKeys(stored);
        const markerRefs = stored.markerRefs ?? [];
        await store.transition(stored.id,
          ["queued", "claimed", "result_ready"],
          terminalPatch(stored, "cancelled", nowMs)).catch(() => null);
        await deleteKeys(store, keys, null, nowMs).catch(() => {});
        for (const markerId of markerRefs)
          await revokeMarkerFully(markerId, deviceIdHash, nowMs);
      }
      if (consentRequired) throw err.consentRequired();
      throw new ApiError(422, "marker_missing", "标记照片已过期或不可用，请重新上传");
    }
    if (!created) {
      const kept = new Set(allKeys(stored, { includeMarkers: true }));
      await deleteKeys(
        store, writtenKeys.filter((k) => !kept.has(k)), null, nowMs,
      );
      if (stored.contentHash !== contentHash) throw err.idConflict();
      const fresh = await applyTimeRules(store, stored, nowMs, cfg, log, notifier, ctx);
      return jsonResponse(200, publicView(fresh));
    }
    // Consent revocation racing this create: if consent is gone now,
    // cancel the just-created job and delete its own photos instead
    // of leaving a live request the revocation already swept past.
    const consentChecks = [];
    if (cfg.requireServerConsent)
      consentChecks.push(["queue", cfg.consentVersion]);
    for (const role of new Set(inputs.filter((i) => i.markerId).map((i) => i.role)))
      consentChecks.push([`marker_${role}`, cfg.markerConsentVersion]);
    if (consentChecks.length &&
        !(await consentStillValid(deviceIdHash, consentChecks, credentialHash))) {
      const keys = allKeys(stored);
      const markerRefs = stored.markerRefs ?? [];
      await store.transition(stored.id, ["queued"],
        terminalPatch(stored, "cancelled", nowMs)).catch(() => null);
      await deleteKeys(store, keys, null, nowMs).catch(() => {});
      for (const markerId of markerRefs)
        await revokeMarkerFully(markerId, deviceIdHash, nowMs);
      throw err.consentRequired();
    }
    log("queued", stored, nowMs);
    await audit("queued", stored.id, "app", nowMs);
    // Wake the generation side (#444 slice B). Only a genuinely new
    // queued record broadcasts: idempotent retries returned above,
    // and the consent-revocation race cancelled instead of reaching
    // here. Best-effort; failure keeps the 201.
    await emitWorkAvailable(notifier, cfg, nowMs, ctx);
    return jsonResponse(201, publicView(stored));
  }

  async function downloadResult(id, nowMs, ctx = null) {
    const record = await getFresh(id, nowMs, ctx);
    if (record.status !== "result_ready" || !record.result?.key)
      throw err.stateConflict("结果尚未就绪或已不可下载");
    const obj = await store.getObject(record.result.key);
    if (!obj) throw err.stateConflict("结果对象已删除");
    // Re-check after the object read (same pattern as downloadInput):
    // a cancel/ack that landed while KV was being read - including
    // the window where a KV delete is still propagating and the
    // bytes above are stale - must not receive the result.
    const fresh = await store.get(id);
    if (!fresh || fresh.status !== "result_ready" ||
        fresh.result?.key !== record.result.key)
      throw err.stateConflict("结果已不可下载");
    return new Response(obj.bytes, {
      status: 200,
      headers: {
        "content-type": record.result.contentType,
        "cache-control": "no-store",
        "x-content-sha256": record.result.sha256,
      },
    });
  }

  async function ack(id, request, nowMs, ctx = null) {
    const record = await getFresh(id, nowMs, ctx);
    // Optional result hash: when the App sends the hash it verified
    // after decoding, it must match before the result is deleted.
    const bodyBytes = await readBodyBounded(request, 64 * 1024);
    if (bodyBytes?.length) {
      let body = null;
      try { body = JSON.parse(new TextDecoder().decode(bodyBytes)); } catch {
        throw err.invalid("ack 请求体必须是 JSON");
      }
      if (!body || typeof body !== "object" || Array.isArray(body))
        throw err.invalid("ack 请求体必须是 JSON 对象");
      for (const key of Object.keys(body))
        if (key !== "sha256") throw err.invalid(`不允许的字段: ${key}`);
      if (body.sha256 !== undefined) {
        if (!/^[0-9a-f]{64}$/.test(body.sha256 ?? "") ||
            (record.result && body.sha256 !== record.result.sha256))
          throw new ApiError(422, "validation_failed", "结果图校验和不一致");
      }
    }
    if (record.status === "done") return jsonResponse(200, publicView(record));
    if (record.status !== "result_ready")
      throw err.stateConflict("只有结果已回传的请求可以确认下载");
    const keys = allKeys(record);
    const updated = await store.transition(
      id, ["result_ready"], terminalPatch(record, "done", nowMs));
    if (!updated) {
      const fresh = await store.get(id);
      if (fresh?.status === "done") return jsonResponse(200, publicView(fresh));
      throw err.stateConflict();
    }
    log("done", updated, nowMs);
    await deleteKeys(store, keys, updated, nowMs);
    return jsonResponse(200, publicView((await store.get(id)) ?? updated));
  }

  async function cancel(id, nowMs, ctx = null) {
    const record = await getFresh(id, nowMs, ctx);
    if (record.status === "cancelled")
      return jsonResponse(200, publicView(record));
    if (TERMINAL.has(record.status))
      throw err.stateConflict("已结束的请求不能取消");
    const keys = allKeys(record);
    const updated = await store.transition(
      id, ["queued", "claimed", "result_ready"],
      terminalPatch(record, "cancelled", nowMs),
    );
    if (!updated) {
      const fresh = await store.get(id);
      if (fresh?.status === "cancelled")
        return jsonResponse(200, publicView(fresh));
      throw err.stateConflict();
    }
    log("cancelled", updated, nowMs);
    await deleteKeys(store, keys, updated, nowMs);
    return jsonResponse(200, publicView((await store.get(id)) ?? updated));
  }

  // -------------------------------------------------------- Operator routes

  async function listQueue(nowMs, ctx = null) {
    // Lazy expiry so the operator never sees (or claims) a stale request.
    await sweep(store, nowMs, cfg, log, notifier, ctx);
    const queued = await store.listQueued(50);
    return jsonResponse(200, {
      requests: queued.map((r) => publicView(r, { operator: true })),
    });
  }

  async function claim(id, nowMs, ctx = null) {
    requireQueueOpen();
    await getFresh(id, nowMs, ctx); // applies lease recovery / expiry first
    // Fresh claim generation. The previous claimer's claimId (if any)
    // stops matching from this moment, even though the operator token is
    // the same: isolation is per claim, not per token holder.
    const claimId = crypto.randomUUID();
    const updated = await store.claim(
      id, claimId, nowMs, cfg.leaseMs, cfg.maxAttempts);
    if (!updated) throw err.stateConflict("请求不在排队状态，领取失败");
    log("claimed", updated, nowMs);
    return jsonResponse(200, publicView(updated, { operator: true, includeClaimId: true }));
  }

  /** Atomic claim-next (#444 slice A): sweep first so expired leases
   *  re-queue (or fail at the attempts cap) and stale queued records
   *  expire, then take the oldest claimable record in one atomic
   *  store operation. Empty queue is 204, not an error: the watcher
   *  wakes on work_available and an empty answer just means another
   *  claimer won or the event was a duplicate. */
  async function claimNext(nowMs, ctx = null) {
    requireQueueOpen();
    await sweep(store, nowMs, cfg, log, notifier, ctx);
    const claimId = crypto.randomUUID();
    const updated = await store.claimNext(
      claimId, now(), cfg.leaseMs, cfg.maxAttempts);
    if (!updated)
      return new Response(null, {
        status: 204, headers: { "cache-control": "no-store" },
      });
    log("claimed", updated, now());
    return jsonResponse(200, publicView(updated, { operator: true, includeClaimId: true }));
  }

  /** Lease renewal (#444 slice A): the current claimer extends its
   *  lease by cfg.leaseMs from now. Judged against a fresh clock
   *  after the body transfer, and the store re-checks status +
   *  claimId + unexpired lease in the same atomic update, so an
   *  expired or superseded claim gets 409 and is never revived. */
  async function renewLease(id, request, nowMs, ctx = null) {
    // No kill-switch check: pausing new work must not strand a claim
    // already being generated. Renewal only extends an existing
    // valid claim; create/claim/result stay blocked while paused.
    const body = await readJsonBody(request);
    rejectUnknownKeys(body, new Set(["claimId"]));
    const claimId = presentedClaimId(body?.claimId);
    const record = await getFresh(id, nowMs, ctx);
    requireCurrentClaim(record, claimId, now());
    const updated = await store.renewLease(id, claimId, now(), cfg.leaseMs);
    if (!updated) throw staleClaim();
    log("lease_renewed", updated, now());
    return jsonResponse(200, {
      id: updated.id,
      status: updated.status,
      leaseExpiresAt: new Date(updated.leaseExpiresAt).toISOString(),
      attempts: updated.attempts ?? 0,
    });
  }

  /** The record must currently be claimed by exactly this claimId with an
   *  unexpired lease. getFresh has already applied lease recovery, so a
   *  stale claimer sees either queued (claimId cleared) or a newer
   *  claimId; both are 409 here, and the atomic transition guard covers
   *  the race between this check and the write. Callers must pass a
   *  freshly read now() from just before the actual operation, not the
   *  request-start time: processing (body/object transfer) may cross
   *  the lease deadline, and the old claim must then be rejected. */
  function requireCurrentClaim(record, claimId, nowMs) {
    if (
      record.status !== "claimed" ||
      !claimId ||
      record.claimId !== claimId ||
      record.leaseExpiresAt == null ||
      record.leaseExpiresAt <= nowMs
    ) throw staleClaim();
  }

  async function downloadInput(id, indexRaw, request, nowMs, ctx = null) {
    // claimId travels in a header, never the URL (URLs get logged).
    const claimId = presentedClaimId(request.headers.get("x-claim-id"));
    const record = await getFresh(id, nowMs, ctx);
    requireCurrentClaim(record, claimId, now());
    const index = Number(indexRaw);
    const input = record.inputs.find((i) => i.index === index);
    if (!input?.key) throw err.notFound();
    const obj = await store.getObject(input.key);
    if (!obj) throw err.stateConflict("输入照片对象已删除");
    // Re-check after the object read, against a freshly read clock: if
    // the lease expired while reading (whether or not the request was
    // re-claimed meanwhile), this claimer no longer owns the inputs and
    // must not receive them. Checking against the request-start time
    // would let a read that crosses the deadline through.
    const fresh = await store.get(id);
    if (!fresh) throw staleClaim();
    requireCurrentClaim(fresh, claimId, now());
    return new Response(obj.bytes, {
      status: 200,
      headers: {
        "content-type": input.contentType,
        "cache-control": "no-store",
        "x-content-sha256": input.sha256,
      },
    });
  }

  async function uploadResult(id, request, nowMs, ctx = null) {
    requireQueueOpen();
    const record = await getFresh(id, nowMs, ctx);
    // Bounded streaming read before form parsing: ~9MB cap on actual
    // bytes, Content-Length or not. Over the cap: 413, nothing stored.
    const form = await readFormBounded(request, cfg.maxResultBodyBytes);
    for (const key of form.keys())
      if (key !== "result" && key !== "sha256" && key !== "claimId")
        throw err.invalid(`不允许的表单字段: ${key}`);
    const claimId = presentedClaimId(form.get("claimId"));
    const image = await readImage(form.get("result"), {
      maxBytes: cfg.maxResultBytes, label: "result",
    });
    const declaredHash = form.get("sha256");
    if (declaredHash != null) {
      if (typeof declaredHash !== "string" || !/^[0-9a-f]{64}$/.test(declaredHash))
        throw err.invalid("sha256 格式不合法");
      if (declaredHash !== image.sha256) throw err.checksum();
    }

    if (record.status === "result_ready") {
      // Idempotent retry only for the claimer who produced this result:
      // claimId is retained through result_ready for exactly this check.
      // A stale claimer (older generation) gets 409 even with the same
      // image, and a different image is a conflict either way.
      if (!claimId || record.claimId !== claimId) throw staleClaim();
      if (record.result?.sha256 === image.sha256)
        return jsonResponse(200, publicView(record, { operator: true }));
      throw err.stateConflict("结果已回传且内容不同");
    }
    // Fresh clock after the body transfer: if streaming the result
    // crossed the lease deadline, this claim is already stale and
    // nothing is stored. (The record snapshot's leaseExpiresAt is what
    // is compared, so a re-claim during the transfer is caught too:
    // the snapshot lease is the expired one.)
    requireCurrentClaim(record, claimId, now());
    // Result bytes count against the daily hard stop, reserved
    // atomically before the object lands (idempotent same-result
    // retry above counts nothing). No atomic reservation capability
    // means no write, on every production path.
    await reserveUsage(now(), 0, image.size);

    const key = `requests/${id}/result-${image.sha256}-${objectGeneration()}`;
    try {
      await store.putObject(key, image.bytes, image.contentType);
    } catch (writeError) {
      // The object may or may not have landed; remove it unless it is
      // already the stored result (concurrent same-image upload), and
      // track the key in pending_deletes if removal also fails.
      const fresh = await store.get(id).catch(() => null);
      if (fresh?.result?.key !== key)
        await deleteKeys(store, [key], null, now());
      throw writeError;
    }
    // Marker-cached inputs are only unreferenced here; their cache
    // objects live until marker TTL/revoke (separate consent scope).
    const inputKeys = record.inputs
      .filter((i) => !i.markerId).map((i) => i.key).filter(Boolean);
    // Atomic guard: status + this claimId + unexpired lease must still
    // hold at write time, judged against a clock read just before the
    // transition — not the request-start time, so an object write that
    // crosses the lease deadline cannot advance the request. If the
    // lease expired (and someone may have re-claimed) in the meantime,
    // this returns null and the stale result is removed (tracked in
    // pending_deletes if that deletion fails).
    const transitionAt = now();
    let updated;
    try {
      updated = await store.transition(id, ["claimed"], {
        status: "result_ready", resultReadyAt: transitionAt, leaseExpiresAt: null,
        inputs: [],
        result: {
          sha256: image.sha256, size: image.size,
          contentType: image.contentType, key,
        },
        updatedAt: transitionAt,
      }, { claimId, leaseValidAt: transitionAt });
    } catch (transitionError) {
      const fresh = await store.get(id).catch(() => null);
      if (fresh?.result?.key !== key)
        await deleteKeys(store, [key], null, now());
      throw transitionError;
    }
    if (!updated) {
      const fresh = await store.get(id);
      if (fresh?.result?.key !== key)
        await deleteKeys(store, [key], null, now());
      if (
        fresh?.status === "result_ready" &&
        fresh.claimId === claimId &&
        fresh.result?.sha256 === image.sha256
      ) return jsonResponse(200, publicView(fresh, { operator: true }));
      throw staleClaim();
    }
    log("result_ready", updated, transitionAt);
    // Input photos are deleted as soon as the result is safely stored.
    await deleteKeys(store, inputKeys, updated, now());
    return jsonResponse(200, publicView((await store.get(id)) ?? updated, { operator: true }));
  }

  async function fail(id, request, nowMs, ctx = null) {
    const record = await getFresh(id, nowMs, ctx);
    let body;
    try {
      const bytes = await readBodyBounded(request, 64 * 1024);
      body = JSON.parse(new TextDecoder().decode(bytes));
    } catch (e) {
      if (e instanceof ApiError) throw e;
      throw err.invalid("请求体必须是 JSON");
    }
    const claimId = presentedClaimId(body?.claimId);
    if (record.status === "failed") {
      // Idempotent retry only for the claimer who marked it failed.
      if (!claimId || record.claimId !== claimId) throw staleClaim();
      return jsonResponse(200, publicView(record, { operator: true }));
    }
    const reason = body?.reason;
    if (typeof reason !== "string" || reason.trim() === "" || reason.length > 500)
      throw err.invalid("reason 必填且最多 500 字");
    // Failing requires holding the current claim (claim first if queued):
    // a stale claimer must not be able to fail a request that has since
    // been re-claimed by someone else. Judged against a clock read just
    // before the transition, after the body transfer — not the
    // request-start time — so processing that crosses the lease
    // deadline cannot fail the request either.
    const transitionAt = now();
    requireCurrentClaim(record, claimId, transitionAt);
    const keys = allKeys(record);
    const updated = await store.transition(id, ["claimed"],
      terminalPatch(record, "failed", transitionAt, {
        failReason: reason.trim(),
        // Keep the claim generation so only this claimer can
        // idempotently retry the fail call.
        claimId: record.claimId,
      }),
      { claimId, leaseValidAt: transitionAt });
    if (!updated) {
      const fresh = await store.get(id);
      if (fresh?.status === "failed" && fresh.claimId === claimId)
        return jsonResponse(200, publicView(fresh, { operator: true }));
      throw staleClaim();
    }
    log("failed", updated, transitionAt);
    await deleteKeys(store, keys, updated, now());
    return jsonResponse(200, publicView((await store.get(id)) ?? updated, { operator: true }));
  }


  // ------------------------------------------- consent & marker routes
  async function readJsonBody(request) {
    const bytes = await readBodyBounded(request, 64 * 1024);
    try {
      const body = JSON.parse(new TextDecoder().decode(bytes));
      if (!body || typeof body !== "object" || Array.isArray(body))
        throw err.invalid("请求体必须是 JSON 对象");
      return body;
    } catch (e) {
      if (e instanceof ApiError) throw e;
      throw err.invalid("请求体必须是 JSON");
    }
  }

  function rejectUnknownKeys(body, allowed) {
    for (const key of Object.keys(body))
      if (!allowed.has(key)) throw err.invalid(`不允许的字段: ${key}`);
  }

  async function grantConsent(request, nowMs) {
    if (!store.supportsConsent) throw err.queueUnavailable("服务端同意不可用");
    const body = await readJsonBody(request);
    rejectUnknownKeys(body, new Set(["deviceId", "scopes", "version"]));
    const { deviceIdHash, credentialHash } =
      await requireDeviceCredential(request, body.deviceId);
    const scopes = Array.isArray(body.scopes) ? [...new Set(body.scopes)] : [];
    if (!Array.isArray(body.scopes) || scopes.length === 0 ||
        !scopes.every((x) => ["queue", "marker_person", "marker_item"].includes(x)))
      throw err.invalid("scopes 不合法");
    // Version must match the current consent text for each scope;
    // an old-version grant never silently covers new wording.
    // Validate every scope before applying any, so a mixed-version
    // request cannot half-grant.
    for (const scope of scopes) {
      const expected = scope === "queue" ? cfg.consentVersion : cfg.markerConsentVersion;
      if (body.version !== expected)
        throw new ApiError(422, "validation_failed", "同意文案版本已更新，请重新确认");
    }
    for (const scope of scopes) {
      const expected = scope === "queue" ? cfg.consentVersion : cfg.markerConsentVersion;
      const applied = await store.grantConsent(
        { deviceIdHash, scope, version: expected, nowMs, credentialHash });
      // An in-flight grant older than a revocation must not resurrect
      // consent; surface it instead of pretending it was recorded.
      if (applied === false) throw err.consentStale();
    }
    await audit("consent_granted", null, "app", nowMs);
    return jsonResponse(200, { granted: scopes, version: body.version });
  }

  async function revokeConsent(request, nowMs) {
    if (!store.supportsConsent) throw err.queueUnavailable("服务端同意不可用");
    const body = await readJsonBody(request);
    rejectUnknownKeys(body, new Set(["deviceId", "scope"]));
    const { deviceIdHash, credentialHash } =
      await requireDeviceCredential(request, body.deviceId);
    if (body.scope !== undefined &&
        !["queue", "marker_person", "marker_item"].includes(body.scope))
      throw err.invalid("scope 不合法");
    const { revokedScopes = [], staleScopes = [],
            deviceCredentialRequired = false } =
      await store.revokeConsent(
        { deviceIdHash, scope: body.scope ?? null, nowMs, credentialHash });
    if (deviceCredentialRequired) throw err.deviceCredential();
    // A revocation older than the current grant (already in flight
    // when the user re-consented) revokes nothing and must not cancel
    // jobs or delete markers created under the newer consent.
    if (revokedScopes.length === 0 && staleScopes.length > 0)
      throw err.consentStale();
    const revoked = new Set(revokedScopes);
    // Full or queue-scope revocation immediately blocks new uploads
    // (consent check + atomic create check) and cancels live jobs +
    // revokes markers for this device. A marker-scope-only revocation
    // deletes just that namespace's markers and leaves live jobs
    // alone. Marker objects referenced by a just-cancelled job become
    // deletable. Lists are paged by the store, so loop in batches
    // until no live job / active marker remains (bounded, with a
    // no-progress break).
    const fullRevoke = revoked.has("queue");
    let cancelled = 0;
    // Cleanup failures are tracked, never swallowed into a success:
    // anything not confirmed cancelled/deleted makes the response a
    // retryable 503 with cleanupPending, and the App keeps its
    // persisted pending-revoke entry until a retry confirms.
    let cleanupPending = false;
    if (fullRevoke && typeof store.listJobsByDevice === "function") {
      for (let batch = 0; batch < 40; batch++) {
        const jobs = await store.listJobsByDevice(deviceIdHash);
        if (jobs.length === 0) break;
        let progressed = 0;
        for (const job of jobs) {
          const keys = allKeys(job);
          const updated = await store.transition(
            job.id, ["queued", "claimed", "result_ready"],
            terminalPatch(job, "cancelled", nowMs)).catch(() => null);
          if (updated) {
            cancelled++;
            progressed++;
            const remaining = await deleteKeys(store, keys, updated, nowMs)
              .catch(() => keys);
            if (remaining.length > 0) cleanupPending = true;
          } else {
            cleanupPending = true;
          }
        }
        if (progressed === 0) break;
        if (batch === 39) {
          const left = await store.listJobsByDevice(deviceIdHash)
            .catch(() => [1]);
          if (left.length > 0) cleanupPending = true;
        }
      }
    }
    let markersRevoked = 0;
    if (store.supportsMarkers && typeof store.listMarkersByDevice === "function") {
      for (let batch = 0; batch < 40; batch++) {
        const markers = await store.listMarkersByDevice(deviceIdHash);
        let progressed = 0;
        for (const marker of markers) {
          if (!fullRevoke && !revoked.has(`marker_${marker.role}`)) continue;
          let out = null;
          try {
            out = await store.revokeMarker(marker.markerId, deviceIdHash, nowMs);
          } catch {
            cleanupPending = true;
          }
          if (out) {
            markersRevoked++;
            progressed++;
            if (out.deletablePath) {
              const remaining = await deleteKeys(
                store, [out.deletablePath], null, nowMs)
                .catch(() => [out.deletablePath]);
              // Row (metadata) goes only after confirmed deletion;
              // otherwise the revoked row + pending outbox remain
              // for the sweep to finish, and the response says so.
              if (remaining.length === 0) {
                const removed = await store.removeMarkerRecord?.(marker.markerId)
                  .catch(() => false);
                if (removed === false) cleanupPending = true;
              } else {
                cleanupPending = true;
              }
            } else {
              // Still referenced by a live job: deletion completes
              // after that job ends; not yet confirmed.
              cleanupPending = true;
            }
          }
        }
        if (progressed === 0) break;
        if (batch === 39) {
          const left = await store.listMarkersByDevice(deviceIdHash)
            .catch(() => [1]);
          if (left.some((m) => fullRevoke || revoked.has(`marker_${m.role}`)))
            cleanupPending = true;
        }
      }
    }
    await audit("consent_revoked", null, "app", nowMs);
    if (cleanupPending) {
      // Consent itself is revoked (tombstone written); cleanup is
      // tracked in the delete outbox / live rows and this 503 makes
      // the App retry the revoke until everything is confirmed.
      return jsonResponse(503, {
        error: { code: "cleanup_pending",
          message: "同意已撤回，照片清理还没确认，请稍后重试" },
        revoked: true, cleanupPending: true, cancelled, markersRevoked,
        ...(staleScopes.length ? { staleScopes } : {}),
      });
    }
    return jsonResponse(200, {
      revoked: true, cancelled, markersRevoked, cleanupPending: false,
      ...(staleScopes.length ? { staleScopes } : {}),
    });
  }

  function requireMarkersEnabled() {
    if (!cfg.markerCacheEnabled || !store.supportsMarkers)
      throw err.queueUnavailable("照片标记缓存未启用，请上传照片或改走手动转发");
  }

  async function checkMarkers(request, nowMs) {
    requireMarkersEnabled();
    const body = await readJsonBody(request);
    rejectUnknownKeys(body, new Set(["deviceId", "markers"]));
    const { deviceIdHash } =
      await requireDeviceCredential(request, body.deviceId);
    if (!Array.isArray(body.markers) || body.markers.length === 0 ||
        body.markers.length > DEFAULTS.maxPhotos)
      throw err.invalid("markers 必须是 1 到 6 项");
    const hits = [];
    const missing = [];
    for (const item of body.markers) {
      if (!item || typeof item !== "object") throw err.invalid("markers 每项必须是对象");
      rejectUnknownKeys(item, new Set(["markerId", "sha256", "role"]));
      if (!MARKER_ID_PATTERN.test(item.markerId ?? "") ||
          !["person", "item"].includes(item.role) ||
          (item.sha256 !== undefined && !/^[0-9a-f]{64}$/.test(item.sha256)))
        throw err.invalid("markers 每项字段不合法");
      const marker = await store.getMarker(item.markerId);
      const usable = marker && marker.status === "active" &&
        marker.expiresAt > nowMs && marker.deviceIdHash === deviceIdHash &&
        marker.role === item.role &&
        (!item.sha256 || item.sha256 === marker.sha256);
      // Same shape for unknown, expired, revoked and other-device
      // markers: existence of someone else's marker is not revealed.
      if (usable) hits.push(item.markerId); else missing.push(item.markerId);
    }
    return jsonResponse(200, { hits, missing });
  }

  async function uploadMarker(request, nowMs) {
    requireMarkersEnabled();
    requireQueueOpen();
    const form = await readFormBounded(request, cfg.maxPhotoBytes + 64 * 1024);
    const metaRaw = form.get("meta");
    if (typeof metaRaw !== "string") throw err.invalidMeta("缺少 meta 字段");
    let meta;
    try { meta = JSON.parse(metaRaw); } catch { throw err.invalidMeta("meta 不是合法 JSON"); }
    if (!meta || typeof meta !== "object" || Array.isArray(meta))
      throw err.invalidMeta("meta 必须是对象");
    rejectUnknownKeys(meta, new Set(["markerId", "deviceId", "role", "sha256", "consentVersion"]));
    if (!MARKER_ID_PATTERN.test(meta.markerId ?? ""))
      throw err.invalidMeta("markerId 格式不合法");
    if (!["person", "item"].includes(meta.role))
      throw err.invalidMeta("role 只能是 person 或 item");
    if (meta.consentVersion !== cfg.markerConsentVersion)
      throw new ApiError(422, "validation_failed", "同意文案版本已更新，请重新确认");
    for (const key of form.keys())
      if (key !== "meta" && key !== "photo")
        throw err.invalid(`不允许的表单字段: ${key}`);
    const { deviceIdHash, credentialHash } =
      await requireDeviceCredential(request, meta.deviceId);
    // Separate consent per namespace: item consent never implies
    // person-photo consent.
    await requireConsent(
      deviceIdHash, `marker_${meta.role}`, cfg.markerConsentVersion,
      credentialHash);
    const image = await readImage(form.get("photo"), {
      maxBytes: cfg.maxPhotoBytes, label: "photo",
    });
    if (meta.sha256 !== undefined && meta.sha256 !== image.sha256)
      throw err.checksum();
    // Idempotent re-upload of an already-active identical marker
    // writes no new object and counts no bytes; it only refreshes
    // TTL through createMarker. Any other upload writes a fresh
    // generation path and the previous path is deleted after.
    const existingMarker = await store.getMarker(meta.markerId).catch(() => null);
    const alreadyActive = existingMarker &&
      existingMarker.status === "active" &&
      existingMarker.expiresAt > nowMs &&
      existingMarker.deviceIdHash === deviceIdHash &&
      existingMarker.role === meta.role &&
      existingMarker.sha256 === image.sha256;
    const key = alreadyActive
      ? existingMarker.key
      : `markers/${meta.markerId}-${image.sha256}-${objectGeneration()}`;
    if (!alreadyActive) {
      await reserveUsage(nowMs, 0, image.size);
      await store.putObject(key, image.bytes, image.contentType);
    }
    const marker = {
      markerId: meta.markerId, deviceIdHash, role: meta.role,
      sha256: image.sha256, size: image.size, contentType: image.contentType,
      key, consentVersion: cfg.markerConsentVersion,
      deviceCredentialHash: credentialHash,
      createdAt: nowMs, expiresAt: nowMs + cfg.markerTtlMs, status: "active",
    };
    let out;
    try {
      out = await store.createMarker(marker);
    } catch (e) {
      const existing = await store.getMarker(meta.markerId).catch(() => null);
      if (existing?.key !== key) await deleteKeys(store, [key], null, nowMs);
      throw e;
    }
    if (out.deviceCredentialRequired) {
      await deleteKeys(store, [key], null, nowMs).catch(() => {});
      throw err.deviceCredential();
    }
    if (out.consentRequired) {
      // Consent was revoked between the pre-check and the atomic
      // marker create; the store stored/reactivated nothing. Remove
      // the object just written and any pre-existing marker row.
      if (out.marker) await revokeMarkerFully(meta.markerId, deviceIdHash, nowMs);
      else await deleteKeys(store, [key], null, nowMs).catch(() => {});
      throw err.consentRequired();
    }
    if (out.conflict) {
      if (out.marker?.key !== key) await deleteKeys(store, [key], null, nowMs);
      throw err.idConflict();
    }
    if (!(await consentStillValid(
      deviceIdHash, [[`marker_${meta.role}`, cfg.markerConsentVersion]],
      credentialHash))) {
      await revokeMarkerFully(meta.markerId, deviceIdHash, nowMs);
      throw err.consentRequired();
    }
    if (out.previousKey && out.previousKey !== key)
      await deleteKeys(store, [out.previousKey], null, nowMs).catch(() => {});
    await audit("marker_created", null, "app", nowMs);
    return jsonResponse(out.created ? 201 : 200, {
      markerId: meta.markerId, role: meta.role, sha256: image.sha256,
      expiresAt: new Date(out.marker?.expiresAt ?? marker.expiresAt).toISOString(),
    });
  }

  async function revokeMarkerRoute(markerId, request, nowMs) {
    // Deletion is never blocked by the cache switch: turning the
    // cache off must not strand already-cached photos.
    if (!store.supportsMarkers)
      throw err.queueUnavailable("照片标记缓存不可用，请改走手动转发");
    if (!MARKER_ID_PATTERN.test(markerId)) throw err.notFound();
    const body = await readJsonBody(request);
    rejectUnknownKeys(body, new Set(["deviceId"]));
    const { deviceIdHash } =
      await requireDeviceCredential(request, body.deviceId);
    const out = await store.revokeMarker(markerId, deviceIdHash, nowMs);
    if (!out) throw err.notFound();
    let deletionPending = false;
    if (out.deletablePath) {
      const remaining = await deleteKeys(store, [out.deletablePath], null, nowMs)
        .catch(() => [out.deletablePath]);
      deletionPending = remaining.length > 0;
      if (!deletionPending) {
        const removed = await store.removeMarkerRecord?.(markerId)
          .catch(() => false);
        if (removed === false) deletionPending = true;
      }
    } else {
      deletionPending = true; // live job still references it
    }
    await audit("marker_revoked", null, "app", nowMs);
    return jsonResponse(200, { markerId, revoked: true, deletionPending });
  }

  /** Work-available subscription (#444 slice B). Auth already ran
   *  in the router (operator, claim scope or master token; read
   *  scope and App token refused there). Disabled is the same 404
   *  shape as an unknown route; enabled-but-unbound is an honest
   *  503 so a deployment mistake is visible instead of silent. */
  async function notifyEndpoint(request) {
    if (!cfg.notifyEnabled) throw err.notFound();
    if (!notifier)
      throw new ApiError(503, "notify_unavailable", "推送枢纽未绑定");
    return notifier.upgrade(request);
  }

  // ------------------------------------------- config codes (#645 slice 1)
  // One-time redemption codes for signed config import. Create is
  // master-operator only (route action "general": scoped read/claim/
  // result tokens get 403, no token 401; OPERATOR_TOKEN_NEXT counts
  // as master during its rotation window). Redeem is the only
  // unauthenticated route and is matched exactly in fetchHandler;
  // the code itself is the credential. Codes and config plaintext
  // are never logged or audited; audit carries event names only.

  const configCodeUnavailable = () => new ApiError(
    503, "config_code_unavailable", "配置兑换暂不可用，请改走文件导入");
  const configCodeKeyCache = new Map(); // version -> derived keys
  const redeemIpBuckets = new Map();

  function requireConfigCodeStore() {
    if (!store.supportsConfigCodes ||
        typeof store.createConfigCode !== "function" ||
        typeof store.redeemConfigCode !== "function" ||
        typeof store.resetConfigCodeRate !== "function" ||
        typeof store.statusConfigCode !== "function")
      throw configCodeUnavailable();
  }

  /** Current (and, during rotation, previous) CONFIG_CODE_SECRET
   *  entries. Missing/short secret or a bad key version fails
   *  closed with 503: codes are never keyed from OPERATOR_TOKEN. */
  function configCodeSecretEntries() {
    requireConfigCodeStore();
    // A deployment without queue tokens is broken; do not let a
    // redeem consume a code for a config that cannot work.
    if (!env.APP_TOKEN || !env.OPERATOR_TOKEN ||
        env.APP_TOKEN === env.OPERATOR_TOKEN)
      throw configCodeUnavailable();
    const secret = env.CONFIG_CODE_SECRET;
    const versionRaw = env.CONFIG_CODE_KEY_VERSION;
    const version = versionRaw === undefined ? 1 : Number(versionRaw);
    if (typeof secret !== "string" || secret.length < 32 ||
        !Number.isInteger(version) || version <= 0)
      throw configCodeUnavailable();
    const entries = [{ version, secret }];
    const previous = env.CONFIG_CODE_SECRET_PREVIOUS;
    if (previous !== undefined) {
      if (typeof previous !== "string" || previous.length < 32 || version <= 1)
        throw configCodeUnavailable();
      entries.push({ version: version - 1, secret: previous });
    }
    return entries;
  }

  async function configCodeKeys(entry) {
    if (!configCodeKeyCache.has(entry.version))
      configCodeKeyCache.set(entry.version,
        await deriveConfigCodeKeys(entry.secret, entry.version));
    return configCodeKeyCache.get(entry.version);
  }

  /** Strict JSON body for the config-code routes: bounded read,
   *  fatal UTF-8, duplicate keys and unknown fields rejected. */
  async function readStrictJsonBody(request, maxBytes, allowedKeys) {
    const bytes = await readBodyBounded(request, maxBytes);
    let text;
    try {
      text = new TextDecoder("utf-8", { fatal: true }).decode(bytes);
    } catch {
      throw err.invalid("请求体必须是 UTF-8 JSON");
    }
    let body;
    try {
      body = parseJsonObjectStrict(text);
    } catch (e) {
      if (e instanceof ConfigValidationError) throw err.invalid(e.message);
      throw e;
    }
    rejectUnknownKeys(body, allowedKeys);
    return body;
  }

  async function createConfigCode(request, nowMs) {
    const [current] = configCodeSecretEntries();
    const body = await readStrictJsonBody(
      request, CONFIG_CODE_LIMITS.createBodyBytes, new Set(["config"]));
    if (typeof body.config !== "string")
      throw err.invalid("config 必须是签名配置 JSON 原文");
    let verified;
    try {
      verified = await verifySignedConfig(body.config, {
        nowMs,
        // Test-only injection point; productionHandler never sets
        // it, so production always uses the built-in table that
        // mirrors the App's trusted keys.
        trustedKeys: config.trustedConfigKeys ?? TRUSTED_CONFIG_PUBLIC_KEYS,
      });
    } catch (e) {
      if (e instanceof ConfigValidationError)
        throw new ApiError(422, "config_invalid", e.message);
      throw configCodeUnavailable();
    }
    // Pinned at create time from the verified signature; redeem
    // only ever reads this stored value.
    const expiresAtMs = Math.min(
      nowMs + CONFIG_CODE_LIMITS.codeTtlMs, verified.importDeadlineMs);
    const keys = await configCodeKeys(current);
    // Hash collisions (in practice only a reissued short code) get
    // fresh codes; the previous pair is revoked by the store in the
    // same transaction that inserts the new one.
    for (let attempt = 0; attempt < 3; attempt++) {
      const qrCode = generateLongCode();
      const shortCode = generateShortCode();
      const recordId = crypto.randomUUID();
      const [qrHash, shortHash, ciphertext] = await Promise.all([
        configCodeHmacHex(keys.hmacKey, "long", qrCode),
        configCodeHmacHex(keys.hmacKey, "short", shortCode),
        encryptConfig(keys.aesKey, recordId, body.config),
      ]);
      let out;
      try {
        out = await store.createConfigCode({
          id: recordId, qrHash, shortHash, ciphertext,
          cryptoKeyVersion: current.version,
          createdAtMs: nowMs, expiresAtMs,
        });
      } catch {
        throw configCodeUnavailable();
      }
      if (out?.status === "conflict") continue;
      if (out?.status !== "created") throw configCodeUnavailable();
      await audit("config_code_created", null, "operator", nowMs);
      // Codes are returned exactly once, in this response only.
      return jsonResponse(201, {
        recordId,
        qrCode,
        qrPayload: `wenwen-tryon://config-code?v=1&c=${qrCode}`,
        shortCode,
        expiresAt: new Date(expiresAtMs).toISOString(),
      });
    }
    throw configCodeUnavailable();
  }

  /** Per-IP soft bucket (per isolate, 5/minute per kind). The hard
   *  global caps live in the store transaction; this layer only
   *  sheds obvious single-source spam before it writes to the DB. */
  async function checkRedeemIpLimit(request, kind, nowMs, ctx = null) {
    const ip = request.headers.get("cf-connecting-ip") ?? "";
    const windowStart = Math.floor(nowMs / 60000);
    const key = await sha256Hex(encoder.encode(`${kind}|${ip}|${windowStart}`));
    const next = (redeemIpBuckets.get(key)?.count ?? 0) + 1;
    redeemIpBuckets.set(key, { windowStart, count: next });
    if (redeemIpBuckets.size > 5000)
      for (const [k, v] of redeemIpBuckets)
        if (v.windowStart !== windowStart) redeemIpBuckets.delete(k);
    if (next > CONFIG_CODE_LIMITS.perIpPerMinute) {
      // Bounded attempt log (#680): only the first trip per IP
      // window writes an event, so the entry limiter still sheds
      // write load instead of amplifying it.
      if (next === CONFIG_CODE_LIMITS.perIpPerMinute + 1 &&
          typeof store.logConfigCodeEvent === "function") {
        // Fire-and-forget with a short cap: a slow log write must
        // never delay the 429 it is recording.
        const write = store.logConfigCodeEvent({
          eventType: "redeem_attempt", kind, recordId: null,
          outcome: "failed", reason: "rate_limited", atMs: nowMs,
        }).catch(() => {});
        if (ctx?.waitUntil) ctx.waitUntil(write);
        else Promise.race([write,
          new Promise((resolve) => setTimeout(resolve, 250))]).catch(() => {});
      }
      throw err.rateLimited();
    }
  }

  async function redeemConfigCode(request, nowMs, ctx = null) {
    const entries = configCodeSecretEntries();
    const body = await readStrictJsonBody(
      request, CONFIG_CODE_LIMITS.redeemBodyBytes,
      new Set(["kind", "code", "idempotency_key"]));
    const { kind, code, idempotency_key: idempotencyKey } = body;
    const codePattern = kind === "qr" ? LONG_CODE_PATTERN
      : kind === "short" ? SHORT_CODE_PATTERN : null;
    if (!codePattern || typeof code !== "string" ||
        !codePattern.test(code) ||
        typeof idempotencyKey !== "string" ||
        !IDEMPOTENCY_KEY_PATTERN.test(idempotencyKey))
      throw err.invalid("兑换请求格式不合法");
    await checkRedeemIpLimit(request, kind, nowMs, ctx);
    const codeHashes = [];
    const idempotencyHashes = {};
    for (const entry of entries) {
      const keys = await configCodeKeys(entry);
      codeHashes.push(await configCodeHmacHex(
        keys.hmacKey, kind === "qr" ? "long" : "short", code));
      idempotencyHashes[String(entry.version)] =
        await configCodeHmacHex(keys.hmacKey, "idempotency", idempotencyKey);
    }
    const nowDate = new Date(nowMs);
    let out;
    try {
      out = await store.redeemConfigCode({
        kind, codeHashes, idempotencyHashes, nowMs,
        minuteBucketMs: Math.floor(nowMs / 60000) * 60000,
        dayBucketMs: Date.UTC(
          nowDate.getUTCFullYear(), nowDate.getUTCMonth(), nowDate.getUTCDate()),
        minuteLimit: kind === "short"
          ? CONFIG_CODE_LIMITS.shortPerMinute : CONFIG_CODE_LIMITS.qrPerMinute,
        dayLimit: kind === "short"
          ? CONFIG_CODE_LIMITS.shortPerDay : CONFIG_CODE_LIMITS.qrPerDay,
        retryWindowMs: CONFIG_CODE_LIMITS.retryWindowMs,
        maxRedeemCount: CONFIG_CODE_LIMITS.maxRedeemCount,
      });
    } catch {
      // Dependency failure fails closed as 503, never disguised as
      // a wrong code and never waved through without the global cap.
      throw configCodeUnavailable();
    }
    if (out?.status === "rate_limited") throw err.rateLimited();
    // Wrong, expired, revoked, already-redeemed and wrong-
    // idempotency-key all return the identical 404 shape.
    if (out?.status === "not_found") throw err.notFound();
    if (out?.status !== "ok") throw configCodeUnavailable();
    const entry = entries.find((e) => e.version === out.cryptoKeyVersion);
    if (!entry) throw configCodeUnavailable();
    let configText;
    try {
      configText = await decryptConfig(
        (await configCodeKeys(entry)).aesKey, out.recordId, out.ciphertext);
    } catch {
      throw configCodeUnavailable();
    }
    await audit("config_code_redeemed", null, "public", nowMs);
    return jsonResponse(200, { config: configText });
  }

  /** Operator-only status query (#680, master token via route
   *  action "general"): classify a code as active/redeemed/revoked/
   *  expired/not_found with timestamps, without redeeming it and
   *  without returning config plaintext or ciphertext. Not exposed
   *  to the App, so codes cannot be enumerated through it. */
  async function statusConfigCode(request, nowMs) {
    const entries = configCodeSecretEntries();
    const body = await readStrictJsonBody(
      request, CONFIG_CODE_LIMITS.redeemBodyBytes, new Set(["kind", "code"]));
    const { kind, code } = body;
    const codePattern = kind === "qr" ? LONG_CODE_PATTERN
      : kind === "short" ? SHORT_CODE_PATTERN : null;
    if (!codePattern || typeof code !== "string" || !codePattern.test(code))
      throw err.invalid("状态查询请求格式不合法");
    const codeHashes = [];
    for (const entry of entries) {
      const keys = await configCodeKeys(entry);
      codeHashes.push(await configCodeHmacHex(
        keys.hmacKey, kind === "qr" ? "long" : "short", code));
    }
    let out;
    try {
      out = await store.statusConfigCode({ kind, codeHashes, nowMs });
    } catch {
      throw configCodeUnavailable();
    }
    if (out?.status === "not_found")
      return jsonResponse(200, { state: "not_found" });
    if (out?.status !== "ok") throw configCodeUnavailable();
    const isoOrNull = (ms) => (ms == null ? null : new Date(ms).toISOString());
    await audit("config_code_status_checked", null, "operator", nowMs);
    return jsonResponse(200, {
      state: out.state, recordId: out.recordId,
      createdAt: isoOrNull(out.createdAtMs),
      expiresAt: isoOrNull(out.expiresAtMs),
      redeemedAt: isoOrNull(out.redeemedAtMs),
      revokedAt: isoOrNull(out.revokedAtMs),
      redeemCount: out.redeemCount,
    });
  }

  /** Operator quota reset (master token only, via route action):
   *  recovery when guessing spam exhausts the short-code quota.
   *  Re-issuing codes alone does not reset the buckets. */
  async function resetConfigCodeRate(request, nowMs) {
    requireConfigCodeStore();
    const body = await readStrictJsonBody(
      request, CONFIG_CODE_LIMITS.redeemBodyBytes, new Set(["kind"]));
    if (!["qr", "short", "all"].includes(body.kind))
      throw err.invalid("kind 必须是 qr、short 或 all");
    const nowDate = new Date(nowMs);
    let out;
    try {
      out = await store.resetConfigCodeRate({
        kind: body.kind,
        minuteBucketMs: Math.floor(nowMs / 60000) * 60000,
        dayBucketMs: Date.UTC(
          nowDate.getUTCFullYear(), nowDate.getUTCMonth(), nowDate.getUTCDate()),
      });
    } catch {
      throw configCodeUnavailable();
    }
    if (out?.status !== "reset") throw configCodeUnavailable();
    await audit("config_code_rate_reset", null, "operator", nowMs);
    return jsonResponse(200, { reset: true, kind: body.kind });
  }

  // ---------------------------------------------------------------- router

  // Explicit route whitelist (P0): method + path shape + role +
  // operator action class. Anything else is the same 404 shape, so
  // the API surface cannot grow by accident and ids are not probed.
  const ROUTES = [
    // Read-only connectivity check (#402): APP role only, no device
    // credential, no enrollment, no job, no consent write, no photo.
    // Coarse answer only: available, or unavailable while the kill
    // switch pauses new uploads or the daily quota is exhausted.
    // Never leaks switch state, remaining quota, or queue internals.
    { method: "GET", seg: ["v1", "health"], role: "app", cls: "health",
      run: async (_req, _p, nowMs) => {
        if (cfg.killSwitch)
          return jsonResponse(503, { status: "unavailable" });
        // Daily quota exhausted means new jobs cannot be created.
        // Read-only probe; a store that cannot answer fails closed
        // instead of reporting available.
        if (!store.supportsUsage || typeof store.readUsage !== "function")
          return jsonResponse(503, { status: "unavailable" });
        let usage;
        try {
          usage = await store.readUsage(
            new Date(nowMs).toISOString().slice(0, 10));
        } catch {
          return jsonResponse(503, { status: "unavailable" });
        }
        if (!usage || usage.jobs >= cfg.maxJobsPerDay ||
            usage.bytes >= cfg.maxBytesPerDay)
          return jsonResponse(503, { status: "unavailable" });
        return jsonResponse(200, { status: "available" });
      } },
    { method: "POST", seg: ["v1", "devices", "enroll"], role: "app", cls: "device",
      run: (req, _p, nowMs) => enrollDevice(req, nowMs) },
    { method: "POST", seg: ["v1", "requests"], role: "app", cls: "create",
      run: (req, _p, nowMs, ctx) => createRequest(req, nowMs, ctx) },
    { method: "GET", seg: ["v1", "requests", ":id"], role: "app", cls: "poll",
      run: async (req, p, nowMs, ctx) => {
        const record = await getFresh(p.id, nowMs, ctx);
        await requireDeviceForRecord(req, record);
        await requireJobSecret(req, record);
        return jsonResponse(200, publicView(record));
      } },
    { method: "GET", seg: ["v1", "requests", ":id", "result"], role: "app", cls: "download",
      run: async (req, p, nowMs, ctx) => {
        const record = await getFresh(p.id, nowMs, ctx);
        await requireDeviceForRecord(req, record);
        await requireJobSecret(req, record);
        return downloadResult(p.id, nowMs, ctx);
      } },
    { method: "POST", seg: ["v1", "requests", ":id", "ack"], role: "app", cls: "ack",
      run: async (req, p, nowMs, ctx) => {
        const record = await getFresh(p.id, nowMs, ctx);
        await requireDeviceForRecord(req, record);
        await requireJobSecret(req, record);
        return ack(p.id, req, nowMs, ctx);
      } },
    { method: "POST", seg: ["v1", "requests", ":id", "cancel"], role: "app", cls: "cancel",
      run: async (req, p, nowMs, ctx) => {
        const record = await getFresh(p.id, nowMs, ctx);
        await requireDeviceForRecord(req, record);
        await requireJobSecret(req, record);
        return cancel(p.id, nowMs, ctx);
      } },
    { method: "POST", seg: ["v1", "consent"], role: "app", cls: "consent",
      run: (req, _p, nowMs) => grantConsent(req, nowMs) },
    { method: "POST", seg: ["v1", "consent", "revoke"], role: "app", cls: "consent",
      run: (req, _p, nowMs) => revokeConsent(req, nowMs) },
    { method: "POST", seg: ["v1", "markers", "check"], role: "app", cls: "marker",
      run: (req, _p, nowMs) => checkMarkers(req, nowMs) },
    { method: "POST", seg: ["v1", "markers"], role: "app", cls: "marker",
      run: (req, _p, nowMs) => uploadMarker(req, nowMs) },
    { method: "POST", seg: ["v1", "markers", ":markerId", "revoke"], role: "app", cls: "marker",
      run: (req, p, nowMs) => revokeMarkerRoute(p.markerId, req, nowMs) },
    { method: "GET", seg: ["v1", "operator", "queue"], role: "operator", action: "read", cls: "operator",
      run: (_req, _p, nowMs, ctx) => listQueue(nowMs, ctx) },
    // Work-available WebSocket (#444 slice B): claim scope or master
    // token only. A read-only token must not learn try-on timing,
    // and the App never subscribes (completion discovery is the
    // App's own polling / local notification, #446).
    { method: "GET", seg: ["v1", "operator", "notify"], role: "operator", action: ["claim"], cls: "notify",
      run: (req) => notifyEndpoint(req) },
    { method: "POST", seg: ["v1", "operator", "claim-next"], role: "operator", action: "claim", cls: "operator",
      run: (_req, _p, nowMs, ctx) => claimNext(nowMs, ctx) },
    { method: "POST", seg: ["v1", "operator", "requests", ":id", "claim"], role: "operator", action: "claim", cls: "operator",
      run: (_req, p, nowMs, ctx) => claim(p.id, nowMs, ctx) },
    { method: "POST", seg: ["v1", "operator", "requests", ":id", "renew"], role: "operator", action: "claim", cls: "operator",
      run: (req, p, nowMs, ctx) => renewLease(p.id, req, nowMs, ctx) },
    { method: "GET", seg: ["v1", "operator", "requests", ":id", "inputs", ":index"], role: "operator", action: "read", cls: "operator",
      run: (req, p, nowMs, ctx) => downloadInput(p.id, p.index, req, nowMs, ctx) },
    { method: "POST", seg: ["v1", "operator", "requests", ":id", "result"], role: "operator", action: "result", cls: "operator",
      run: (req, p, nowMs, ctx) => uploadResult(p.id, req, nowMs, ctx) },
    { method: "POST", seg: ["v1", "operator", "requests", ":id", "fail"], role: "operator", action: "result", cls: "operator",
      run: (req, p, nowMs, ctx) => fail(p.id, req, nowMs, ctx) },
    // Config codes (#645): action "general" is deliberate - no
    // scoped operator token (read/claim/result) holds it, so only
    // the master OPERATOR_TOKEN (and its *_NEXT rotation twin) can
    // create codes or reset the redeem quota. Do not "fix" this to
    // a scoped action.
    { method: "POST", seg: ["v1", "operator", "config-codes"], role: "operator", action: "general", cls: "config-code",
      run: (req, _p, nowMs) => createConfigCode(req, nowMs) },
    { method: "POST", seg: ["v1", "operator", "config-codes", "rate-reset"], role: "operator", action: "general", cls: "config-code",
      run: (req, _p, nowMs) => resetConfigCodeRate(req, nowMs) },
    { method: "POST", seg: ["v1", "operator", "config-codes", "status"], role: "operator", action: "general", cls: "config-code",
      run: (req, _p, nowMs) => statusConfigCode(req, nowMs) },
  ];

  function matchRoute(method, seg) {
    for (const route of ROUTES) {
      if (route.method !== method || route.seg.length !== seg.length) continue;
      const params = {};
      let ok = true;
      for (let i = 0; i < seg.length; i++) {
        if (route.seg[i].startsWith(":")) params[route.seg[i].slice(1)] = seg[i];
        else if (route.seg[i] !== seg[i]) { ok = false; break; }
      }
      if (ok) return { route, params };
    }
    return null;
  }

  return async function fetchHandler(request, ctx = null) {
    const nowMs = now();
    try {
      const url = new URL(request.url);
      const path = url.pathname.replace(/\/+$/, "") || "/";
      const method = request.method.toUpperCase();
      const seg = path.split("/").filter(Boolean);
      // The one public route (#645): exact method + exact raw path
      // only. A trailing slash, a sub-path or another method falls
      // through to the authenticated router below, so the public
      // surface cannot grow by prefix or normalization accident.
      if (method === "POST" && url.pathname === "/v1/config-codes/redeem")
        return await redeemConfigCode(request, nowMs, ctx);
      const matched = matchRoute(method, seg);
      // Authenticate against the matched route's role; unmatched
      // paths still require a valid app token before the 404, so
      // route probing without credentials reveals nothing.
      const { role, tokenHash } = await authenticate(
        request, matched?.route.role ?? "app", matched?.route.action ?? "general");
      const deviceKey = request.headers.get("x-device-id") ?? "";
      // Health has no device credential by design (#402): its bucket
      // is keyed by client IP plus the authenticated token's hash, so
      // one source cannot probe unboundedly. Neither is stored/logged.
      let rateKey = DEVICE_ID_PATTERN.test(deviceKey) ? deviceKey : "";
      if (matched?.route.cls === "health") {
        const ip = request.headers.get("cf-connecting-ip") ?? "";
        rateKey = await sha256Hex(encoder.encode(`${ip}|${tokenHash}`));
      }
      checkRateLimit(role, nowMs, matched?.route.cls ?? "unknown", rateKey);
      if (!matched) throw err.notFound();
      return await matched.route.run(request, matched.params, nowMs, ctx);
    } catch (e) {
      if (e instanceof ApiError) return errorResponse(e);
      console.log(JSON.stringify({
        event: "internal_error", at: new Date(nowMs).toISOString(),
      }));
      return errorResponse(new ApiError(500, "internal_error", "队列内部错误"));
    }
  };
}

// ------------------------------------------------------------ Worker entry
// Production bindings, exactly one adapter (see README.md):
//   SUPABASE_URL + SUPABASE_SERVICE_ROLE_KEY (secrets) - Supabase
//     PostgREST/Storage, preferred when both are set
//   QUEUE_DO (Durable Object) + PHOTOS (KV)  - no-card path, preferred
//   DB (D1) + BUCKET (R2)                    - kept alternative
// plus secrets APP_TOKEN and OPERATOR_TOKEN. Undeployed and unverified
// against real Cloudflare. If no complete pair is configured the
// Worker fails closed with 500 instead of falling back to in-memory
// storage (which would silently lose photos and break deletion
// guarantees) or mixing halves of two adapters. If both pairs are
// configured, DO+KV wins; switching pairs with live requests queued
// would orphan their records, so only switch when the queue is empty.

export function storeFromEnv(env) {
  const hasSupabaseUrl = !!env?.SUPABASE_URL;
  const hasSupabaseKey = !!env?.SUPABASE_SERVICE_ROLE_KEY;
  if (hasSupabaseUrl && hasSupabaseKey)
    return new SupabaseStore({
      url: env.SUPABASE_URL, serviceRoleKey: env.SUPABASE_SERVICE_ROLE_KEY,
    });
  // Half-configured Supabase must fail closed, never silently fall
  // back to another adapter and split records from photos.
  if (hasSupabaseUrl !== hasSupabaseKey) return null;
  if (env?.QUEUE_DO && env?.PHOTOS)
    return new DoKvStore(env.QUEUE_DO, env.PHOTOS);
  if (env?.DB && env?.BUCKET)
    return new D1R2Store(env.DB, env.BUCKET);
  return null;
}

// Cache the handler per env object: rate-limit buckets and the
// fallback usage counter live in the handler closure, so rebuilding
// it on every fetch would reset them per request and the limits
// would never trip. Cloudflare passes the same env object for the
// life of an isolate; a different env (tests, redeploy) rebuilds.
const productionHandlers = new WeakMap();

function productionHandler(env) {
  if (env && typeof env === "object" && productionHandlers.has(env))
    return productionHandlers.get(env);
  const store = storeFromEnv(env);
  if (!store) return null;
  // Supabase path is new (no legacy clients): server-checkable
  // consent is required by default there; REQUIRE_SERVER_CONSENT=0
  // is an explicit, documented opt-out for demo-photo trials only.
  const config = store instanceof SupabaseStore &&
      env.REQUIRE_SERVER_CONSENT === undefined
    ? { requireServerConsent: true }
    : {};
  const handler = createHandler({ store, env, config });
  if (env && typeof env === "object") productionHandlers.set(env, handler);
  return handler;
}

function sweepConfigFromEnv(env) {
  const cfg = applyLeaseEnvConfig({ ...DEFAULTS }, env);
  if (env?.MARKER_CACHE_ENABLED === "1") cfg.markerCacheEnabled = true;
  // The scheduled sweep has no handler closure, so it must resolve
  // the same kill switch / notify switches itself: lease recovery
  // still runs while paused, but no work_available is broadcast.
  if (env?.QUEUE_KILL_SWITCH === "1" || env?.QUEUE_ENABLED === "0")
    cfg.killSwitch = true;
  if (env?.NOTIFY_ENABLED === "1") cfg.notifyEnabled = true;
  return cfg;
}

export default {
  async fetch(request, env, ctx) {
    const handler = productionHandler(env);
    if (!handler)
      return errorResponse(new ApiError(500, "internal_error", "队列未配置"));
    return handler(request, ctx);
  },
  async scheduled(_event, env, ctx) {
    const store = storeFromEnv(env);
    if (!store) return;
    ctx.waitUntil(sweep(store, Date.now(), sweepConfigFromEnv(env), defaultLog, notifyFromEnv(env), ctx));
  },
};
