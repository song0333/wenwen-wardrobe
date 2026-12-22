// Supabase adapter tests against a fake fetch: explicit whitelist
// URLs, service_role header only, RPC names for atomic operations,
// storage paths validated before any network call.
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { SupabaseStore, isAllowedObjectPath } from "../src/supabase.js";
import { storeFromEnv } from "../src/index.js";

const KEY = "service-role-key-for-tests";

function fakeFetch(responder) {
  const calls = [];
  const fetchImpl = async (url, init = {}) => {
    calls.push({ url, init });
    return responder(url, init, calls);
  };
  return { calls, fetchImpl };
}
const jsonRes = (body, status = 200) => new Response(
  body == null ? null : JSON.stringify(body),
  { status, headers: { "content-type": "application/json" } },
);

function makeStore(responder) {
  const { calls, fetchImpl } = fakeFetch(responder);
  const store = new SupabaseStore({
    url: "https://example.supabase.co", serviceRoleKey: KEY, fetchImpl,
  });
  return { store, calls };
}

test("supabase get: explicit table+columns, service_role headers, row mapping", async () => {
  const { store, calls } = makeStore(() => jsonRes([{
    public_id: "tryon-00000001", status: "queued",
    created_at_ms: 1000, updated_at_ms: 1000, claimed_at_ms: null,
    lease_until_ms: null, claim_id: null, result_ready_at_ms: null,
    meta: {}, inputs: [], result: null, fail_reason: null,
    content_hash: "abc", pending_delete_keys: [],
    device_id_hash: "dh", job_secret_hash: null, consent_version: 1,
    marker_refs: [], attempts: 0,
  }]));
  const record = await store.get("tryon-00000001");
  assert.equal(record.id, "tryon-00000001");
  assert.equal(record.createdAt, 1000);
  assert.match(calls[0].url, /\/rest\/v1\/tryon_jobs\?select=/);
  assert.equal(calls[0].init.headers.apikey, KEY);
  assert.equal(calls[0].init.headers.authorization, `Bearer ${KEY}`);
});

test("supabase claim/transition/create go through whitelisted RPCs only", async () => {
  const { store, calls } = makeStore((url) => {
    if (url.includes("tryon_claim")) return jsonRes({
      public_id: "tryon-00000001", status: "claimed", created_at_ms: 1,
      updated_at_ms: 2, meta: {}, inputs: [], content_hash: "x",
      pending_delete_keys: [], marker_refs: [], attempts: 1,
    });
    if (url.includes("tryon_transition")) return jsonRes(null);
    if (url.includes("tryon_create_job"))
      return jsonRes({ created: true, job: {
        public_id: "tryon-00000001", status: "queued", created_at_ms: 1,
        updated_at_ms: 1, meta: {}, inputs: [], content_hash: "x",
        pending_delete_keys: [], marker_refs: [], attempts: 0 } });
    throw new Error(`unexpected ${url}`);
  });
  const claimed = await store.claim("tryon-00000001", "claim-1", 100, 600000, 3);
  assert.equal(claimed.status, "claimed");
  assert.match(calls[0].url, /\/rest\/v1\/rpc\/tryon_claim$/);
  assert.equal(JSON.parse(calls[0].init.body).p_max_attempts, 3);
  const lost = await store.transition("tryon-00000001", ["claimed"],
    { status: "result_ready", evilField: "drop-me" },
    { claimId: "claim-1", leaseValidAt: 200 });
  assert.equal(lost, null);
  assert.equal(JSON.parse(calls[1].init.body).p_lease_equals_at_ms, null);
  const patch = JSON.parse(calls[1].init.body).p_patch;
  assert.deepEqual(patch, { status: "result_ready" }, "non-whitelisted patch fields dropped");
  const created = await store.create({
    id: "tryon-00000001", status: "queued", createdAt: 1, updatedAt: 1,
    claimedAt: null, leaseExpiresAt: null, claimId: null, resultReadyAt: null,
    meta: {}, inputs: [], result: null, failReason: null, contentHash: "x",
    pendingDeleteKeys: [], deviceIdHash: "dh", consentVersion: 1,
    deviceCredentialHash: "c".repeat(64),
    consentChecks: [{ scope: "queue", version: 1, required: true }],
  });
  assert.equal(created.created, true);
  await assert.rejects(() => store.rpc("tryon_drop_everything", {}), /not whitelisted/);
  await assert.rejects(() => store.select("auth.users", "select=*"), /not whitelisted/);
});

