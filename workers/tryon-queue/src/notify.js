// Try-on work-available notification hub (#444 slice B).
//
// One job only: after the queue Worker stores a new request or a
// claimed request's lease expires back to queued, wake the generation
// side (the VM watcher, slice C) over a WebSocket so it claims within
// seconds instead of waiting for its polling fallback. The event is a
// wake-up signal, never the truth: it carries no task id and no
// business fields, and the watcher must reconcile against the queue
// (list / claim-next) after every event and every reconnect. A lost
// or duplicated event therefore cannot lose or duplicate a job; the
// low-frequency patrol remains the safety net.
//
// This Durable Object is deliberately separate from TryonQueueDO
// (store.js): QUEUE_DO is the storage-adapter switch in
// storeFromEnv, and borrowing that binding name for notifications
// would couple "add push" with "change storage" and could orphan
// in-flight requests. The notify binding is NOTIFY_DO, the class is
// TryonNotifyDO, and NOTIFY_ENABLED (plain var, default off) gates
// both the endpoint and the broadcasts: with it off the Worker
// behaves exactly as before this slice. That switch is also the
// rollback: NOTIFY_ENABLED=0 plus the watcher back on pure polling.
//
// Auth lives in the Worker (index.js): GET /v1/operator/notify
// requires the operator token (claim scope or the master token;
// read scope and the App token are refused) in the Authorization
// header, never in the URL. The Worker strips the credential before
// forwarding the upgrade to this object, and the internal broadcast
// path is reachable only through the private NOTIFY_DO binding, so
// no token is stored or logged here. Logs carry seq / connection
// counts only.

export const NOTIFY_SINGLETON_NAME = "wenwen-tryon-notify";
// One watcher in production; headroom for a shadow/debug client.
// Enforced in the DO (the only place with a global view), not in the
// per-isolate Worker rate buckets.
export const NOTIFY_MAX_CONNECTIONS = 4;
// Exact heartbeat strings. The watcher sends PING verbatim; the
// hibernation auto-response answers PONG without waking the DO.
// Non-verbatim JSON pings are still answered in webSocketMessage.
export const NOTIFY_PING = '{"type":"ping"}';
export const NOTIFY_PONG = '{"type":"pong"}';
// Alarm cadence and idle-connection cleanup. The idle threshold is
// deliberately generous: auto-responded pings never reach
// webSocketMessage, so lastSeen is refreshed only by explicit
// messages and successful broadcasts, and a tight threshold would
// kill a healthy idle watcher between jobs. The alarm mainly reaps
// connections whose attachment is missing or corrupt; a watcher
// that wants a tighter liveness proof sends an explicit
// {"type":"heartbeat"} message, which refreshes lastSeen.
export const NOTIFY_ALARM_MS = 5 * 60 * 1000;
export const NOTIFY_IDLE_MS = 60 * 60 * 1000;

function jsonResponse(status, body) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", "cache-control": "no-store" },
  });
}

