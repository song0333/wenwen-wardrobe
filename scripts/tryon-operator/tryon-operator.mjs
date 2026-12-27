#!/usr/bin/env node
// Try-on semi-auto queue operator CLI (#261 / #266).
//
// Side-chat claim/download/result/fail tool for the Workers queue merged in
// PR #273. Zero dependencies, Node >= 20 (global fetch/FormData).
//
// Secret handling, by design:
// - The operator token is read ONLY from the TRYON_OPERATOR_TOKEN
//   environment variable. It is never accepted on argv (visible in `ps`),
//   never written to disk, never printed, and never put in a URL.
// - The queue base URL comes from TRYON_QUEUE_BASE, with no default, so a
//   stray run cannot silently talk to a production queue.
// - HTTPS is mandatory. Plain HTTP is accepted only for a loopback host
//   AND only when TRYON_ALLOW_LOCAL_HTTP=1 is set explicitly (local
//   MemoryStore verification); every such run warns on stderr.
// - claimId (the per-claim generation id returned once by claim) is kept
//   in a 0600 state file under the OS temp dir, never printed (not even
//   with --json), and never accepted on argv. Losing the state file means
//   waiting for the lease (10 minutes by default, #444) to expire and
//   the request to re-queue; `renew <id>` extends a live lease.
// - Downloaded input photos live only in the temp state dir (0700/0600),
//   are refused inside any git worktree (photos must not enter the public
//   repo), and are deleted on successful result/fail or via `cleanup`.
// - `config-code <file>` (#645) reads a signed config file (refused
//   inside a git worktree: it carries the App token), asks the Worker
//   for a one-time QR + short code pair and prints them once to this
//   terminal only. Codes are never written to disk by this tool;
//   stdout therefore contains live codes - do not pipe it into logs.
//
// Exit codes: 0 ok, 1 usage/config, 2 network or server error,
// 3 state conflict (already claimed / cancelled / stale claim).
import { createHash } from "node:crypto";
import {
  chmodSync, existsSync, mkdirSync, readFileSync, readdirSync,
  realpathSync, renameSync, rmSync, writeFileSync,
} from "node:fs";
import { tmpdir } from "node:os";
import { basename, dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

export const ID_PATTERN = /^tryon-[0-9a-f]{8}$/;
export const MAX_RESULT_BYTES = 8 * 1024 * 1024;
const LOOPBACK_HOSTS = new Set(["localhost", "127.0.0.1", "::1", "[::1]"]);

export class CliError extends Error {
  constructor(message, exitCode = 1, { retryable = false } = {}) {
    super(message);
    this.exitCode = exitCode;
    this.retryable = retryable;
  }
}

/** Validate the queue base URL. Returns a normalized base string without
 *  trailing slash. Throws CliError on anything unsafe. */
export function validateBaseUrl(raw, { allowLocalHttp = false } = {}) {
  if (!raw || typeof raw !== "string" || raw.trim() === "")
    throw new CliError(
      "未设置 TRYON_QUEUE_BASE。队列地址只从环境变量读，没有默认值；" +
      "部署验证前不要指向任何真实地址。");
  let url;
  try {
    url = new URL(raw.trim());
  } catch {
    throw new CliError("TRYON_QUEUE_BASE 不是合法 URL。");
  }
  if (url.username || url.password)
    throw new CliError("TRYON_QUEUE_BASE 不许带用户名/密码，令牌只走请求头。");
  if (url.search || url.hash)
    throw new CliError("TRYON_QUEUE_BASE 不许带 query 或 fragment。");
  if (url.protocol === "https:") {
    // ok
  } else if (url.protocol === "http:" && LOOPBACK_HOSTS.has(url.hostname)) {
    if (!allowLocalHttp)
      throw new CliError(
        "本地 HTTP 验证例外未开启：确属本机 MemoryStore 验证时，" +
        "显式设置 TRYON_ALLOW_LOCAL_HTTP=1 再跑。真实队列只走 HTTPS。");
  } else {
    throw new CliError(
      "队列地址必须走 HTTPS。HTTP 只允许本机回环地址做本地验证，" +
      "且须显式开启 TRYON_ALLOW_LOCAL_HTTP=1。");
  }
  return url.toString().replace(/\/+$/, "");
}

export function isLocalHttpBase(base) {
  return base.startsWith("http://");
}

/** Sniff webp/jpeg/png by magic bytes, same rule as the Worker. */
export function detectImageType(bytes) {
  if (bytes.length >= 12 &&
      bytes[0] === 0x52 && bytes[1] === 0x49 && bytes[2] === 0x46 && bytes[3] === 0x46 &&
      bytes[8] === 0x57 && bytes[9] === 0x45 && bytes[10] === 0x42 && bytes[11] === 0x50)
    return { contentType: "image/webp", ext: "webp" };
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff)
    return { contentType: "image/jpeg", ext: "jpg" };
  if (bytes.length >= 8 &&
      bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47)
    return { contentType: "image/png", ext: "png" };
  return null;
}

