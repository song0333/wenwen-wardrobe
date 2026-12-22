// Claim lease hardening tests (#444 slice A): 10-minute renewable
// lease, atomic claim-next, attempts cap with terminal fail.
// Run: node --test   (from workers/tryon-queue/)
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { createHandler, sweep, applyTimeRules, DEFAULTS } from "../src/index.js";
import { MemoryStore } from "../src/store.js";

const APP = "app-token-for-tests";
const OPERATOR = "operator-token-for-tests";
const BASE = "https://queue.example.invalid";
const DEVICE = "device-0123456789abcdef";
const DEVICE_CREDENTIAL = "device-credential-0123456789abcdef";
const sha = (bytes) => createHash("sha256").update(bytes).digest("hex");

function pngBytes() {
  return new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1, 2, 3]);
}
function jpegBytes() {
  return new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);
}

function setup({ config = {}, env = {} } = {}) {
  const store = new MemoryStore();
  store.devices.set(sha(new TextEncoder().encode(DEVICE)), {
    credentialHash: sha(new TextEncoder().encode(DEVICE_CREDENTIAL)),
    createdAt: 0,
  });
  let nowMs = 1_700_000_000_000;
  const logs = [];
  const handler = createHandler({
    store,
    env: { APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR, ...env },
    now: () => nowMs,
    log: (event, record, at) => logs.push({ event, id: record.id, at }),
    config,
  });
  return {
    store, handler, logs,
    advance: (ms) => { nowMs += ms; },
    now: () => nowMs,
  };
}

function req(path, { method = "GET", token, body, headers = {} } = {}) {
  const init = { method, headers: { ...headers } };
  if (token) init.headers.authorization = `Bearer ${token}`;
  if (token === APP) {
    init.headers["x-device-id"] ??= DEVICE;
    init.headers["x-device-credential"] ??= DEVICE_CREDENTIAL;
  }
  if (body !== undefined) init.body = body;
  return new Request(BASE + path, init);
}

async function createOk(handler, id) {
  const person = pngBytes();
  const item = jpegBytes();
  const form = new FormData();
  form.set("meta", JSON.stringify({
    id, outfitId: "outfit-1", schemaVersion: 2,
    deviceId: DEVICE, consentVersion: 1,
    photos: [
      { field: "photo0", role: "person", sha256: sha(person) },
      { field: "photo1", role: "item", sha256: sha(item) },
    ],
  }));
  form.set("photo0", new Blob([person], { type: "image/png" }), "photo0.png");
  form.set("photo1", new Blob([item], { type: "image/jpeg" }), "photo1.jpg");
  const res = await handler(req("/v1/requests", { method: "POST", token: APP, body: form }));
  assert.equal(res.status, 201, await res.clone().text());
  return res.json();
}

const claimNext = (handler, token = OPERATOR) =>
  handler(req("/v1/operator/claim-next", { method: "POST", token }));
const renew = (handler, id, claimId, token = OPERATOR) =>
  handler(req(`/v1/operator/requests/${id}/renew`, {
    method: "POST", token,
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ claimId }),
  }));

test("defaults: 10-minute lease, attempts cap 3", async () => {
  assert.equal(DEFAULTS.leaseMs, 600_000);
  assert.equal(DEFAULTS.maxAttempts, 3);
  const { handler, now } = setup();
  await createOk(handler, "tryon-00000001");
  const res = await claimNext(handler);
  assert.equal(res.status, 200);
  const body = await res.json();
  assert.equal(body.id, "tryon-00000001");
  assert.equal(body.status, "claimed");
  assert.equal(body.attempts, 1);
  assert.ok(body.claimId);
  assert.equal(Date.parse(body.leaseExpiresAt), now() + 600_000);
});

test("claim-next: empty queue is 204, FIFO order, concurrent callers split", async () => {
  const { handler, advance } = setup();
  assert.equal((await claimNext(handler)).status, 204);
  await createOk(handler, "tryon-00000002");
  advance(1000);
  await createOk(handler, "tryon-00000001");
  advance(1000);
  await createOk(handler, "tryon-00000003");
  const [a, b] = await Promise.all([claimNext(handler), claimNext(handler)]);
  const ids = [(await a.json()).id, (await b.json()).id].sort();
  assert.deepEqual(ids, ["tryon-00000001", "tryon-00000002"],
    "two oldest, never the same record twice");
  const third = await (await claimNext(handler)).json();
  assert.equal(third.id, "tryon-00000003");
  assert.equal((await claimNext(handler)).status, 204);
});

test("claim-next skips queued records past the 7-day TTL (sweep expires them)", async () => {
  const { handler, advance, store } = setup();
  await createOk(handler, "tryon-00000001");
  advance(7 * 24 * 60 * 60 * 1000 + 1000);
  await createOk(handler, "tryon-00000002");
  const body = await (await claimNext(handler)).json();
  assert.equal(body.id, "tryon-00000002");
  assert.equal((await store.get("tryon-00000001")).status, "expired");
});