export class TryonNotifyDO {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.env = env ?? {};
    this.sql = ctx.storage.sql;
    // The only persisted state: the broadcast sequence counter, so
    // seq stays monotonic across hibernation and restarts and the
    // watcher can spot gaps (a metric only; gaps are healed by
    // queue reconciliation, never by replaying events).
    this.sql.exec(
      "CREATE TABLE IF NOT EXISTS notify_meta (id INTEGER PRIMARY KEY CHECK (id = 1), seq INTEGER NOT NULL)",
    );
    this.sql.exec("INSERT OR IGNORE INTO notify_meta (id, seq) VALUES (1, 0)");
    // Hibernation heartbeat: exact ping answered without waking the
    // DO. Guarded so unit tests can inject fakes (Node has neither
    // global); production Cloudflare provides both.
    if (typeof this.ctx.setWebSocketAutoResponse === "function" &&
        typeof WebSocketRequestResponsePair !== "undefined") {
      this.ctx.setWebSocketAutoResponse(
        new WebSocketRequestResponsePair(NOTIFY_PING, NOTIFY_PONG));
    }
  }

  async fetch(request) {
    const url = new URL(request.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";
    if (request.method === "POST" && path === "/internal/broadcast") {
      // Binding-private path: only the Worker holding NOTIFY_DO can
      // call it. The body is pinned to the single event type so this
      // endpoint can never grow into a general message relay.
      let body = null;
      try { body = await request.json(); } catch { /* handled below */ }
      if (!body || typeof body !== "object" || Array.isArray(body) ||
          Object.keys(body).length !== 1 || body.type !== "work_available")
        return jsonResponse(400, { error: { code: "invalid_request" } });
      const out = this.broadcastWorkAvailable();
      return jsonResponse(200, out);
    }
    if (request.method === "GET" && path === "/v1/operator/notify")
      return this.acceptWatcher(request);
    return jsonResponse(404, { error: { code: "not_found" } });
  }

  acceptWatcher(request) {
    // Defense in depth: the Worker already gates on NOTIFY_ENABLED
    // and operator auth before forwarding; re-checking the switch
    // here means a misrouted upgrade still cannot subscribe while
    // notifications are off.
    if (this.env.NOTIFY_ENABLED !== "1")
      return jsonResponse(404, { error: { code: "not_found" } });
    if ((request.headers.get("upgrade") ?? "").toLowerCase() !== "websocket")
      return jsonResponse(426, { error: { code: "upgrade_required" } });
    if (this.ctx.getWebSockets().length >= NOTIFY_MAX_CONNECTIONS)
      return jsonResponse(429, { error: { code: "rate_limited" } });
    const pair = new WebSocketPair();
    const [client, server] = [pair[0], pair[1]];
    this.ctx.acceptWebSocket(server);
    this.touch(server, Date.now());
    this.scheduleAlarm();
    try {
      return new Response(null, { status: 101, webSocket: client });
    } catch {
      // Non-Cloudflare runtimes (unit tests) reject status 101 in
      // the Response constructor; Cloudflare always takes the path
      // above. The fallback keeps the same shape for assertions.
      return { status: 101, webSocket: client, headers: new Headers() };
    }
  }

  /** Broadcast one work_available event to every watcher. Each send
   *  is isolated: a dead connection is closed and never blocks or
   *  fails delivery to the others. Returns { seq, delivered }. */
  broadcastWorkAvailable(nowMs = Date.now()) {
    // Atomic increment-and-read: concurrent broadcasts can neither
    // reuse nor reorder a seq. A broadcast with zero watchers still
    // consumes a seq; the gap is how a reconnecting watcher knows
    // it may have missed work (it reconciles regardless).
    const seq = this.ctx.storage.transactionSync(() => {
      this.sql.exec("UPDATE notify_meta SET seq = seq + 1 WHERE id = 1");
      const rows = this.sql.exec("SELECT seq FROM notify_meta WHERE id = 1").toArray();
      return rows[0].seq;
    });
    // Payload pinned to exactly these three fields: no task id, no
    // status, no photo or item detail. sentAt lets the watcher
    // measure push latency without learning anything about the job.
    const payload = JSON.stringify({
      type: "work_available",
      seq,
      sentAt: new Date(nowMs).toISOString(),
    });
    let delivered = 0;
    for (const ws of this.ctx.getWebSockets()) {
      try {
        ws.send(payload);
        delivered++;
        this.touch(ws, nowMs);
      } catch {
        try { ws.close(1011, "send failed"); } catch { /* already gone */ }
      }
    }
    return { seq, delivered };
  }

  webSocketMessage(ws, message) {
    this.touch(ws, Date.now());
    // Verbatim NOTIFY_PING is answered by the auto-response and
    // never reaches here; answer the near-miss shapes too so a
    // client with different JSON spacing still gets its pong.
    let isPing = message === "ping";
    if (!isPing && typeof message === "string") {
      try { isPing = JSON.parse(message)?.type === "ping"; } catch { /* ignore */ }
    }
    if (isPing) {
      try { ws.send(NOTIFY_PONG); } catch { /* close path handles it */ }
    }
    // Every other client message is ignored by design: watchers
    // receive wake-ups, they do not publish.
  }

  webSocketClose(ws) {
    try { ws.close(); } catch { /* already closed */ }
  }

  webSocketError(ws) {
    try { ws.close(1011, "websocket error"); } catch { /* already gone */ }
  }

  async alarm(nowMs = Date.now()) {
    let remaining = 0;
    for (const ws of this.ctx.getWebSockets()) {
      let lastSeen = null;
      try { lastSeen = ws.deserializeAttachment()?.lastSeen ?? null; }
      catch { lastSeen = null; }
      if (typeof lastSeen !== "number" || nowMs - lastSeen > NOTIFY_IDLE_MS) {
        try { ws.close(1001, "idle"); } catch { /* already gone */ }
      } else {
        remaining++;
      }
    }
    if (remaining > 0) this.scheduleAlarm(nowMs);
  }

  touch(ws, nowMs) {
    try { ws.serializeAttachment({ lastSeen: nowMs }); } catch { /* fake/closed */ }
  }

  scheduleAlarm(fromMs = Date.now()) {
    try {
      this.ctx.storage.setAlarm(fromMs + NOTIFY_ALARM_MS);
    } catch { /* alarms unavailable in unit fakes; cleanup is best-effort */ }
  }
}

/** Build the Worker-side notifier from env, or null when
 *  notifications are off or the binding is absent. Null is the
 *  normal pre-rollout state: no endpoint, no broadcasts, queue
 *  behaviour unchanged. Never reuse QUEUE_DO here (storage switch). */
export function notifyFromEnv(env) {
  if (env?.NOTIFY_ENABLED !== "1" || !env?.NOTIFY_DO) return null;
  const stub = env.NOTIFY_DO.get(
    env.NOTIFY_DO.idFromName(NOTIFY_SINGLETON_NAME));
  return {
    // Forward the upgrade without the operator credential: auth was
    // already decided in the Worker and the DO needs no token. The
    // query string is dropped too, so a credential smuggled into
    // the URL (?token=...) never reaches the DO or its logs.
    upgrade(request) {
      const url = new URL(request.url);
      url.search = "";
      url.hash = "";
      // Forward with the original request as init (#497): the
      // WebSocket upgrade semantics Cloudflare attaches to the
      // incoming request do not survive a hand-built
      // { method, headers } copy — the DO then sees a plain GET
      // and the real-environment handshake 500s, while Node fakes
      // stay green. Building from the original request preserves
      // the upgrade; only the credential and query are stripped.
      const forwarded = new Request(url, request);
      forwarded.headers.delete("authorization");
      return stub.fetch(forwarded);
    },
    async broadcast() {
      const response = await stub.fetch(new Request(
        "https://notify.internal/internal/broadcast", {
          method: "POST",
          headers: { "content-type": "application/json" },
          body: JSON.stringify({ type: "work_available" }),
        }));
      if (!response.ok)
        throw new Error(`notify DO broadcast failed: ${response.status}`);
      return response.json().catch(() => null);
    },
  };
}
