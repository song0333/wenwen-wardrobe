// One-time config redemption codes (#645 slice 1, Worker side).
//
// A signed try-on config (.wenwen-tryon, nine fields, Ed25519) is
// handed to the App through a pair of one-time codes instead of a
// file: a 128-bit long code carried in a QR payload
// (wenwen-tryon://config-code?v=1&c=<long code>, no u parameter - the
// App redeems only against its built-in rendezvous origin) and an
// 8-digit short code typed by hand. The channel only transports the
// signed config; it creates no trust. The App still verifies the
// Ed25519 signature, runs the connectivity checks and atomically
// replaces the old config exactly as with file import.
//
// Server-side rules fixed by the codex review of #645:
// - The create endpoint verifies the signature itself (WebCrypto
//   Ed25519, same trusted key table and canonical string as the App)
//   and pins expires_at = min(created + 72h, signed import_deadline)
//   in storage. An already-expired import_deadline is refused.
// - Code hashes and the config ciphertext are keyed from a dedicated
//   CONFIG_CODE_SECRET via HKDF domain separation with a key
//   version, never from OPERATOR_TOKEN.
// - Retry after a successful redeem is bound to the same
//   idempotency key (only its HMAC is stored), 10 minutes, at most
//   4 retries after the first success. A different key gets the
//   same 404 as a wrong code.
// - Plaintext codes and plaintext config never reach storage, logs
//   or audit rows. The ciphertext is deleted (nulled) on revoke,
//   expiry and after the retry window.

const encoder = new TextEncoder();
const decoder = new TextDecoder("utf-8", { fatal: true });

export const CONFIG_CODE_LIMITS = {
  createBodyBytes: 128 * 1024,
  redeemBodyBytes: 1024,
  configBytes: 64 * 1024,
  codeTtlMs: 72 * 60 * 60 * 1000,
  retryWindowMs: 10 * 60 * 1000,
  maxRedeemCount: 5, // first success + at most 4 same-key retries
  perIpPerMinute: 5,
  shortPerMinute: 10,
  shortPerDay: 300,
  qrPerMinute: 60,
  qrPerDay: 10000,
};

export const LONG_CODE_PATTERN = /^[A-Za-z0-9_-]{22}$/;
export const SHORT_CODE_PATTERN = /^[0-9]{8}$/;
// App-generated 128-bit idempotency key, base64url without padding.
export const IDEMPOTENCY_KEY_PATTERN = /^[A-Za-z0-9_-]{22}$/;

// Trusted config-signing public keys (Ed25519 SPKI base64), keyed by
// key_id. MUST stay identical to TryOnConfigImport.TRUSTED_PUBLIC_KEYS
// in the App; rotating a key means updating both and redeploying the
// Worker, otherwise create fails closed on the unknown key_id while
// the App would have accepted it (visible to the operator at once).
export const TRUSTED_CONFIG_PUBLIC_KEYS = {
  "tryon-config-2026-12-a":
    "MCowBQYDK2VwAyEAZFO7bPMwygM6/9WZIdUZORkY2P8g7E1vogXEYbFeL+c=",
};

const CONFIG_FIELDS = [
  "format_version", "issuer", "key_id", "issued_at", "import_deadline",
  "expires_at", "queue_url", "app_token", "signature",
];
const CONFIG_ISSUER = "wenwen-tryon-marley";
const ID_PATTERN = /^[A-Za-z0-9._-]{1,64}$/;
const TIME_PATTERN = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,9})?Z$/;
const IMPORT_WINDOW_MS = 72 * 60 * 60 * 1000;
const CONFIG_VALIDITY_MS = 90 * 24 * 60 * 60 * 1000;

export class ConfigValidationError extends Error {
  constructor(message) {
    super(message);
    this.name = "ConfigValidationError";
  }
}

// ------------------------------------------------------------ JSON strict

/** Parse a JSON object text, rejecting duplicate top-level keys.
 *  JSON.parse alone silently keeps the last duplicate, which would
 *  let the verified object differ from the used object. Throws
 *  ConfigValidationError on malformed JSON, a non-object top level,
 *  or a duplicate key (compared after unescaping, so "a" and
 *  "\u0061" collide). */
