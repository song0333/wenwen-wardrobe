// Queue behaviour tests, grouped by the eight #263 test cases.
// Run: node --test   (from workers/tryon-queue/)
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { createHandler, sweep, DEFAULTS, readBodyBounded } from "../src/index.js";
import { MemoryStore } from "../src/store.js";

const APP = "app-token-for-tests";
const OPERATOR = "operator-token-for-tests";
const BASE = "https://queue.example.invalid";
const DEVICE = "device-0123456789abcdef";
const DEVICE_CREDENTIAL = "device-credential-0123456789abcdef";

function pngBytes(extra = 32) {
  const head = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];
  return new Uint8Array([...head, ...new Array(extra).fill(7)]);
}
function jpegBytes() {
  return new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);
}
function webpBytes() {
  return new Uint8Array([
    ...new TextEncoder().encode("RIFF"), 0, 0, 0, 0,
    ...new TextEncoder().encode("WEBP"), 1, 2,
  ]);
}
const sha = (bytes) => createHash("sha256").update(bytes).digest("hex");

function setup(config = {}) {
  const store = new MemoryStore();
  store.devices.set(sha(new TextEncoder().encode(DEVICE)), {
    credentialHash: sha(new TextEncoder().encode(DEVICE_CREDENTIAL)),
    createdAt: 0,
  });
  let nowMs = 1_700_000_000_000;
  const logs = [];
  const handler = createHandler({
    store,
    env: { APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR },
    now: () => nowMs,
    log: (event, record, at) => logs.push({ event, id: record.id, status: record.status, at }),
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

function uploadForm(id, { person = pngBytes(), item = jpegBytes(), metaExtra = {}, photoMeta } = {}) {
  const form = new FormData();
  const photos = photoMeta ?? [
    { field: "photo0", role: "person", sha256: sha(person) },
    { field: "photo1", role: "item", sha256: sha(item) },
  ];
  form.set("meta", JSON.stringify({
    id, outfitId: "outfit-1", photos, schemaVersion: 2,
    deviceId: DEVICE, consentVersion: 1, ...metaExtra,
  }));
  form.set("photo0", new Blob([person], { type: "image/png" }), "photo0.png");
  if (photos.length > 1)
    form.set("photo1", new Blob([item], { type: "image/jpeg" }), "photo1.jpg");
  return form;
}

async function createOk(handler, id = "tryon-00000001", opts) {
  const res = await handler(req("/v1/requests", {
    method: "POST", token: APP, body: uploadForm(id, opts),
  }));
  assert.equal(res.status, 201, await res.clone().text());
  return res.json();
}
async function claimOk(handler, id = "tryon-00000001") {
  const res = await handler(req(`/v1/operator/requests/${id}/claim`, {
    method: "POST", token: OPERATOR,
  }));
  assert.equal(res.status, 200, await res.clone().text());
  return res.json();
}
function resultForm(bytes = webpBytes(), claimId) {
  const form = new FormData();
  form.set("result", new Blob([bytes], { type: "image/webp" }), "result.webp");
  form.set("sha256", sha(bytes));
  if (claimId) form.set("claimId", claimId);
  return form;
}
async function uploadResultOk(handler, claimId, id = "tryon-00000001", bytes) {
  const res = await handler(req(`/v1/operator/requests/${id}/result`, {
    method: "POST", token: OPERATOR, body: resultForm(bytes, claimId),
  }));
  assert.equal(res.status, 200, await res.clone().text());
  return res;
}
async function statusOf(handler, id = "tryon-00000001") {
  const res = await handler(req(`/v1/requests/${id}`, { token: APP }));
  assert.equal(res.status, 200);
  return (await res.json()).status;
}

// ---------------------------------------------------------- case 1: happy

test("case1 normal chain: upload, claim, inputs, result, download, ack, objects deleted", async () => {
  const { store, handler, logs } = setup();
  const created = await createOk(handler);
  assert.equal(created.status, "queued");
  assert.equal(await statusOf(handler), "queued");
  assert.equal(store.objects.size, 2);

  const queue = await (await handler(req("/v1/operator/queue", { token: OPERATOR }))).json();
  assert.equal(queue.requests.length, 1);
  assert.equal(queue.requests[0].inputs.length, 2);
  assert.equal(queue.requests[0].inputs[0].role, "person");

  const claimed = await claimOk(handler);
  assert.equal(claimed.status, "claimed");
  assert.ok(claimed.leaseExpiresAt);
  assert.ok(claimed.claimId, "claim returns the claim generation id");
  // claimId is not exposed to the App or in queue listings.
  const appView = await (await handler(req("/v1/requests/tryon-00000001", { token: APP }))).json();
  assert.equal(appView.claimId, undefined);

  const input = await handler(req("/v1/operator/requests/tryon-00000001/inputs/0", {
    token: OPERATOR, headers: { "x-claim-id": claimed.claimId },
  }));
  assert.equal(input.status, 200);
  assert.equal(input.headers.get("x-content-sha256"), sha(pngBytes()));
  assert.equal((await input.arrayBuffer()).byteLength, pngBytes().length);

  const result = webpBytes();
  const up = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(result, claimed.claimId),
  }));
  assert.equal(up.status, 200);
  assert.equal((await up.json()).status, "result_ready");
  // Inputs deleted as soon as the result is stored; only the result remains.
  assert.equal(store.objects.size, 1);
  const gone = await handler(req("/v1/operator/requests/tryon-00000001/inputs/0", {
    token: OPERATOR, headers: { "x-claim-id": claimed.claimId },
  }));
  assert.equal(gone.status, 409);

  const download = await handler(req("/v1/requests/tryon-00000001/result", { token: APP }));
  assert.equal(download.status, 200);
  assert.equal(download.headers.get("x-content-sha256"), sha(result));

  const ack = await handler(req("/v1/requests/tryon-00000001/ack", { method: "POST", token: APP }));
  assert.equal(ack.status, 200);
  assert.equal((await ack.json()).status, "done");
  assert.equal(store.objects.size, 0, "all objects deleted after ack");
  assert.equal(await statusOf(handler), "done");

  // Logs carry id/status/time only, never tokens.
  assert.ok(logs.length > 0);
  assert.ok(!JSON.stringify(logs).includes(APP));
  assert.ok(!JSON.stringify(logs).includes(OPERATOR));
});

