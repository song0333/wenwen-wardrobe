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

import { D1R2Store, DoKvStore } from "./store.js";

// The Durable Object class must be exported from the Worker entry for
// the QUEUE_DO binding (SQLite-backed, see wrangler.toml.example).
export { TryonQueueDO } from "./store.js";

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
  leaseMs: 2 * 60 * 60 * 1000, // claim lease: 2h, then back to queued
  queuedTtlMs: 7 * 24 * 60 * 60 * 1000, // queued 7d -> expired
  resultTtlMs: 3 * 24 * 60 * 60 * 1000, // result_ready 3d -> expired
  rateLimitPerMinute: 120,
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
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}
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
  rateLimited: () => new ApiError(429, "rate_limited", "请求过于频繁"),
};

function jsonResponse(status, body) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", "cache-control": "no-store" },
  });
}
function errorResponse(e) {
  return jsonResponse(e.status, { error: { code: e.code, message: e.message } });
}

function publicView(record, { operator = false, includeClaimId = false } = {}) {
  const view = {
    id: record.id,
    status: record.status,
    createdAt: new Date(record.createdAt).toISOString(),
    updatedAt: new Date(record.updatedAt).toISOString(),
    photoCount: record.meta?.photos?.length ?? record.inputs.length,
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
    view.outfitId = record.meta?.outfitId ?? null;
    view.note = record.meta?.note ?? null;
    view.inputs = record.inputs.map(({ index, role, sha256, size, contentType }) => ({
      index, role, sha256, size, contentType,
    }));
  }
  return view;
}

// ------------------------------------------------------------- meta schema
// Minimal allowlist. Unknown fields (name, location, contacts, ...) are
// rejected rather than stored: the queue must never become a place where
// personal data accumulates.

const META_KEYS = new Set(["id", "outfitId", "note", "photos"]);
const PHOTO_KEYS = new Set(["field", "role", "sha256"]);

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
    if (!/^photo[0-9]+$/.test(photo.field ?? "") || fields.has(photo.field))
      throw err.invalidMeta("photos.field 必须是互不重复的 photoN");
    fields.add(photo.field);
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

function allKeys(record) {
  const keys = record.inputs.map((i) => i.key).filter(Boolean);
  if (record.result?.key) keys.push(record.result.key);
  return keys;
}

/** Apply time-based transitions to one record. Returns the fresh record. */
export async function applyTimeRules(store, record, nowMs, cfg, log) {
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

  const queuedExpired = current.createdAt + cfg.queuedTtlMs <= nowMs;
  if (
    (current.status === "queued" && queuedExpired) ||
    (current.status === "claimed" && queuedExpired &&
      current.leaseExpiresAt != null && current.leaseExpiresAt <= nowMs)
  ) {
    const keys = allKeys(current);
    const updated = await store.transition(current.id, [current.status], {
      status: "expired", inputs: [], result: current.result
        ? { ...current.result, key: null } : null,
      leaseExpiresAt: null, claimId: null, updatedAt: nowMs,
    });
    if (updated) {
      log("expired", updated, nowMs);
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
    });
    if (updated) {
      log("lease_expired_requeued", updated, nowMs);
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
    const updated = await store.transition(current.id, ["result_ready"], {
      status: "expired", inputs: [],
      result: current.result ? { ...current.result, key: null } : null,
      claimId: null, updatedAt: nowMs,
    });
    if (updated) {
      log("expired", updated, nowMs);
      await deleteKeys(store, keys, updated, nowMs);
      return (await store.get(current.id)) ?? updated;
    }
    return (await store.get(current.id)) ?? current;
  }

  return current;
}

export async function sweep(store, nowMs, cfg = DEFAULTS, log = defaultLog) {
  const summary = {
    scanned: 0, expired: 0, requeued: 0, pendingDeleted: 0, pendingRemaining: 0,
  };
  // Independent pending deletes first (orphan cleanup failures etc.).
  // Least-recently-attempted first; a key that fails again is re-added,
  // which bumps its last-attempt time and rotates it behind the rest, so
  // 200 permanently failing keys cannot starve newer ones.
  const pending = await store.listPendingDeletes(200);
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
  if (deleted.length) await store.removePendingDeletes(deleted);
  if (stillFailing.length) await store.addPendingDeletes(stillFailing, nowMs);
  summary.pendingDeleted = deleted.length;
  summary.pendingRemaining = stillFailing.length;

  const candidates = await store.listSweepCandidates(nowMs, cfg);
  summary.scanned = candidates.length;
  for (const candidate of candidates) {
    const after = await applyTimeRules(store, candidate, nowMs, cfg, log);
    if (after.status === "expired" && candidate.status !== "expired") summary.expired++;
    if (after.status === "queued" && candidate.status === "claimed") summary.requeued++;
  }
  return summary;
}

