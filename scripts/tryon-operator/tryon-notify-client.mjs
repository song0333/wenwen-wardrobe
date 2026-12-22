// Try-on work-available WebSocket client (#444 slice C, epic #435).
//
// The watcher-side half of the notify hub (workers/tryon-queue/src/
// notify.js, slice B): subscribe to GET /v1/operator/notify and turn
// each {"type":"work_available","seq":N,"sentAt":...} event into a
// reconcile request against the queue. The event is only a wake-up
// signal -- it carries no task id, and this client never claims
// anything; the watcher re-checks the queue through the existing
// atomic marker path, so a lost or duplicated event cannot lose or
// duplicate a job. The 5s poll / 1-minute patrol fallback stays.
//
// Privacy, by design:
// - The operator token comes from the caller (environment only),
//   travels only in the Authorization header of the upgrade request,
//   and is never logged, persisted, or put in the URL.
// - Logs and status carry seq / counts / timings / close codes only:
//   no URL, no token, no raw message, no server error body. A failed
//   handshake is opaque through the global WebSocket API (error /
//   close 1006 for 401/403/404/429 alike), so failures are reported
//   as an unclassified category, never as a guessed HTTP status.
//
// Zero dependencies: the global WebSocket constructor (Node 22+; the
// Authorization header option is verified on Node 24). When the
// constructor is missing the client reports "unsupported" and the
// watcher simply stays on polling -- push is an accelerator, never a
// requirement, and its absence must not stop the watcher.

export const NOTIFY_PING = '{"type":"ping"}'; // verbatim, matches DO auto-response
export const DEFAULT_PING_MS = 25_000;
export const DEFAULT_PONG_TIMEOUT_MS = 75_000;
const RECONNECT_BASE_MS = 1_000;
const RECONNECT_MAX_MS = 60_000;

/** Reconnect backoff: 1s doubling to a 60s cap, +/-20% jitter. The
 *  cap keeps a long outage from turning into a long silence, and the
 *  floor keeps a dead endpoint (or a rotated token) from being
 *  hammered: worst case is about one handshake a minute, while the
 *  polling fallback carries discovery in the meantime. */
export function reconnectDelayMs(failures, rng = Math.random) {
  const exp = Math.min(
    RECONNECT_MAX_MS, RECONNECT_BASE_MS * 2 ** Math.max(0, failures - 1));
  return Math.round(exp * (0.8 + 0.4 * rng()));
}

/** Derive the notify WebSocket URL from the validated queue base.
 *  https -> wss, http (loopback local validation only) -> ws. The
 *  token never enters the URL. */
export function notifyUrlFromBase(base) {
  if (base.startsWith("https://"))
    return "wss://" + base.slice("https://".length) + "/v1/operator/notify";
  if (base.startsWith("http://"))
    return "ws://" + base.slice("http://".length) + "/v1/operator/notify";
  throw new Error("unsupported queue base scheme");
}

/** Parse one server message. Only two shapes are meaningful; anything
 *  else (including a payload smuggling extra business fields) is
 *  reduced to the whitelisted fields or ignored outright. */
export function parseNotifyMessage(data) {
  if (typeof data !== "string") return null;
  let parsed;
  try { parsed = JSON.parse(data); } catch { return null; }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed))
    return null;
  if (parsed.type === "pong") return { type: "pong" };
  if (parsed.type !== "work_available") return null;
  const seq = Number.isInteger(parsed.seq) && parsed.seq >= 0
    ? parsed.seq : null;
  const sentMs = Date.parse(parsed.sentAt ?? "");
  return {
    type: "work_available",
    seq,
    sentMs: Number.isFinite(sentMs) ? sentMs : null,
  };
}