test("renew extends the lease, attempts unchanged, old deadline no longer bites", async () => {
  const { handler, advance, store, logs } = setup();
  await createOk(handler, "tryon-00000001");
  const claimed = await (await claimNext(handler)).json();
  advance(3 * 60 * 1000); // renew at ~1/3 of the lease
  const res = await renew(handler, claimed.id, claimed.claimId);
  assert.equal(res.status, 200, await res.clone().text());
  const body = await res.json();
  assert.equal(body.attempts, 1);
  assert.equal(Date.parse(body.leaseExpiresAt),
    Date.parse(claimed.leaseExpiresAt) + 3 * 60 * 1000);
  // Past the original deadline the claim is still held.
  advance(8 * 60 * 1000);
  const listed = await (await handler(
    req("/v1/operator/queue", { token: OPERATOR }))).json();
  assert.deepEqual(listed.requests, [], "renewed claim not re-queued");
  assert.equal((await store.get(claimed.id)).status, "claimed");
  assert.ok(logs.some((l) => l.event === "lease_renewed"));
});

test("renew rejects wrong claimId, expired lease, unknown keys, wrong roles", async () => {
  const { handler, advance, store } = setup({
    env: { OPERATOR_READ_TOKEN: "read-token", OPERATOR_CLAIM_TOKEN: "claim-token" },
  });
  await createOk(handler, "tryon-00000001");
  const claimed = await (await claimNext(handler)).json();
  assert.equal((await renew(handler, claimed.id, "wrong-claim")).status, 409);
  assert.equal((await renew(handler, claimed.id, claimed.claimId, APP)).status, 403);
  assert.equal((await renew(handler, claimed.id, claimed.claimId, "read-token")).status, 403,
    "read scope cannot renew");
  assert.equal((await renew(handler, claimed.id, claimed.claimId, "claim-token")).status, 200,
    "claim scope can renew");
  const badKey = await handler(req(`/v1/operator/requests/${claimed.id}/renew`, {
    method: "POST", token: OPERATOR,
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ claimId: claimed.claimId, leaseMs: 999999999 }),
  }));
  assert.equal(badKey.status, 400, "caller cannot name its own lease length");
  advance(DEFAULTS.leaseMs + 1000);
  assert.equal((await renew(handler, claimed.id, claimed.claimId)).status, 409,
    "expired lease is never revived");
  assert.equal((await store.get(claimed.id)).status, "queued",
    "expired claim re-queued by lazy recovery");
});

test("attempts cap: third expired claim fails terminally, inputs deleted", async () => {
  const { handler, advance, store, logs } = setup();
  await createOk(handler, "tryon-00000001");
  for (let attempt = 1; attempt <= 3; attempt++) {
    const claimed = await (await claimNext(handler)).json();
    assert.equal(claimed.attempts, attempt);
    advance(DEFAULTS.leaseMs + 1000);
  }
  // Next touch applies the cap instead of a fourth claim.
  assert.equal((await claimNext(handler)).status, 204);
  const record = await store.get("tryon-00000001");
  assert.equal(record.status, "failed");
  assert.equal(record.failReason, "生成多次未完成，请重试");
  assert.deepEqual(record.inputs, []);
  assert.equal(store.objects.size, 0, "input photos deleted at terminal fail");
  assert.ok(logs.some((l) => l.event === "attempts_exhausted"));
  const appView = await (await handler(
    req("/v1/requests/tryon-00000001", { token: APP }))).json();
  assert.equal(appView.status, "failed");
  assert.equal(appView.failReason, "生成多次未完成，请重试");
  assert.equal(appView.attempts, undefined, "attempts stays operator-only");
});

test("queued record already at the cap fails on sweep, claim by id conflicts", async () => {
  const { handler, store, now } = setup();
  await createOk(handler, "tryon-00000001");
  const record = store.records.get("tryon-00000001");
  record.attempts = 3; // cap lowered / legacy state
  const claimRes = await handler(req(
    "/v1/operator/requests/tryon-00000001/claim",
    { method: "POST", token: OPERATOR }));
  assert.equal(claimRes.status, 409);
  assert.equal((await store.get("tryon-00000001")).status, "failed");
  const summary = await sweep(store, now(), DEFAULTS, () => {});
  assert.equal(summary.attemptsExhausted, 0, "already terminal, not double-counted");
});

test("sweep counts attempts-exhausted fails", async () => {
  const { handler, advance, store, now } = setup({ config: { maxAttempts: 1 } });
  await createOk(handler, "tryon-00000001");
  await claimNext(handler);
  advance(DEFAULTS.leaseMs + 1000);
  const summary = await sweep(store, now(), { ...DEFAULTS, maxAttempts: 1 }, () => {});
  assert.equal(summary.attemptsExhausted, 1);
  assert.equal(summary.requeued, 0);
  assert.equal((await store.get("tryon-00000001")).status, "failed");
});