export function sha256Hex(bytes) {
  return createHash("sha256").update(bytes).digest("hex");
}

/** True when `dir` is inside a git worktree (a `.git` entry at or above
 *  it). Downloaded photos are refused there so they cannot be committed
 *  to the public repo by accident. */
function hasGitAncestor(start) {
  let current = start;
  for (;;) {
    if (existsSync(join(current, ".git"))) return true;
    const parent = dirname(current);
    if (parent === current) return false;
    current = parent;
  }
}

/** Resolve symlinks for the deepest existing ancestor, then re-append
 *  the not-yet-existing tail. A state/download dir that is a symlink
 *  into a repo must be judged by where bytes actually land. */
function resolveReal(dir) {
  let current = resolve(dir);
  const tail = [];
  while (!existsSync(current)) {
    tail.unshift(basename(current));
    const parent = dirname(current);
    if (parent === current) break;
    current = parent;
  }
  let real = current;
  try { real = realpathSync(current); } catch { /* keep literal */ }
  return tail.length ? join(real, ...tail) : real;
}

export function isInsideGitWorktree(dir) {
  // Refuse if either the literal path or the symlink-resolved path is
  // inside a worktree: both are ways claimId/photos could reach the repo.
  return hasGitAncestor(resolve(dir)) || hasGitAncestor(resolveReal(dir));
}

export function parseArgs(argv) {
  const [command, ...rest] = argv;
  const positional = [];
  const flags = {};
  for (let i = 0; i < rest.length; i++) {
    const arg = rest[i];
    if (arg === "--json") flags.json = true;
    else if (arg === "--cleanup-result") flags.cleanupResult = true;
    else if (arg === "--expired") flags.expired = true;
    else if (arg === "--reason" || arg === "--dir" || arg === "--kind") {
      const value = rest[++i];
      if (value === undefined) throw new CliError(`${arg} 缺少取值。`);
      flags[arg.slice(2)] = value;
    } else if (arg.startsWith("--")) {
      throw new CliError(`不认识的参数 ${arg}。令牌和 claimId 不许走命令行参数。`);
    } else positional.push(arg);
  }
  return { command, positional, flags };
}

// ------------------------------------------------------------------ state

export function stateDir(env = process.env) {
  return env.TRYON_OPERATOR_STATE_DIR
    ? resolve(env.TRYON_OPERATOR_STATE_DIR)
    : join(tmpdir(), "wenwen-tryon-operator");
}

function ensurePrivateDir(dir) {
  mkdirSync(dir, { recursive: true, mode: 0o700 });
  try { chmodSync(dir, 0o700); } catch { /* best effort on odd fs */ }
}

function stateFile(dir, id) {
  return join(dir, `${id}.json`);
}
function requestDir(dir, id) {
  return join(dir, id);
}

function assertStateDirSafe(dir) {
  // The state file holds claimId. If the state dir were inside a git
  // worktree, claimId could be committed to the public repo by accident,
  // so refuse before any server call (claiming first and failing to save
  // would lose the claimId). cleanup is exempt: deleting must always work.
  if (isInsideGitWorktree(dir))
    throw new CliError(
      "状态目录在 git 仓库内，拒绝写入含 claimId 的状态文件。" +
      "去掉 TRYON_OPERATOR_STATE_DIR 用默认临时目录，或指向仓库外的临时目录。");
}

/** Write bytes to `file` without following a pre-existing symlink at
 *  that path: unlink whatever is there first (a symlink is removed
 *  itself, its target untouched), then create exclusively. Without
 *  this, a planted input-0-person.png symlink in an outside download
 *  dir could redirect photo bytes into the repo despite the dir guard. */
function writeFileNoFollow(file, bytes) {
  rmSync(file, { force: true });
  writeFileSync(file, bytes, { mode: 0o600, flag: "wx" });
  try { chmodSync(file, 0o600); } catch { /* best effort */ }
}

function saveState(dir, state) {
  assertStateDirSafe(dir);
  ensurePrivateDir(dir);
  const file = stateFile(dir, state.id);
  const tmp = `${file}.tmp-${process.pid}`;
  writeFileNoFollow(tmp, JSON.stringify(state, null, 2));
  renameSync(tmp, file);
  try { chmodSync(file, 0o600); } catch { /* best effort */ }
}

/** Best-effort salvage of downloaded-file paths from a corrupt state
 *  file's raw text. The JSON may be unparseable, but the registered
 *  custom --dir photo paths must stay deletable; losing them would
 *  strand photos on disk with no record pointing at them. */