test("supabase storage: private bucket paths, traversal refused before fetch", async () => {
  const objects = new Map();
  const { store, calls } = makeStore((url, init) => {
    const path = url.split("/tryon-private/")[1];
    if (init.method === "POST") { objects.set(path, init.body); return jsonRes({ Key: path }); }
    if (init.method === "GET") {
      if (!objects.has(path)) return jsonRes({ error: "not found" }, 404);
      return new Response(objects.get(path), { headers: { "content-type": "image/png" } });
    }
    if (init.method === "DELETE") { objects.delete(path); return jsonRes({}); }
    if (init.method === "HEAD") return new Response(null, { status: objects.has(path) ? 200 : 404 });
    throw new Error(init.method);
  });
  const key = `requests/tryon-00000001/inputs/0-${"a".repeat(64)}-${"c".repeat(16)}`;
  await store.putObject(key, new Uint8Array([1, 2]), "image/png");
  assert.match(calls[0].url, /\/storage\/v1\/object\/tryon-private\/requests\//);
  assert.equal(calls[0].init.headers["x-upsert"], "true");
  assert.equal(await store.hasObject(key), true);
  assert.deepEqual([...(await store.getObject(key)).bytes], [1, 2]);
  await store.deleteObject(key);
  assert.equal(await store.hasObject(key), false);
  await store.deleteObject(key); // 404 delete is success (already gone)
  const before = calls.length;
  await assert.rejects(() => store.putObject("../secret", new Uint8Array([1]), "image/png"));
  await assert.rejects(() => store.getObject("requests/tryon-00000001/../../etc/passwd"));
  assert.equal(calls.length, before, "refused paths never reach the network");
  assert.equal(isAllowedObjectPath(`markers/mk_${"a".repeat(24)}-${"b".repeat(64)}-${"c".repeat(16)}`), true);
  assert.equal(isAllowedObjectPath(`markers/mk_${"a".repeat(24)}-${"b".repeat(64)}`), false,
    "generation-less paths are refused");
});

test("supabase consent/usage/marker RPCs map results", async () => {
  const { store, calls } = makeStore((url) => {
    if (url.includes("tryon_check_consent")) return jsonRes(true);
    if (url.includes("tryon_reserve_usage")) return jsonRes(false);
    if (url.includes("tryon_create_marker")) return jsonRes({
      created: false, conflict: true, marker: {
        marker_id: `mk_${"a".repeat(24)}`, device_id_hash: "dh", role: "item",
        sha256: "b".repeat(64), size_bytes: 10, content_type: "image/png",
        object_path: `markers/mk_${"a".repeat(24)}-${"b".repeat(64)}-${"c".repeat(16)}`,
        status: "active", consent_version: 2, created_at_ms: 1, expires_at_ms: 2 } });
    return jsonRes(true);
  });
  assert.equal(await store.checkConsent({ deviceIdHash: "dh", scope: "queue", version: 1 }), true);
  assert.equal(await store.reserveUsage({
    day: "2026-12-20", jobs: 1, bytes: 10, maxJobs: 20, maxBytes: 100 }), false);
  const out = await store.createMarker({
    markerId: `mk_${"a".repeat(24)}`, deviceIdHash: "dh", role: "item",
    sha256: "b".repeat(64), size: 10, contentType: "image/png",
    key: `markers/mk_${"a".repeat(24)}-${"b".repeat(64)}-${"c".repeat(16)}`,
    consentVersion: 2, createdAt: 1, expiresAt: 2,
  });
  assert.equal(out.conflict, true);
  assert.ok(calls.every((c) => !c.url.includes(KEY)), "key never in URL");
});

test("supabase errors surface status only, never the key or body", async () => {
  const { store } = makeStore(() => jsonRes({ message: `leak ${KEY}` }, 500));
  await assert.rejects(() => store.get("tryon-00000001"), (e) => {
    assert.match(e.message, /500/);
    assert.ok(!e.message.includes(KEY));
    return true;
  });
  assert.throws(() => new SupabaseStore({ url: "http://example.com", serviceRoleKey: KEY }), /https/);
  assert.throws(() => new SupabaseStore({ url: "https://x.co" }), /requires/);
});

test("storeFromEnv: supabase preferred, half-configured fails closed, DO+KV kept", () => {
  const supa = storeFromEnv({
    SUPABASE_URL: "https://example.supabase.co",
    SUPABASE_SERVICE_ROLE_KEY: KEY,
    QUEUE_DO: { idFromName: () => ({}), get: () => ({}) },
    PHOTOS: { put() {}, getWithMetadata() {}, delete() {}, list() {} },
  });
  assert.ok(supa instanceof SupabaseStore);
  assert.equal(storeFromEnv({ SUPABASE_URL: "https://example.supabase.co" }), null);
  assert.equal(storeFromEnv({ SUPABASE_SERVICE_ROLE_KEY: KEY }), null);
  const dokv = storeFromEnv({
    QUEUE_DO: { idFromName: () => ({}), get: () => ({}) },
    PHOTOS: { put() {}, getWithMetadata() {}, delete() {}, list() {} },
  });
  assert.equal(dokv.constructor.name, "DoKvStore", "DO+KV alternative retained");
});

test("schema.sql: RLS locked on every table, no policies, RPC state table, TTL cap", () => {
  const sql = readFileSync(new URL("../supabase/schema.sql", import.meta.url), "utf8");
  for (const table of ["tryon_devices", "tryon_jobs", "pending_deletes",
    "photo_markers", "tryon_consents", "tryon_audit", "tryon_usage_daily"]) {
    assert.match(sql, new RegExp(`alter table public\\.${table} enable row level security`));
    assert.match(sql, new RegExp(`revoke all on public\\.${table} from public, anon, authenticated`));
  }
  assert.ok(!/^\s*create policy/im.test(sql), "no anon/authenticated policies");
  assert.match(sql, /insert into storage\.buckets[\s\S]*'tryon-private', 'tryon-private', false/);
  for (const fn of ["tryon_enroll_device", "tryon_verify_device",
    "tryon_create_job", "tryon_claim", "tryon_claim_next",
    "tryon_renew_lease", "tryon_transition",
    "tryon_upsert_pending_deletes", "tryon_claim_pending_deletes",
    "tryon_complete_pending_deletes", "tryon_grant_consent", "tryon_revoke_consent",
    "tryon_check_consent", "tryon_reserve_usage", "tryon_create_marker",
    "tryon_revoke_marker", "tryon_expire_marker", "tryon_remove_marker_record",
    "tryon_purge_audit"]) {
    assert.match(sql, new RegExp(`create or replace function public\\.${fn}`));
    assert.match(sql, new RegExp(`revoke execute on function public\\.${fn}`));
    assert.match(sql, new RegExp(`grant execute on function public\\.${fn}[^;]*to service_role`));
  }
  // Transition table + terminal states have no outgoing edge.
  // queued -> claimed only via tryon_claim, never the generic transition.
  assert.match(sql, /v_current = 'queued'\s+and v_target in \('cancelled','expired','failed'\)/);
  assert.ok(!/v_current = 'queued'[^\n]*'claimed'/.test(sql));
  assert.match(sql, /v_current = 'claimed' and v_target in \('queued','result_ready','failed','cancelled','expired'\)/);
  assert.match(sql, /v_current = 'result_ready' and v_target in \('done','cancelled','expired'\)/);
  // Same-status patches are restricted; terminal scrub only.
  assert.match(sql, /v_allowed_keys := array\['status','pendingDeleteKeys','updatedAt'\]/);
  // Marker TTL hard cap 7 days + opaque id + role namespaces.
  assert.match(sql, /expires_at_ms - created_at_ms <= 7 \* 24 \* 60 \* 60 \* 1000/);
  assert.match(sql, /marker_id ~ '\^mk_/);
  assert.match(sql, /role in \('person','item'\)/);
  assert.match(sql, /scope in \('queue','marker_person','marker_item'\)/);
  // Atomic consent: create job/marker validate consent under FOR SHARE
  // locks inside the RPC, not only in the Worker pre-check.
  assert.match(sql, /consent_checks/);
  assert.match(sql, /from public\.tryon_consents[\s\S]*?for share/);
  assert.match(sql, /'consent_required', true/);
  assert.match(sql, /'marker_missing', true/);
  // Stale grant/revoke guards + revocation tombstone.
  assert.match(sql, /excluded\.granted_at_ms > public\.tryon_consents\.revoked_at_ms/);
  assert.match(sql, /v_row\.granted_at_ms > p_now_ms/);
  assert.match(sql, /'stale_scopes'/);
  // Expiry/revoke write the pending-delete outbox and keep the marker
  // row; only tryon_remove_marker_record deletes it, after the object
  // deletion is confirmed, and never for an active marker.
  assert.match(sql, /'marker_expired'/);
  assert.match(sql, /'marker_revoked'/);
  const expireFn = sql.slice(sql.indexOf("tryon_expire_marker"),
    sql.indexOf("tryon_remove_marker_record"));
  assert.ok(!/delete from public\.photo_markers/.test(expireFn),
    "expire must not delete the marker row before the object");
  assert.match(sql, /delete from public\.photo_markers\s+where marker_id = p_marker_id and status in \('revoked','expired'\)/);
  // Terminal metadata scrub fields are patchable; the device binding
  // is explicitly rejected as a patch field.
  for (const field of ["meta", "markerRefs", "consentVersion"])
    assert.match(sql, new RegExp(`p_patch \\? '${field}'`));
  assert.match(sql, /p_patch \? 'deviceIdHash' or p_patch \? 'jobSecretHash'/);
  // Device credential verified in SQL for consent/marker/job create;
  // required consent set derived, marker_refs derived, initial state
  // forced, outbox claimed under a token.
  assert.match(sql, /tryon_verify_device\(\s*p_row->>'device_id_hash'/);
  assert.match(sql, /v_required_scopes/);
  assert.match(sql, /jsonb_agg\(distinct value->>'markerId'\)/);
  assert.match(sql, /p_row->>'public_id', 'queued'/);
  assert.match(sql, /for update skip locked/);
  assert.match(sql, /claim_token = p_claim_token/);
  // Negative usage reservations are refused in SQL too.
  assert.match(sql, /p_jobs < 0 or p_bytes < 0/);
});

test("supabase adapter maps consent flags, stale scopes, marker removal, scrub patch", async () => {
  const { store, calls } = makeStore((url) => {
    if (url.includes("tryon_create_job"))
      return jsonRes({ created: false, consent_required: true, job: null });
    if (url.includes("tryon_grant_consent")) return jsonRes(false);
    if (url.includes("tryon_revoke_consent"))
      return jsonRes({ revoked_scopes: [], stale_scopes: ["queue"] });
    if (url.includes("tryon_create_marker"))
      return jsonRes({ created: false, conflict: false, consent_required: true, marker: null });
    if (url.includes("tryon_remove_marker_record")) return jsonRes(true);
    if (url.includes("tryon_transition")) return jsonRes(null);
    if (url.includes("photo_markers")) return jsonRes([]);
    throw new Error(`unexpected ${url}`);
  });
  const created = await store.create({
    id: "tryon-00000001", status: "queued", createdAt: 1, updatedAt: 1,
    meta: {}, inputs: [], contentHash: "x", pendingDeleteKeys: [],
    consentChecks: [{ scope: "queue", version: 1, required: true }],
    deviceCredentialHash: "c".repeat(64),
  });
  assert.equal(created.consentRequired, true);
  assert.equal(created.record, null);
  assert.deepEqual(JSON.parse(calls[0].init.body).p_row.consent_checks,
    [{ scope: "queue", version: 1, required: true }]);
  assert.equal(await store.grantConsent(
    { deviceIdHash: "dh", scope: "queue", version: 1, nowMs: 1 }), false);
  assert.deepEqual(await store.revokeConsent(
    { deviceIdHash: "dh", scope: "queue", nowMs: 1 }),
    { revokedScopes: [], staleScopes: ["queue"], deviceCredentialRequired: false });
  const marker = await store.createMarker({
    markerId: `mk_${"a".repeat(24)}`, deviceIdHash: "dh", role: "person",
    sha256: "b".repeat(64), size: 10, contentType: "image/png",
    key: `markers/mk_${"a".repeat(24)}-${"b".repeat(64)}-${"c".repeat(16)}`,
    consentVersion: 2, createdAt: 1, expiresAt: 2,
  });
  assert.equal(marker.consentRequired, true);
  assert.equal(await store.removeMarkerRecord(`mk_${"a".repeat(24)}`), true);
  await store.transition("tryon-00000001", ["queued"], {
    status: "cancelled", meta: { photoCount: 2 }, markerRefs: [],
    deviceIdHash: null, consentVersion: null, evilField: "drop-me",
  });
  const patch = JSON.parse(calls.at(-1).init.body).p_patch;
  assert.deepEqual(patch, {
    status: "cancelled", meta: { photoCount: 2 }, markerRefs: [],
    consentVersion: null,
  }, "device binding is never patchable and is dropped here");
  await store.listExpiredMarkers(1000);
  assert.match(decodeURIComponent(calls.at(-1).url),
    /status\.in\.\(revoked,expired\)/);
});

test("supabase claimNext/renewLease go through whitelisted RPCs (#444)", async () => {
  const { store, calls } = makeStore((url) => {
    if (url.endsWith("tryon_claim_next")) return jsonRes({
      public_id: "tryon-00000001", status: "claimed", created_at_ms: 1,
      updated_at_ms: 2, meta: {}, inputs: [], content_hash: "x",
      pending_delete_keys: [], marker_refs: [], attempts: 1,
      lease_until_ms: 603000, claim_id: "claim-a",
    });
    if (url.endsWith("tryon_renew_lease")) return jsonRes(null);
    if (url.includes("/tryon_jobs?")) return jsonRes([]);
    throw new Error(`unexpected ${url}`);
  });
  const claimed = await store.claimNext("claim-a", 3000, 600_000, 3);
  assert.equal(claimed.id, "tryon-00000001");
  assert.equal(claimed.leaseExpiresAt, 603_000);
  assert.deepEqual(JSON.parse(calls[0].init.body), {
    p_claim_id: "claim-a", p_now_ms: 3000, p_lease_ms: 600_000,
    p_max_attempts: 3,
  });
  assert.equal(
    await store.renewLease("tryon-00000001", "claim-a", 4000, 600_000), null);
  assert.deepEqual(JSON.parse(calls[1].init.body), {
    p_public_id: "tryon-00000001", p_claim_id: "claim-a",
    p_now_ms: 4000, p_lease_ms: 600_000,
  });
  await store.listSweepCandidates(
    5000, { queuedTtlMs: 100, resultTtlMs: 200, maxAttempts: 3 });
  assert.ok(decodeURIComponent(calls[2].url)
    .includes("and(status.eq.queued,attempts.gte.3)"),
    "queued at-cap records are sweep candidates on Supabase too");
});
