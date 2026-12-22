#!/usr/bin/env node
// Try-on queue local watcher (#443, epic #435).
//
// Stopgap discovery speedup: poll the EXISTING operator queue endpoint
// (GET /v1/operator/queue) every 5s from the VM, write an atomic local
// marker when new queued requests appear, and let a Muse hook (which
// holds no secret) read only that marker and wake the agent. No new
// public endpoint, no App/Worker change. Claiming still goes through
// the existing operator CLI atomic claim + lease, so duplicate wakes
// cannot duplicate generation.
//
// Slice C (#444) adds the formal trigger on top, default off: with
// TRYON_WATCH_NOTIFY_ENABLED=1 the watcher also subscribes to the
// Worker notify hub (GET /v1/operator/notify, tryon-notify-client.mjs)
// and each work_available event requests an immediate queue reconcile
// through the same atomic marker. Shadow mode (default on once notify
// is enabled) records events without triggering or relaxing the 5s
// poll, for shadow comparison before cutover; with shadow off, a
// healthy subscription relaxes the fallback poll to 60s and any drop
// restores 5s plus reconnect reconciliation. Push is only ever an
// accelerator: disabled, unsupported, shadowed or broken, discovery
// is never worse than the #443 polling shape, and the 1-minute patrol
// keeps running independently either way.
//
// Privacy, by design:
// - The operator token is read ONLY from TRYON_OPERATOR_TOKEN, sent only
//   as a Bearer header, never logged, never written to the marker/state.
// - Queue items are whitelisted to id/status/createdAt on receipt; note,
//   outfitId and input metadata are dropped immediately. Marker and logs
//   store only counts, generation numbers, timings and SHA-256 hashes of
//   request ids -- no image, token, URL, item name or prompt.
// - State dir must live outside any git worktree (0700 dir, 0600 files).
//
// Modes:
//   watch       daemon loop: startup repair + immediate catch-up poll,
//               then poll every TRYON_WATCH_INTERVAL_MS (default 5000),
//               exponential backoff with cap on failure.
//   once        single poll (manual check / tests).
//   hook-check  hook entry: print {"wake":true,...} exactly once per
//               generation, acking it atomically; otherwise wake:false.
//   patrol      1-minute fallback: poll once, and re-arm a wake if work
//               is still queued long after the last ack (lost wake).
//   status      print marker/state summary (no ids, no token).
//   pause/resume  one-key stop: while paused, no polling and no wake.
//
// Exit codes: 0 ok, 1 usage/config, 2 queue unreachable/server error.
import { createHash } from "node:crypto";
import {
  appendFileSync, chmodSync, existsSync, mkdirSync, readFileSync,
  renameSync, rmSync, statSync, writeFileSync, openSync, fsyncSync,
  closeSync,
} from "node:fs";
import { homedir } from "node:os";
import { join, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import {
  CliError, ID_PATTERN, isInsideGitWorktree, validateBaseUrl,
} from "./tryon-operator.mjs";
import {
  createNotifyClient, notifyUrlFromBase,
} from "./tryon-notify-client.mjs";

export const MARKER_VERSION = 2;
export const DEFAULT_INTERVAL_MS = 5_000;
export const DEFAULT_NOTIFY_FALLBACK_MS = 60_000;
export const DEFAULT_DAILY_BUDGET = 17_280; // 5s polling for 24h
export const DEFAULT_REARM_MS = 180_000;
const MAX_BACKOFF_MS = 60_000;
const AUTH_BACKOFF_MS = 300_000;
const LOCK_STALE_MS = 15_000;
const EVENT_RETENTION_MS = 7 * 24 * 3600 * 1000;

export function hashId(id) {
  return createHash("sha256").update(id).digest("hex").slice(0, 16);
}

/** Whitelist queue items: anything else the server sends is dropped. */
export function sanitizeQueue(data) {
  const requests = Array.isArray(data?.requests) ? data.requests : [];
  const out = [];
  for (const r of requests) {
    if (!r || typeof r.id !== "string" || !ID_PATTERN.test(r.id)) continue;
    if (r.status !== "queued") continue;
    const createdMs = Date.parse(r.createdAt ?? "");
    out.push({ id: r.id, createdMs: Number.isFinite(createdMs) ? createdMs : null });
  }
  return out;
}

/** Failure backoff: interval * 2^(failures-1), capped, +/-20% jitter.
 *  429 Retry-After wins when larger; auth failures back off much longer
 *  so a rotated token never turns into a request storm. */
export function nextDelayMs({ intervalMs, failures, retryAfterMs = 0, auth = false, rng = Math.random }) {
  if (failures <= 0) return intervalMs;
  if (auth) return Math.max(AUTH_BACKOFF_MS, retryAfterMs);
  const exp = Math.min(MAX_BACKOFF_MS, intervalMs * 2 ** (failures - 1));
  const jittered = Math.round(exp * (0.8 + 0.4 * rng()));
  return Math.max(jittered, Math.min(retryAfterMs, MAX_BACKOFF_MS));
}

export function defaultStateDir(env = process.env) {
  if (env.TRYON_WATCH_STATE_DIR) return resolve(env.TRYON_WATCH_STATE_DIR);
  const base = env.XDG_STATE_HOME ? resolve(env.XDG_STATE_HOME)
    : join(homedir(), ".local", "state");
  return join(base, "wenwen-tryon-watch");
}

function freshState(nowMs) {
  return {
    version: MARKER_VERSION,
    generation: 0,
    ackedGeneration: 0,
    pendingCount: 0,
    seenHashes: [],
    firstSeenAt: null,
    lastPollAt: null,
    lastSuccessAt: null,
    lastWakeAt: null,
    consecutiveFailures: 0,
    pollDay: null,
    pollCountDay: 0,
    budgetWarnedDay: null,
    patrolTriggers: 0,
    pollSeq: 0,
    committedPollSeq: 0,
    // Notify snapshot (#444 slice C): counts/seq/timings only, never
    // token or URL. notifyState is a snapshot for status readers; a
    // restarted watcher resets it before trusting anything.
    notifyState: "disabled",
    notifyShadow: true,
    notifyEvents: 0,
    notifyReconnects: 0,
    notifyFailures: 0,
    lastNotifySeq: null,
    lastNotifyAt: null,
    lastPongAt: null,
    updatedAt: nowMs,
  };
}

function validState(s) {
  // v1 markers (pre-notify) migrate in place: generation and ack
  // survive, notify fields take fresh defaults. Rebuilding from
  // scratch would re-wake for already-acked work.
  return s && typeof s === "object" &&
    (s.version === 1 || s.version === MARKER_VERSION) &&
    Number.isInteger(s.generation) && s.generation >= 0 &&
    Number.isInteger(s.ackedGeneration) && s.ackedGeneration >= 0 &&
    s.ackedGeneration <= s.generation &&
    Array.isArray(s.seenHashes) &&
    s.seenHashes.every((h) => typeof h === "string" && /^[0-9a-f]{16}$/.test(h));
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

export function createWatcher({
  stateDir,
  fetchQueue,
  now = () => Date.now(),
  log = () => {},
  intervalMs = DEFAULT_INTERVAL_MS,
  dailyBudget = DEFAULT_DAILY_BUDGET,
  rearmMs = DEFAULT_REARM_MS,
  rng = Math.random,
  // Slice C: notify config { url, token, WebSocketImpl?, timers? }
  // or null = polling only (the default, byte-for-byte #443 shape).
  // The watcher builds the client so event/health handlers close over
  // the reconcile path; the token arrives from the environment via
  // the caller and goes only into the client's upgrade header.
  notify = null,
  notifyShadow = true,
  notifyFallbackMs = DEFAULT_NOTIFY_FALLBACK_MS,
} = {}) {
  if (!stateDir) throw new CliError("守望状态目录未设置。");
  if (isInsideGitWorktree(stateDir))
    throw new CliError("守望状态目录不许放在 git 仓库内，标记和日志不能进公开仓库。");
  const dir = resolve(stateDir);
  const stateFile = join(dir, "watch-state.json");
  const pauseFile = join(dir, "paused");
  const eventsFile = join(dir, "events.jsonl");
  const lockDir = join(dir, ".lock");

  function ensureDir() {
    mkdirSync(dir, { recursive: true, mode: 0o700 });
    try { chmodSync(dir, 0o700); } catch { /* best effort */ }
  }

  function emit(event, fields = {}) {
    // Also accepts a prebuilt line object (notify client logs).
    const line = typeof event === "object"
      ? event
      : { ts: new Date(now()).toISOString(), event, ...fields };
    log(line);
    try {
      ensureDir();
      appendFileSync(eventsFile, JSON.stringify(line) + "\n", { mode: 0o600 });
    } catch { /* metrics must never break watching */ }
    return line;
  }

  async function withLock(fn) {
    ensureDir();
    const deadline = now() + LOCK_STALE_MS * 2;
    for (;;) {
      try {
        mkdirSync(lockDir);
        break;
      } catch (e) {
        if (e.code !== "EEXIST") throw e;
        let stale = false;
        try { stale = now() - statSync(lockDir).mtimeMs > LOCK_STALE_MS; }
        catch { stale = true; }
        if (stale) { rmSync(lockDir, { recursive: true, force: true }); continue; }
        if (now() > deadline) throw new CliError("守望标记锁超时，稍后重试。", 2);
        await sleep(25);
      }
    }
    try { return await fn(); }
    finally { rmSync(lockDir, { recursive: true, force: true }); }
  }

  function readStateLocked() {
    if (!existsSync(stateFile)) return freshState(now());
    try {
      const parsed = JSON.parse(readFileSync(stateFile, "utf8"));
      if (validState(parsed))
        return { ...freshState(now()), ...parsed, version: MARKER_VERSION };
      throw new Error("invalid marker shape");
    } catch {
      // Corrupt marker: quarantine and rebuild. The queue is the truth;
      // the next poll re-discovers anything still queued.
      const quarantine = join(dir, `watch-state.corrupt-${now()}.json`);
      try { renameSync(stateFile, quarantine); } catch { /* ignore */ }
      emit("marker_repaired", {});
      return freshState(now());
    }
  }

  function writeStateLocked(state) {
    state.updatedAt = now();
    const tmp = join(dir, `.watch-state.${process.pid}.tmp`);
    const fd = openSync(tmp, "w", 0o600);
    try {
      writeFileSync(fd, JSON.stringify(state) + "\n");
      fsyncSync(fd);
    } finally { closeSync(fd); }
    renameSync(tmp, stateFile); // atomic on same filesystem
    try { chmodSync(stateFile, 0o600); } catch { /* best effort */ }
  }

  function pruneEvents() {
    try {
      if (!existsSync(eventsFile)) return;
      const cutoff = now() - EVENT_RETENTION_MS;
      const kept = readFileSync(eventsFile, "utf8").split("\n")
        .filter((l) => {
          if (!l.trim()) return false;
          try { return Date.parse(JSON.parse(l).ts) >= cutoff; }
          catch { return false; }
        });
      writeFileSync(eventsFile, kept.length ? kept.join("\n") + "\n" : "", { mode: 0o600 });
    } catch { /* best effort */ }
  }

  const paused = () => existsSync(pauseFile);

  /** One queue poll. Returns a summary; never throws for queue errors
   *  (they are classified into backoff), throws only for config/lock. */
  async function pollOnce({ patrol = false, source = null } = {}) {
    if (paused()) {
      emit("poll_skipped_paused", { patrol });
      return { ok: false, paused: true, delayMs: intervalMs };
    }
    // Daily budget guard, persisted so restarts keep counting.
    const day = new Date(now()).toISOString().slice(0, 10);
    // Poll sequence fencing: watch and patrol may fetch concurrently,
    // but only the newest sequence may commit. A slow older response
    // must never overwrite newer state (duplicate wake / wrong count).
    let seq = 0;
    const budgetHit = await withLock(async () => {
      const s = readStateLocked();
      if (s.pollDay !== day) { s.pollDay = day; s.pollCountDay = 0; }
      if (s.pollCountDay >= dailyBudget && !patrol) {
        if (s.budgetWarnedDay !== day) {
          s.budgetWarnedDay = day;
          emit("daily_budget_reached", { pollCountDay: s.pollCountDay, dailyBudget });
        }
        writeStateLocked(s);
        return true;
      }
      s.pollCountDay += 1;
      s.pollSeq = (s.pollSeq ?? 0) + 1;
      seq = s.pollSeq;
      s.lastPollAt = now();
      writeStateLocked(s);
      return false;
    });
    if (budgetHit) return { ok: false, budgetHit: true, delayMs: 60_000 };

    let items;
    try {
      items = sanitizeQueue(await fetchQueue());
    } catch (e) {
      const status = e?.status ?? 0;
      const auth = status === 401 || status === 403;
      const failures = await withLock(async () => {
        const s = readStateLocked();
        if (seq < (s.pollSeq ?? 0) || seq <= (s.committedPollSeq ?? 0)) return -1; // stale: a newer poll is already in flight
        s.committedPollSeq = seq;
        s.consecutiveFailures += 1;
        writeStateLocked(s);
        return s.consecutiveFailures;
      });
      if (failures < 0) {
        emit("poll_stale_discarded", { seq, patrol });
        return { ok: true, stale: true, delayMs: intervalMs };
      }
      const delayMs = nextDelayMs({
        intervalMs, failures, auth, rng,
        retryAfterMs: e?.retryAfterMs ?? 0,
      });
      // Status/code only: no URL, no token, no server message body.
      emit("poll_failed", { status, code: e?.code ?? "network", failures, delayMs, patrol, source });
      return { ok: false, status, failures, delayMs };
    }

    return withLock(async () => {
      const s = readStateLocked();
      if (seq < (s.pollSeq ?? 0) || seq <= (s.committedPollSeq ?? 0)) {
        emit("poll_stale_discarded", { seq, patrol });
        return {
          ok: true, stale: true, pendingCount: s.pendingCount,
          newCount: 0, generation: s.generation, discoveryMs: null,
          delayMs: intervalMs,
        };
      }
      s.committedPollSeq = seq;
      const hashes = items.map((i) => hashId(i.id));
      const seen = new Set(s.seenHashes);
      const fresh = items.filter((i) => !seen.has(hashId(i.id)));
      s.consecutiveFailures = 0;
      s.lastSuccessAt = now();
      s.pendingCount = items.length;
      s.seenHashes = hashes;
      let discoveryMs = null;
      if (fresh.length > 0) {
        s.generation += 1;
        if (!s.firstSeenAt || s.ackedGeneration === s.generation - 1)
          s.firstSeenAt = now();
        const oldest = Math.min(...fresh.map((i) => i.createdMs ?? now()));
        discoveryMs = Math.max(0, now() - oldest);
        emit("discovered", {
          generation: s.generation, newCount: fresh.length,
          pendingCount: items.length, discoveryMs, patrol, source,
        });
      }
      if (items.length === 0) s.firstSeenAt = null;
      writeStateLocked(s);
      return {
        ok: true, pendingCount: items.length, newCount: fresh.length,
        generation: s.generation, discoveryMs, delayMs: intervalMs,
      };
    });
  }

  /** Hook entry point. Wakes exactly once per generation; the ack is
   *  written under the same lock before returning, so concurrent or
   *  repeated hook polls cannot double-wake for one generation. */
  async function hookCheck() {
    if (paused()) return { wake: false, paused: true };
    return withLock(async () => {
      const s = readStateLocked();
      if (s.generation <= s.ackedGeneration)
        return { wake: false, generation: s.generation, pendingCount: s.pendingCount };
      s.ackedGeneration = s.generation;
      s.lastWakeAt = now();
      writeStateLocked(s);
      emit("wake", { generation: s.generation, pendingCount: s.pendingCount });
      return { wake: true, generation: s.generation, pendingCount: s.pendingCount };
    });
  }

  // --- Notify trigger path (#444 slice C) ---------------------------
  // One reconcile entry for every trigger source (timer poll, WS
  // event, reconnect). A single poll runs at a time; triggers that
  // arrive mid-poll set one pending flag and exactly one follow-up
  // poll runs after, because the in-flight response may predate the
  // job the event announced. Generation + hook ack still decide
  // waking, so merged triggers can neither lose nor duplicate a wake.
  let reconcileInFlight = null;
  let reconcilePendingSource = null;
  let lastReconcileAt = null;
  let lastReconcileResult = null;

  function requestReconcile(source) {
    if (reconcileInFlight) {
      reconcilePendingSource = source;
      return reconcileInFlight;
    }
    const run = (async () => {
      let current = source;
      let result = null;
      while (current) {
        reconcilePendingSource = null;
        result = await pollOnce({ source: current });
        lastReconcileAt = now();
        lastReconcileResult = result;
        current = reconcilePendingSource;
      }
      return result;
    })();
    reconcileInFlight = run.finally(() => {
      reconcileInFlight = null;
      // A trigger that landed after the loop's last check but before
      // this finally must not be dropped.
      if (reconcilePendingSource) {
        const pending = reconcilePendingSource;
        reconcilePendingSource = null;
        requestReconcile(pending);
      }
    });
    return reconcileInFlight;
  }

  const notifyClient = notify ? createNotifyClient({
    url: notify.url,
    token: notify.token,
    WebSocketImpl: notify.WebSocketImpl,
    setTimeoutFn: notify.setTimeoutFn,
    clearTimeoutFn: notify.clearTimeoutFn,
    setIntervalFn: notify.setIntervalFn,
    clearIntervalFn: notify.clearIntervalFn,
    now, rng, log: emit,
    onEvent: ({ seq, gap, latencyMs }) => {
      // Shadow: record only -- no reconcile, no poll relaxation --
      // so event arrival can be compared against 5s discovery
      // without changing production behaviour. Cutover: reconcile
      // now; the queue, not the event, decides what is claimable.
      emit("notify_trigger", { seq, gap, latencyMs, shadow: notifyShadow });
      void persistNotifySnapshot();
      if (!notifyShadow && !paused()) void requestReconcile("notify");
    },
    onHealthChange: (healthy) => {
      void persistNotifySnapshot();
      // (Re)connect reconciliation: anything queued while the
      // socket was down is found now, not at the next fallback tick.
      // Shadow suppresses it for the same reason as event triggers.
      if (healthy && !notifyShadow && !paused())
        void requestReconcile("reconnect");
    },
  }) : null;

  /** Persist the safe notify snapshot (counts/seq/timings only) so a
   *  separate status process can see subscription health. */
  async function persistNotifySnapshot() {
    if (!notifyClient) return;
    const st = notifyClient.status();
    try {
      await withLock(async () => {
        const s = readStateLocked();
        s.notifyState = st.state;
        s.notifyShadow = notifyShadow;
        s.notifyEvents = st.events;
        s.notifyReconnects = st.reconnects;
        s.notifyFailures = st.failures;
        s.lastNotifySeq = st.lastSeq;
        s.lastNotifyAt = st.lastEventAt;
        s.lastPongAt = st.lastPongAt;
        writeStateLocked(s);
      });
    } catch { /* snapshot must never break watching */ }
  }

  /** Timer-poll cadence: failure backoff wins; a healthy cutover
   *  subscription relaxes to the fallback interval; anything else
   *  (disabled, shadow, connecting, dropped) is the #443 interval. */
  function currentIntervalMs() {
    if (lastReconcileResult && !lastReconcileResult.ok)
      return lastReconcileResult.delayMs ?? intervalMs;
    if (notifyClient && !notifyShadow && notifyClient.status().healthy)
      return notifyFallbackMs;
    return intervalMs;
  }

  /** 1-minute fallback: poll, then re-arm if queued work survived long
   *  past the last ack (agent died / wake lost). Re-arming only bumps
   *  the generation; claiming stays atomic on the server. */
  async function patrolOnce() {
    const result = await pollOnce({ patrol: true });
    if (!result.ok) return { ...result, rearmed: false };
    return withLock(async () => {
      const s = readStateLocked();
      const ackedAndStale = s.pendingCount > 0 &&
        s.ackedGeneration === s.generation && s.lastWakeAt &&
        now() - s.lastWakeAt >= rearmMs;
      if (!ackedAndStale) return { ...result, rearmed: false };
      s.generation += 1;
      s.patrolTriggers += 1;
      writeStateLocked(s);
      emit("patrol_rearm", {
        generation: s.generation, pendingCount: s.pendingCount,
        patrolTriggers: s.patrolTriggers,
      });
      return { ...result, rearmed: true, generation: s.generation };
    });
  }

  async function status() {
    return withLock(async () => {
      const s = readStateLocked();
      return {
        version: s.version, generation: s.generation,
        ackedGeneration: s.ackedGeneration, pendingCount: s.pendingCount,
        paused: paused(), consecutiveFailures: s.consecutiveFailures,
        pollDay: s.pollDay, pollCountDay: s.pollCountDay,
        patrolTriggers: s.patrolTriggers,
        lastPollAt: s.lastPollAt, lastSuccessAt: s.lastSuccessAt,
        lastWakeAt: s.lastWakeAt,
        notifyState: s.notifyState ?? "disabled",
        notifyShadow: s.notifyShadow ?? true,
        notifyEvents: s.notifyEvents ?? 0,
        notifyReconnects: s.notifyReconnects ?? 0,
        notifyFailures: s.notifyFailures ?? 0,
        lastNotifySeq: s.lastNotifySeq ?? null,
        lastNotifyAt: s.lastNotifyAt ?? null,
        lastPongAt: s.lastPongAt ?? null,
      };
    });
  }

  async function setPaused(value) {
    ensureDir();
    if (value) writeFileSync(pauseFile, `${now()}\n`, { mode: 0o600 });
    else rmSync(pauseFile, { force: true });
    emit(value ? "paused" : "resumed", {});
    return { paused: value };
  }

  /** Daemon loop. Startup: repair marker, prune old events, poll
   *  immediately (catch-up for orders queued while down), then loop.
   *  With notify enabled the subscription runs alongside: events and
   *  reconnects reconcile immediately through requestReconcile, the
   *  timer only supplies the fallback cadence (5s, or 60s while a
   *  cutover subscription is healthy). A stale notify snapshot from
   *  a previous process is reset before anything trusts it. */
  async function watch({ shouldStop = () => false, sleepFn = sleep } = {}) {
    ensureDir();
    pruneEvents();
    emit("watcher_started", {
      intervalMs, dailyBudget,
      notify: Boolean(notifyClient), notifyShadow,
      notifyFallbackMs: notifyClient ? notifyFallbackMs : null,
    });
    if (notifyClient) {
      await persistNotifySnapshot();
      notifyClient.start();
      await persistNotifySnapshot();
    } else {
      // Notify turned off since a previous run: clear the stale
      // snapshot so status never reports a phantom subscription.
      try {
        await withLock(async () => {
          const s = readStateLocked();
          if (s.notifyState !== "disabled") {
            s.notifyState = "disabled";
            writeStateLocked(s);
          }
        });
      } catch { /* best effort */ }
    }
    let first = true;
    try {
      while (!shouldStop()) {
        const dueAt = lastReconcileAt === null
          ? now() : lastReconcileAt + currentIntervalMs();
        if (now() >= dueAt) {
          const result = await requestReconcile(first ? "startup" : "poll");
          if (first) {
            emit("startup_catchup_done", {
              ok: result.ok, pendingCount: result.pendingCount ?? null,
            });
            first = false;
          }
          continue;
        }
        await sleepFn(Math.min(250, Math.max(1, dueAt - now())));
      }
    } finally {
      if (notifyClient) {
        notifyClient.stop();
        await persistNotifySnapshot();
      }
    }
    emit("watcher_stopped", {});
  }

  return {
    pollOnce, hookCheck, patrolOnce, status, setPaused, watch,
    requestReconcile, notifyClient, stateDir: dir,
  };
}

// ------------------------------------------------------------------- CLI

function operatorTokenAndBase(env) {
  const token = env.TRYON_OPERATOR_TOKEN;
  if (!token)
    throw new CliError(
      "未设置 TRYON_OPERATOR_TOKEN。令牌只从环境变量读，不许写进命令行、聊天记录或仓库。");
  const base = validateBaseUrl(env.TRYON_QUEUE_BASE, {
    allowLocalHttp: env.TRYON_ALLOW_LOCAL_HTTP === "1",
  });
  return { token, base };
}

function makeFetchQueue(env) {
  const { token, base } = operatorTokenAndBase(env);
  return async () => {
    let response;
    try {
      response = await fetch(base + "/v1/operator/queue", {
        headers: { authorization: `Bearer ${token}` },
        redirect: "error",
        signal: AbortSignal.timeout(10_000),
      });
    } catch (e) {
      const err = new Error("network");
      err.code = e.cause?.code ?? e.name ?? "network";
      err.status = 0;
      throw err;
    }
    if (!response.ok) {
      await response.arrayBuffer().catch(() => {});
      const err = new Error(`queue ${response.status}`);
      err.status = response.status;
      err.code = `http_${response.status}`;
      const retryAfter = Number(response.headers.get("retry-after"));
      if (Number.isFinite(retryAfter) && retryAfter > 0)
        err.retryAfterMs = retryAfter * 1000;
      throw err;
    }
    return response.json();
  };
}

function intEnv(env, name, fallback, min) {
  const raw = env[name];
  if (raw === undefined || raw === "") return fallback;
  const value = Number(raw);
  if (!Number.isInteger(value) || value < min)
    throw new CliError(`${name} 必须是大于等于 ${min} 的整数。`);
  return value;
}

export async function main(argv = process.argv.slice(2), env = process.env) {
  const [command = "watch"] = argv;
  const known = ["watch", "once", "hook-check", "patrol", "status", "pause", "resume"];
  if (!known.includes(command) || argv.length > 1)
    throw new CliError(`用法：tryon-watch.mjs <${known.join("|")}>，不接受其他参数，令牌不许走命令行。`);
  // Notify subscription (#444 slice C) is watch-mode only and off
  // unless explicitly enabled; shadow defaults on so enabling the
  // socket can never change trigger behaviour by accident. Cutover
  // is the deliberate TRYON_WATCH_NOTIFY_SHADOW=0.
  const notifyEnabled = command === "watch" &&
    env.TRYON_WATCH_NOTIFY_ENABLED === "1";
  const notifyShadow = env.TRYON_WATCH_NOTIFY_SHADOW !== "0";
  const watcher = createWatcher({
    stateDir: defaultStateDir(env),
    // hook-check/status/pause never touch the queue or the token.
    fetchQueue: ["watch", "once", "patrol"].includes(command)
      ? makeFetchQueue(env)
      : async () => { throw new Error("not used"); },
    log: (line) => console.error(JSON.stringify(line)),
    intervalMs: intEnv(env, "TRYON_WATCH_INTERVAL_MS", DEFAULT_INTERVAL_MS, 1000),
    dailyBudget: intEnv(env, "TRYON_WATCH_DAILY_BUDGET", DEFAULT_DAILY_BUDGET, 1),
    rearmMs: intEnv(env, "TRYON_WATCH_REARM_MS", DEFAULT_REARM_MS, 1000),
    notify: notifyEnabled ? (() => {
      const { token, base } = operatorTokenAndBase(env);
      return { url: notifyUrlFromBase(base), token };
    })() : null,
    notifyShadow,
    notifyFallbackMs: intEnv(
      env, "TRYON_WATCH_NOTIFY_FALLBACK_MS", DEFAULT_NOTIFY_FALLBACK_MS, 1000),
  });
  switch (command) {
    case "watch": {
      let stop = false;
      process.on("SIGTERM", () => { stop = true; });
      process.on("SIGINT", () => { stop = true; });
      await watcher.watch({ shouldStop: () => stop });
      return 0;
    }
    case "once": {
      const r = await watcher.pollOnce();
      console.log(JSON.stringify({ mode: "once", ...r }));
      return r.ok || r.paused ? 0 : 2;
    }
    case "patrol": {
      const r = await watcher.patrolOnce();
      console.log(JSON.stringify({ mode: "patrol", ...r }));
      return r.ok || r.paused ? 0 : 2;
    }
    case "hook-check":
      console.log(JSON.stringify(await watcher.hookCheck()));
      return 0;
    case "status":
      console.log(JSON.stringify(await watcher.status()));
      return 0;
    case "pause":
      console.log(JSON.stringify(await watcher.setPaused(true)));
      return 0;
    case "resume":
      console.log(JSON.stringify(await watcher.setPaused(false)));
      return 0;
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main().then(
    (code) => { process.exitCode = code; },
    (e) => {
      console.error(e instanceof CliError ? e.message : `守望失败：${e.name}`);
      process.exitCode = e instanceof CliError ? e.exitCode : 2;
    },
  );
}
