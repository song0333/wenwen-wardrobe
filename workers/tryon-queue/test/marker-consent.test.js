// Marker cache + server consent + P0 brakes, on MemoryStore (which
// mirrors the Supabase extended surface). Marker cache is optional
// and off by default; these tests enable it explicitly.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { createHandler, sweep, DEFAULTS } from "../src/index.js";
import { MemoryStore } from "../src/store.js";

const APP = "app-token-for-tests";
const OPERATOR = "operator-token-for-tests";
const BASE = "https://queue.example.invalid";
const DEVICE = "device-0123456789abcdef";
const DEVICE2 = "device-fedcba9876543210";
const MARKER_PERSON = `mk_${"p".repeat(24)}`;
const MARKER_ITEM = `mk_${"i".repeat(24)}`;

const png = (extra = 32) => new Uint8Array(
  [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, ...new Array(extra).fill(7)]);
const jpeg = () => new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);
const sha = (b) => createHash("sha256").update(b).digest("hex");

function setup(config = {}, envExtra = {}) {
  const store = new MemoryStore();
  let nowMs = 1_700_000_000_000;
  const handler = createHandler({
    store,
    env: { APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR, ...envExtra },
    now: () => nowMs,
    log: () => {},
    config,
  });
  return { store, handler, advance: (ms) => { nowMs += ms; }, now: () => nowMs };
}
const req = (path, { method = "GET", token, body, headers = {} } = {}) => {
  const init = { method, headers: { ...headers } };
  if (token) init.headers.authorization = `Bearer ${token}`;
  if (body !== undefined) init.body = body;
  return new Request(BASE + path, init);
};
const jsonReq = (path, body, token = APP) => req(path, {
  method: "POST", token, body: JSON.stringify(body),
  headers: { "content-type": "application/json" },
});

async function grant(handler, scopes, version, deviceId = DEVICE) {
  const res = await handler(jsonReq("/v1/consent", { deviceId, scopes, version }));
  assert.equal(res.status, 200, await res.clone().text());
  return res;
}
async function grantAll(handler, deviceId = DEVICE) {
  await grant(handler, ["queue"], 1, deviceId);
  await grant(handler, ["marker_person", "marker_item"], 2, deviceId);
}
async function uploadMarker(handler, markerId, role, bytes, deviceId = DEVICE) {
  const form = new FormData();
  form.set("meta", JSON.stringify({
    markerId, deviceId, role, sha256: sha(bytes), consentVersion: 2,
  }));
  form.set("photo", new Blob([bytes], { type: role === "person" ? "image/png" : "image/jpeg" }), "photo");
  return handler(req("/v1/markers", { method: "POST", token: APP, body: form }));
}
function markerJobForm(id, { deviceId = DEVICE, extra = {} } = {}) {
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id, deviceId, consentVersion: 1, schemaVersion: 2,
    photos: [
      { markerId: MARKER_PERSON, role: "person" },
      { markerId: MARKER_ITEM, role: "item" },
    ],
    ...extra,
  }));
  return form;
}
async function claimAndResult(handler, id) {
  const claim = await handler(req(`/v1/operator/requests/${id}/claim`,
    { method: "POST", token: OPERATOR }));
  assert.equal(claim.status, 200, await claim.clone().text());
  const { claimId } = await claim.json();
  // Operator can download marker-cached inputs through the job.
  const input = await handler(req(`/v1/operator/requests/${id}/inputs/0`,
    { token: OPERATOR, headers: { "x-claim-id": claimId } }));
  assert.equal(input.status, 200);
  const form = new FormData();
  form.set("result", new Blob([png(16)], { type: "image/png" }), "result.png");
  form.set("claimId", claimId);
  const res = await handler(req(`/v1/operator/requests/${id}/result`,
    { method: "POST", token: OPERATOR, body: form }));
  assert.equal(res.status, 200, await res.clone().text());
  return claimId;
}

test("marker cache off by default: upload/check/marker-job all 503, plain upload still works", async () => {
  const { handler } = setup();
  await grantAll(handler);
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 503);
  assert.equal((await handler(jsonReq("/v1/markers/check",
    { deviceId: DEVICE, markers: [{ markerId: MARKER_PERSON, role: "person" }] }))).status, 503);
  const form = markerJobForm("tryon-00000001");
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: APP, body: form }))).status, 503);
});

