// Config redemption codes (#645 slice 1): create/redeem routes,
// server-side signature verification, idempotency-key retry window,
// layered rate limits, same-shape 404, storage shape, public-route
// boundary, Supabase adapter shape and schema statics.
// Run: node --test   (from workers/tryon-queue/)
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createHandler, sweep } from "../src/index.js";
import { MemoryStore, D1R2Store, DoKvStore } from "../src/store.js";
import { SupabaseStore } from "../src/supabase.js";
import {
  canonicalConfigString, generateLongCode, generateShortCode,
  verifySignedConfig,
} from "../src/config-codes.js";

const APP = "app-token-for-tests";
const OPERATOR = "operator-token-for-tests";
const SECRET = "config-code-secret-for-tests-0123456789";
const BASE = "https://queue.example.invalid";
const T0 = Date.parse("2026-12-27T12:00:00Z");
const HOUR = 60 * 60 * 1000;

const iso = (ms) => new Date(ms).toISOString().replace(/\.\d{3}Z$/, "Z");
const idem = (n) => `i${n}`.padEnd(22, "x");

async function makeSigner(keyId = "test-key-a") {
  const kp = await crypto.subtle.generateKey(
    { name: "Ed25519" }, true, ["sign", "verify"]);
  const spki = Buffer.from(
    await crypto.subtle.exportKey("spki", kp.publicKey)).toString("base64");
  async function signConfig(overrides = {}) {
    const issued = overrides.issuedMs ?? T0 - HOUR;
    const fields = {
      format_version: 1,
      issuer: "wenwen-tryon-marley",
      key_id: keyId,
      issued_at: iso(issued),
      import_deadline: iso(overrides.deadlineMs ?? issued + 72 * HOUR),
      expires_at: iso(overrides.expiresMs ?? issued + 90 * 24 * HOUR),
      queue_url: "https://queue.example.invalid",
      app_token: "test-app-token-0123456789",
      ...overrides.fields,
    };
    const sig = Buffer.from(await crypto.subtle.sign(
      { name: "Ed25519" }, kp.privateKey,
      new TextEncoder().encode(canonicalConfigString(fields))))
      .toString("base64");
    return JSON.stringify({ ...fields, signature: sig });
  }
  return { keyId, spki, signConfig };
}

function setup({ signer, envExtra = {}, store = new MemoryStore() } = {}) {
  const clock = { now: T0 };
  const handler = createHandler({
    store,
    env: {
      APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR,
      OPERATOR_READ_TOKEN: "read-token-for-tests",
      OPERATOR_CLAIM_TOKEN: "claim-token-for-tests",
      OPERATOR_RESULT_TOKEN: "result-token-for-tests",
      CONFIG_CODE_SECRET: SECRET,
      ...envExtra,
    },
    now: () => clock.now,
    log: () => {},
    config: signer
      ? { trustedConfigKeys: { [signer.keyId]: signer.spki } } : {},
  });
  return { store, handler, clock };
}

function req(path, { method = "POST", token, body, ip } = {}) {
  const headers = {};
  if (token) headers.authorization = `Bearer ${token}`;
  if (ip) headers["cf-connecting-ip"] = ip;
  if (body !== undefined) headers["content-type"] = "application/json";
  return new Request(BASE + path, { method, headers, body });
}
const createReq = (token, configText) => req("/v1/operator/config-codes", {
  token, body: JSON.stringify({ config: configText }),
});
const redeemReq = (kind, code, key, ip) => req("/v1/config-codes/redeem", {
  body: JSON.stringify({ kind, code, idempotency_key: key }), ip,
});

async function createPair(handler, signer, overrides) {
  const configText = await signer.signConfig(overrides);
  const res = await handler(createReq(OPERATOR, configText));
  assert.equal(res.status, 201, await res.clone().text());
  return { configText, ...(await res.json()) };
}

