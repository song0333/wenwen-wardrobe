-- D1 schema for the try-on semi-auto queue (#263).
-- Only for the alternative D1 + R2 adapter pair. The primary DO + KV
-- pair (user decision 2026-12-20, no payment method) needs no schema
-- step: TryonQueueDO creates these same tables in its own SQLite.
-- Apply only at deployment time, after the user's explicit approval.
-- Nothing here has been run against a real Cloudflare account yet.
CREATE TABLE IF NOT EXISTS tryon_requests (
  id TEXT PRIMARY KEY,
  status TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  claimed_at INTEGER,
  lease_expires_at INTEGER,
  claim_id TEXT,
  result_ready_at INTEGER,
  meta_json TEXT NOT NULL,
  inputs_json TEXT NOT NULL,
  result_json TEXT,
  fail_reason TEXT,
  content_hash TEXT NOT NULL,
  pending_delete_keys_json TEXT NOT NULL DEFAULT '[]',
  device_id_hash TEXT,
  job_secret_hash TEXT,
  consent_version INTEGER,
  marker_refs_json TEXT NOT NULL DEFAULT '[]',
  attempts INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_tryon_status_created
  ON tryon_requests (status, created_at);
-- Sweep candidates are read oldest-updated first (ORDER BY updated_at)
-- with a 200 cap; attempts that make no progress bump updated_at so a
-- stuck record rotates behind newer candidates instead of hiding them.
CREATE INDEX IF NOT EXISTS idx_tryon_updated_at
  ON tryon_requests (updated_at);

-- Object keys whose deletion failed, retried by the scheduled sweep.
-- Independent of tryon_requests: orphan cleanup (id-conflict uploads,
-- half-written creates, lost result races) has no request record to
-- attach to, and those keys must never be dropped. Re-adding a key bumps
-- last_attempt_at, so permanently failing keys rotate behind newer ones.
CREATE TABLE IF NOT EXISTS pending_deletes (
  key TEXT PRIMARY KEY,
  created_at INTEGER NOT NULL,
  last_attempt_at INTEGER NOT NULL,
  attempts INTEGER NOT NULL DEFAULT 1,
  claim_token TEXT,
  claim_until INTEGER
);

-- Device credential binding (P0): first enrollment wins, only the
-- credential SHA-256 is stored, bound to the deviceId hash.
CREATE TABLE IF NOT EXISTS tryon_devices (
  device_id_hash TEXT PRIMARY KEY,
  credential_hash TEXT NOT NULL,
  created_at INTEGER NOT NULL
);

-- Daily hard-stop counters, reserved by conditional upsert so
-- concurrent reservations cannot jointly exceed the caps.
CREATE TABLE IF NOT EXISTS tryon_usage_daily (
  day TEXT PRIMARY KEY,
  jobs INTEGER NOT NULL DEFAULT 0,
  bytes INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_pending_deletes_attempt
  ON pending_deletes (last_attempt_at, created_at);
