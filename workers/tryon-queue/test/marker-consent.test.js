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
const CREDENTIALS = {
  [DEVICE]: "device-credential-0123456789abcdef",
  [DEVICE2]: "device-credential-fedcba9876543210",
};
const MARKER_PERSON = `mk_${"p".repeat(24)}`;
const MARKER_ITEM = `mk_${"i".repeat(24)}`;

const png = (extra = 32) => new Uint8Array(
  [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, ...new Array(extra).fill(7)]);
const jpeg = () => new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);
const sha = (b) => createHash("sha256").update(b).digest("hex");

function setup(config = {}, envExtra = {}) {
  const store = new MemoryStore();
  for (const [deviceId, credential] of Object.entries(CREDENTIALS))
    store.devices.set(sha(new TextEncoder().encode(deviceId)), {
      credentialHash: sha(new TextEncoder().encode(credential)),
      createdAt: 0,
    });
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
const req = (path, { method = "GET", token, body, headers = {}, deviceId = DEVICE } = {}) => {
  const init = { method, headers: { ...headers } };
  if (token) init.headers.authorization = `Bearer ${token}`;
  if (token === APP) {
    init.headers["x-device-id"] ??= deviceId;
    init.headers["x-device-credential"] ??= CREDENTIALS[deviceId];
  }
  if (body !== undefined) init.body = body;
  return new Request(BASE + path, init);
};
const jsonReq = (path, body, token = APP) => req(path, {
  method: "POST", token, body: JSON.stringify(body),
  headers: { "content-type": "application/json" },
  deviceId: body?.deviceId ?? DEVICE,
});

const credHash = (deviceId = DEVICE) =>
  sha(new TextEncoder().encode(CREDENTIALS[deviceId]));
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
  return handler(req("/v1/markers", { method: "POST", token: APP, body: form, deviceId }));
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
    { method: "POST", token: APP, body: foreign, deviceId: DEVICE2 }))).status, 422);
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
  assert.deepEqual(await revoke.json(), { revoked: true, cancelled: 1, markersRevoked: 2, cleanupPending: false });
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
    id: "tryon-00000001", deviceId: DEVICE, consentVersion: 1, schemaVersion: 2,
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
    id: "tryon-00000001", deviceId: DEVICE, consentVersion: 1, schemaVersion: 2,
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
      id, deviceId: DEVICE, consentVersion: 1, schemaVersion: 2, photos: [{ field: "photo0", role: "person" }, { field: "photo1", role: "item" }],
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
    id: "tryon-00000001", deviceId: DEVICE, consentVersion: 1, schemaVersion: 2, jobSecretHash: sha(new TextEncoder().encode(secret)),
    photos: [{ field: "photo0", role: "person" }, { field: "photo1", role: "item" }],
  }));
  form.set("photo0", new Blob([png()], { type: "image/png" }), "a.png");
  form.set("photo1", new Blob([jpeg()], { type: "image/jpeg" }), "b.jpg");
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: "app-token-next", body: form,
      headers: { "x-device-id": DEVICE,
        "x-device-credential": CREDENTIALS[DEVICE] } }))).status, 201);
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

test("stale grant cannot overwrite revocation; stale revoke cannot overwrite newer grant", async () => {
  const { store, handler, advance, now } = setup({
    markerCacheEnabled: true, requireServerConsent: true,
  });
  await grantAll(handler);
  advance(10);
  const revoke = await handler(jsonReq("/v1/consent/revoke", { deviceId: DEVICE }));
  assert.equal(revoke.status, 200);
  // An in-flight grant stamped before the revocation lands late.
  const deviceIdHash = [...store.consents.values()][0].deviceIdHash;
  assert.equal(await store.grantConsent({
    deviceIdHash, scope: "queue", version: 1, nowMs: now() - 5,
    credentialHash: credHash(),
  }), false, "old grant must not resurrect revoked consent");
  assert.equal(await store.checkConsent(
    { deviceIdHash, scope: "queue", version: 1 }), false);
  // Handler surfaces a same-instant re-grant as stale, a later one works.
  const staleGrant = await handler(jsonReq("/v1/consent",
    { deviceId: DEVICE, scopes: ["queue"], version: 1 }));
  assert.equal(staleGrant.status, 409);
  assert.equal((await staleGrant.json()).error.code, "consent_stale");
  advance(10);
  await grant(handler, ["queue"], 1);
  // A revocation stamped before this grant is stale and cancels nothing.
  const staleRevoke = await store.revokeConsent(
    { deviceIdHash, scope: "queue", nowMs: now() - 5, credentialHash: credHash() });
  assert.deepEqual(staleRevoke, { revokedScopes: [], staleScopes: ["queue"] });
  assert.equal(await store.checkConsent(
    { deviceIdHash, scope: "queue", version: 1 }), true);
  // Revoking before any grant writes a tombstone an old grant cannot beat.
  const fresh = setup({ requireServerConsent: true });
  const tomb = await fresh.handler(jsonReq("/v1/consent/revoke",
    { deviceId: DEVICE2, scope: "queue" }));
  assert.equal(tomb.status, 200);
  const hash2 = [...fresh.store.consents.values()][0].deviceIdHash;
  assert.equal(await fresh.store.grantConsent({
    deviceIdHash: hash2, scope: "queue", version: 1, nowMs: fresh.now() - 1,
    credentialHash: credHash(DEVICE2),
  }), false);
  fresh.advance(1);
  await grant(fresh.handler, ["queue"], 1, DEVICE2);
});