// ----------------------------------------------------------- case 2: auth

test("case2 auth: missing/wrong token 401, cross-role 403", async () => {
  const { handler } = setup();
  await createOk(handler);
  const cases = [
    [req("/v1/requests/tryon-00000001"), 401],
    [req("/v1/requests/tryon-00000001", { token: "wrong" }), 401],
    [req("/v1/operator/queue"), 401],
    [req("/v1/operator/queue", { token: "wrong" }), 401],
    [req("/v1/operator/queue", { token: APP }), 403],
    [req("/v1/operator/requests/tryon-00000001/claim", { method: "POST", token: APP }), 403],
    [req("/v1/requests/tryon-00000001", { token: OPERATOR }), 403],
    [req("/v1/requests", { method: "POST", token: OPERATOR, body: uploadForm("tryon-00000002") }), 403],
    [req("/v1/requests/tryon-00000001/result", { token: OPERATOR }), 403],
  ];
  for (const [request, expected] of cases) {
    const res = await handler(request);
    assert.equal(res.status, expected, `${request.method} ${request.url}`);
    const body = await res.json();
    assert.ok(body.error.code);
  }
  // Nonexistent id and malformed id share the same 404 shape.
  for (const id of ["tryon-ffffffff", "nonsense", "tryon-XYZ"]) {
    const res = await handler(req(`/v1/requests/${id}`, { token: APP }));
    assert.equal(res.status, 404);
    assert.equal((await res.json()).error.code, "not_found");
  }
});

// -------------------------------------------------- case 3: state conflicts

test("case3 state conflicts: double claim, result after done, download after cancel", async () => {
  const { handler } = setup();
  await createOk(handler);
  const claimed3 = await claimOk(handler);
  const again = await handler(req("/v1/operator/requests/tryon-00000001/claim", {
    method: "POST", token: OPERATOR,
  }));
  assert.equal(again.status, 409);
  assert.equal(await statusOf(handler), "claimed");

  // Result before claim is a conflict too (second request).
  await createOk(handler, "tryon-00000002");
  const early = await handler(req("/v1/operator/requests/tryon-00000002/result", {
    method: "POST", token: OPERATOR, body: resultForm(),
  }));
  assert.equal(early.status, 409);

  await uploadResultOk(handler, claimed3.claimId);
  await handler(req("/v1/requests/tryon-00000001/ack", { method: "POST", token: APP }));
  const lateResult = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(webpBytes(), claimed3.claimId),
  }));
  assert.equal(lateResult.status, 409);
  assert.equal(await statusOf(handler), "done");

  await handler(req("/v1/requests/tryon-00000002/cancel", { method: "POST", token: APP }));
  const download = await handler(req("/v1/requests/tryon-00000002/result", { token: APP }));
  assert.equal(download.status, 409);
  assert.equal(await statusOf(handler, "tryon-00000002"), "cancelled");
  // Terminal states never go back: claim/cancel/fail on cancelled all fail.
  for (const [path, token, body] of [
    ["/v1/operator/requests/tryon-00000002/claim", OPERATOR, undefined],
    ["/v1/operator/requests/tryon-00000002/fail", OPERATOR,
      JSON.stringify({ reason: "x" })],
  ]) {
    const res = await handler(req(path, {
      method: "POST", token, body,
      headers: body ? { "content-type": "application/json" } : {},
    }));
    assert.equal(res.status, 409, path);
  }
});