export function salvageDownloadedPaths(raw) {
  const paths = [];
  for (const match of String(raw).matchAll(/"file"\s*:\s*"((?:[^"\\]|\\.)*)"/g)) {
    try {
      const file = JSON.parse(`"${match[1]}"`);
      if (typeof file === "string" && file) paths.push({ file });
    } catch { /* skip unparseable entry */ }
  }
  return paths;
}

function loadState(dir, id) {
  const file = stateFile(dir, id);
  if (!existsSync(file)) return null;
  let state;
  try {
    state = JSON.parse(readFileSync(file, "utf8"));
  } catch {
    throw new CliError(
      `本地状态文件损坏（${file}）。不要猜 claimId；` +
      "等租约到期请求回队后重新领取，或先 cleanup 再等回队。");
  }
  if (state.id !== id || typeof state.claimId !== "string" || !state.claimId)
    throw new CliError("本地状态文件内容不完整，拒绝继续。等租约到期回队后重新领取。");
  return state;
}

/** Delete local temp photos + state for one request. Returns what was
 *  removed, for the operator to eyeball. Never touches the server. */
function cleanupLocal(dir, id) {
  const removed = [];
  // Files downloaded to a custom --dir are recorded in state; delete
  // exactly those files, never the whole custom directory.
  try {
    const raw = readFileSync(stateFile(dir, id), "utf8");
    let downloaded;
    try {
      downloaded = JSON.parse(raw).downloaded ?? [];
    } catch {
      // Corrupt state: salvage registered paths from the raw text so
      // custom --dir photos stay deletable.
      downloaded = salvageDownloadedPaths(raw);
    }
    for (const entry of downloaded) {
      if (entry.file && existsSync(entry.file)) {
        rmSync(entry.file, { force: true });
        removed.push(entry.file);
      }
    }
  } catch { /* no state or unreadable: default dir cleanup below still runs */ }
  const photos = requestDir(dir, id);
  if (existsSync(photos)) {
    rmSync(photos, { recursive: true, force: true });
    removed.push(photos);
  }
  const file = stateFile(dir, id);
  if (existsSync(file)) {
    rmSync(file, { force: true });
    removed.push(file);
  }
  return removed;
}

// ------------------------------------------------------------------- http

function makeClient(env) {
  const token = env.TRYON_OPERATOR_TOKEN;
  if (!token)
    throw new CliError(
      "未设置 TRYON_OPERATOR_TOKEN。令牌只从环境变量读，" +
      "不许写进命令行、聊天记录或仓库。入机方式见 docs/TRYON-OPERATOR-RUNBOOK.md。");
  const base = validateBaseUrl(env.TRYON_QUEUE_BASE, {
    allowLocalHttp: env.TRYON_ALLOW_LOCAL_HTTP === "1",
  });
  if (isLocalHttpBase(base))
    console.error("警告：正在用本机 HTTP 例外访问队列，这只许用于本地验证，真实队列必须走 HTTPS。");

  async function call(path, { method = "GET", headers = {}, body, retry = false } = {}) {
    const attempts = retry ? 3 : 1;
    let lastError;
    for (let attempt = 1; attempt <= attempts; attempt++) {
      let response;
      try {
        response = await fetch(base + path, {
          method,
          headers: { authorization: `Bearer ${token}`, ...headers },
          body,
          redirect: "error",
          signal: AbortSignal.timeout(30_000),
        });
      } catch (e) {
        // Network failure: message may contain the URL (no token in it),
        // never headers. Retry only idempotent calls.
        lastError = new CliError(`连不上队列（${e.cause?.code ?? e.name}）。停领并记录故障，App 侧退回手动队列。`, 2, { retryable: true });
        if (attempt < attempts) await sleep(1000 * 2 ** (attempt - 1));
        continue;
      }
      if (response.status >= 500 && attempt < attempts) {
        await response.arrayBuffer().catch(() => {});
        await sleep(1000 * 2 ** (attempt - 1));
        continue;
      }
      return response;
    }
    throw lastError;
  }

  async function callJson(path, options) {
    const response = await call(path, options);
    const text = await response.text();
    let data = null;
    try { data = JSON.parse(text); } catch { /* handled below */ }
    if (!response.ok) throw serverError(response.status, data);
    if (data === null) throw new CliError("队列返回了非 JSON 响应，停领并记录。", 2);
    return data;
  }

  return { base, call, callJson };
}

function sleep(ms) {
  return new Promise((r) => setTimeout(r, ms));
}

