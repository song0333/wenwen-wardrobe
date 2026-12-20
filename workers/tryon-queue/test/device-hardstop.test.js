// P0 regression tests (Wangmin review of a37b7c7):
//  1. Device consent/marker/job access is bound to an independently
//     enrolled per-device credential, not to a self-reported deviceId
//     under the shared APP_TOKEN.
//  2. The daily hard stop reserves atomically in shared storage on
//     every production path; a store without that capability refuses
//     writes instead of degrading to a per-isolate soft counter.
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { DatabaseSync } from "node:sqlite";
import { createHandler, sweep, DEFAULTS } from "../src/index.js";
import {
  MemoryStore, D1R2Store, CREATE_TABLE_STATEMENTS,
} from "../src/store.js";

const APP = "app-token-for-tests";
const OPERATOR = "operator-token-for-tests";
const BASE = "https://queue.example.invalid";
const DEVICE = "device-0123456789abcdef";
const DEVICE2 = "device-fedcba9876543210";
const CRED = "device-credential-0123456789abcdef";
const CRED2 = "device-credential-fedcba9876543210";
const MARKER = `mk_${"p".repeat(24)}`;
const sha = (b) => createHash("sha256").update(b).digest("hex");
const png = (extra = 32) => new Uint8Array(
  [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, ...new Array(extra).fill(7)]);
const jpeg = () => new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);

function setup(config = {}) {
  const store = new MemoryStore();
  let nowMs = 1_700_000_000_000;
  const handler = createHandler({
    store,
    env: { APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR },
    now: () => nowMs,
    log: () => {},
    config,
  });
  return { store, handler, advance: (ms) => { nowMs += ms; }, now: () => nowMs };
}

function req(path, {
  method = "GET", token = APP, body, deviceId = DEVICE,
  credential = CRED, headers = {},
} = {}) {
  const init = { method, headers: { ...headers } };
  if (token) init.headers.authorization = `Bearer ${token}`;
  if (token === APP) {
    if (deviceId) init.headers["x-device-id"] = deviceId;
    if (credential) init.headers["x-device-credential"] = credential;
  }
  if (body !== undefined) init.body = body;
  return new Request(BASE + path, init);
}
const jsonReq = (path, body, opts = {}) => req(path, {
  method: "POST", body: JSON.stringify(body),
  headers: { "content-type": "application/json" },
  deviceId: body?.deviceId ?? DEVICE, ...opts,
});
async function enroll(handler, deviceId = DEVICE, credential = CRED) {
  return handler(jsonReq("/v1/devices/enroll", { deviceId }, { credential }));
}
function jobForm(id = "tryon-00000001", deviceId = DEVICE) {
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id, deviceId, consentVersion: 1, schemaVersion: 2,
    photos: [
      { field: "photo0", role: "person", sha256: sha(png()) },
      { field: "photo1", role: "item", sha256: sha(jpeg()) },
    ],
  }));
  form.set("photo0", new Blob([png()], { type: "image/png" }), "a.png");
  form.set("photo1", new Blob([jpeg()], { type: "image/jpeg" }), "b.jpg");
  return form;
}
async function grantQueue(handler, deviceId = DEVICE, credential = CRED) {
  const res = await handler(jsonReq("/v1/consent",
    { deviceId, scopes: ["queue"], version: 1 }, { credential }));
  assert.equal(res.status, 200, await res.clone().text());
}

test("enroll: first wins, same secret idempotent, different secret conflicts", async () => {
  const { handler } = setup();
  assert.equal((await enroll(handler)).status, 200);
  assert.equal((await enroll(handler)).status, 200, "idempotent re-enroll");
  const conflict = await enroll(handler, DEVICE, CRED2);
  assert.equal(conflict.status, 409);
  assert.equal((await conflict.json()).error.code, "device_credential_conflict");
  // The original credential still works after the conflict attempt.
  await grantQueue(handler);
});

