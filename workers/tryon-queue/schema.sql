-- D1 schema for the try-on semi-auto queue (#263).
-- Apply only at deployment time, after the #262 contract/cost decision and
-- the user's explicit approval. Nothing here has been run against a real
-- Cloudflare account yet.
CREATE TABLE IF NOT EXISTS tryon_requests (
  id TEXT PRIMARY KEY,
  status TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  claimed_at INTEGER,
  lease_expires_at INTEGER,
  result_ready_at INTEGER,
  meta_json TEXT NOT NULL,
  inputs_json TEXT NOT NULL,
  result_json TEXT,
  fail_reason TEXT,
  content_hash TEXT NOT NULL,
  pending_delete_keys_json TEXT NOT NULL DEFAULT '[]'
);
CREATE INDEX IF NOT EXISTS idx_tryon_status_created
  ON tryon_requests (status, created_at);