// ---------------------------------------------------------- shared vector
// Fixed vector: canonical string must stay byte-identical to
// TryOnConfigImport.canonicalBytes in the App. If this test needs a
// new vector, the App side changed too - update both together.
test("shared vector: canonical string shape and Ed25519 verify", async () => {
  const fields = {
    format_version: 1, issuer: "wenwen-tryon-marley",
    key_id: "test-vector-key",
    issued_at: "2026-12-27T00:00:00Z",
    import_deadline: "2026-12-30T00:00:00Z",
    expires_at: "2027-03-27T00:00:00Z",
    queue_url: "https://queue.example.invalid",
    app_token: "test-app-token-0123456789",
  };
  assert.equal(canonicalConfigString(fields),
    "wenwen-tryon-config-v1\n" +
    "format_version=1\n" +
    "issuer=wenwen-tryon-marley\n" +
    "key_id=test-vector-key\n" +
    "issued_at=2026-12-27T00:00:00Z\n" +
    "import_deadline=2026-12-30T00:00:00Z\n" +
    "expires_at=2027-03-27T00:00:00Z\n" +
    "queue_url=https://queue.example.invalid\n" +
    "app_token=test-app-token-0123456789\n");
  const configText = JSON.stringify({
    ...fields,
    signature:
      "KMt/yAzjObrULGdJ/TZALJes4TMdx3iYBkLqov6BWDgxUU15Q8RnzH/D4Jf2s2HHxOrxlfzGeb9ML16mk6ViDA==",
  });
  const trustedKeys = {
    "test-vector-key":
      "MCowBQYDK2VwAyEAOH6PxwJPHDT2+OMR4UooN0wgbBfsTj8jiOTuItGH7s8=",
  };
  const ok = await verifySignedConfig(configText, { nowMs: T0, trustedKeys });
  assert.equal(ok.importDeadlineMs, Date.parse("2026-12-30T00:00:00Z"));
  const tampered = configText.replace(
    "test-app-token-0123456789", "test-app-token-9876543210");
  await assert.rejects(
    verifySignedConfig(tampered, { nowMs: T0, trustedKeys }),
    /签名验证不过/);
});

test("code generation: long code shape, short code rejection sampling", () => {
  assert.match(generateLongCode(), /^[A-Za-z0-9_-]{22}$/);
  assert.equal(
    generateLongCode(() => new Uint8Array(16)).length, 22);
  // Values at/above the rejection limit are redrawn, never folded
  // in with modulo bias; small values zero-pad to 8 digits.
  const draws = [4_200_000_000, 4_294_967_295, 42];
  assert.equal(generateShortCode(() => draws.shift()), "00000042");
  assert.match(generateShortCode(), /^[0-9]{8}$/);
});

// ------------------------------------------------------------------ create

test("create: master only - no token 401, app and scoped tokens 403", async () => {
  const signer = await makeSigner();
  const { handler } = setup({ signer });
  const configText = await signer.signConfig();
  assert.equal((await handler(createReq(null, configText))).status, 401);
  assert.equal((await handler(createReq("wrong", configText))).status, 401);
  assert.equal((await handler(createReq(APP, configText))).status, 403);
  for (const scoped of ["read-token-for-tests", "claim-token-for-tests",
      "result-token-for-tests"])
    assert.equal((await handler(createReq(scoped, configText))).status, 403);
  const res = await handler(createReq(OPERATOR, configText));
  assert.equal(res.status, 201);
  const body = await res.json();
  assert.match(body.qrCode, /^[A-Za-z0-9_-]{22}$/);
  assert.match(body.shortCode, /^[0-9]{8}$/);
  // QR payload carries no u parameter: the App redeems only against
  // its built-in rendezvous origin.
  assert.equal(body.qrPayload,
    `wenwen-tryon://config-code?v=1&c=${body.qrCode}`);
  assert.equal(body.qrPayload.includes("u="), false);
  // expires_at pinned to min(created + 72h, import_deadline):
  // deadline here is T0 + 71h, so it wins.
  assert.equal(Date.parse(body.expiresAt), T0 + 71 * HOUR);
  assert.equal(res.headers.get("cache-control"), "no-store");
});