test("APP_TOKEN + known deviceId without the credential cannot consent/revoke/create", async () => {
  const { store, handler } = setup({ requireServerConsent: true });
  await enroll(handler);
  await grantQueue(handler);
  // No credential header at all.
  assert.equal((await handler(jsonReq("/v1/consent/revoke",
    { deviceId: DEVICE }, { credential: null }))).status, 403);
  // Wrong credential (another device's secret).
  assert.equal((await handler(jsonReq("/v1/consent/revoke",
    { deviceId: DEVICE }, { credential: CRED2 }))).status, 403);
  assert.equal((await handler(jsonReq("/v1/consent",
    { deviceId: DEVICE, scopes: ["marker_person"], version: 2 },
    { credential: CRED2 }))).status, 403);
  // Create with wrong credential stores nothing.
  const created = await handler(req("/v1/requests",
    { method: "POST", body: jobForm(), credential: CRED2 }));
  assert.equal(created.status, 403);
  assert.equal(store.records.size, 0);
  assert.equal(store.objects.size, 0);
  // Consent was not revoked by the impersonation attempts.
  assert.equal(await store.checkConsent({
    deviceIdHash: sha(new TextEncoder().encode(DEVICE)),
    scope: "queue", version: 1,
    credentialHash: sha(new TextEncoder().encode(CRED)),
  }), true);
});

test("unenrolled device cannot create or consent even with a credential", async () => {
  const { handler } = setup({ requireServerConsent: true });
  assert.equal((await handler(jsonReq("/v1/consent",
    { deviceId: DEVICE, scopes: ["queue"], version: 1 }))).status, 403);
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", body: jobForm() }))).status, 403);
});

test("job status/result/ack/cancel are bound to the creating device", async () => {
  const { handler } = setup({ requireServerConsent: true });
  await enroll(handler);
  await enroll(handler, DEVICE2, CRED2);
  await grantQueue(handler);
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", body: jobForm() }))).status, 201);
  const asOther = { deviceId: DEVICE2, credential: CRED2 };
  assert.equal((await handler(req("/v1/requests/tryon-00000001", asOther))).status,
    403, "other enrolled device cannot poll");
  assert.equal((await handler(req("/v1/requests/tryon-00000001/cancel",
    { method: "POST", ...asOther }))).status, 403);
  assert.equal((await handler(req("/v1/requests/tryon-00000001",
    { credential: CRED2 }))).status, 403, "right deviceId, wrong credential");
  assert.equal((await handler(req("/v1/requests/tryon-00000001"))).status, 200);
  assert.equal((await handler(req("/v1/requests/tryon-00000001/cancel",
    { method: "POST" }))).status, 200);
  // Binding survives terminal scrub.
  assert.equal((await handler(req("/v1/requests/tryon-00000001", asOther))).status, 403);
  assert.equal((await handler(req("/v1/requests/tryon-00000001"))).status, 200);
});

test("marker check/upload/revoke require the owning device credential", async () => {
  const { store, handler } = setup({
    markerCacheEnabled: true, requireServerConsent: true,
  });
  await enroll(handler);
  await enroll(handler, DEVICE2, CRED2);
  await grantQueue(handler);
  assert.equal((await handler(jsonReq("/v1/consent",
    { deviceId: DEVICE, scopes: ["marker_person"], version: 2 }))).status, 200);
  const form = new FormData();
  form.set("meta", JSON.stringify({
    markerId: MARKER, deviceId: DEVICE, role: "person",
    sha256: sha(png()), consentVersion: 2,
  }));
  form.set("photo", new Blob([png()], { type: "image/png" }), "photo");
  assert.equal((await handler(req("/v1/markers",
    { method: "POST", body: form, credential: CRED2 }))).status, 403);
  assert.equal(store.markers.size, 0);
  assert.equal((await handler(req("/v1/markers",
    { method: "POST", body: form }))).status, 201);
  assert.equal((await handler(jsonReq("/v1/markers/check",
    { deviceId: DEVICE, markers: [{ markerId: MARKER, role: "person" }] },
    { credential: CRED2 }))).status, 403);
  assert.equal((await handler(jsonReq(`/v1/markers/${MARKER}/revoke`,
    { deviceId: DEVICE }, { credential: CRED2 }))).status, 403);
  assert.equal(store.markers.get(MARKER).status, "active");
});

test("store without atomic usage reservation refuses writes, stores nothing", async () => {
  const { store, handler } = setup({ requireServerConsent: true });
  await enroll(handler);
  await grantQueue(handler);
  store.supportsUsage = false;
  delete store.reserveUsage;
  const res = await handler(req("/v1/requests",
    { method: "POST", body: jobForm() }));
  assert.equal(res.status, 503);
  assert.equal(store.records.size, 0);
  assert.equal(store.objects.size, 0);
});