test("case3b concurrent claims: exactly one wins", async () => {
  const { handler } = setup();
  await createOk(handler);
  const [a, b] = await Promise.all([
    handler(req("/v1/operator/requests/tryon-00000001/claim", { method: "POST", token: OPERATOR })),
    handler(req("/v1/operator/requests/tryon-00000001/claim", { method: "POST", token: OPERATOR })),
  ]);
  assert.deepEqual([a.status, b.status].sort(), [200, 409]);
});

// ------------------------------------------------------- case 4: idempotent

test("case4 idempotency: same upload, same result, double ack; different content 409", async () => {
  const { store, handler } = setup();
  await createOk(handler);
  const retry = await handler(req("/v1/requests", {
    method: "POST", token: APP, body: uploadForm("tryon-00000001"),
  }));
  assert.equal(retry.status, 200);
  assert.equal((await retry.json()).status, "queued");
  assert.equal(store.objects.size, 2, "no duplicate objects");

  const conflict = await handler(req("/v1/requests", {
    method: "POST", token: APP,
    body: uploadForm("tryon-00000001", { person: pngBytes(64) }),
  }));
  assert.equal(conflict.status, 409);
  assert.equal((await conflict.json()).error.code, "id_conflict");
  assert.equal(store.objects.size, 2, "conflicting upload left no orphans");

  const claimed4 = await claimOk(handler);
  const first = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(webpBytes(), claimed4.claimId),
  }));
  assert.equal(first.status, 200);
  const second = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(webpBytes(), claimed4.claimId),
  }));
  assert.equal(second.status, 200, "same claimer idempotent retry");
  assert.equal(store.objects.size, 1);
  const different = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR,
    body: resultForm(new Uint8Array([...webpBytes(), 9, 9, 9]), claimed4.claimId),
  }));
  assert.equal(different.status, 409);

  for (let i = 0; i < 2; i++) {
    const ack = await handler(req("/v1/requests/tryon-00000001/ack", {
      method: "POST", token: APP,
    }));
    assert.equal(ack.status, 200);
    assert.equal((await ack.json()).status, "done");
  }
  assert.equal(store.objects.size, 0);
});

// --------------------------------------------------------- case 5: deletion

test("case5 deletion paths: cancel, fail, queued expiry, result expiry, sweep", async () => {
  const { store, handler, advance, now } = setup();

  // Cancel deletes inputs.
  await createOk(handler, "tryon-0000000a");
  const cancel = await handler(req("/v1/requests/tryon-0000000a/cancel", {
    method: "POST", token: APP,
  }));
  assert.equal((await cancel.json()).status, "cancelled");
  assert.equal(store.objects.size, 0);
  const cancelAgain = await handler(req("/v1/requests/tryon-0000000a/cancel", {
    method: "POST", token: APP,
  }));
  assert.equal(cancelAgain.status, 200, "cancel is idempotent");

  // Fail deletes inputs and records the reason.
  await createOk(handler, "tryon-0000000b");
  const claimedB = await claimOk(handler, "tryon-0000000b");
  const fail = await handler(req("/v1/operator/requests/tryon-0000000b/fail", {
    method: "POST", token: OPERATOR,
    body: JSON.stringify({ reason: "照片太模糊", claimId: claimedB.claimId }),
    headers: { "content-type": "application/json" },
  }));
  assert.equal(fail.status, 200);
  assert.equal(store.objects.size, 0);
  const failedView = await (await handler(req("/v1/requests/tryon-0000000b", { token: APP }))).json();
  assert.equal(failedView.status, "failed");
  assert.equal(failedView.failReason, "照片太模糊");

  // Queued expiry via scheduled sweep.
  await createOk(handler, "tryon-0000000c");
  assert.equal(store.objects.size, 2);
  advance(DEFAULTS.queuedTtlMs + 1000);
  const summary = await sweep(store, now(), DEFAULTS, () => {});
  assert.equal(summary.expired, 1);
  assert.equal(store.objects.size, 0);
  assert.equal(await statusOf(handler, "tryon-0000000c"), "expired");

  // Result expiry: result_ready older than 3d is swept and deleted.
  await createOk(handler, "tryon-0000000d");
  const claimedD = await claimOk(handler, "tryon-0000000d");
  await uploadResultOk(handler, claimedD.claimId, "tryon-0000000d");
  assert.equal(store.objects.size, 1);
  advance(DEFAULTS.resultTtlMs + 1000);
  const summary2 = await sweep(store, now(), DEFAULTS, () => {});
  assert.equal(summary2.expired, 1);
  assert.equal(store.objects.size, 0);
  assert.equal(await statusOf(handler, "tryon-0000000d"), "expired");
  const download = await handler(req("/v1/requests/tryon-0000000d/result", { token: APP }));
  assert.equal(download.status, 409);
});