test("mixed-version grant applies nothing; negative usage reservation refused", async () => {
  const { store, handler } = setup({ requireServerConsent: true });
  const res = await handler(jsonReq("/v1/consent",
    { deviceId: DEVICE, scopes: ["queue", "marker_person"], version: 1 }));
  assert.equal(res.status, 422);
  assert.equal(store.consents.size, 0, "no partial grant");
  assert.equal(await store.reserveUsage({
    day: "2026-12-20", jobs: -1, bytes: 0, maxJobs: 20, maxBytes: 100,
  }), false);
  assert.equal(await store.reserveUsage({
    day: "2026-12-20", jobs: 0, bytes: -100, maxJobs: 20, maxBytes: 100,
  }), false);
});

test("marker create validates consent in the store, not only in the handler", async () => {
  const { store, handler, now } = setup({
    markerCacheEnabled: true, requireServerConsent: true,
  });
  await grant(handler, ["marker_person"], 2);
  const deviceIdHash = [...store.consents.values()][0].deviceIdHash;
  const marker = {
    markerId: MARKER_PERSON, deviceIdHash, role: "person",
    sha256: sha(png()), size: png().length, contentType: "image/png",
    key: `markers/${MARKER_PERSON}-${sha(png())}`,
    consentVersion: 2, createdAt: now(), expiresAt: now() + 1000,
    deviceCredentialHash: credHash(),
  };
  assert.equal((await store.createMarker(marker)).created, true);
  // Revoke, then a direct reactivation attempt must be refused.
  await store.revokeConsent(
    { deviceIdHash, scope: "marker_person", nowMs: now() + 1, credentialHash: credHash() });
  const again = await store.createMarker(
    { ...marker, createdAt: now() + 2, expiresAt: now() + 2000 });
  assert.equal(again.consentRequired, true);
  assert.equal(store.markers.get(MARKER_PERSON).status, "active",
    "row untouched by refused reactivation (revoke cleanup is separate)");
  // No consent at all for item namespace.
  const item = await store.createMarker({
    ...marker, markerId: MARKER_ITEM, role: "item",
    key: `markers/${MARKER_ITEM}-${sha(png())}`,
  });
  assert.equal(item.consentRequired, true);
  assert.equal(store.markers.has(MARKER_ITEM), false);
});

test("revocation racing job/marker create leaves no live record or object", async () => {
  const { store, handler, now } = setup({
    markerCacheEnabled: true, requireServerConsent: true,
  });
  await grantAll(handler);
  const deviceIdHash = [...store.consents.values()][0].deviceIdHash;
  // Marker upload: consent revoked after handler pre-check, before
  // the atomic store create.
  const origCreateMarker = store.createMarker.bind(store);
  store.createMarker = async (marker) => {
    await store.revokeConsent(
      { deviceIdHash, scope: "marker_person", nowMs: now() + 1, credentialHash: credHash() });
    return origCreateMarker(marker);
  };
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 403);
  store.createMarker = origCreateMarker;
  assert.equal(store.markers.size, 0);
  assert.equal(store.objects.size, 0, "written object cleaned up");

  // Job create with inline photos: queue consent revoked mid-create.
  const origCreate = store.create.bind(store);
  store.create = async (record) => {
    await store.revokeConsent(
      { deviceIdHash, scope: "queue", nowMs: now() + 2, credentialHash: credHash() });
    return origCreate(record);
  };
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id: "tryon-00000001", deviceId: DEVICE, consentVersion: 1, schemaVersion: 2,
    photos: [{ field: "photo0", role: "person" }, { field: "photo1", role: "item" }],
  }));
  form.set("photo0", new Blob([png()], { type: "image/png" }), "a.png");
  form.set("photo1", new Blob([jpeg()], { type: "image/jpeg" }), "b.jpg");
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: APP, body: form }))).status, 403);
  store.create = origCreate;
  assert.equal(store.records.size, 0, "no live job after raced revocation");
  assert.equal(store.objects.size, 0, "inline objects cleaned up");
});

