#!/usr/bin/env bash
# Muse hook template for the try-on queue watcher (#443).
#
# Poll every 5s. This script holds NO secret and never talks to the
# queue: it only asks the local watcher marker whether a new generation
# is pending (hook-check acks atomically, so one generation wakes once).
# The woken agent must re-check the real queue with the operator CLI;
# the marker only means "there may be work", it is not the work itself.
#
# Install: create a hook with poll_interval_secs=5 using this script
# body, replacing REPO_DIR with the checkout path. Dry runs must not
# ack a generation, so they only read status and stay silent.
set -euo pipefail
source "$HATCH_HOOK_RUNTIME"

REPO_DIR="${TRYON_WATCH_REPO_DIR:-$HOME/workspace/wenwen-wardrobe}"
export TRYON_WATCH_STATE_DIR="${TRYON_WATCH_STATE_DIR:-$HOME/.local/state/wenwen-tryon-watch}"

if [ "${HATCH_HOOK_DRY_RUN:-0}" = "1" ]; then
  status_json="$(node "$REPO_DIR/scripts/tryon-operator/tryon-watch.mjs" status 2>/dev/null || echo '{}')"
  log "tryon watch dry-run status" "$status_json"
  silent "dry-run: marker not acked" '{}'
  exit 0
fi

result="$(node "$REPO_DIR/scripts/tryon-operator/tryon-watch.mjs" hook-check 2>/dev/null || echo '{"wake":false}')"
if printf '%s' "$result" | grep -q '"wake":true'; then
  wake "tryon queue has pending work; re-check queue with operator CLI and claim FIFO" "$result"
else
  silent "no new tryon generation" '{}'
fi