test("LEASE_MS / MAX_ATTEMPTS env overrides, invalid values ignored", async () => {
  const a = setup({ env: { LEASE_MS: "7200000", MAX_ATTEMPTS: "1" } });
  await createOk(a.handler, "tryon-00000001");
  const claimed = await (await claimNext(a.handler)).json();
  assert.equal(Date.parse(claimed.leaseExpiresAt), a.now() + 7_200_000,
    "rollout can keep the 2h lease until renewal is wired");
  a.advance(7_200_000 + 1000);
  assert.equal((await claimNext(a.handler)).status, 204);
  assert.equal((await a.store.get("tryon-00000001")).status, "failed",
    "MAX_ATTEMPTS=1 fails after the first expired claim");

  const b = setup({ env: { LEASE_MS: "5", MAX_ATTEMPTS: "0" } });
  await createOk(b.handler, "tryon-00000001");
  const claimedB = await (await claimNext(b.handler)).json();
  assert.equal(Date.parse(claimedB.leaseExpiresAt), b.now() + 600_000,
    "out-of-range LEASE_MS ignored, default stands");
});

test("kill switch blocks claim-next but renew of a live claim still works", async () => {
  const { handler, store, now } = setup();
  await createOk(handler, "tryon-00000001");
  const claimed = await (await claimNext(handler)).json();
  // Same store, kill switch now on: pausing new work must not strand
  // the claim already being generated.
  const paused = createHandler({
    store,
    env: { APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR, QUEUE_KILL_SWITCH: "1" },
    now, log: () => {},
  });
  assert.equal((await claimNext(paused)).status, 503);
  const res = await renew(paused, claimed.id, claimed.claimId);
  assert.equal(res.status, 200, "renewal of an existing claim passes the pause");
});

test("store claimNext/renewLease guards (memory mirror of SQL semantics)", async () => {
  const store = new MemoryStore();
  const rec = (id, createdAt) => ({
    id, status: "queued", createdAt, updatedAt: createdAt, claimedAt: null,
    leaseExpiresAt: null, claimId: null, resultReadyAt: null,
    meta: {}, inputs: [], result: null, failReason: null,
    contentHash: "b".repeat(64), pendingDeleteKeys: [],
    deviceIdHash: null, consentChecks: [],
  });
  await store.create(rec("tryon-00000002", 2000));
  await store.create(rec("tryon-00000001", 2000)); // tie: id order
  const first = await store.claimNext("claim-a", 3000, 600_000, 3);
  assert.equal(first.id, "tryon-00000001");
  assert.equal(await store.renewLease(first.id, "claim-b", 4000, 600_000), null);
  const renewed = await store.renewLease(first.id, "claim-a", 4000, 600_000);
  assert.equal(renewed.leaseExpiresAt, 604_000);
  assert.equal(renewed.attempts, 1);
  assert.equal(
    await store.renewLease(first.id, "claim-a", 604_000, 600_000), null,
    "lease expiring exactly now cannot renew");
  // At-cap queued record is skipped by claimNext and claim.
  store.records.get("tryon-00000002").attempts = 3;
  assert.equal(await store.claimNext("claim-c", 5000, 600_000, 3), null);
  assert.equal(await store.claim("tryon-00000002", "claim-c", 5000, 600_000, 3), null);
});

test("stale sweep snapshot cannot clear a newer claim generation", async () => {
  const { handler, advance, store, now } = setup();
  await createOk(handler, "tryon-00000001");
  const first = await (await claimNext(handler)).json();
  const staleSnapshot = await store.get(first.id);
  advance(DEFAULTS.leaseMs + 1000);
  const second = await (await claimNext(handler)).json();
  assert.notEqual(second.claimId, first.claimId);
  // A sweep still holding the first generation's expired snapshot
  // must not re-queue (or fail) the live second claim.
  const after = await applyTimeRules(
    store, staleSnapshot, now(), DEFAULTS, () => {});
  assert.equal(after.status, "claimed");
  assert.equal(after.claimId, second.claimId);
  assert.equal((await store.get(first.id)).claimId, second.claimId);
});

test("stale snapshot after same-claimId renew cannot recover the live claim", async () => {
  const { handler, advance, store, now } = setup();
  await createOk(handler, "tryon-00000001");
  const claimed = await (await claimNext(handler)).json();
  const staleSnapshot = await store.get(claimed.id);
  advance(3 * 60 * 1000);
  await renew(handler, claimed.id, claimed.claimId);
  // Past the snapshot lease, before the renewed lease: a sweep still
  // holding the pre-renew snapshot must not re-queue the live claim.
  advance(8 * 60 * 1000);
  const after = await applyTimeRules(
    store, staleSnapshot, now(), DEFAULTS, () => {});
  assert.equal(after.status, "claimed");
  assert.equal(after.claimId, claimed.claimId);
  assert.ok(after.leaseExpiresAt > now(), "renewed lease intact");
});

test("7-day TTL wins over attempts cap when both apply", async () => {
  const { handler, advance, store } = setup();
  await createOk(handler, "tryon-00000001");
  store.records.get("tryon-00000001").attempts = 3;
  advance(7 * 24 * 60 * 60 * 1000 + 1000);
  assert.equal((await claimNext(handler)).status, 204);
  assert.equal((await store.get("tryon-00000001")).status, "expired");
  assert.equal(store.objects.size, 0, "photos deleted either way");
});