test("store without device credential capability refuses writes", async () => {
  const { store, handler } = setup();
  store.supportsDeviceCredential = false;
  assert.equal((await enroll(handler)).status, 503);
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", body: jobForm() }))).status, 503);
  assert.equal(store.records.size, 0);
});

test("result upload bytes count against the daily hard stop", async () => {
  const { store, handler } = setup({
    requireServerConsent: true, maxBytesPerDay: 100,
  });
  await enroll(handler);
  await grantQueue(handler);
  assert.equal((await handler(req("/v1/requests",
    { method: "POST", body: jobForm() }))).status, 201);
  const claim = await (await handler(req(
    "/v1/operator/requests/tryon-00000001/claim",
    { method: "POST", token: OPERATOR }))).json();
  const form = new FormData();
  form.set("result", new Blob([png(200)], { type: "image/png" }), "r.png");
  form.set("claimId", claim.claimId);
  const res = await handler(req("/v1/operator/requests/tryon-00000001/result",
    { method: "POST", token: OPERATOR, body: form }));
  assert.equal(res.status, 503, "result bytes over the cap are refused");
  assert.equal(store.records.get("tryon-00000001").status, "claimed");
});

test("concurrent usage reservations cannot jointly exceed the cap", async () => {
  const store = new MemoryStore();
  const results = await Promise.all(Array.from({ length: 10 }, () =>
    store.reserveUsage({
      day: "2026-12-20", jobs: 1, bytes: 10, maxJobs: 3, maxBytes: 1000,
    })));
  assert.equal(results.filter(Boolean).length, 3);
});

test("outbox claim: disjoint claims, stale completion refused, re-add resets", async () => {
  const store = new MemoryStore();
  await store.addPendingDeletes(["k1", "k2"], 1000);
  const first = await store.claimPendingDeletes(1, 2000, "token-a", 60000);
  const second = await store.claimPendingDeletes(1, 2000, "token-b", 60000);
  assert.equal(first.length, 1);
  assert.equal(second.length, 1);
  assert.notEqual(first[0].key, second[0].key, "claims are disjoint");
  // A third sweep finds nothing due while both leases run.
  assert.equal((await store.claimPendingDeletes(10, 3000, "token-c")).length, 0);
  // Stale/wrong token cannot complete another consumer's row.
  await store.removePendingDeletes([first[0].key], "token-b");
  assert.equal((await store.listPendingDeletes()).length, 2);
  await store.removePendingDeletes([first[0].key], "token-a");
  assert.equal((await store.listPendingDeletes()).length, 1);
  // Re-adding clears the claim so the row is claimable again at once,
  // and the old token can no longer complete it.
  await store.addPendingDeletes([second[0].key], 4000);
  const reclaimed = await store.claimPendingDeletes(10, 4000, "token-d");
  assert.equal(reclaimed.length, 1);
  await store.removePendingDeletes([second[0].key], "token-b");
  assert.equal((await store.listPendingDeletes()).length, 1);
});

test("revoke with failed object deletion returns retryable cleanupPending, outbox kept", async () => {
  const { store, handler, now } = setup({
    markerCacheEnabled: true, requireServerConsent: true,
  });
  await enroll(handler);
  await grantQueue(handler);
  await handler(jsonReq("/v1/consent",
    { deviceId: DEVICE, scopes: ["marker_person"], version: 2 }));
  const form = new FormData();
  form.set("meta", JSON.stringify({
    markerId: MARKER, deviceId: DEVICE, role: "person",
    sha256: sha(png()), consentVersion: 2,
  }));
  form.set("photo", new Blob([png()], { type: "image/png" }), "photo");
  assert.equal((await handler(req("/v1/markers",
    { method: "POST", body: form }))).status, 201);
  const realDelete = store.deleteObject.bind(store);
  store.deleteObject = async () => { throw new Error("storage down"); };
  const revoke = await handler(jsonReq("/v1/consent/revoke", { deviceId: DEVICE }));
  assert.equal(revoke.status, 503, "cleanup failure is not reported as success");
  const body = await revoke.json();
  assert.equal(body.revoked, true);
  assert.equal(body.cleanupPending, true);
  assert.equal(store.pendingDeletes.size, 1, "outbox row retained for retry");
  assert.equal(store.markers.get(MARKER).status, "revoked");
  // Retry after storage recovers confirms and cleans up.
  store.deleteObject = realDelete;
  await sweep(store, now(), { ...DEFAULTS, markerCacheEnabled: true }, () => {});
  assert.equal(store.objects.size, 0);
  assert.equal(store.markers.size, 0);
  const retry = await handler(jsonReq("/v1/consent/revoke", { deviceId: DEVICE }));
  assert.equal(retry.status, 200);
  assert.equal((await retry.json()).cleanupPending, false);
});