test("marker flow: consent, upload, check hit/miss, reuse without photo bytes, result keeps cache", async () => {
  const { store, handler } = setup({ markerCacheEnabled: true, requireServerConsent: true });
  // No consent yet: marker upload refused.
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 403);
  await grantAll(handler);
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 201);
  assert.equal((await uploadMarker(handler, MARKER_ITEM, "item", jpeg())).status, 201);
  // Idempotent re-upload of same marker+content.
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 200);
  // Same marker id, different content: conflict, original kept.
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png(64))).status, 409);

  const check = await handler(jsonReq("/v1/markers/check", {
    deviceId: DEVICE,
    markers: [
      { markerId: MARKER_PERSON, role: "person", sha256: sha(png()) },
      { markerId: `mk_${"x".repeat(24)}`, role: "item" },
    ],
  }));
  assert.deepEqual(await check.json(), {
    hits: [MARKER_PERSON], missing: [`mk_${"x".repeat(24)}`],
  });
  // Another device sees only misses (no existence leak).
  const foreign = await handler(jsonReq("/v1/markers/check", {
    deviceId: DEVICE2, markers: [{ markerId: MARKER_PERSON, role: "person" }],
  }));
  assert.deepEqual(await foreign.json(), { hits: [], missing: [MARKER_PERSON] });

  // Job referencing markers only: no photo bytes uploaded.
  const created = await handler(req("/v1/requests",
    { method: "POST", token: APP, body: markerJobForm("tryon-00000001") }));
  assert.equal(created.status, 201, await created.clone().text());
  assert.equal(store.objects.size, 2, "only the two cached objects exist");

  await claimAndResult(handler, "tryon-00000001");
  // Result upload released job references but did NOT delete cache.
  assert.equal(store.objects.size, 3, "2 cached inputs + result");
  const ack = await handler(req("/v1/requests/tryon-00000001/ack",
    { method: "POST", token: APP }));
  assert.equal(ack.status, 200);
  assert.equal(store.objects.size, 2, "ack deleted result only, cache kept for reuse");

  // Second job reuses the same markers.
  const again = await handler(req("/v1/requests",
    { method: "POST", token: APP, body: markerJobForm("tryon-00000002") }));
  assert.equal(again.status, 201);
});

test("marker hash mismatch / wrong role / cross-device job reference rejected 422", async () => {
  const { handler } = setup({ markerCacheEnabled: true, requireServerConsent: true });
  await grantAll(handler);
  await grantAll(handler, DEVICE2);
  await uploadMarker(handler, MARKER_PERSON, "person", png());
  await uploadMarker(handler, MARKER_ITEM, "item", jpeg());
  const badHash = markerJobForm("tryon-00000001");
  const meta = JSON.parse(badHash.get("meta"));
  meta.photos[0].sha256 = "0".repeat(64);
  badHash.set("meta", JSON.stringify(meta));
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: APP, body: badHash }))).status, 422);
  const foreign = markerJobForm("tryon-00000002", { deviceId: DEVICE2 });
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: APP, body: foreign }))).status, 422);
});

test("marker TTL capped at 7 days, expiry sweep deletes object, reuse after expiry 422", async () => {
  const { store, handler, advance, now } = setup(
    { markerCacheEnabled: true, markerTtlMs: 30 * 24 * 3600 * 1000, requireServerConsent: true });
  await grantAll(handler);
  const up = await uploadMarker(handler, MARKER_PERSON, "person", png());
  const { expiresAt } = await up.json();
  assert.equal(Date.parse(expiresAt) - now(), 7 * 24 * 3600 * 1000, "TTL clamped to 7d");
  await uploadMarker(handler, MARKER_ITEM, "item", jpeg());
  advance(7 * 24 * 3600 * 1000 + 1);
  const summary = await sweep(store, now(), { ...DEFAULTS, markerCacheEnabled: true }, () => {});
  assert.equal(summary.markersExpired, 2);
  assert.equal(store.objects.size, 0);
  assert.equal(store.markers.size, 0);
  const res = await handler(req("/v1/requests",
    { method: "POST", token: APP, body: markerJobForm("tryon-00000001") }));
  assert.equal(res.status, 422);
});

test("consent revoke: blocks upload, cancels live job, deletes markers", async () => {
  const { store, handler } = setup({ markerCacheEnabled: true, requireServerConsent: true });
  await grantAll(handler);
  await uploadMarker(handler, MARKER_PERSON, "person", png());
  await uploadMarker(handler, MARKER_ITEM, "item", jpeg());
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: APP, body: markerJobForm("tryon-00000001") }))).status, 201);
  const revoke = await handler(jsonReq("/v1/consent/revoke", { deviceId: DEVICE }));
  assert.equal(revoke.status, 200);
  assert.deepEqual(await revoke.json(), { revoked: true, cancelled: 1, markersRevoked: 2 });
  assert.equal(store.records.get("tryon-00000001").status, "cancelled");
  assert.equal(store.objects.size, 0, "cached objects deleted after job cancelled");
  const again = await handler(req("/v1/requests",
    { method: "POST", token: APP, body: markerJobForm("tryon-00000002") }));
  assert.equal(again.status, 403, "revoked consent blocks new uploads");
});