test("create: signature failure, unknown key and expired deadline refused", async () => {
  const signer = await makeSigner();
  const { handler } = setup({ signer });
  const good = await signer.signConfig();
  const tampered = good.replace(
    "test-app-token-0123456789", "test-app-token-9876543210");
  assert.equal((await handler(createReq(OPERATOR, tampered))).status, 422);
  const stranger = await makeSigner("unknown-key");
  assert.equal((await handler(createReq(
    OPERATOR, await stranger.signConfig()))).status, 422);
  // Deadline already passed (spans still legal): refused at create,
  // no immediately-dead record is stored.
  const stale = await signer.signConfig({ issuedMs: T0 - 73 * HOUR });
  assert.equal((await handler(createReq(OPERATOR, stale))).status, 422);
  const notJson = await handler(createReq(OPERATOR, "not json"));
  assert.equal(notJson.status, 422);
});

test("create/redeem: body caps, duplicate keys, unknown fields, format", async () => {
  const signer = await makeSigner();
  const { handler } = setup({ signer });
  const configText = await signer.signConfig();
  const big = JSON.stringify({ config: configText + " ".repeat(140 * 1024) });
  assert.equal((await handler(req("/v1/operator/config-codes",
    { token: OPERATOR, body: big }))).status, 413);
  const dup = `{"config":${JSON.stringify(configText)},"config":"x"}`;
  assert.equal((await handler(req("/v1/operator/config-codes",
    { token: OPERATOR, body: dup }))).status, 400);
  const unknown = JSON.stringify({ config: configText, extra: 1 });
  assert.equal((await handler(req("/v1/operator/config-codes",
    { token: OPERATOR, body: unknown }))).status, 400);
  // Config text itself over 64KB (body still under 128KB): refused.
  const fatConfig = configText.replace(
    "test-app-token-0123456789", "a".repeat(70 * 1024));
  assert.equal((await handler(createReq(OPERATOR, fatConfig))).status, 422);

  const bigRedeem = JSON.stringify({
    kind: "short", code: "12345678", idempotency_key: idem(1),
    pad: "x".repeat(2048),
  });
  assert.equal((await handler(req("/v1/config-codes/redeem",
    { body: bigRedeem }))).status, 413);
  const dupRedeem =
    `{"kind":"short","kind":"qr","code":"12345678","idempotency_key":"${idem(1)}"}`;
  assert.equal((await handler(req("/v1/config-codes/redeem",
    { body: dupRedeem }))).status, 400);
  for (const bad of [
    { kind: "short", code: "1234567", idempotency_key: idem(1) },
    { kind: "qr", code: "12345678", idempotency_key: idem(1) },
    { kind: "short", code: "12345678", idempotency_key: "short" },
    { kind: "other", code: "12345678", idempotency_key: idem(1) },
    { kind: "short", code: "12345678" },
    { kind: "short", code: "12345678", idempotency_key: idem(1), x: 1 },
  ]) {
    const res = await handler(req("/v1/config-codes/redeem",
      { body: JSON.stringify(bad) }));
    assert.equal(res.status, 400, JSON.stringify(bad));
  }
});

// ------------------------------------------------------------------ redeem

test("redeem: qr and short return the exact signed config, no-store", async () => {
  const signer = await makeSigner();
  const { handler } = setup({ signer });
  const pair = await createPair(handler, signer);
  const res = await handler(redeemReq("qr", pair.qrCode, idem(1), "203.0.113.1"));
  assert.equal(res.status, 200);
  assert.equal(res.headers.get("cache-control"), "no-store");
  assert.deepEqual(await res.json(), { config: pair.configText });

  const pair2 = await createPair(handler, signer);
  const res2 = await handler(
    redeemReq("short", pair2.shortCode, idem(2), "203.0.113.2"));
  assert.equal(res2.status, 200);
  assert.deepEqual(await res2.json(), { config: pair2.configText });
  // The other channel of a redeemed pair is dead for a different
  // idempotency key.
  const cross = await handler(
    redeemReq("qr", pair2.qrCode, idem(3), "203.0.113.3"));
  assert.equal(cross.status, 404);
});

