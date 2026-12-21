// GET /v1/health read-only connectivity check (#402).
// Run: node --test   (from workers/tryon-queue/)
import { test } from "node:test";
import assert from "node:assert/strict";
import { createHandler } from "../src/index.js";
import { MemoryStore } from "../src/store.js";

const APP = "app-token-for-tests";
const OPERATOR = "operator-token-for-tests";
const BASE = "https://queue.example.invalid";

function setup(config = {}, envExtra = {}) {
  const store = new MemoryStore();
  const handler = createHandler({
    store,
    env: { APP_TOKEN: APP, OPERATOR_TOKEN: OPERATOR, ...envExtra },
    now: () => 1_700_000_000_000,
    log: () => {},
    config,
  });
  return { store, handler };
}

function healthReq(token, headers = {}) {
  const init = { method: "GET", headers: { ...headers } };
  if (token) init.headers.authorization = `Bearer ${token}`;
  return new Request(BASE + "/v1/health", init);
}

test("health: app token gets coarse available, no side effects", async () => {
  const { store, handler } = setup();
  const before = JSON.stringify({
    records: [...store.records.keys()],
    devices: [...store.devices.keys()],
    usage: [...store.usage.entries()],
  });
  const res = await handler(healthReq(APP));
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { status: "available" });
  const after = JSON.stringify({
    records: [...store.records.keys()],
    devices: [...store.devices.keys()],
    usage: [...store.usage.entries()],
  });
  assert.equal(after, before);
});

test("health: missing or wrong token 401, operator token 403", async () => {
  const { handler } = setup();
  assert.equal((await handler(healthReq(null))).status, 401);
  assert.equal((await handler(healthReq("wrong-token"))).status, 401);
  assert.equal((await handler(healthReq(OPERATOR))).status, 403);
});

test("health: kill switch returns coarse unavailable without internals", async () => {
  const { handler } = setup({}, { QUEUE_KILL_SWITCH: "1" });
  const res = await handler(healthReq(APP));
  assert.equal(res.status, 503);
  const body = await res.json();
  assert.deepEqual(body, { status: "unavailable" });
  assert.equal(JSON.stringify(body).includes("kill"), false);
});

test("health: daily quota exhausted returns unavailable, read-only", async () => {
  const { store, handler } = setup({ maxJobsPerDay: 2 });
  const day = new Date(1_700_000_000_000).toISOString().slice(0, 10);
  store.usage.set(day, { jobs: 2, bytes: 0 });
  const res = await handler(healthReq(APP));
  assert.equal(res.status, 503);
  assert.deepEqual(await res.json(), { status: "unavailable" });
  // Probe must not reserve or mutate usage.
  assert.deepEqual(store.usage.get(day), { jobs: 2, bytes: 0 });
});

test("health: rate limit trips per ip and token hash bucket", async () => {
  const { handler } = setup({ rateLimitPerMinute: 3 });
  const headers = { "cf-connecting-ip": "203.0.113.7" };
  for (let i = 0; i < 3; i++)
    assert.equal((await handler(healthReq(APP, headers))).status, 200);
  const limited = await handler(healthReq(APP, headers));
  assert.equal(limited.status, 429);
  assert.ok(limited.headers.get("retry-after"));
});