test("case5b lazy expiry on read also deletes (missed cron safety net)", async () => {
  const { store, handler, advance } = setup();
  await createOk(handler);
  advance(DEFAULTS.queuedTtlMs + 1);
  assert.equal(await statusOf(handler), "expired");
  assert.equal(store.objects.size, 0);
});

// ---------------------------------------------- case 6: limits & validation

test("case6 validation: oversize, non-image, too many, bad meta, checksum, rate limit", async () => {
  const { store, handler } = setup({ maxPhotoBytes: 1024, maxTotalBytes: 1500 });

  // Oversize single photo (valid PNG header, too many bytes).
  let res = await handler(req("/v1/requests", {
    method: "POST", token: APP,
    body: uploadForm("tryon-00000011", { person: pngBytes(4096) }),
  }));
  assert.equal(res.status, 413);

  // Total over limit while each photo is under the single limit.
  res = await handler(req("/v1/requests", {
    method: "POST", token: APP,
    body: uploadForm("tryon-00000012", {
      person: pngBytes(900), item: new Uint8Array([0xff, 0xd8, 0xff, ...new Array(900).fill(1)]),
    }),
  }));
  assert.equal(res.status, 413);

  // Non-image bytes with an image content type: magic bytes decide.
  const form = new FormData();
  const text = new TextEncoder().encode("not an image at all");
  form.set("meta", JSON.stringify({
    id: "tryon-00000013", deviceId: DEVICE, consentVersion: 1, schemaVersion: 2,
    photos: [
      { field: "photo0", role: "person" },
      { field: "photo1", role: "item" },
    ],
  }));
  form.set("photo0", new Blob([text], { type: "image/png" }), "x.png");
  form.set("photo1", new Blob([jpegBytes()], { type: "image/jpeg" }), "y.jpg");
  res = await handler(req("/v1/requests", { method: "POST", token: APP, body: form }));
  assert.equal(res.status, 415);

  // Too many photos.
  const many = new FormData();
  const photos = Array.from({ length: 7 }, (_, i) => ({
    field: `photo${i}`, role: i === 0 ? "person" : "item",
  }));
  many.set("meta", JSON.stringify({ id: "tryon-00000014", deviceId: DEVICE, consentVersion: 1, schemaVersion: 2, photos }));
  photos.forEach((p, i) =>
    many.set(p.field, new Blob([pngBytes()], { type: "image/png" }), `${i}.png`));
  res = await handler(req("/v1/requests", { method: "POST", token: APP, body: many }));
  assert.equal(res.status, 413);

  // Sensitive / unknown meta fields are rejected, not stored.
  res = await handler(req("/v1/requests", {
    method: "POST", token: APP,
    body: uploadForm("tryon-00000015", { metaExtra: { name: "someone", location: "somewhere" } }),
  }));
  assert.equal(res.status, 400);
  assert.equal((await res.json()).error.code, "invalid_meta");

  // Declared sha256 must match when provided.
  res = await handler(req("/v1/requests", {
    method: "POST", token: APP,
    body: uploadForm("tryon-00000016", {
      photoMeta: [
        { field: "photo0", role: "person", sha256: "0".repeat(64) },
        { field: "photo1", role: "item" },
      ],
    }),
  }));
  assert.equal(res.status, 400);
  assert.equal((await res.json()).error.code, "checksum_mismatch");

  // Missing item role.
  res = await handler(req("/v1/requests", {
    method: "POST", token: APP,
    body: uploadForm("tryon-00000017", {
      photoMeta: [{ field: "photo0", role: "person" }],
    }),
  }));
  assert.equal(res.status, 400);

  assert.equal(store.objects.size, 0, "rejected uploads stored nothing");
  assert.equal(store.records.size, 0);
});

test("case6b rate limit: polling over the minute window gets 429", async () => {
  const { handler, advance } = setup({ rateLimitPerMinute: 3 });
  await createOk(handler);
  for (let i = 0; i < 2; i++)
    assert.equal((await handler(req("/v1/requests/tryon-00000001", { token: APP }))).status, 200);
  const limited = await handler(req("/v1/requests/tryon-00000001", { token: APP }));
  assert.equal(limited.status, 429);
  assert.equal((await limited.json()).error.code, "rate_limited");
  advance(61000);
  assert.equal((await handler(req("/v1/requests/tryon-00000001", { token: APP }))).status, 200);
});