test("redeem: same idempotency key retries in window, other key 404", async () => {
  const signer = await makeSigner();
  const { handler, clock } = setup({ signer });
  const pair = await createPair(handler, signer);
  for (let i = 0; i < 5; i++) {
    const res = await handler(redeemReq(
      "short", pair.shortCode, idem(1), `203.0.113.${10 + i}`));
    assert.equal(res.status, 200, `attempt ${i + 1}`);
    await res.json();
  }
  // First + 4 retries used up: even the same key now 404s.
  const sixth = await handler(
    redeemReq("short", pair.shortCode, idem(1), "203.0.113.20"));
  assert.equal(sixth.status, 404);

  const pair2 = await createPair(handler, signer);
  assert.equal((await handler(redeemReq(
    "qr", pair2.qrCode, idem(1), "203.0.113.21"))).status, 200);
  const otherKey = await handler(
    redeemReq("qr", pair2.qrCode, idem(2), "203.0.113.22"));
  assert.equal(otherKey.status, 404);
  clock.now += 10 * 60 * 1000 + 1;
  const afterWindow = await handler(
    redeemReq("qr", pair2.qrCode, idem(1), "203.0.113.23"));
  assert.equal(afterWindow.status, 404);
});

test("redeem: expired code 404; new create revokes the old pair", async () => {
  const signer = await makeSigner();
  const { handler, clock, store } = setup({ signer });
  const old = await createPair(handler, signer);
  const fresh = await createPair(handler, signer);
  assert.equal((await handler(redeemReq(
    "qr", old.qrCode, idem(1), "203.0.113.1"))).status, 404);
  assert.equal((await handler(redeemReq(
    "short", old.shortCode, idem(1), "203.0.113.2"))).status, 404);
  // Revoked record's ciphertext is deleted, not just flagged.
  const records = [...store.configCodes.values()];
  assert.equal(records[0].ciphertext, null);
  assert.notEqual(records[0].revokedAtMs, null);
  assert.equal((await handler(redeemReq(
    "short", fresh.shortCode, idem(1), "203.0.113.3"))).status, 200);

  const shortLived = await createPair(handler, signer,
    { issuedMs: clock.now - 71 * HOUR });
  clock.now += HOUR + 1; // past the pinned expires_at (deadline)
  assert.equal((await handler(redeemReq(
    "qr", shortLived.qrCode, idem(9), "203.0.113.4"))).status, 404);
});

test("redeem: every well-formed failure is the identical 404 shape", async () => {
  const signer = await makeSigner();
  const { handler, clock } = setup({ signer });
  const pair = await createPair(handler, signer);
  const shapes = [];
  const collect = async (res) => {
    shapes.push({
      status: res.status,
      type: res.headers.get("content-type"),
      cache: res.headers.get("cache-control"),
      body: await res.text(),
    });
  };
  await collect(await handler(redeemReq("short", "00000000", idem(1), "203.0.113.1")));
  await handler(redeemReq("qr", pair.qrCode, idem(1), "203.0.113.2"));
  await collect(await handler(redeemReq("qr", pair.qrCode, idem(2), "203.0.113.3")));
  const pair2 = await createPair(handler, signer);
  await collect(await handler(redeemReq("qr", pair.qrCode, idem(1), "203.0.113.4")));
  clock.now += 72 * HOUR;
  await collect(await handler(redeemReq("short", pair2.shortCode, idem(1), "203.0.113.5")));
  for (const shape of shapes) assert.deepEqual(shape, shapes[0]);
  assert.equal(shapes[0].status, 404);
});

test("redeem: concurrent redeems with distinct keys - exactly one wins", async () => {
  const signer = await makeSigner();
  const { handler } = setup({ signer });
  const pair = await createPair(handler, signer);
  const results = await Promise.all(
    Array.from({ length: 8 }, (_, i) => handler(redeemReq(
      "qr", pair.qrCode, idem(i + 1), `203.0.113.${30 + i}`))));
  const statuses = results.map((r) => r.status).sort();
  assert.deepEqual(statuses, [200, 404, 404, 404, 404, 404, 404, 404]);
});

// -------------------------------------------------------------- rate limits