test("memory create forces initial state, derives markerRefs, refuses empty consent checks", async () => {
  const store = new MemoryStore();
  const deviceIdHash = sha(new TextEncoder().encode(DEVICE));
  const credentialHash = sha(new TextEncoder().encode(CRED));
  await store.enrollDevice({ deviceIdHash, credentialHash, nowMs: 1 });
  await store.grantConsent({
    deviceIdHash, scope: "queue", version: 1, nowMs: 1, credentialHash,
  });
  const base = {
    id: "tryon-00000001", status: "claimed", createdAt: 1000, updatedAt: 1000,
    claimedAt: 1000, leaseExpiresAt: 9999, claimId: "pre-claimed",
    resultReadyAt: 1000, meta: {}, result: { key: "x" }, failReason: "x",
    contentHash: "b".repeat(64), pendingDeleteKeys: ["x"], attempts: 9,
    deviceIdHash, deviceCredentialHash: credentialHash, consentVersion: 1,
    markerRefs: ["mk_forged"],
    inputs: [{ index: 0, role: "person", sha256: "a".repeat(64), markerId: null }],
  };
  const empty = await store.create({ ...base, consentChecks: [] });
  assert.equal(empty.created, false, "empty consent checks refused");
  assert.equal(empty.consentRequired, true);
  const created = await store.create({
    ...base,
    consentChecks: [{ scope: "queue", version: 1, required: true }],
  });
  assert.equal(created.created, true);
  assert.equal(created.record.status, "queued");
  assert.equal(created.record.claimId, null);
  assert.equal(created.record.leaseExpiresAt, null);
  assert.equal(created.record.result, null);
  assert.equal(created.record.attempts, 0);
  assert.deepEqual(created.record.markerRefs, [], "derived, not caller-supplied");
  assert.equal(created.record.deviceCredentialHash, undefined);
});

test("memory transition field rules: no claim assignment, no device rewrite, markerRefs derived", async () => {
  const store = new MemoryStore();
  await store.create({
    id: "tryon-00000001", status: "queued", createdAt: 1000, updatedAt: 1000,
    meta: {}, inputs: [], result: null, failReason: null,
    contentHash: "b".repeat(64), pendingDeleteKeys: [],
  });
  assert.equal(await store.transition("tryon-00000001", ["queued"], {
    claimId: "forged", updatedAt: 1100,
  }), null, "same-status claim assignment refused");
  assert.equal(await store.transition("tryon-00000001", ["queued"], {
    deviceIdHash: "other", updatedAt: 1100,
  }), null, "device binding rewrite refused");
  assert.equal(await store.transition("tryon-00000001", ["queued"], {
    markerRefs: ["mk_forged"], updatedAt: 1100,
  }), null, "markerRefs inconsistent with inputs refused");
  const claimed = await store.claim("tryon-00000001", "claim-1", 1200, 60000);
  assert.equal(claimed.status, "claimed");
  const ready = await store.transition("tryon-00000001", ["claimed"], {
    status: "result_ready", resultReadyAt: 1300, leaseExpiresAt: null,
    inputs: [], result: { sha256: "a".repeat(64), key: "k" }, updatedAt: 1300,
  }, { claimId: "claim-1", leaseValidAt: 1300 });
  assert.equal(ready.status, "result_ready");
  assert.deepEqual(ready.markerRefs, []);
});