test("case6c oversize result rejected, request stays claimed", async () => {
  const { store, handler } = setup({ maxResultBytes: 64 });
  await createOk(handler);
  const claimed6c = await claimOk(handler);
  const res = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(pngBytes(256), claimed6c.claimId),
  }));
  assert.equal(res.status, 413);
  assert.equal(await statusOf(handler), "claimed");
  assert.equal(store.objects.size, 2, "inputs untouched");
});

// -------------------------------------------------- case 7: lease recovery

test("case7 claim lease timeout returns to queued, photos kept, re-claim works", async () => {
  const { store, handler, advance } = setup();
  await createOk(handler);
  await claimOk(handler);
  advance(DEFAULTS.leaseMs + 1000);
  assert.equal(await statusOf(handler), "queued");
  assert.equal(store.objects.size, 2, "inputs not deleted on lease expiry");
  const queue = await (await handler(req("/v1/operator/queue", { token: OPERATOR }))).json();
  assert.equal(queue.requests.length, 1);
  const reclaimed = await claimOk(handler);
  assert.equal(reclaimed.status, "claimed");
  assert.ok(reclaimed.claimId);
});

test("case7b sweep also recovers expired leases", async () => {
  const { store, handler, advance, now } = setup();
  await createOk(handler);
  await claimOk(handler);
  advance(DEFAULTS.leaseMs + 1000);
  const summary = await sweep(store, now(), DEFAULTS, () => {});
  assert.equal(summary.requeued, 1);
  assert.equal(await statusOf(handler), "queued");
});

// Case 8 (free-tier quota figures) is a documentation check owned by #262;
// this code makes no quota claim. README records it as unverified.

// ------------------------------------- P1-1: claim generation isolation

test("P1-1 stale claimer: after lease expiry and re-claim, old claimId gets 409 everywhere, new claimId works", async () => {
  const { store, handler, advance } = setup();
  await createOk(handler);
  const first = await claimOk(handler);
  assert.ok(first.claimId);

  // Missing / wrong claimId is rejected even while the lease is valid.
  for (const headers of [{}, { "x-claim-id": "not-the-claim" }]) {
    const res = await handler(req("/v1/operator/requests/tryon-00000001/inputs/0", {
      token: OPERATOR, headers,
    }));
    assert.equal(res.status, 409);
  }
  const noClaimResult = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(),
  }));
  assert.equal(noClaimResult.status, 409);
  assert.equal(await statusOf(handler), "claimed");

  // Lease expires, a new claim mints a new generation.
  advance(DEFAULTS.leaseMs + 1000);
  const second = await claimOk(handler);
  assert.ok(second.claimId);
  assert.notEqual(second.claimId, first.claimId);

  // Old claimer: download, result upload and fail all 409, no advance.
  const oldDownload = await handler(req("/v1/operator/requests/tryon-00000001/inputs/0", {
    token: OPERATOR, headers: { "x-claim-id": first.claimId },
  }));
  assert.equal(oldDownload.status, 409);
  const oldResult = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(webpBytes(), first.claimId),
  }));
  assert.equal(oldResult.status, 409);
  assert.equal(await statusOf(handler), "claimed", "stale result did not advance state");
  assert.equal(store.objects.size, 2, "stale result object was cleaned up, inputs kept");
  const oldFail = await handler(req("/v1/operator/requests/tryon-00000001/fail", {
    method: "POST", token: OPERATOR,
    body: JSON.stringify({ reason: "旧领取者", claimId: first.claimId }),
    headers: { "content-type": "application/json" },
  }));
  assert.equal(oldFail.status, 409);
  assert.equal(await statusOf(handler), "claimed", "stale fail did not advance state");

  // New claimer: download and result succeed.
  const newDownload = await handler(req("/v1/operator/requests/tryon-00000001/inputs/0", {
    token: OPERATOR, headers: { "x-claim-id": second.claimId },
  }));
  assert.equal(newDownload.status, 200);
  await uploadResultOk(handler, second.claimId);
  assert.equal(await statusOf(handler), "result_ready");

  // Even an identical-image retry from the stale generation is 409;
  // the producing claimer's retry stays idempotent.
  const staleRetry = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(webpBytes(), first.claimId),
  }));
  assert.equal(staleRetry.status, 409);
  const ownRetry = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(webpBytes(), second.claimId),
  }));
  assert.equal(ownRetry.status, 200);
});