test("expired marker: outbox row before object delete, row kept until confirmed", async () => {
  const { store, handler, advance, now } = setup({
    markerCacheEnabled: true, requireServerConsent: true, markerTtlMs: 1000,
  });
  await grantAll(handler);
  await uploadMarker(handler, MARKER_PERSON, "person", png());
  advance(1001);
  // Object deletion fails on the first sweep: marker row and pending
  // outbox must both survive so the object is never orphaned.
  const origDelete = store.deleteObject.bind(store);
  store.deleteObject = async () => { throw new Error("storage down"); };
  const first = await sweep(
    store, now(), { ...DEFAULTS, markerCacheEnabled: true }, () => {});
  assert.equal(first.markersExpired, 1);
  assert.equal(store.objects.size, 1, "object still there");
  assert.equal(store.markers.get(MARKER_PERSON).status, "expired",
    "marker row kept, not deleted before the object");
  assert.equal(store.pendingDeletes.size, 1, "outbox tracks the object");
  // Reactivation is refused while that deletion is in flight.
  const re = await uploadMarker(handler, MARKER_PERSON, "person", png());
  assert.equal(re.status, 409);
  // Next sweep with storage back finishes object + row + outbox.
  store.deleteObject = origDelete;
  await sweep(store, now(), { ...DEFAULTS, markerCacheEnabled: true }, () => {});
  assert.equal(store.objects.size, 0);
  assert.equal(store.markers.size, 0);
  assert.equal(store.pendingDeletes.size, 0);
  // And the same marker id can be created fresh afterwards.
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 201);
});

test("consent revoke scrubs job metadata and marker rows; failed delete keeps tracking", async () => {
  const { store, handler } = setup({
    markerCacheEnabled: true, requireServerConsent: true,
  });
  await grantAll(handler);
  await uploadMarker(handler, MARKER_PERSON, "person", png());
  await uploadMarker(handler, MARKER_ITEM, "item", jpeg());
  const created = await handler(req("/v1/requests", {
    method: "POST", token: APP,
    body: markerJobForm("tryon-00000001", { extra: { outfitId: "outfit-1", note: "note" } }),
  }));
  assert.equal(created.status, 201);
  const revoke = await handler(jsonReq("/v1/consent/revoke", { deviceId: DEVICE }));
  assert.equal(revoke.status, 200);
  const record = store.records.get("tryon-00000001");
  assert.equal(record.status, "cancelled");
  assert.deepEqual(record.meta, { photoCount: 2 },
    "note/outfit/photo hashes scrubbed");
  assert.deepEqual(record.markerRefs, []);
  assert.equal(record.deviceIdHash, sha(new TextEncoder().encode(DEVICE)),
    "device binding survives terminal scrub");
  assert.equal(record.consentVersion, null);
  assert.deepEqual(record.inputs, []);
  assert.equal(store.markers.size, 0, "marker metadata rows removed");
  assert.equal(store.objects.size, 0);
  assert.equal(store.pendingDeletes.size, 0);
  // Status view still reports the photo count from the scrubbed meta.
  const status = await handler(req("/v1/requests/tryon-00000001", { token: APP }));
  assert.equal((await status.json()).photoCount, 2);
});