function serverError(status, data) {
  const code = data?.error?.code ?? "unknown";
  const message = data?.error?.message ?? "";
  if (status === 401)
    return new CliError("令牌无效（401）。停领，核对令牌是否已轮换；不要反复重试。", 2);
  if (status === 403)
    return new CliError("令牌越界（403）：旁聊令牌不能冒充 App。停领并核对令牌种类。", 2);
  if (status === 409)
    return new CliError(`状态冲突（409 ${code}）${message ? `：${message}` : ""}。不要强行处理。`, 3);
  if (status === 404)
    return new CliError("请求不存在或照片已删除（404）。", 3);
  if (status === 410)
    return new CliError("请求已过期（410），照片已删。本地临时文件立即 cleanup。", 3);
  if (status === 429)
    return new CliError("请求太密被限流（429），稍后再试。", 2);
  return new CliError(`队列返回 ${status}（${code}）${message ? `：${message}` : ""}。`, 2, { retryable: status >= 500 });
}

function requireId(id) {
  if (!id || !ID_PATTERN.test(id))
    throw new CliError("请求 id 格式不对，应为 tryon- 加 8 位小写十六进制。");
  return id;
}

function print(data, json, human) {
  if (json) console.log(JSON.stringify(data, null, 2));
  else human();
}

// --------------------------------------------------------------- commands

async function cmdList(client, flags) {
  const data = await client.callJson("/v1/operator/queue", { retry: true });
  const requests = (data.requests ?? []).map((r) => ({
    id: r.id,
    status: r.status,
    createdAt: r.createdAt,
    photoCount: r.photoCount,
    outfitId: r.outfitId ?? null,
    inputs: (r.inputs ?? []).map((i) => ({
      index: i.index, role: i.role, size: i.size, contentType: i.contentType,
    })),
    // note is deliberately not printed: list output stays id/status/items.
  }));
  print({ requests }, flags.json, () => {
    if (requests.length === 0) {
      console.log("队列为空，没有排队中的请求。");
      return;
    }
    for (const r of requests) {
      const items = r.inputs.map((i) => `${i.index}:${i.role}`).join(" ");
      console.log(`${r.id}  ${r.status}  入队 ${r.createdAt}  ${r.photoCount} 张  [${items}]`);
    }
    console.log("按入队时间先来先领，一次只领一条，生成完再领下一条。");
  });
}

function probeStateDirWritable(dir) {
  // Probe state-dir writability before claiming: discovering after the
  // server confirms that claimId cannot be saved would lose it for good.
  ensurePrivateDir(dir);
  const probe = join(dir, `.write-probe-${process.pid}`);
  writeFileNoFollow(probe, "");
  rmSync(probe, { force: true });
}

/** Persist a fresh claim response (claim or claim-next) into the
 *  local state file. claimId custody comes before any cleanup of a
 *  previous round's downloads. Returns the saved state. */
function saveClaim(dir, data, existing) {
  const state = {
    id: data.id,
    claimId: data.claimId,
    leaseExpiresAt: data.leaseExpiresAt ?? null,
    claimedAt: data.claimedAt ?? null,
    outfitId: data.outfitId ?? null,
    inputs: (data.inputs ?? []).map((i) => ({
      index: i.index, role: i.role, sha256: i.sha256,
      size: i.size, contentType: i.contentType,
    })),
    // Carry the previous round's downloaded-file registration into the
    // new state first, so old photos stay findable even if deleting
    // them below fails.
    downloaded: existing?.downloaded ?? [],
  };
  saveState(dir, state);
  if (existing) {
    try {
      for (const entry of state.downloaded)
        if (entry.file) rmSync(entry.file, { force: true });
      rmSync(requestDir(dir, state.id), { recursive: true, force: true });
      state.downloaded = [];
      saveState(dir, state);
    } catch {
      // Claim stands and claimId is saved; old paths stay registered in
      // state, so result/fail/cleanup will retry deleting them.
      console.error("警告：已领取且 claimId 已保管，但旧一轮本地照片清理失败，路径已保留登记，回传或标记失败时会自动重试删除。");
    }
  }
  return state;
}

function printClaim(data, state, flags) {
  print({ id: state.id, status: data.status, leaseExpiresAt: state.leaseExpiresAt, inputs: state.inputs },
    flags.json, () => {
      console.log(`已领取 ${state.id}，租约到 ${state.leaseExpiresAt}。claimId 已保管，不打印。`);
      for (const i of state.inputs)
        console.log(`  输入 ${i.index}：${i.role}，${i.size} 字节，${i.contentType}`);
      console.log(`下一步 download ${state.id} 下载照片核对清单；生成慢时每约 3 分钟 renew ${state.id} 续租。生成只在旁聊里做。`);
    });
}