test("rate: per-IP soft bucket, global short bucket, qr unaffected, reset", async () => {
  const signer = await makeSigner();
  const { handler } = setup({ signer });
  const pair = await createPair(handler, signer);
  // Per-IP: 5 well-formed attempts pass the soft bucket, 6th 429.
  for (let i = 0; i < 5; i++)
    assert.equal((await handler(redeemReq(
      "short", "00000000", idem(i), "198.51.100.1"))).status, 404);
  assert.equal((await handler(redeemReq(
    "short", "00000000", idem(9), "198.51.100.1"))).status, 429);
  // Global short bucket: 5 already counted; 5 more from other IPs
  // reach 10/minute, the next is 429 even with the correct code.
  for (let i = 0; i < 5; i++)
    assert.equal((await handler(redeemReq(
      "short", "11111111", idem(i), `198.51.100.${10 + i}`))).status, 404);
  assert.equal((await handler(redeemReq(
    "short", pair.shortCode, idem(1), "198.51.100.99"))).status, 429);
  // Long code has its own bucket and still redeems.
  assert.equal((await handler(redeemReq(
    "qr", pair.qrCode, idem(1), "198.51.100.99"))).status, 200);

  // Operator reset is master-only and restores the short channel.
  const pair2 = await createPair(handler, signer);
  for (let i = 0; i < 10; i++)
    await handler(redeemReq("short", "22222222", idem(i), `192.0.2.${i}`));
  assert.equal((await handler(redeemReq(
    "short", pair2.shortCode, idem(1), "192.0.2.99"))).status, 429);
  const resetReq = (token) => req(
    "/v1/operator/config-codes/rate-reset",
    { token, body: JSON.stringify({ kind: "short" }) });
  assert.equal((await handler(resetReq(null))).status, 401);
  assert.equal((await handler(resetReq("read-token-for-tests"))).status, 403);
  assert.equal((await handler(resetReq(OPERATOR))).status, 200);
  assert.equal((await handler(redeemReq(
    "short", pair2.shortCode, idem(1), "192.0.2.99"))).status, 200);
});

test("rate: day bucket caps short codes at 300, qr bucket separate", async () => {
  const signer = await makeSigner();
  const { handler, store } = setup({ signer });
  const pair = await createPair(handler, signer);
  const dayBucket = Date.UTC(2026, 11, 27);
  store.configCodeRate.set(`short:day:${dayBucket}`, 300);
  assert.equal((await handler(redeemReq(
    "short", pair.shortCode, idem(1), "203.0.113.1"))).status, 429);
  assert.equal((await handler(redeemReq(
    "qr", pair.qrCode, idem(1), "203.0.113.1"))).status, 200);
});

// ------------------------------------------------------- storage and routes

test("storage: no plaintext code or config anywhere in the store", async () => {
  const signer = await makeSigner();
  const { handler, store } = setup({ signer });
  const pair = await createPair(handler, signer);
  await handler(redeemReq("short", pair.shortCode, idem(1), "203.0.113.1"));
  const dump = JSON.stringify({
    codes: [...store.configCodes.values()],
    rate: [...store.configCodeRate.entries()],
    audit: store.audit,
  });
  for (const secret of [pair.qrCode, pair.shortCode, pair.configText,
      "test-app-token-0123456789", SECRET, OPERATOR])
    assert.equal(dump.includes(secret), false, `leaked: ${secret.slice(0, 12)}`);
  const [record] = store.configCodes.values();
  assert.match(record.qrHash, /^[0-9a-f]{64}$/);
  assert.match(record.shortHash, /^[0-9a-f]{64}$/);
  assert.match(record.idempotencyHash, /^[0-9a-f]{64}$/);
  assert.match(record.ciphertext, /^v1\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/);
  assert.equal(record.cryptoKeyVersion, 1);
  assert.deepEqual(store.audit.map((a) => a.action),
    ["config_code_created", "config_code_redeemed"]);
});

test("public route boundary: only exact POST redeem skips auth", async () => {
  const signer = await makeSigner();
  const { handler } = setup({ signer });
  const body = JSON.stringify(
    { kind: "short", code: "12345678", idempotency_key: idem(1) });
  for (const [method, path] of [
    ["GET", "/v1/config-codes/redeem"],
    ["POST", "/v1/config-codes/redeem/"],
    ["POST", "/v1/config-codes/redeem/extra"],
    ["POST", "/v1/config-codes"],
    ["POST", "/v1/config-codes/reset"],
  ]) {
    const opts = method === "GET" ? { method } : { method, body };
    assert.equal(
      (await handler(req(path, opts))).status, 401, path);
    assert.equal(
      (await handler(req(path, { ...opts, token: APP }))).status,
      404, path);
  }
  // The exact route needs no token (404 here: no such code).
  assert.equal((await handler(req("/v1/config-codes/redeem",
    { body, ip: "203.0.113.1" }))).status, 404);
});