function defaultLog(event, record, nowMs) {
  // id, status, time only. Never tokens, never photo content or meta.
  console.log(JSON.stringify({
    event, id: record.id, status: record.status,
    at: new Date(nowMs).toISOString(),
  }));
}

// ------------------------------------------------------------------ handler

export function createHandler({ store, env = {}, now = () => Date.now(), log = defaultLog, config = {} }) {
  const cfg = { ...DEFAULTS, ...config };
  if (env.RATE_LIMIT_PER_MINUTE) {
    const parsed = Number(env.RATE_LIMIT_PER_MINUTE);
    if (Number.isFinite(parsed) && parsed > 0) cfg.rateLimitPerMinute = parsed;
  }
  // Simple per-token minute window. In production each Worker isolate has
  // its own counter, so this is a soft abuse brake, not a hard quota;
  // README states this limitation plainly.
  const rateBuckets = new Map();

  function checkRateLimit(role, nowMs) {
    const windowStart = Math.floor(nowMs / 60000);
    const key = `${role}:${windowStart}`;
    const count = (rateBuckets.get(key) ?? 0) + 1;
    rateBuckets.set(key, count);
    if (rateBuckets.size > 1000) {
      for (const k of rateBuckets.keys())
        if (!k.endsWith(`:${windowStart}`)) rateBuckets.delete(k);
    }
    if (count > cfg.rateLimitPerMinute) throw err.rateLimited();
  }

  async function authenticate(request, requiredRole) {
    const header = request.headers.get("authorization") ?? "";
    const presented = header.startsWith("Bearer ") ? header.slice(7) : "";
    const appToken = env.APP_TOKEN;
    const operatorToken = env.OPERATOR_TOKEN;
    if (!appToken || !operatorToken || appToken === operatorToken)
      throw new ApiError(500, "internal_error", "队列未配置");
    let role = null;
    if (await tokenMatches(presented, appToken)) role = "app";
    else if (await tokenMatches(presented, operatorToken)) role = "operator";
    if (!role) throw err.unauthorized();
    if (role !== requiredRole) throw err.forbidden();
    return role;
  }

  async function getFresh(id, nowMs) {
    if (!ID_PATTERN.test(id)) throw err.notFound();
    const record = await store.get(id);
    if (!record) throw err.notFound();
    return applyTimeRules(store, record, nowMs, cfg, log);
  }

  // ------------------------------------------------------------ App routes

  async function createRequest(request, nowMs) {
    // Bounded streaming read before form parsing: ~16MB cap, enforced on
    // the actual bytes, not on a (possibly absent) Content-Length.
    const form = await readFormBounded(request, cfg.maxCreateBodyBytes);
    const metaRaw = form.get("meta");
    if (typeof metaRaw !== "string") throw err.invalidMeta("缺少 meta 字段");
    const meta = validateMeta(metaRaw);
    if (meta.photos.length > cfg.maxPhotos)
      throw err.tooLarge(`最多 ${cfg.maxPhotos} 张照片`);

    const declaredFields = new Set(meta.photos.map((p) => p.field));
    for (const key of form.keys()) {
      if (key !== "meta" && !declaredFields.has(key))
        throw err.invalid(`不允许的表单字段: ${key}`);
    }

    // Validate everything before anything is stored: a rejected upload
    // must leave no objects behind.
    const inputs = [];
    let total = 0;
    for (let index = 0; index < meta.photos.length; index++) {
      const photo = meta.photos[index];
      const image = await readImage(form.get(photo.field), {
        maxBytes: cfg.maxPhotoBytes, label: photo.field,
      });
      if (photo.sha256 && photo.sha256 !== image.sha256) throw err.checksum();
      total += image.size;
      if (total > cfg.maxTotalBytes) throw err.tooLarge("上传总大小超过上限");
      inputs.push({
        index, role: photo.role, sha256: image.sha256, size: image.size,
        contentType: image.contentType,
        key: `requests/${meta.id}/inputs/${index}-${image.sha256}`,
        bytes: image.bytes,
      });
    }

    const contentHash = await sha256Hex(encoder.encode(JSON.stringify({
      id: meta.id, outfitId: meta.outfitId ?? null, note: meta.note ?? null,
      photos: inputs.map(({ role, sha256 }) => ({ role, sha256 })),
    })));

    // Write objects, tracking what landed: if a write fails halfway, the
    // objects already written are cleaned up (and tracked in
    // pending_deletes if that cleanup deletion also fails), never left
    // as untracked orphans.
    const writtenKeys = [];
    try {
      for (const input of inputs) {
        await store.putObject(input.key, input.bytes, input.contentType);
        writtenKeys.push(input.key);
      }
    } catch (writeError) {
      // Clean up what landed, except keys that belong to an already
      // stored request with this id (content-addressed keys: an
      // idempotent retry writes the same keys, and its failure must not
      // delete the live request's photos). If cleanup deletion fails,
      // deleteKeys tracks the keys in pending_deletes; if even tracking
      // fails it throws, which surfaces here instead of dropping keys.
      const existing = await store.get(meta.id).catch(() => null);
      const kept = new Set(existing ? allKeys(existing) : []);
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
        photos: inputs.map(({ role, sha256 }) => ({ role, sha256 })),
      },
      inputs: inputs.map(({ bytes, ...rest }) => rest),
      result: null, failReason: null, contentHash, pendingDeleteKeys: [],
    };
    let created;
    let stored;
    try {
      ({ created, record: stored } = await store.create(record));
    } catch (createError) {
      // Objects landed but the record write failed: remove whatever is
      // not part of a record that did get stored (tracked in
      // pending_deletes if removal fails), then surface the failure.
      const existing = await store.get(meta.id).catch(() => null);
      const kept = new Set(existing ? allKeys(existing) : []);
      await deleteKeys(
        store, writtenKeys.filter((k) => !kept.has(k)), null, nowMs,
      );
      throw createError;
    }
    if (!created) {
      // Idempotent retry or id conflict. Either way the objects just
      // written that are not part of the stored request are orphans.
      const kept = new Set(allKeys(stored));
      await deleteKeys(
        store, inputs.map((i) => i.key).filter((k) => !kept.has(k)), null, nowMs,
      );
      if (stored.contentHash !== contentHash) throw err.idConflict();
      const fresh = await applyTimeRules(store, stored, nowMs, cfg, log);
      return jsonResponse(200, publicView(fresh));
    }
    log("queued", stored, nowMs);
    return jsonResponse(201, publicView(stored));
  }

  async function downloadResult(id, nowMs) {
    const record = await getFresh(id, nowMs);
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

  async function ack(id, nowMs) {
    const record = await getFresh(id, nowMs);
    if (record.status === "done") return jsonResponse(200, publicView(record));
    if (record.status !== "result_ready")
      throw err.stateConflict("只有结果已回传的请求可以确认下载");
    const keys = allKeys(record);
    const updated = await store.transition(id, ["result_ready"], {
      status: "done", inputs: [],
      result: record.result ? { ...record.result, key: null } : null,
      claimId: null, updatedAt: nowMs,
    });
    if (!updated) {
      const fresh = await store.get(id);
      if (fresh?.status === "done") return jsonResponse(200, publicView(fresh));
      throw err.stateConflict();
    }
    log("done", updated, nowMs);
    await deleteKeys(store, keys, updated, nowMs);
    return jsonResponse(200, publicView((await store.get(id)) ?? updated));
  }

  async function cancel(id, nowMs) {
    const record = await getFresh(id, nowMs);
    if (record.status === "cancelled")
      return jsonResponse(200, publicView(record));
    if (TERMINAL.has(record.status))
      throw err.stateConflict("已结束的请求不能取消");
    const keys = allKeys(record);
    const updated = await store.transition(
      id, ["queued", "claimed", "result_ready"],
      {
        status: "cancelled", inputs: [],
        result: record.result ? { ...record.result, key: null } : null,
        leaseExpiresAt: null, claimId: null, updatedAt: nowMs,
      },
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

  async function listQueue(nowMs) {
    // Lazy expiry so the operator never sees (or claims) a stale request.
    await sweep(store, nowMs, cfg, log);
    const queued = await store.listQueued(50);
    return jsonResponse(200, {
      requests: queued.map((r) => publicView(r, { operator: true })),
    });
  }

  async function claim(id, nowMs) {
    await getFresh(id, nowMs); // applies lease recovery / expiry first
    // Fresh claim generation. The previous claimer's claimId (if any)
    // stops matching from this moment, even though the operator token is
    // the same: isolation is per claim, not per token holder.
    const claimId = crypto.randomUUID();
    const updated = await store.transition(id, ["queued"], {
      status: "claimed", claimedAt: nowMs, claimId,
      leaseExpiresAt: nowMs + cfg.leaseMs, updatedAt: nowMs,
    });
    if (!updated) throw err.stateConflict("请求不在排队状态，领取失败");
    log("claimed", updated, nowMs);
    return jsonResponse(200, publicView(updated, { operator: true, includeClaimId: true }));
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

  async function downloadInput(id, indexRaw, request, nowMs) {
    // claimId travels in a header, never the URL (URLs get logged).
    const claimId = presentedClaimId(request.headers.get("x-claim-id"));
    const record = await getFresh(id, nowMs);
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

  async function uploadResult(id, request, nowMs) {
    const record = await getFresh(id, nowMs);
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

    const key = `requests/${id}/result-${image.sha256}`;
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
    const inputKeys = record.inputs.map((i) => i.key).filter(Boolean);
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

  async function fail(id, request, nowMs) {
    const record = await getFresh(id, nowMs);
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
    const updated = await store.transition(id, ["claimed"], {
      status: "failed", failReason: reason.trim(), inputs: [],
      leaseExpiresAt: null, updatedAt: transitionAt,
    }, { claimId, leaseValidAt: transitionAt });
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

  // ---------------------------------------------------------------- router

  return async function fetchHandler(request) {
    const nowMs = now();
    try {
      const url = new URL(request.url);
      const path = url.pathname.replace(/\/+$/, "") || "/";
      const method = request.method.toUpperCase();
      const seg = path.split("/").filter(Boolean);

      const isOperator = seg[0] === "v1" && seg[1] === "operator";
      const role = await authenticate(request, isOperator ? "operator" : "app");
      checkRateLimit(role, nowMs);

      if (!isOperator && seg[0] === "v1" && seg[1] === "requests") {
        if (seg.length === 2 && method === "POST")
          return await createRequest(request, nowMs);
        const id = seg[2] ?? "";
        if (seg.length === 3 && method === "GET")
          return jsonResponse(200, publicView(await getFresh(id, nowMs)));
        if (seg.length === 4 && seg[3] === "result" && method === "GET")
          return await downloadResult(id, nowMs);
        if (seg.length === 4 && seg[3] === "ack" && method === "POST")
          return await ack(id, nowMs);
        if (seg.length === 4 && seg[3] === "cancel" && method === "POST")
          return await cancel(id, nowMs);
      }
      if (isOperator) {
        if (seg.length === 3 && seg[2] === "queue" && method === "GET")
          return await listQueue(nowMs);
        if (seg[2] === "requests" && seg[3]) {
          const id = seg[3];
          if (seg.length === 5 && seg[4] === "claim" && method === "POST")
            return await claim(id, nowMs);
          if (seg.length === 6 && seg[4] === "inputs" && method === "GET")
            return await downloadInput(id, seg[5], request, nowMs);
          if (seg.length === 5 && seg[4] === "result" && method === "POST")
            return await uploadResult(id, request, nowMs);
          if (seg.length === 5 && seg[4] === "fail" && method === "POST")
            return await fail(id, request, nowMs);
        }
      }
      // Unknown route and nonexistent id share the same 404 shape, so the
      // API does not reveal which request ids exist.
      throw err.notFound();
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
// Production bindings, exactly one adapter pair (see README.md):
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
  if (env?.QUEUE_DO && env?.PHOTOS)
    return new DoKvStore(env.QUEUE_DO, env.PHOTOS);
  if (env?.DB && env?.BUCKET)
    return new D1R2Store(env.DB, env.BUCKET);
  return null;
}

function productionHandler(env) {
  const store = storeFromEnv(env);
  if (!store) return null;
  return createHandler({ store, env });
}

export default {
  async fetch(request, env) {
    const handler = productionHandler(env);
    if (!handler)
      return errorResponse(new ApiError(500, "internal_error", "队列未配置"));
    return handler(request);
  },
  async scheduled(_event, env, ctx) {
    const store = storeFromEnv(env);
    if (!store) return;
    ctx.waitUntil(sweep(store, Date.now(), DEFAULTS, defaultLog));
  },
};