export function parseJsonObjectStrict(text) {
  let body;
  try {
    body = JSON.parse(text);
  } catch {
    throw new ConfigValidationError("请求体必须是 JSON");
  }
  if (!body || typeof body !== "object" || Array.isArray(body))
    throw new ConfigValidationError("请求体必须是 JSON 对象");
  const keys = topLevelKeys(text);
  if (new Set(keys).size !== keys.length)
    throw new ConfigValidationError("请求体有重复字段");
  return body;
}

/** Top-level keys of a JSON object text already known to parse. */
function topLevelKeys(text) {
  const keys = [];
  let i = 0;
  const skipWs = () => {
    while (i < text.length && " \t\n\r".includes(text[i])) i++;
  };
  const readString = () => {
    const start = i;
    i++; // opening quote
    while (i < text.length) {
      if (text[i] === "\\") i += 2;
      else if (text[i] === '"') { i++; break; }
      else i++;
    }
    return JSON.parse(text.slice(start, i));
  };
  const skipValue = () => {
    skipWs();
    const c = text[i];
    if (c === '"') { readString(); return; }
    if (c === "{" || c === "[") {
      const close = c === "{" ? "}" : "]";
      i++;
      skipWs();
      if (text[i] === close) { i++; return; }
      for (;;) {
        if (c === "{") { skipWs(); readString(); skipWs(); i++; } // key + ':'
        skipValue();
        skipWs();
        if (text[i] === ",") { i++; continue; }
        i++; // close bracket
        return;
      }
    }
    while (i < text.length && !" \t\n\r,}]".includes(text[i])) i++;
  };
  skipWs();
  i++; // '{'
  skipWs();
  if (text[i] === "}") return keys;
  for (;;) {
    skipWs();
    keys.push(readString());
    skipWs();
    i++; // ':'
    skipValue();
    skipWs();
    if (text[i] === ",") { i++; continue; }
    return keys;
  }
}

// ------------------------------------------------------- config verifying

/** Canonical signing string, byte-identical to
 *  TryOnConfigImport.canonicalBytes in the App: fixed header line,
 *  then key=value lines in fixed field order, UTF-8, trailing
 *  newline. The shared test vector in test/config-codes.test.js
 *  pins this shape; change both sides together or not at all. */
export function canonicalConfigString(f) {
  return "wenwen-tryon-config-v1\n" +
    `format_version=${f.format_version}\n` +
    `issuer=${f.issuer}\n` +
    `key_id=${f.key_id}\n` +
    `issued_at=${f.issued_at}\n` +
    `import_deadline=${f.import_deadline}\n` +
    `expires_at=${f.expires_at}\n` +
    `queue_url=${f.queue_url}\n` +
    `app_token=${f.app_token}\n`;
}

function hasIsoControl(s) {
  for (const ch of s) {
    const c = ch.codePointAt(0);
    if (c <= 0x1f || (c >= 0x7f && c <= 0x9f)) return true;
  }
  return false;
}

function parseTimeMs(raw) {
  if (!TIME_PATTERN.test(raw)) return null;
  const ms = Date.parse(raw);
  return Number.isFinite(ms) ? ms : null;
}

/** Mirror of the App's TryOnSemiAuto.validateBaseUrl plus the
 *  no-surrounding-whitespace rule from TryOnConfigImport.parse.
 *  Returns true when acceptable. Extra strictness here (backslash,
 *  whitespace anywhere) only refuses configs the App would also
 *  refuse or that no honest signer produces. */
function queueUrlOk(raw) {
  if (raw !== raw.trim() || /[\s\\]/.test(raw)) return false;
  let url;
  try { url = new URL(raw); } catch { return false; }
  return url.protocol === "https:" && url.hostname !== "" &&
    !url.username && !url.password && !url.search && !url.hash;
}

function base64ToBytes(raw) {
  const s = raw.trim();
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(s) || s.length % 4 !== 0) return null;
  try {
    const bin = atob(s);
    return Uint8Array.from(bin, (c) => c.charCodeAt(0));
  } catch {
    return null;
  }
}