async function cmdClaim(client, dir, id, flags) {
  requireId(id);
  assertStateDirSafe(dir);
  const existing = loadState(dir, id);
  if (existing && existing.leaseExpiresAt &&
      Date.parse(existing.leaseExpiresAt) > Date.now()) {
    print({ id, status: "claimed", leaseExpiresAt: existing.leaseExpiresAt, alreadyHeld: true },
      flags.json, () => {
        console.log(`${id} 已在本机领取，租约到 ${existing.leaseExpiresAt}，claimId 已保管在本地状态文件。`);
        console.log("不要重复领取。直接 download，或生成完后 result / fail。");
      });
    return;
  }
  probeStateDirWritable(dir);
  // No retry: if the claim response is lost, the claimId is unrecoverable
  // and a retry only earns a 409. The lease expires (10 minutes by
  // default) and the request re-queues; the runbook writes this down
  // as the fixed procedure.
  const data = await client.callJson(`/v1/operator/requests/${id}/claim`, { method: "POST" });
  if (!data.claimId)
    throw new CliError("领取响应缺少 claimId，停领并记录，不要继续下载。", 2);
  printClaim(data, saveClaim(dir, { ...data, id }, existing), flags);
}

/** Atomic claim-next (#444): take the oldest claimable queued request
 *  without a list round-trip. Empty queue (204) is a normal answer,
 *  exit 0. No retry, same claimId-loss reasoning as claim. */
async function cmdClaimNext(client, dir, flags) {
  assertStateDirSafe(dir);
  probeStateDirWritable(dir);
  const response = await client.call("/v1/operator/claim-next", { method: "POST" });
  if (response.status === 204) {
    print({ claimed: false }, flags.json, () => {
      console.log("队列为空，没有可领取的请求。");
    });
    return;
  }
  const text = await response.text();
  let data = null;
  try { data = JSON.parse(text); } catch { /* handled below */ }
  if (!response.ok) throw serverError(response.status, data);
  if (!data || !ID_PATTERN.test(data.id ?? "") || !data.claimId)
    throw new CliError("claim-next 响应缺少 id 或 claimId，停领并记录，不要继续下载。", 2);
  // A corrupt previous state file for this id must not lose the fresh
  // claimId: warn and overwrite it (old downloads stay reachable via
  // cleanup <id> on the request dir).
  let existing = null;
  try {
    existing = loadState(dir, data.id);
  } catch {
    // Salvage the old downloaded-file registration from the corrupt
    // file before overwriting it, so saveClaim deletes those photos
    // (including custom --dir ones) instead of stranding them.
    let salvaged = [];
    try {
      salvaged = salvageDownloadedPaths(
        readFileSync(stateFile(dir, data.id), "utf8"));
    } catch { /* unreadable: nothing to salvage */ }
    existing = { downloaded: salvaged };
    console.error(`警告：${data.id} 的旧本地状态文件损坏，已抢救 ${salvaged.length} 处旧照片登记并清理，已用新领取状态覆盖。`);
  }
  printClaim(data, saveClaim(dir, data, existing), flags);
}

/** Extend the live lease (#444). claimId comes from the state file,
 *  never argv; the new expiry is written back to the same file.
 *  Bounded retry is safe: renewing twice only extends further. A 409
 *  means the lease already expired or was superseded: stop, do not
 *  upload a result against this claim. */
async function cmdRenew(client, dir, id, flags) {
  requireId(id);
  const state = loadState(dir, id);
  if (!state)
    throw new CliError(`本机没有 ${id} 的领取状态。先 claim 或 claim-next 再续租，不要猜 claimId。`);
  const data = await client.callJson(`/v1/operator/requests/${id}/renew`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ claimId: state.claimId }),
    retry: true,
  });
  if (!data.leaseExpiresAt)
    throw new CliError("续租响应缺少 leaseExpiresAt，停下核对并记录。", 2);
  state.leaseExpiresAt = data.leaseExpiresAt;
  saveState(dir, state);
  print({ id, status: data.status, leaseExpiresAt: data.leaseExpiresAt }, flags.json, () => {
    console.log(`已续租 ${id}，租约到 ${data.leaseExpiresAt}。`);
  });
}