test("fail closed: unsupported store, missing secret, store errors -> 503", async () => {
  const signer = await makeSigner();
  const configText = await signer.signConfig();
  const body = JSON.stringify(
    { kind: "short", code: "12345678", idempotency_key: idem(1) });

  const unsupported = new MemoryStore();
  unsupported.supportsConfigCodes = false;
  const a = setup({ signer, store: unsupported });
  assert.equal((await a.handler(createReq(OPERATOR, configText))).status, 503);
  assert.equal((await a.handler(req("/v1/config-codes/redeem",
    { body }))).status, 503);

  const b = setup({ signer, envExtra: { CONFIG_CODE_SECRET: "" } });
  assert.equal((await b.handler(createReq(OPERATOR, configText))).status, 503);
  assert.equal((await b.handler(req("/v1/config-codes/redeem",
    { body }))).status, 503);

  const broken = new MemoryStore();
  broken.redeemConfigCode = async () => { throw new Error("db down"); };
  broken.createConfigCode = async () => { throw new Error("db down"); };
  const c = setup({ signer, store: broken });
  assert.equal((await c.handler(createReq(OPERATOR, configText))).status, 503);
  assert.equal((await c.handler(req("/v1/config-codes/redeem",
    { body, ip: "203.0.113.1" }))).status, 503);

  // DO+KV and D1+R2 adapters do not implement config codes.
  const d1 = new D1R2Store({}, {});
  assert.equal(d1.supportsConfigCodes, false);
  const dokv = new DoKvStore(
    { idFromName: () => ({}), get: () => ({}) },
    { put: async () => {}, getWithMetadata: async () => null,
      delete: async () => {}, list: async () => ({ keys: [] }) });
  assert.equal(dokv.supportsConfigCodes, false);
});

test("key rotation: previous secret redeems old codes, new codes use v2", async () => {
  const signer = await makeSigner();
  const store = new MemoryStore();
  const v1 = setup({ signer, store });
  const old = await createPair(v1.handler, signer);
  const v2 = setup({
    signer, store,
    envExtra: {
      CONFIG_CODE_SECRET: "rotated-config-secret-0123456789abcdef",
      CONFIG_CODE_SECRET_PREVIOUS: SECRET,
      CONFIG_CODE_KEY_VERSION: "2",
    },
  });
  assert.equal((await v2.handler(redeemReq(
    "short", old.shortCode, idem(1), "203.0.113.1"))).status, 200);
  const fresh = await createPair(v2.handler, signer);
  assert.equal([...store.configCodes.values()].at(-1).cryptoKeyVersion, 2);
  assert.equal((await v2.handler(redeemReq(
    "qr", fresh.qrCode, idem(1), "203.0.113.2"))).status, 200);
});

test("sweep purges ciphertext after the retry window", async () => {
  const signer = await makeSigner();
  const { handler, store, clock } = setup({ signer });
  const pair = await createPair(handler, signer);
  await handler(redeemReq("qr", pair.qrCode, idem(1), "203.0.113.1"));
  clock.now += 10 * 60 * 1000 + 1;
  const summary = await sweep(store, clock.now);
  assert.equal(summary.configCodesPurged, 1);
  assert.equal([...store.configCodes.values()][0].ciphertext, null);
});

// -------------------------------------------------------- supabase adapter