/** Verify a signed config exactly as the App does (field set, types,
 *  issuer, key_id, Ed25519 signature over the canonical string,
 *  queue_url and token shape, time-span caps), plus the create-side
 *  rule that import_deadline must still be in the future.
 *  Returns { fields, importDeadlineMs } or throws
 *  ConfigValidationError with an operator-facing reason that never
 *  echoes token or signature content. */
export async function verifySignedConfig(configText, {
  nowMs,
  trustedKeys = TRUSTED_CONFIG_PUBLIC_KEYS,
} = {}) {
  if (typeof configText !== "string" || configText.length === 0)
    throw new ConfigValidationError("config 必须是签名配置 JSON 原文");
  if (encoder.encode(configText).length > CONFIG_CODE_LIMITS.configBytes)
    throw new ConfigValidationError("config 超过 64KB 上限");
  const fields = parseJsonObjectStrict(configText);
  const keys = Object.keys(fields).sort();
  if (JSON.stringify(keys) !== JSON.stringify([...CONFIG_FIELDS].sort()))
    throw new ConfigValidationError("config 字段不齐全或有未知字段");
  if (fields.format_version !== 1)
    throw new ConfigValidationError("config format_version 不受支持");
  for (const name of CONFIG_FIELDS.slice(1)) {
    const v = fields[name];
    if (typeof v !== "string" || v.length === 0 || hasIsoControl(v))
      throw new ConfigValidationError(`config 字段 ${name} 不合法`);
  }
  if (fields.issuer !== CONFIG_ISSUER || !ID_PATTERN.test(fields.key_id))
    throw new ConfigValidationError("config issuer 或 key_id 不合法");
  const spki = trustedKeys[fields.key_id];
  if (!spki)
    throw new ConfigValidationError("config key_id 未知，Worker 受信公钥表需同步更新");
  const signature = base64ToBytes(fields.signature);
  if (!signature || signature.length !== 64)
    throw new ConfigValidationError("config 签名格式不合法");
  const spkiBytes = base64ToBytes(spki);
  // SPKI for Ed25519 is a fixed 12-byte header + 32-byte raw key;
  // WebCrypto importKey("raw") takes the raw key directly.
  if (!spkiBytes || spkiBytes.length !== 44)
    throw new ConfigValidationError("受信公钥配置损坏");
  let verified = false;
  try {
    const key = await crypto.subtle.importKey(
      "raw", spkiBytes.subarray(12), { name: "Ed25519" }, false, ["verify"]);
    verified = await crypto.subtle.verify(
      { name: "Ed25519" }, key, signature,
      encoder.encode(canonicalConfigString(fields)));
  } catch {
    verified = false;
  }
  if (!verified)
    throw new ConfigValidationError("config 签名验证不过");
  if (!queueUrlOk(fields.queue_url))
    throw new ConfigValidationError("config queue_url 不合法");
  const token = fields.app_token;
  if (token.length < 16 || token.length > 512 ||
      /[\s"\\]/.test(token))
    throw new ConfigValidationError("config app_token 不合法");
  const issuedMs = parseTimeMs(fields.issued_at);
  const deadlineMs = parseTimeMs(fields.import_deadline);
  const expiresMs = parseTimeMs(fields.expires_at);
  if (issuedMs === null || deadlineMs === null || expiresMs === null)
    throw new ConfigValidationError("config 时间字段不合法");
  // Same strict span caps as the App: a signer writing a longer
  // import window or validity is refused, never honoured.
  if (issuedMs > nowMs + 5 * 60 * 1000 ||
      deadlineMs < issuedMs ||
      deadlineMs > issuedMs + IMPORT_WINDOW_MS ||
      expiresMs <= issuedMs ||
      expiresMs > issuedMs + CONFIG_VALIDITY_MS)
    throw new ConfigValidationError("config 时间跨度不合法");
  if (deadlineMs <= nowMs)
    throw new ConfigValidationError("config 导入期限已过，重新生成配置再申请兑换码");
  if (expiresMs <= nowMs)
    throw new ConfigValidationError("config 已过期，重新生成配置再申请兑换码");
  return { fields, importDeadlineMs: deadlineMs };
}

// ------------------------------------------------------------- code mint

function base64Url(bytes) {
  let bin = "";
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function base64UrlToBytes(s) {
  const b64 = s.replace(/-/g, "+").replace(/_/g, "/") +
    "=".repeat((4 - (s.length % 4)) % 4);
  const bin = atob(b64);
  return Uint8Array.from(bin, (c) => c.charCodeAt(0));
}

/** 16 CSPRNG bytes as base64url without padding: exactly 22 chars. */
export function generateLongCode(randomBytes) {
  const bytes = randomBytes
    ? randomBytes(16)
    : crypto.getRandomValues(new Uint8Array(16));
  return base64Url(bytes);
}

/** 8-digit short code by rejection sampling (no modulo bias):
 *  uint32 values at or above the largest multiple of 10^8 below
 *  2^32 are discarded and redrawn. `nextUint32` is injectable for
 *  tests; production draws from crypto.getRandomValues. */
export function generateShortCode(nextUint32) {
  const draw = nextUint32 ?? (() =>
    crypto.getRandomValues(new Uint32Array(1))[0]);
  const limit = Math.floor(2 ** 32 / 100_000_000) * 100_000_000;
  for (;;) {
    const v = draw() >>> 0;
    if (v < limit) return String(v % 100_000_000).padStart(8, "0");
  }
}

// ------------------------------------------------------------ key material

/** Derive the HMAC and AES-256-GCM keys for one key version from
 *  CONFIG_CODE_SECRET via HKDF-SHA256 with domain-separated info
 *  labels that include the version. The secret itself is never used
 *  directly as either key. */
export async function deriveConfigCodeKeys(secret, version) {
  const base = await crypto.subtle.importKey(
    "raw", encoder.encode(secret), "HKDF", false, ["deriveKey", "deriveBits"]);
  const salt = encoder.encode("wenwen/tryon-config-code/hkdf-salt/v1");
  const aesKey = await crypto.subtle.deriveKey(
    {
      name: "HKDF", hash: "SHA-256", salt,
      info: encoder.encode(`wenwen/tryon-config-code/aead/v1/key-${version}`),
    },
    base, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]);
  const hmacBits = await crypto.subtle.deriveBits(
    {
      name: "HKDF", hash: "SHA-256", salt,
      info: encoder.encode(`wenwen/tryon-config-code/hmac/v1/key-${version}`),
    },
    base, 256);
  const hmacKey = await crypto.subtle.importKey(
    "raw", hmacBits, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return { aesKey, hmacKey };
}

/** HMAC-SHA256 hex with a per-purpose domain prefix, so a long code,
 *  a short code and an idempotency key never share a hash space. */
export async function configCodeHmacHex(hmacKey, domain, value) {
  const sig = await crypto.subtle.sign(
    "HMAC", hmacKey, encoder.encode(`wenwen/tryon/${domain}/v1:${value}`));
  return [...new Uint8Array(sig)]
    .map((b) => b.toString(16).padStart(2, "0")).join("");
}

// ------------------------------------------------------- config ciphertext
// Stored form: "v1.<base64url iv>.<base64url ciphertext+tag>".
// AES-256-GCM with a random 96-bit IV; the record id is the AAD, so
// a ciphertext cannot be transplanted onto another record.

export async function encryptConfig(aesKey, recordId, configText) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = await crypto.subtle.encrypt(
    {
      name: "AES-GCM", iv,
      additionalData: encoder.encode(`wenwen/tryon-config-code/record/${recordId}`),
    },
    aesKey, encoder.encode(configText));
  return `v1.${base64Url(iv)}.${base64Url(new Uint8Array(ct))}`;
}

export async function decryptConfig(aesKey, recordId, stored) {
  const parts = typeof stored === "string" ? stored.split(".") : [];
  if (parts.length !== 3 || parts[0] !== "v1")
    throw new Error("config ciphertext shape");
  const iv = base64UrlToBytes(parts[1]);
  const ct = base64UrlToBytes(parts[2]);
  const plain = await crypto.subtle.decrypt(
    {
      name: "AES-GCM", iv,
      additionalData: encoder.encode(`wenwen/tryon-config-code/record/${recordId}`),
    },
    aesKey, ct);
  return decoder.decode(plain);
}