// ------------------------------------- P1-2: delete-failure tracking

test("P1-2 id-conflict cleanup delete failure is tracked and swept, not dropped", async () => {
  const { store, handler, now } = setup();
  await createOk(handler);
  // Orphan cleanup deletion fails once.
  const realDelete = store.deleteObject.bind(store);
  let failDeletes = true;
  store.deleteObject = async (key) => {
    if (failDeletes) throw new Error("R2 delete unavailable");
    return realDelete(key);
  };
  const conflict = await handler(req("/v1/requests", {
    method: "POST", token: APP,
    body: uploadForm("tryon-00000001", { person: pngBytes(64) }),
  }));
  assert.equal(conflict.status, 409);
  // Per-upload generation paths: both conflict photos are orphans
  // (the identical item photo no longer overwrites the original key).
  assert.equal(store.objects.size, 4, "orphans still present because delete failed");
  const pending = await store.listPendingDeletes();
  assert.equal(pending.length, 2, "failed orphan deletes are tracked");
  assert.ok(pending.every((entry) => /inputs\/[01]-/.test(entry.key)));

  failDeletes = false;
  const summary = await sweep(store, now(), DEFAULTS, () => {});
  assert.equal(summary.pendingDeleted, 2);
  assert.equal(store.objects.size, 2, "sweep removed the orphan, originals kept");
  assert.equal((await store.listPendingDeletes()).length, 0);
});

test("P1-2 create half-written failure: written objects cleaned up, delete failure tracked and swept", async () => {
  const { store, handler, now } = setup();
  const realPut = store.putObject.bind(store);
  let puts = 0;
  store.putObject = async (key, bytes, contentType) => {
    puts++;
    if (puts === 2) throw new Error("R2 put unavailable");
    return realPut(key, bytes, contentType);
  };
  const realDelete = store.deleteObject.bind(store);
  let failDeletes = true;
  store.deleteObject = async (key) => {
    if (failDeletes) throw new Error("R2 delete unavailable");
    return realDelete(key);
  };
  const res = await handler(req("/v1/requests", {
    method: "POST", token: APP, body: uploadForm("tryon-00000021"),
  }));
  assert.equal(res.status, 500);
  assert.equal(store.records.size, 0, "no record for the failed create");
  assert.equal(store.objects.size, 1, "first object landed before the failure");
  assert.equal((await store.listPendingDeletes()).length, 1,
    "cleanup delete failure is tracked, not dropped");

  failDeletes = false;
  const summary = await sweep(store, now(), DEFAULTS, () => {});
  assert.equal(summary.pendingDeleted, 1);
  assert.equal(store.objects.size, 0, "sweep removed the half-written object");
});

test("P1-2 ack delete failure is tracked in pending_deletes and swept", async () => {
  const { store, handler, now } = setup();
  await createOk(handler);
  const claimed = await claimOk(handler);
  await uploadResultOk(handler, claimed.claimId);
  assert.equal(store.objects.size, 1);
  const realDelete = store.deleteObject.bind(store);
  let failDeletes = true;
  store.deleteObject = async (key) => {
    if (failDeletes) throw new Error("R2 delete unavailable");
    return realDelete(key);
  };
  const ack = await handler(req("/v1/requests/tryon-00000001/ack", {
    method: "POST", token: APP,
  }));
  assert.equal(ack.status, 200);
  assert.equal((await ack.json()).status, "done");
  assert.equal(store.objects.size, 1, "result object survived the failed delete");
  assert.equal((await store.listPendingDeletes()).length, 1);

  failDeletes = false;
  const summary = await sweep(store, now(), DEFAULTS, () => {});
  assert.equal(summary.pendingDeleted, 1);
  assert.equal(store.objects.size, 0);
  assert.equal((await store.listPendingDeletes()).length, 0);
});

// ------------------------------------- P1-3: bounded body before formData

function streamingRequest(path, token, totalBytes, contentType) {
  // No Content-Length: a streamed body the server must measure itself.
  const stream = new ReadableStream({
    start(controller) {
      const chunk = new Uint8Array(1024).fill(65);
      for (let sent = 0; sent < totalBytes; sent += chunk.length)
        controller.enqueue(chunk);
      controller.close();
    },
  });
  const request = new Request(BASE + path, {
    method: "POST",
    headers: { authorization: `Bearer ${token}`, "content-type": contentType },
    body: stream,
    duplex: "half",
  });
  assert.equal(request.headers.get("content-length"), null);
  return request;
}