test("supabase adapter: RPC whitelist shape, no plaintext, no select", async () => {
  const calls = [];
  const store = new SupabaseStore({
    url: "https://example.supabase.co",
    serviceRoleKey: "service-role-test-key",
    fetchImpl: async (url, init) => {
      calls.push({ url, body: JSON.parse(init.body ?? "{}") });
      return new Response(JSON.stringify(
        url.includes("redeem")
          ? { status: "not_found" }
          : url.includes("reset")
            ? { status: "reset", deleted: 2 }
            : url.includes("purge") ? 3
            : url.includes("status")
              ? { status: "ok", state: "active", record_id: "x",
                  created_at_ms: T0, expires_at_ms: T0 + HOUR,
                  redeemed_at_ms: null, revoked_at_ms: null, redeem_count: 0 }
            : { status: "created", id: "x", expires_at_ms: 1, revoked_count: 0 }),
        { status: 200, headers: { "content-type": "application/json" } });
    },
  });
  assert.equal(store.supportsConfigCodes, true);
  const hash = "a".repeat(64);
  await store.createConfigCode({
    id: "00000000-0000-4000-8000-000000000001", qrHash: hash,
    shortHash: "b".repeat(64), ciphertext: "v1.iv.ct",
    cryptoKeyVersion: 1, createdAtMs: T0, expiresAtMs: T0 + HOUR,
  });
  await store.redeemConfigCode({
    kind: "short", codeHashes: [hash],
    idempotencyHashes: { 1: "c".repeat(64) }, nowMs: T0,
    minuteBucketMs: T0, dayBucketMs: T0, minuteLimit: 10, dayLimit: 300,
    retryWindowMs: 600000, maxRedeemCount: 5,
  });
  await store.resetConfigCodeRate(
    { kind: "short", minuteBucketMs: T0, dayBucketMs: T0 });
  assert.equal(await store.purgeConfigCodes(
    { nowMs: T0, retryWindowMs: 600000 }), 3);
  const st = await store.statusConfigCode(
    { kind: "short", codeHashes: [hash], nowMs: T0 });
  assert.equal(st.state, "active");
  assert.deepEqual(calls.at(-1).body,
    { p_kind: "short", p_code_hashes: [hash], p_now_ms: T0 });
  await store.logConfigCodeEvent({ eventType: "redeem_attempt",
    kind: "short", recordId: null, outcome: "failed",
    reason: "rate_limited", atMs: T0 });
  assert.deepEqual(calls.map((c) => c.url.split("/rpc/")[1]), [
    "tryon_create_config_code", "tryon_redeem_config_code",
    "tryon_reset_config_code_rate", "tryon_purge_config_codes",
    "tryon_config_code_status", "tryon_log_config_code_event",
  ]);
  await assert.rejects(store.select("tryon_config_codes", "select=*"),
    /not whitelisted/);
  await assert.rejects(store.createConfigCode({
    id: "x", qrHash: "plaintext-code", shortHash: hash,
    ciphertext: "v1.iv.ct", cryptoKeyVersion: 1,
    createdAtMs: T0, expiresAtMs: T0 + HOUR,
  }), /hash shape/);
});

test("schema.sql: config code tables locked, RPCs definer + service_role only", () => {
  const sql = readFileSync(
    new URL("../supabase/schema.sql", import.meta.url), "utf8");
  for (const table of ["tryon_config_codes", "tryon_config_code_rate",
      "tryon_config_code_events"]) {
    assert.ok(sql.includes(`create table if not exists public.${table}`), table);
    assert.ok(sql.includes(
      `alter table public.${table} enable row level security;`), table);
    assert.ok(sql.includes(
      `revoke all on public.${table} from public, anon, authenticated;`), table);
  }
  assert.equal(/^\s*create policy/im.test(sql), false);
  for (const fn of ["tryon_create_config_code", "tryon_redeem_config_code",
      "tryon_reset_config_code_rate", "tryon_purge_config_codes",
      "tryon_config_code_status", "tryon_log_config_code_event"]) {
    const start = sql.indexOf(`create or replace function public.${fn}`);
    assert.ok(start >= 0, fn);
    const body = sql.slice(start, sql.indexOf("$$;", start));
    assert.ok(body.includes("security definer"), fn);
    assert.ok(body.includes("set search_path = public"), fn);
    assert.ok(sql.includes(
      `grant execute on function public.${fn}(`), fn);
    assert.ok(new RegExp(
      `revoke execute on function public\\.${fn}\\([^)]*\\) ` +
      "from public, anon, authenticated;").test(sql), fn);
  }
  const redeem = sql.slice(
    sql.indexOf("create or replace function public.tryon_redeem_config_code"));
  assert.ok(redeem.includes("for update"), "redeem locks the record row");
  assert.ok(redeem.includes("pg_advisory_xact_lock"), "create/redeem serialize");
});