export function createNotifyClient({
  url,
  token,
  WebSocketImpl = globalThis.WebSocket,
  now = () => Date.now(),
  rng = Math.random,
  log = () => {},
  onEvent = () => {},
  onHealthChange = () => {},
  pingMs = DEFAULT_PING_MS,
  pongTimeoutMs = DEFAULT_PONG_TIMEOUT_MS,
  setTimeoutFn = setTimeout,
  clearTimeoutFn = clearTimeout,
  setIntervalFn = setInterval,
  clearIntervalFn = clearInterval,
} = {}) {
  // state: unsupported | connecting | open | healthy | backoff | stopped
  // "open" = socket up but no pong yet; only "healthy" (first pong
  // received) may relax the polling fallback.
  let state = typeof WebSocketImpl === "function" ? "stopped" : "unsupported";
  let ws = null;
  let pingTimer = null;
  let reconnectTimer = null;
  let stopped = true;
  let failures = 0;
  let reconnects = 0;
  let events = 0;
  let lastSeq = null;
  let lastEventAt = null;
  let lastPongAt = null;
  let connectedAt = null;

  const emit = (event, fields = {}) =>
    log({ ts: new Date(now()).toISOString(), event, ...fields });

  function setState(next) {
    const wasHealthy = state === "healthy";
    state = next;
    const healthy = state === "healthy";
    if (healthy !== wasHealthy) onHealthChange(healthy, state);
  }

  function clearTimers() {
    if (pingTimer !== null) { clearIntervalFn(pingTimer); pingTimer = null; }
    if (reconnectTimer !== null) {
      clearTimeoutFn(reconnectTimer);
      reconnectTimer = null;
    }
  }

  function scheduleReconnect() {
    if (stopped) return;
    failures += 1;
    const delayMs = reconnectDelayMs(failures, rng);
    setState("backoff");
    emit("notify_reconnect_scheduled", { failures, delayMs });
    reconnectTimer = setTimeoutFn(() => {
      reconnectTimer = null;
      reconnects += 1;
      connect();
    }, delayMs);
  }

  function teardownSocket(code) {
    const dead = ws;
    ws = null;
    if (pingTimer !== null) { clearIntervalFn(pingTimer); pingTimer = null; }
    if (dead) {
      // Detach first: a late pong/close from the old socket must not
      // touch the new connection's health or counters.
      dead.onopen = dead.onmessage = dead.onerror = dead.onclose = null;
      try { dead.close(code); } catch { /* already gone */ }
    }
  }

  function handleDrop(reason, code = null) {
    if (stopped) return;
    teardownSocket();
    emit("notify_disconnected", { reason, code, failures: failures + 1 });
    scheduleReconnect();
  }

  function connect() {
    if (stopped || state === "unsupported") return;
    setState("connecting");
    let socket;
    try {
      socket = new WebSocketImpl(url, {
        headers: { authorization: `Bearer ${token}` },
      });
    } catch {
      // Constructor refused (bad URL shape etc.): same opaque
      // category as a failed handshake, never the exception text.
      emit("notify_connect_failed", { category: "constructor" });
      scheduleReconnect();
      return;
    }
    ws = socket;
    socket.onopen = () => {
      if (ws !== socket || stopped) return;
      connectedAt = now();
      lastPongAt = connectedAt; // first pong is due within the timeout
      setState("open");
      emit("notify_connected", { reconnects });
      // Ping immediately so health is proven in one round trip, not
      // after the first 25s tick.
      sendPing(socket);
      pingTimer = setIntervalFn(() => {
        if (ws !== socket) return;
        if (now() - lastPongAt >= pongTimeoutMs) {
          emit("notify_pong_timeout", { sincePongMs: now() - lastPongAt });
          handleDrop("pong_timeout");
          return;
        }
        sendPing(socket);
      }, pingMs);
    };
    socket.onmessage = (message) => {
      if (ws !== socket || stopped) return;
      const parsed = parseNotifyMessage(message?.data);
      if (!parsed) return;
      if (parsed.type === "pong") {
        lastPongAt = now();
        if (state !== "healthy") {
          failures = 0; // proven connection resets reconnect backoff
          setState("healthy");
          emit("notify_healthy", { reconnects });
        }
        return;
      }
      events += 1;
      lastEventAt = now();
      // Gap = events broadcast while disconnected (or dropped). It is
      // a metric only: reconciliation against the queue heals it,
      // events are never replayed by count.
      const gap = parsed.seq !== null && lastSeq !== null
        ? Math.max(0, parsed.seq - lastSeq - 1) : 0;
      if (parsed.seq !== null && (lastSeq === null || parsed.seq > lastSeq))
        lastSeq = parsed.seq;
      const latencyMs = parsed.sentMs !== null
        ? Math.max(0, lastEventAt - parsed.sentMs) : null;
      emit("notify_event", { seq: parsed.seq, gap, latencyMs, events });
      onEvent({ seq: parsed.seq, gap, latencyMs });
    };
    socket.onerror = () => {
      if (ws !== socket || stopped) return;
      // The close event follows and drives reconnect; error alone
      // carries no classifiable detail worth logging.
    };
    socket.onclose = (event) => {
      if (ws !== socket || stopped) return;
      const code = Number.isInteger(event?.code) ? event.code : null;
      handleDrop("closed", code);
    };
  }

  function sendPing(socket) {
    try { socket.send(NOTIFY_PING); }
    catch { handleDrop("send_failed"); }
  }

  return {
    start() {
      if (state === "unsupported") {
        emit("notify_unsupported", {});
        return false;
      }
      if (!stopped) return true;
      stopped = false;
      connect();
      return true;
    },
    stop() {
      stopped = true;
      clearTimers();
      teardownSocket(1000);
      if (state !== "unsupported") setState("stopped");
    },
    status() {
      return {
        state,
        healthy: state === "healthy",
        failures,
        reconnects,
        events,
        lastSeq,
        lastEventAt,
        lastPongAt,
        connectedAt,
      };
    },
  };
}