async function cmdDownload(client, dir, id, flags) {
  requireId(id);
  const state = loadState(dir, id);
  if (!state)
    throw new CliError(`本机没有 ${id} 的领取状态。先 claim；状态文件丢了就等租约到期回队再领，不要猜 claimId。`);
  const inputs = [...state.inputs].sort((a, b) => a.index - b.index);
  const persons = inputs.filter((i) => i.role === "person").length;
  const items = inputs.filter((i) => i.role === "item").length;
  if (persons !== 1 || items < 1)
    throw new CliError(
      `清单不齐：人物照 ${persons} 张、单品照 ${items} 张。不要猜着生成；` +
      "用 fail 标记失败并写明原因，朋友可重新建请求或改走手动。", 3);
  const targetDir = flags.dir ? resolve(flags.dir) : requestDir(dir, id);
  if (isInsideGitWorktree(targetDir))
    throw new CliError("拒绝把照片下载到 git 仓库目录内，照片不许进公开仓库。用默认临时目录。");
  ensurePrivateDir(targetDir);

  const saved = [];
  // Register each landed file in state immediately: if a later input
  // fails, cleanup/fail must still know about the files already on disk
  // (custom --dir files are only reachable through state.downloaded).
  state.downloadDir = targetDir;
  state.downloaded = state.downloaded ?? [];
  try {
  for (const input of inputs) {
    const response = await client.call(
      `/v1/operator/requests/${id}/inputs/${input.index}`,
      { headers: { "x-claim-id": state.claimId }, retry: true });
    if (!response.ok) {
      const data = await response.json().catch(() => null);
      throw serverError(response.status, data);
    }
    const bytes = new Uint8Array(await response.arrayBuffer());
    const digest = sha256Hex(bytes);
    const headerDigest = response.headers.get("x-content-sha256");
    if (digest !== input.sha256 || (headerDigest && headerDigest !== digest))
      throw new CliError(
        `输入 ${input.index} 哈希对不上清单，照片可能损坏。不要生成；` +
        "重试下载一次仍不对就 fail 写明原因。", 2);
    const type = detectImageType(bytes);
    if (!type || type.contentType !== input.contentType)
      throw new CliError(`输入 ${input.index} 文件头与清单类型对不上，不要生成，fail 写明原因。`, 2);
    const file = join(targetDir, `input-${input.index}-${input.role}.${type.ext}`);
    writeFileNoFollow(file, bytes);
    saved.push({ index: input.index, role: input.role, file, size: bytes.length, sha256: digest });
    state.downloaded = [
      ...state.downloaded.filter((d) => d.file !== file),
      { index: input.index, role: input.role, file },
    ];
    saveState(dir, state);
  }
  } catch (e) {
    // Roll back this attempt's landed files so a half-download never
    // leaves unregistered photos behind; earlier registered files from
    // a previous complete download stay tracked for cleanup.
    for (const entry of saved) rmSync(entry.file, { force: true });
    const savedFiles = new Set(saved.map((entry) => entry.file));
    state.downloaded = state.downloaded.filter((d) => !savedFiles.has(d.file));
    try { saveState(dir, state); } catch { /* original error wins */ }
    throw e;
  }
  print({ id, files: saved }, flags.json, () => {
    console.log(`已下载 ${id} 的 ${saved.length} 张输入照片到临时目录（哈希已核对）：`);
    for (const f of saved) console.log(`  ${f.index} ${f.role}  ${f.file}`);
    console.log("照片只用于本次生成，不转发其他服务。回传或失败后本地副本自动删除。");
  });
}

async function cmdResult(client, dir, id, file, flags) {
  requireId(id);
  if (!file) throw new CliError("用法：result <id> <结果图文件> [--cleanup-result]");
  const state = loadState(dir, id);
  if (!state)
    throw new CliError(`本机没有 ${id} 的领取状态，无法回传。等租约到期回队后重新领取生成。`);
  const resultPath = resolve(file);
  if (!existsSync(resultPath)) throw new CliError(`结果图文件不存在：${resultPath}`);
  const bytes = readFileSync(resultPath);
  if (bytes.length === 0) throw new CliError("结果图是空文件，不回传坏图。重新生成或 fail。");
  if (bytes.length > MAX_RESULT_BYTES)
    throw new CliError(`结果图 ${bytes.length} 字节超过 8MB 上限，先压缩再回传。`);
  const type = detectImageType(bytes);
  if (!type)
    throw new CliError("结果图文件头不是 WebP/JPEG/PNG，不回传。重新生成或 fail。");

  // Idempotent for the same claimId + same hash, so bounded retry on
  // network/5xx is safe. A fresh FormData per attempt is required
  // because request bodies are one-shot.
  let data;
  try {
    for (let attempt = 1; ; attempt++) {
      const form = new FormData();
      form.set("result", new Blob([bytes], { type: type.contentType }), `${id}-result.${type.ext}`);
      form.set("sha256", sha256Hex(bytes));
      form.set("claimId", state.claimId);
      try {
        data = await client.callJson(`/v1/operator/requests/${id}/result`, {
          method: "POST", body: form, retry: false,
        });
        break;
      } catch (e) {
        if (!(e instanceof CliError && e.retryable) || attempt >= 3) throw e;
        await sleep(1000 * 2 ** (attempt - 1));
      }
    }
  } catch (e) {
    if (e instanceof CliError && e.exitCode === 3) {
      console.error("回传被拒绝（多半是请求已被取消、过期或租约失效）。本地照片不要留，立即 cleanup。");
    } else {
      console.error("回传结果不明时保留本地状态，用同一张结果图重试回传是幂等的；不要换图重试。");
    }
    throw e;
  }
  if (data.status !== "result_ready")
    throw new CliError(`回传后状态是 ${data.status}，不是 result_ready，停下核对并记录。`, 2);
  const removed = cleanupLocal(dir, id);
  if (flags.cleanupResult) {
    rmSync(resultPath, { force: true });
    removed.push(resultPath);
  }
  print({ id, status: data.status, cleaned: removed }, flags.json, () => {
    console.log(`已回传 ${id}，队列状态 result_ready，输入照片已由队列删除。`);
    console.log(`本地临时文件已删 ${removed.length} 处。${flags.cleanupResult ? "" : "结果图副本还在原处，确认后手动删或下次带 --cleanup-result。"}`);
  });
}