// ------------------------------------------------- observability (#680)
const statusReq = (token, kind, code) => req("/v1/operator/config-codes/status", {
  token, body: JSON.stringify({ kind, code }),
});

test("status: active/redeemed/revoked/expired/not_found, master only", async () => {
  const signer = await makeSigner();
  const { handler, clock } = setup({ signer });
  const pair = await createPair(handler, signer);
  assert.ok(pair.recordId);
  // App and scoped tokens cannot enumerate code state.
  assert.equal((await handler(statusReq(APP, "short", pair.shortCode))).status, 403);
  assert.equal((await handler(statusReq("read-token-for-tests", "short", pair.shortCode))).status, 403);
  assert.equal((await handler(statusReq(null, "short", pair.shortCode))).status, 401);
  let body = await (await handler(statusReq(OPERATOR, "short", pair.shortCode))).json();
  assert.equal(body.state, "active");
  assert.equal(body.recordId, pair.recordId);
  assert.equal(body.redeemedAt, null);
  // Unknown code: explicit not_found for the operator only.
  body = await (await handler(statusReq(OPERATOR, "short", "99999999"))).json();
  if (pair.shortCode !== "99999999") assert.equal(body.state, "not_found");
  // Redeem, then status shows redeemed with timestamp; redeeming
  // again with a different idempotency key still 404s publicly.
  assert.equal((await handler(redeemReq("short", pair.shortCode, idem(1)))).status, 200);
  body = await (await handler(statusReq(OPERATOR, "qr", pair.qrCode))).json();
  assert.equal(body.state, "redeemed");
  assert.equal(Date.parse(body.redeemedAt), T0);
  assert.equal(body.redeemCount, 1);
  assert.equal((await handler(redeemReq("short", pair.shortCode, idem(2)))).status, 404);
  // Reissue revokes the old pair; status distinguishes revoked.
  const pair2 = await createPair(handler, signer);
  body = await (await handler(statusReq(OPERATOR, "short", pair.shortCode))).json();
  assert.equal(body.state, "revoked");
  assert.equal(Date.parse(body.revokedAt), T0);
  // Expiry is its own state, distinct from revoked.
  clock.now = T0 + 72 * HOUR;
  body = await (await handler(statusReq(OPERATOR, "short", pair2.shortCode))).json();
  assert.equal(body.state, "expired");
});

test("events: ledger and attempt log classify failures, no plaintext", async () => {
  const signer = await makeSigner();
  const { handler, store } = setup({ signer });
  const pair = await createPair(handler, signer);
  await handler(redeemReq("short", "00000000", idem(3)));
  await handler(redeemReq("short", pair.shortCode, idem(4)));
  await handler(redeemReq("short", pair.shortCode, idem(5)));
  const pair2 = await createPair(handler, signer);
  await handler(redeemReq("short", pair.shortCode, idem(6)));
  const events = store.configCodeEvents;
  assert.deepEqual(events.map((e) => [e.eventType, e.outcome, e.reason]), [
    ["issued", "created", null],
    ["redeem_attempt", "failed", "wrong_code"],
    ["redeem_attempt", "ok", null],
    ["redeem_attempt", "failed", "wrong_idempotency"],
    ["revoked", "revoked", "superseded"],
    ["issued", "created", null],
    ["redeem_attempt", "failed", "revoked"],
  ]);
  assert.equal(events[0].recordId, pair.recordId);
  assert.equal(events[5].recordId, pair2.recordId);
  const dump = JSON.stringify(events);
  assert.equal(dump.includes(pair.shortCode), false);
  assert.equal(dump.includes(pair.qrCode), false);
  assert.equal(dump.includes(pair2.shortCode), false);
});

test("events: per-IP limiter first trip logged once, bounded", async () => {
  const signer = await makeSigner();
  const { handler, store } = setup({ signer });
  await createPair(handler, signer);
  let last;
  for (let i = 0; i < 7; i++)
    last = await handler(redeemReq("short", "00000000", idem(10 + i), "1.2.3.4"));
  assert.equal(last.status, 429);
  const attempts = store.configCodeEvents.filter((e) => e.eventType === "redeem_attempt");
  assert.equal(attempts.filter((e) => e.reason === "rate_limited").length, 1);
  assert.equal(attempts.length, 6);
});