test("P1-3 create body over cap without Content-Length: 413, nothing stored", async () => {
  const { store, handler } = setup({ maxCreateBodyBytes: 4096 });
  const res = await handler(streamingRequest(
    "/v1/requests", APP, 64 * 1024, "multipart/form-data; boundary=x",
  ));
  assert.equal(res.status, 413);
  assert.equal((await res.json()).error.code, "payload_too_large");
  assert.equal(store.objects.size, 0);
  assert.equal(store.records.size, 0);
});

test("P1-3 result body over cap without Content-Length: 413, stays claimed, inputs kept", async () => {
  const { store, handler } = setup({ maxResultBodyBytes: 4096 });
  await createOk(handler);
  const claimed = await claimOk(handler);
  const res = await handler(streamingRequest(
    "/v1/operator/requests/tryon-00000001/result", OPERATOR, 64 * 1024,
    "multipart/form-data; boundary=x",
  ));
  assert.equal(res.status, 413);
  assert.equal(await statusOf(handler), "claimed");
  assert.equal(store.objects.size, 2, "inputs untouched, no result stored");
  // The claim is still usable after the rejected upload.
  await uploadResultOk(handler, claimed.claimId);
  assert.equal(await statusOf(handler), "result_ready");
});

test("P1-3 default body caps are ~16MB create / ~9MB result", () => {
  assert.equal(DEFAULTS.maxCreateBodyBytes, 16 * 1024 * 1024);
  assert.equal(DEFAULTS.maxResultBodyBytes, 9 * 1024 * 1024);
});

test("P1-2 record-write failure after objects landed: cleanup tracked and swept", async () => {
  const { store, handler, now } = setup();
  const realCreate = store.create.bind(store);
  let failCreate = true;
  store.create = async (record) => {
    if (failCreate) throw new Error("D1 unavailable");
    return realCreate(record);
  };
  const realDelete = store.deleteObject.bind(store);
  let failDeletes = true;
  store.deleteObject = async (key) => {
    if (failDeletes) throw new Error("R2 delete unavailable");
    return realDelete(key);
  };
  const res = await handler(req("/v1/requests", {
    method: "POST", token: APP, body: uploadForm("tryon-00000022"),
  }));
  assert.equal(res.status, 500);
  assert.equal(store.objects.size, 2);
  assert.equal((await store.listPendingDeletes()).length, 2,
    "both landed objects tracked for deletion");
  failCreate = false;
  failDeletes = false;
  const summary = await sweep(store, now(), DEFAULTS, () => {});
  assert.equal(summary.pendingDeleted, 2);
  assert.equal(store.objects.size, 0);
});

test("P1-2 idempotent-retry write failure does not delete the live request's photos", async () => {
  const { store, handler } = setup();
  await createOk(handler);
  const realPut = store.putObject.bind(store);
  let puts = 0;
  store.putObject = async (key, bytes, contentType) => {
    puts++;
    if (puts === 2) throw new Error("R2 put unavailable");
    return realPut(key, bytes, contentType);
  };
  const res = await handler(req("/v1/requests", {
    method: "POST", token: APP, body: uploadForm("tryon-00000001"),
  }));
  assert.equal(res.status, 500);
  assert.equal(store.objects.size, 2, "stored inputs untouched by retry cleanup");
  assert.equal((await store.listPendingDeletes()).length, 0);
  assert.equal(await statusOf(handler), "queued");
});

// ---------------- P1 lease clock: processing crosses the lease deadline
// The lease must be judged when the operation actually happens, not at
// request start: a transfer that crosses the deadline must not let the
// old claimer download inputs, upload a result, or mark failed. Each
// scenario advances the injected clock mid-processing, after the
// request-start time was captured and the lease was still valid.

test("P1 lease clock: input download crossing lease expiry is rejected, no bytes served", async () => {
  const { store, handler, advance } = setup();
  await createOk(handler);
  const claimed = await claimOk(handler);
  // The object read itself crosses the lease deadline.
  const realGetObject = store.getObject.bind(store);
  store.getObject = async (key) => {
    const obj = await realGetObject(key);
    advance(DEFAULTS.leaseMs + 1000);
    return obj;
  };
  const res = await handler(req("/v1/operator/requests/tryon-00000001/inputs/0", {
    token: OPERATOR, headers: { "x-claim-id": claimed.claimId },
  }));
  assert.equal(res.status, 409, "lease expired during the read: stale claim rejected");
  assert.equal(store.objects.size, 2, "inputs kept for the next claimer");
  assert.equal(await statusOf(handler), "queued", "expired lease requeues on read");
});