async function cmdFail(client, dir, id, flags) {
  requireId(id);
  const reason = (flags.reason ?? "").trim();
  if (!reason)
    throw new CliError("fail 必须带 --reason，写朋友看得懂的一句话，不带姓名位置等个人信息。");
  if (reason.length > 500) throw new CliError("失败原因最多 500 字。");
  const state = loadState(dir, id);
  if (!state)
    throw new CliError(`本机没有 ${id} 的领取状态。排队中的请求要先 claim 再 fail。`);
  const data = await client.callJson(`/v1/operator/requests/${id}/fail`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ reason, claimId: state.claimId }),
    retry: true,
  });
  if (data.status !== "failed")
    throw new CliError(`标记失败后状态是 ${data.status}，停下核对并记录。`, 2);
  const removed = cleanupLocal(dir, id);
  print({ id, status: data.status, cleaned: removed }, flags.json, () => {
    console.log(`已标记 ${id} 失败，队列照片已删，本地临时文件已删 ${removed.length} 处。`);
  });
}

function cmdCleanup(dir, id, flags) {
  if (flags.expired) {
    const cleaned = [];
    if (existsSync(dir)) {
      for (const name of readdirSync(dir)) {
        if (!name.endsWith(".json")) continue;
        const candidate = name.slice(0, -".json".length);
        if (!ID_PATTERN.test(candidate)) continue;
        let state = null;
        try { state = JSON.parse(readFileSync(join(dir, name), "utf8")); } catch { /* treat as expired */ }
        const lease = state?.leaseExpiresAt ? Date.parse(state.leaseExpiresAt) : 0;
        if (!lease || lease <= Date.now()) cleaned.push(...cleanupLocal(dir, candidate));
      }
    }
    print({ cleaned }, flags.json, () => {
      console.log(cleaned.length
        ? `已清过期本地临时文件 ${cleaned.length} 处。`
        : "没有过期的本地临时文件。");
    });
    return;
  }
  requireId(id);
  const removed = cleanupLocal(dir, id);
  print({ id, cleaned: removed }, flags.json, () => {
    console.log(removed.length
      ? `已删 ${id} 的本地临时照片与状态 ${removed.length} 处。服务端状态不受影响。`
      : `本机没有 ${id} 的临时文件，无需清理。`);
  });
}

export const LONG_CODE_PATTERN = /^[A-Za-z0-9_-]{22}$/;
export const SHORT_CODE_PATTERN = /^[0-9]{8}$/;

/** "12345678" -> "1234 5678" for reading over chat; the App strips
 *  the space again. */
export function formatShortCode(code) {
  return `${code.slice(0, 4)} ${code.slice(4)}`;
}

/** Validate a config-code create response before printing anything:
 *  the QR payload must be exactly the no-u form carrying the same
 *  long code, so a confused or hostile endpoint cannot get this
 *  terminal to display a payload pointing somewhere else. */
export function validateConfigCodeResponse(data) {
  if (!data || !LONG_CODE_PATTERN.test(data.qrCode ?? "") ||
      !SHORT_CODE_PATTERN.test(data.shortCode ?? "") ||
      data.qrPayload !==
        `wenwen-tryon://config-code?v=1&c=${data.qrCode}` ||
      typeof data.expiresAt !== "string" ||
      !Number.isFinite(Date.parse(data.expiresAt)))
    throw new CliError(
      "队列返回的兑换码响应形状不对，停下核对，不要把任何内容发给朋友。", 2);
  return data;
}

/** Apply for a one-time QR + short code pair for a signed config
 *  file (#645). Master operator token only (the Worker refuses
 *  scoped tokens). No retry: a lost response means the pair exists
 *  but was never seen - run the command again, the new application
 *  revokes the unseen pair. Codes print once, to this terminal. */