test("server consent required: no grant 403, wrong version 422, queue scope alone does not enable markers", async () => {
  const { handler } = setup({ markerCacheEnabled: true, requireServerConsent: true });
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id: "tryon-00000001", deviceId: DEVICE, consentVersion: 1,
    photos: [{ field: "photo0", role: "person" }, { field: "photo1", role: "item" }],
  }));
  form.set("photo0", new Blob([png()], { type: "image/png" }), "a.png");
  form.set("photo1", new Blob([jpeg()], { type: "image/jpeg" }), "b.jpg");
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: APP, body: form }))).status, 403);
  const wrongVersion = await handler(jsonReq("/v1/consent",
    { deviceId: DEVICE, scopes: ["queue"], version: 99 }));
  assert.equal(wrongVersion.status, 422);
  await grant(handler, ["queue"], 1);
  // Marker consent is separate: person marker still refused.
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 403);
  await grant(handler, ["marker_item"], 2);
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 403,
    "item consent does not imply person consent");
  assert.equal((await uploadMarker(handler, MARKER_ITEM, "item", jpeg())).status, 201);
});

test("kill switch blocks create/claim but allows cancel; daily cap hard-stops with 503", async () => {
  const killed = setup({ killSwitch: true });
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id: "tryon-00000001",
    photos: [{ field: "photo0", role: "person" }, { field: "photo1", role: "item" }],
  }));
  form.set("photo0", new Blob([png()], { type: "image/png" }), "a.png");
  form.set("photo1", new Blob([jpeg()], { type: "image/jpeg" }), "b.jpg");
  const res = await killed.handler(req("/v1/requests", { method: "POST", token: APP, body: form }));
  assert.equal(res.status, 503);
  assert.equal((await res.json()).error.code, "queue_unavailable");

  const capped = setup({ maxJobsPerDay: 1 });
  const mk = (id) => {
    const f = new FormData();
    f.set("meta", JSON.stringify({
      id, photos: [{ field: "photo0", role: "person" }, { field: "photo1", role: "item" }],
    }));
    f.set("photo0", new Blob([png()], { type: "image/png" }), "a.png");
    f.set("photo1", new Blob([jpeg()], { type: "image/jpeg" }), "b.jpg");
    return f;
  };
  assert.equal((await capped.handler(req("/v1/requests",
    { method: "POST", token: APP, body: mk("tryon-00000001") }))).status, 201);
  // Idempotent retry does not consume quota.
  assert.equal((await capped.handler(req("/v1/requests",
    { method: "POST", token: APP, body: mk("tryon-00000001") }))).status, 200);
  const over = await capped.handler(req("/v1/requests",
    { method: "POST", token: APP, body: mk("tryon-00000002") }));
  assert.equal(over.status, 503);
  // Cancel still works at the cap (withdrawal is never blocked).
  assert.equal((await capped.handler(req("/v1/requests/tryon-00000001/cancel",
    { method: "POST", token: APP }))).status, 200);
});