// D1 adapter against a real SQLite engine: the exact conditional SQL
// for enrollment, usage reservation, claim and outbox claim executes,
// not just its shape.
class SqliteD1 {
  constructor() {
    this.db = new DatabaseSync(":memory:");
    for (const stmt of CREATE_TABLE_STATEMENTS) this.db.exec(stmt);
  }
  prepare(sql) {
    const db = this.db;
    const stmt = {
      params: [],
      bind(...params) { stmt.params = params; return stmt; },
      async run() {
        const info = db.prepare(sql).run(...stmt.params);
        return { meta: { changes: Number(info.changes) } };
      },
      async first() {
        return db.prepare(sql).get(...stmt.params) ?? null;
      },
      async all() {
        return { results: db.prepare(sql).all(...stmt.params) };
      },
    };
    return stmt;
  }
}
class FakeR2 {
  constructor() { this.objects = new Map(); }
  async put(key, bytes, opts) { this.objects.set(key, { bytes, opts }); }
  async get(key) {
    const obj = this.objects.get(key);
    return obj ? {
      arrayBuffer: async () => obj.bytes.buffer,
      httpMetadata: { contentType: obj.opts.httpMetadata.contentType },
    } : null;
  }
  async delete(key) { this.objects.delete(key); }
  async head(key) { return this.objects.has(key) ? {} : null; }
}

test("D1 (real SQLite): enroll conflict, atomic usage cap, claim, outbox claim", async () => {
  const store = new D1R2Store(new SqliteD1(), new FakeR2());
  const deviceIdHash = "d".repeat(64);
  const credentialHash = "c".repeat(64);
  assert.deepEqual(
    await store.enrollDevice({ deviceIdHash, credentialHash, nowMs: 1 }),
    { enrolled: true, conflict: false });
  assert.deepEqual(
    await store.enrollDevice(
      { deviceIdHash, credentialHash: "e".repeat(64), nowMs: 2 }),
    { enrolled: false, conflict: true });
  assert.equal(await store.verifyDeviceCredential(
    { deviceIdHash, credentialHash }), true);
  assert.equal(await store.verifyDeviceCredential(
    { deviceIdHash, credentialHash: "e".repeat(64) }), false);

  // First-of-day reservation alone over the cap is refused.
  assert.equal(await store.reserveUsage({
    day: "2026-12-20", jobs: 5, bytes: 0, maxJobs: 3, maxBytes: 100,
  }), false);
  assert.equal(await store.reserveUsage({
    day: "2026-12-20", jobs: 2, bytes: 60, maxJobs: 3, maxBytes: 100,
  }), true);
  assert.equal(await store.reserveUsage({
    day: "2026-12-20", jobs: 2, bytes: 0, maxJobs: 3, maxBytes: 100,
  }), false, "jointly over the job cap");
  assert.equal(await store.reserveUsage({
    day: "2026-12-20", jobs: 1, bytes: 41, maxJobs: 3, maxBytes: 100,
  }), false, "jointly over the byte cap");
  assert.equal(await store.reserveUsage({
    day: "2026-12-20", jobs: 1, bytes: 40, maxJobs: 3, maxBytes: 100,
  }), true);

  const created = await store.create({
    id: "tryon-00000001", status: "claimed", createdAt: 1000, updatedAt: 1000,
    claimedAt: 1000, leaseExpiresAt: 9999, claimId: "forged",
    meta: {}, inputs: [], result: { key: "x" }, failReason: null,
    contentHash: "b".repeat(64), pendingDeleteKeys: ["x"],
    deviceIdHash, deviceCredentialHash: credentialHash, consentVersion: 1,
  });
  assert.equal(created.created, true);
  assert.equal(created.record.status, "queued", "initial state forced in SQL");
  assert.equal(created.record.claimId, null);
  const claimed = await store.claim("tryon-00000001", "claim-1", 2000, 60000);
  assert.equal(claimed.status, "claimed");
  assert.equal(claimed.attempts, 1);
  assert.equal(await store.claim("tryon-00000001", "claim-2", 2100, 60000), null);

  await store.addPendingDeletes(["k1", "k2"], 1000);
  const claimedDeletes = await store.claimPendingDeletes(1, 2000, "tok-a", 60000);
  assert.equal(claimedDeletes.length, 1);
  const other = await store.claimPendingDeletes(10, 2000, "tok-b", 60000);
  assert.equal(other.length, 1);
  assert.notEqual(other[0].key, claimedDeletes[0].key);
  await store.removePendingDeletes([claimedDeletes[0].key], "tok-b");
  assert.equal((await store.listPendingDeletes()).length, 2,
    "stale token cannot complete");
  await store.removePendingDeletes([claimedDeletes[0].key], "tok-a");
  assert.equal((await store.listPendingDeletes()).length, 1);
});