test("single marker revoke works with cache disabled; ack rejects malformed body", async () => {
  const enabled = setup({ markerCacheEnabled: true, requireServerConsent: true });
  await grantAll(enabled.handler);
  await uploadMarker(enabled.handler, MARKER_PERSON, "person", png());
  // Same store, cache switch now off: deletion must still work.
  const disabled = createHandler({
    store: enabled.store,
    env: { APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR },
    now: enabled.now, log: () => {}, config: { requireServerConsent: true },
  });
  const revoke = await disabled(jsonReq(
    `/v1/markers/${MARKER_PERSON}/revoke`, { deviceId: DEVICE }));
  assert.equal(revoke.status, 200, await revoke.clone().text());
  assert.equal(enabled.store.objects.size, 0);
  assert.equal(enabled.store.markers.size, 0);

  // Ack with malformed JSON / unknown fields keeps the result.
  const { store, handler } = setup({ requireServerConsent: true });
  await grant(handler, ["queue"], 1);
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id: "tryon-00000001", deviceId: DEVICE, consentVersion: 1, schemaVersion: 2,
    photos: [{ field: "photo0", role: "person" }, { field: "photo1", role: "item" }],
  }));
  form.set("photo0", new Blob([png()], { type: "image/png" }), "a.png");
  form.set("photo1", new Blob([jpeg()], { type: "image/jpeg" }), "b.jpg");
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", token: APP, body: form }))).status, 201);
  const claim = await handler(req("/v1/operator/requests/tryon-00000001/claim",
    { method: "POST", token: OPERATOR }));
  const { claimId } = await claim.json();
  const rf = new FormData();
  rf.set("result", new Blob([png(16)], { type: "image/png" }), "r.png");
  rf.set("claimId", claimId);
  assert.equal((await handler(req("/v1/operator/requests/tryon-00000001/result",
    { method: "POST", token: OPERATOR, body: rf }))).status, 200);
  const badAck = await handler(req("/v1/requests/tryon-00000001/ack", {
    method: "POST", token: APP,
    headers: { "content-type": "application/json" }, body: "{not json",
  }));
  assert.equal(badAck.status, 400);
  const unknownAck = await handler(req("/v1/requests/tryon-00000001/ack", {
    method: "POST", token: APP,
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ sha256: sha(png(16)), extra: 1 }),
  }));
  assert.equal(unknownAck.status, 400);
  assert.equal(store.records.get("tryon-00000001").status, "result_ready",
    "result kept after malformed ack");
  const goodAck = await handler(req("/v1/requests/tryon-00000001/ack", {
    method: "POST", token: APP,
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ sha256: sha(png(16)) }),
  }));
  assert.equal(goodAck.status, 200);
  assert.deepEqual(store.records.get("tryon-00000001").meta, { photoCount: 2 });
});

test("stale sweep list cannot expire a reactivated marker; legacy terminal metadata scrubbed", async () => {
  const { store, handler, advance, now } = setup({
    markerCacheEnabled: true, requireServerConsent: true, markerTtlMs: 1000,
  });
  await grantAll(handler);
  await uploadMarker(handler, MARKER_PERSON, "person", png());
  advance(1001);
  const staleList = await store.listExpiredMarkers(now());
  assert.equal(staleList.length, 1);
  // Re-upload reactivates before the sweep acts on its stale list.
  assert.equal((await uploadMarker(handler, MARKER_PERSON, "person", png())).status, 200);
  const out = await store.expireMarker(MARKER_PERSON, now());
  assert.equal(out.deletablePath, null);
  assert.equal(store.markers.get(MARKER_PERSON).status, "active");
  assert.equal(store.objects.size, 1);

  // A terminal record carrying pre-scrub metadata is cleaned on read.
  store.records.set("tryon-00000009", {
    id: "tryon-00000009", status: "cancelled", createdAt: now(), updatedAt: now(),
    claimedAt: null, leaseExpiresAt: null, claimId: null, resultReadyAt: null,
    meta: { outfitId: "o1", note: "n", photos: [{ role: "person", sha256: "a".repeat(64), markerId: MARKER_PERSON }] },
    inputs: [], result: null, failReason: null, contentHash: "x",
    pendingDeleteKeys: [], deviceIdHash: sha(new TextEncoder().encode(DEVICE)), jobSecretHash: null,
    consentVersion: 1, markerRefs: [MARKER_PERSON], attempts: 0,
  });
  const status = await handler(req("/v1/requests/tryon-00000009", { token: APP }));
  assert.equal(status.status, 200);
  assert.equal((await status.json()).photoCount, 1);
  const scrubbed = store.records.get("tryon-00000009");
  assert.deepEqual(scrubbed.meta, { photoCount: 1 });
  assert.deepEqual(scrubbed.markerRefs, []);
  assert.equal(scrubbed.deviceIdHash, sha(new TextEncoder().encode(DEVICE)), "binding retained");
});