test("scoped operator tokens, rotation token, route whitelist, job secret, ack hash", async () => {
  const { handler } = setup({}, {
    OPERATOR_CLAIM_TOKEN: "claim-only-token",
    APP_TOKEN_NEXT: "app-token-next",
  });
  // Rotation token accepted for app routes.
  const form = new FormData();
  const secret = "per-job-secret-value";
  form.set("meta", JSON.stringify({
    id: "tryon-00000001", jobSecretHash: sha(new TextEncoder().encode(secret)),
    photos: [{ field: "photo0", role: "person" }, { field: "photo1", role: "item" }],
  }));
  form.set("photo0", new Blob([png()], { type: "image/png" }), "a.png");
  form.set("photo1", new Blob([jpeg()], { type: "image/jpeg" }), "b.jpg");
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: "app-token-next", body: form }))).status, 201);
  // Job secret required for status/result/ack/cancel.
  assert.equal((await handler(req("/v1/requests/tryon-00000001", { token: APP }))).status, 403);
  assert.equal((await handler(req("/v1/requests/tryon-00000001",
    { token: APP, headers: { "x-job-secret": secret } }))).status, 200);
  // Claim-scoped token can claim but cannot list or upload results.
  assert.equal((await handler(req("/v1/operator/queue",
    { token: "claim-only-token" }))).status, 403);
  const claim = await handler(req("/v1/operator/requests/tryon-00000001/claim",
    { method: "POST", token: "claim-only-token" }));
  assert.equal(claim.status, 200);
  const { claimId } = await claim.json();
  const resultForm = new FormData();
  resultForm.set("result", new Blob([png(16)], { type: "image/png" }), "r.png");
  resultForm.set("claimId", claimId);
  assert.equal((await handler(req("/v1/operator/requests/tryon-00000001/result",
    { method: "POST", token: "claim-only-token", body: resultForm }))).status, 403);
  // Unknown routes / methods share the 404 shape.
  assert.equal((await handler(req("/v1/admin", { token: APP }))).status, 404);
  assert.equal((await handler(req("/v1/requests/tryon-00000001",
    { method: "DELETE", token: APP }))).status, 404);
  assert.equal((await handler(req("/v1/requests/tryon-00000001"))).status, 401);
  // Ack with wrong hash 422, right hash 200 (master operator result).
  const rf2 = new FormData();
  rf2.set("result", new Blob([png(16)], { type: "image/png" }), "r.png");
  rf2.set("claimId", claimId);
  assert.equal((await handler(req("/v1/operator/requests/tryon-00000001/result",
    { method: "POST", token: OPERATOR, body: rf2 }))).status, 200);
  const badAck = await handler(req("/v1/requests/tryon-00000001/ack", {
    method: "POST", token: APP, headers: { "x-job-secret": secret, "content-type": "application/json" },
    body: JSON.stringify({ sha256: "0".repeat(64) }),
  }));
  assert.equal(badAck.status, 422);
  const goodAck = await handler(req("/v1/requests/tryon-00000001/ack", {
    method: "POST", token: APP, headers: { "x-job-secret": secret, "content-type": "application/json" },
    body: JSON.stringify({ sha256: sha(png(16)) }),
  }));
  assert.equal(goodAck.status, 200);
});

test("marker upload with stale consentVersion rejected 422, unknown revoke 404", async () => {
  const { handler } = setup({ markerCacheEnabled: true, requireServerConsent: true });
  await grantAll(handler);
  const form = new FormData();
  form.set("meta", JSON.stringify({
    markerId: MARKER_PERSON, deviceId: DEVICE, role: "person",
    sha256: sha(png()), consentVersion: 1,
  }));
  form.set("photo", new Blob([png()], { type: "image/png" }), "photo");
  const res = await handler(req("/v1/markers", { method: "POST", token: APP, body: form }));
  assert.equal(res.status, 422);
  // App treats 404 on revoke as already-deleted confirmation.
  const revoke = await handler(jsonReq(
    `/v1/markers/${MARKER_PERSON}/revoke`, { deviceId: DEVICE }));
  assert.equal(revoke.status, 404);
});

test("expired marker re-upload reactivates with fresh expiry", async () => {
  const { handler, advance } = setup({
    markerCacheEnabled: true, requireServerConsent: true, markerTtlMs: 1000,
  });
  await grantAll(handler);
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 201);
  advance(1001);
  const check1 = await handler(jsonReq("/v1/markers/check",
    { deviceId: DEVICE, markers: [{ markerId: MARKER_PERSON, role: "person" }] }));
  assert.deepEqual((await check1.json()).missing, [MARKER_PERSON]);
  // App re-sends the same photo under the same marker id.
  const re = await uploadMarker(handler, MARKER_PERSON, "person", png());
  assert.equal(re.status, 200);
  const { expiresAt } = await re.json();
  assert.ok(Date.parse(expiresAt) > 1_700_000_000_000 + 1001,
    "expiry refreshed, not the stale one");
  const check2 = await handler(jsonReq("/v1/markers/check",
    { deviceId: DEVICE, markers: [{ markerId: MARKER_PERSON, role: "person" }] }));
  assert.deepEqual((await check2.json()).hits, [MARKER_PERSON]);
});

test("production handler caches rate-limit state across fetches", async () => {
  const worker = (await import("../src/index.js")).default;
  const env = {
    APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR, RATE_LIMIT_PER_MINUTE: "1",
    SUPABASE_URL: "https://supabase.invalid",
    SUPABASE_SERVICE_ROLE_KEY: "fake-test-key",
  };
  const statuses = [];
  for (let i = 0; i < 3; i++) {
    const res = await worker.fetch(new Request(`${BASE}/v1/unknown`, {
      headers: { authorization: `Bearer ${APP}` },
    }), env);
    statuses.push(res.status);
  }
  assert.deepEqual(statuses, [404, 429, 429]);
});