test("P1 lease clock: result upload crossing lease expiry is rejected, object cleaned, re-claim works", async () => {
  const { store, handler, advance } = setup();
  await createOk(handler);
  const claimed = await claimOk(handler);
  // The result object write crosses the lease deadline; the atomic
  // transition guard must judge the lease at transition time.
  const realPut = store.putObject.bind(store);
  let crossed = false;
  store.putObject = async (key, bytes, contentType) => {
    if (!crossed) { crossed = true; advance(DEFAULTS.leaseMs + 1000); }
    return realPut(key, bytes, contentType);
  };
  const res = await handler(req("/v1/operator/requests/tryon-00000001/result", {
    method: "POST", token: OPERATOR, body: resultForm(webpBytes(), claimed.claimId),
  }));
  assert.equal(res.status, 409, "lease expired during the write: stale claim rejected");
  assert.equal(store.objects.size, 2, "stale result object removed, inputs kept");
  assert.equal(await statusOf(handler), "queued", "request did not advance, lease requeues");
  // A fresh claim (new generation) can still complete the request.
  const reclaimed = await claimOk(handler);
  assert.notEqual(reclaimed.claimId, claimed.claimId);
  await uploadResultOk(handler, reclaimed.claimId);
  assert.equal(await statusOf(handler), "result_ready");
});

test("P1 lease clock: fail crossing lease expiry is rejected, request not failed", async () => {
  const { store, handler, advance } = setup();
  await createOk(handler);
  const claimed = await claimOk(handler);
  // The clock crosses the lease deadline while the fail request is being
  // processed (after its start time and record read, before transition).
  const realGet = store.get.bind(store);
  let crossed = false;
  store.get = async (id) => {
    const record = await realGet(id);
    if (!crossed) { crossed = true; advance(DEFAULTS.leaseMs + 1000); }
    return record;
  };
  const res = await handler(req("/v1/operator/requests/tryon-00000001/fail", {
    method: "POST", token: OPERATOR,
    body: JSON.stringify({ reason: "处理中租约过期", claimId: claimed.claimId }),
    headers: { "content-type": "application/json" },
  }));
  assert.equal(res.status, 409, "lease expired during processing: stale fail rejected");
  assert.equal(store.objects.size, 2, "inputs kept, nothing deleted by the stale fail");
  assert.equal(await statusOf(handler), "queued", "request requeues instead of failing");
});

// ---------------- P2 readBodyBounded: single bounded buffer

test("P2 readBodyBounded reassembles many chunks, exact cap ok, over cap 413 and stream cancelled", async () => {
  const chunked = (sizes, onCancel) => {
    let next = 0;
    return new Request(BASE + "/x", {
      method: "POST",
      // Pull-based, so the stream is still open when the cap trips and
      // the reader's cancel is observable.
      body: new ReadableStream({
        pull(controller) {
          if (next >= sizes.length) { controller.close(); return; }
          controller.enqueue(new Uint8Array(sizes[next]).fill(next % 251));
          next++;
        },
        cancel() { onCancel?.(); },
      }),
      duplex: "half",
    });
  };

  // Growth across several buffer doublings reassembles byte-exactly.
  const sizes = [1, 100, 5000, 70000, 300000];
  const bytes = await readBodyBounded(chunked(sizes), 1024 * 1024);
  assert.equal(bytes.length, sizes.reduce((a, b) => a + b, 0));
  let offset = 0;
  sizes.forEach((size, i) => {
    assert.equal(bytes[offset], i % 251);
    assert.equal(bytes[offset + size - 1], i % 251);
    offset += size;
  });

  // Exactly at the cap is accepted; one byte over is 413.
  const atCap = await readBodyBounded(chunked([4096, 4096]), 8192);
  assert.equal(atCap.length, 8192);
  let cancelled = false;
  await assert.rejects(
    readBodyBounded(chunked([4096, 4097], () => { cancelled = true; }), 8192),
    (e) => e.status === 413 && e.code === "payload_too_large",
  );
  assert.equal(cancelled, true, "over-cap stream is cancelled, not drained");
});

test("result download racing cancel: re-check after object read rejects stale bytes", async () => {
  const { store, handler } = setup();
  await createOk(handler);
  const claimed = await claimOk(handler);
  await uploadResultOk(handler, claimed.claimId);
  // Simulate KV delete propagation: the object read returns bytes even
  // though a cancel lands (and deletes) during the read.
  const realGetObject = store.getObject.bind(store);
  store.getObject = async (key) => {
    const obj = await realGetObject(key);
    const cancel = await handler(req("/v1/requests/tryon-00000001/cancel", {
      method: "POST", token: APP,
    }));
    assert.equal(cancel.status, 200);
    return obj;
  };
  const res = await handler(req("/v1/requests/tryon-00000001/result", { token: APP }));
  assert.equal(res.status, 409);
  assert.equal(await statusOf(handler), "cancelled");
});