async function cmdConfigCode(client, file, flags) {
  if (!file) throw new CliError("用法：config-code <签名配置文件>");
  const configPath = resolve(file);
  if (!existsSync(configPath))
    throw new CliError(`配置文件不存在：${configPath}`);
  // Judge by the real target: a symlink outside the repo pointing
  // in must not smuggle a token-bearing config out of the worktree.
  if (isInsideGitWorktree(realpathSync(configPath)))
    throw new CliError(
      "拒绝读取 git 仓库内的配置文件：里面有 App 令牌，不许进公开仓库。" +
      "把配置文件放到仓库外再申请。");
  const bytes = readFileSync(configPath);
  if (bytes.length === 0 || bytes.length > 64 * 1024)
    throw new CliError("配置文件为空或超过 64KB 上限，重新生成配置再申请。");
  let configText;
  try {
    configText = new TextDecoder("utf-8", { fatal: true }).decode(bytes);
  } catch {
    throw new CliError("配置文件不是 UTF-8 文本，重新生成配置再申请。");
  }
  const data = validateConfigCodeResponse(await client.callJson(
    "/v1/operator/config-codes", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ config: configText }),
    }));
  print({
    qrCode: data.qrCode, qrPayload: data.qrPayload,
    shortCode: data.shortCode, expiresAt: data.expiresAt,
  }, flags.json, () => {
    console.log("一次性兑换码已生成，只显示这一次，服务端不存明文码：");
    console.log(`  二维码载荷：${data.qrPayload}`);
    console.log(`  短码：${formatShortCode(data.shortCode)}`);
    console.log(`  过期：${data.expiresAt}`);
    console.log("二维码用载荷生成图片发给朋友，或直接发短码。任一通道兑换成功后另一通道同时失效；重新申请会撤销这一对。不要把本终端输出贴进日志或公开渠道。");
  });
}

/** Reset the redeem rate quota (#645) after guessing spam exhausts
 *  the short-code bucket. Master operator token only. */
async function cmdConfigCodeReset(client, flags) {
  const kind = flags.kind ?? "short";
  if (!["qr", "short", "all"].includes(kind))
    throw new CliError("--kind 只能是 qr、short 或 all。");
  const data = await client.callJson(
    "/v1/operator/config-codes/rate-reset", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ kind }),
    });
  if (data.reset !== true)
    throw new CliError("队列没有确认额度重置，停下核对。", 2);
  print({ reset: true, kind }, flags.json, () => {
    console.log(`已重置 ${kind} 兑换额度（当前分钟与今日桶）。`);
  });
}

const USAGE = `用法（令牌与地址只从环境变量读）：
  TRYON_QUEUE_BASE=https://... TRYON_OPERATOR_TOKEN=... node tryon-operator.mjs <命令>

命令：
  list                              列排队请求（先来先领，一次一条）
  claim <id>                        领取指定请求，claimId 保管在本地状态文件，不打印
  claim-next                        原子领取最旧的排队请求，队列为空正常返回
  renew <id>                        续租（生成慢时每约 3 分钟一次）
  download <id> [--dir <临时目录>]   下载输入照片并核对哈希（拒绝仓库目录）
  result <id> <结果图> [--cleanup-result]  回传结果，成功后删本地输入照片
  fail <id> --reason "一句话原因"     标记失败，删队列与本地照片
  cleanup <id> | cleanup --expired  只删本地临时照片与状态
  config-code <签名配置文件>         申请一次性二维码载荷加短码（主令牌，只显示一次）
  config-code-reset [--kind short|qr|all]  重置兑换限速额度（主令牌，默认 short）

环境变量：TRYON_QUEUE_BASE（必填，无默认）、TRYON_OPERATOR_TOKEN（必填）、
TRYON_ALLOW_LOCAL_HTTP=1（仅本机 HTTP 验证例外）、TRYON_OPERATOR_STATE_DIR（可选）。
规程见 docs/TRYON-OPERATOR-RUNBOOK.md。`;

export async function main(argv = process.argv.slice(2), env = process.env) {
  const { command, positional, flags } = parseArgs(argv);
  const dir = stateDir(env);
  switch (command) {
    case "list": return cmdList(makeClient(env), flags);
    case "claim": return cmdClaim(makeClient(env), dir, positional[0], flags);
    case "claim-next": return cmdClaimNext(makeClient(env), dir, flags);
    case "renew": return cmdRenew(makeClient(env), dir, positional[0], flags);
    case "download": return cmdDownload(makeClient(env), dir, positional[0], flags);
    case "result": return cmdResult(makeClient(env), dir, positional[0], positional[1], flags);
    case "fail": return cmdFail(makeClient(env), dir, positional[0], flags);
    case "cleanup": return cmdCleanup(dir, positional[0], flags);
    case "config-code": return cmdConfigCode(makeClient(env), positional[0], flags);
    case "config-code-reset": return cmdConfigCodeReset(makeClient(env), flags);
    case undefined:
    case "help":
    case "--help":
      console.log(USAGE);
      return;
    default:
      throw new CliError(`不认识的命令 ${command}。\n${USAGE}`);
  }
}

const invokedDirectly = process.argv[1] &&
  resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (invokedDirectly) {
  main().catch((e) => {
    console.error(e instanceof Error ? e.message : String(e));
    process.exitCode = e instanceof CliError ? e.exitCode : 2;
  });
}
