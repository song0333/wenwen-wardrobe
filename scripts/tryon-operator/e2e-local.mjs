#!/usr/bin/env node
// Local end-to-end verification for the try-on operator CLI (#266).
//
// Boots the real Workers handler (PR #273) on a MemoryStore behind a
// loopback HTTP server, then drives the real CLI as a subprocess through
// the full circle: create -> list -> claim -> download -> result ->
// download result -> ack -> deletion audit. Also covers the fail path,
// claim-next + renew (#444 slice A), the cancel race, and HTTPS
// enforcement negatives.
//
// This is local verification only: no Cloudflare, no deployment, no real
// photos (synthetic magic-byte payloads), no friend upload. Tokens are
// generated per run and passed to the CLI via environment only; the
// harness asserts they (and claimId) never appear in CLI output.
//
// Run: node scripts/tryon-operator/e2e-local.mjs
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { createHash, randomBytes } from "node:crypto";
import {
  existsSync, lstatSync, mkdirSync, mkdtempSync, readFileSync,
  readdirSync, rmSync, statSync, symlinkSync, writeFileSync,
} from "node:fs";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import { createHandler } from "../../workers/tryon-queue/src/index.js";
import { MemoryStore } from "../../workers/tryon-queue/src/store.js";

const HERE = dirname(fileURLToPath(import.meta.url));
const CLI = join(HERE, "tryon-operator.mjs");
const sha = (bytes) => createHash("sha256").update(bytes).digest("hex");
const png = (tag) => new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, ...new TextEncoder().encode(tag)]);
const jpeg = (tag) => new Uint8Array([0xff, 0xd8, 0xff, 0xe0, ...new TextEncoder().encode(tag)]);
const webp = (tag) => new Uint8Array([
  ...new TextEncoder().encode("RIFF"), 0, 0, 0, 0,
  ...new TextEncoder().encode("WEBP"), ...new TextEncoder().encode(tag),
]);

let step = 0;
function pass(name) {
  step += 1;
  console.log(`PASS ${step}. ${name}`);
}

async function main() {
  const appToken = randomBytes(24).toString("hex");
  const operatorToken = randomBytes(24).toString("hex");
  const store = new MemoryStore();
  const logs = [];
  const handler = createHandler({
    store,
    env: { APP_TOKEN: appToken, OPERATOR_TOKEN: operatorToken },
    log: (event, record) => logs.push({ event, id: record.id, status: record.status }),
  });
  const server = createServer(async (req, res) => {
    try {
      const chunks = [];
      for await (const chunk of req) chunks.push(chunk);
      const body = Buffer.concat(chunks);
      const request = new Request(`http://127.0.0.1${req.url}`, {
        method: req.method,
        headers: req.headers,
        body: ["GET", "HEAD"].includes(req.method) ? undefined : body,
      });
      const response = await handler(request);
      res.writeHead(response.status, Object.fromEntries(response.headers));
      res.end(Buffer.from(await response.arrayBuffer()));
    } catch (e) {
      res.writeHead(500).end(String(e));
    }
  });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const base = `http://127.0.0.1:${server.address().port}`;
  const work = mkdtempSync(join(tmpdir(), "tryon-operator-e2e-"));
  const stateDir = join(work, "state");
  const cliOutputs = [];

  // Async spawn: the queue server lives in this process, so a blocking
  // spawnSync would deadlock the event loop and starve the server.
  function cli(args, envExtra = {}) {
    return new Promise((resolvePromise, rejectPromise) => {
      const child = spawn(process.execPath, [CLI, ...args], {
        env: {
          ...process.env,
          TRYON_QUEUE_BASE: base,
          TRYON_OPERATOR_TOKEN: operatorToken,
          TRYON_ALLOW_LOCAL_HTTP: "1",
          TRYON_OPERATOR_STATE_DIR: stateDir,
          ...envExtra,
        },
      });
      let stdout = "";
      let stderr = "";
      child.stdout.on("data", (d) => { stdout += d; });
      child.stderr.on("data", (d) => { stderr += d; });
      child.on("error", rejectPromise);
      child.on("close", (status) => {
        cliOutputs.push(stdout + stderr);
        resolvePromise({ status, stdout, stderr });
      });
    });
  }
  async function cliOk(args, envExtra) {
    const result = await cli(args, envExtra);
    assert.equal(result.status, 0, `cli ${args.join(" ")} failed: ${result.stderr}`);
    return result;
  }
  const deviceId = "device-e2e-0123456789abcdef";
  const deviceCredential = "device-credential-e2e-0123456789";
  async function app(path, { method = "GET", body } = {}) {
    return fetch(base + path, {
      method,
      headers: {
        authorization: `Bearer ${appToken}`,
        "x-device-id": deviceId,
        "x-device-credential": deviceCredential,
      },
      body,
    });
  }
  // Device credential enrollment (P0): the App side binds its own
  // random credential to the deviceId before any consent/job call.
  const enrolled = await app("/v1/devices/enroll", {
    method: "POST",
    body: JSON.stringify({ deviceId }),
  });
  assert.equal(enrolled.status, 200, await enrolled.clone().text());
  async function createRequest(id, personTag, itemTag) {
    const person = png(personTag);
    const item = jpeg(itemTag);
    const form = new FormData();
    form.set("meta", JSON.stringify({
      id, outfitId: "outfit-e2e", schemaVersion: 2,
      deviceId, consentVersion: 1,
      photos: [
        { field: "photo0", role: "person", sha256: sha(person) },
        { field: "photo1", role: "item", sha256: sha(item) },
      ],
    }));
    form.set("photo0", new Blob([person], { type: "image/png" }), "photo0.png");
    form.set("photo1", new Blob([item], { type: "image/jpeg" }), "photo1.jpg");
    const res = await app("/v1/requests", { method: "POST", body: form });
    assert.equal(res.status, 201, await res.clone().text());
    return { person, item };
  }
  async function appStatus(id) {
    const res = await app(`/v1/requests/${id}`);
    assert.equal(res.status, 200);
    return (await res.json()).status;
  }

  try {
    // ------------------------------------------------ happy circle
    const id = "tryon-0000e2e1";
    const { person, item } = await createRequest(id, "person-a", "item-a");
    assert.equal(await appStatus(id), "queued");
    assert.equal(store.objects.size, 2);
    pass("App 建请求入队，队列存 2 个输入对象");

    const listed = await cliOk(["list"]);
    assert.ok(listed.stdout.includes(id));
    pass("CLI list 看到排队请求");

    await cliOk(["claim", id]);
    const stateFile = join(stateDir, `${id}.json`);
    assert.ok(existsSync(stateFile));
    assert.equal(statSync(stateFile).mode & 0o777, 0o600);
    const state = JSON.parse(readFileSync(stateFile, "utf8"));
    assert.ok(state.claimId);
    assert.equal(await appStatus(id), "claimed");
    pass("CLI claim 成功，claimId 保管在 0600 状态文件");

    const again = await cliOk(["claim", id]);
    assert.ok(again.stdout.includes("已在本机领取"));
    pass("重复 claim 本机短路，不重复调用服务端");

    await cliOk(["download", id]);
    const photoDir = join(stateDir, id);
    const files = readdirSync(photoDir).sort();
    assert.deepEqual(files, ["input-0-person.png", "input-1-item.jpg"]);
    assert.equal(sha(readFileSync(join(photoDir, files[0]))), sha(person));
    assert.equal(sha(readFileSync(join(photoDir, files[1]))), sha(item));
    assert.equal(statSync(join(photoDir, files[0])).mode & 0o777, 0o600);
    pass("CLI download 两张输入，哈希与清单一致，文件 0600");

    const resultBytes = webp("result-a");
    const resultFile = join(work, `${id}-result.webp`);
    writeFileSync(resultFile, resultBytes);
    await cliOk(["result", id, resultFile, "--cleanup-result"]);
    assert.equal(await appStatus(id), "result_ready");
    assert.ok(!existsSync(photoDir), "local inputs deleted");
    assert.ok(!existsSync(stateFile), "local state deleted");
    assert.ok(!existsSync(resultFile), "result copy deleted");
    assert.equal(store.objects.size, 1, "only result object remains");
    pass("CLI result 回传成功，本地输入/状态/结果副本全删，队列只剩结果对象");

    const download = await app(`/v1/requests/${id}/result`);
    assert.equal(download.status, 200);
    const downloaded = new Uint8Array(await download.arrayBuffer());
    assert.equal(sha(downloaded), sha(resultBytes));
    assert.equal(download.headers.get("x-content-sha256"), sha(resultBytes));
    const ack = await app(`/v1/requests/${id}/ack`, { method: "POST" });
    assert.equal(ack.status, 200);
    assert.equal(await appStatus(id), "done");
    pass("App 下载结果哈希一致，ack 后 done");

    const record = await store.get(id);
    assert.equal(store.objects.size, 0, "all objects deleted");
    assert.deepEqual(record.inputs, []);
    assert.equal(record.result.key, null);
    assert.deepEqual(record.pendingDeleteKeys ?? [], []);
    assert.equal(record.claimId, null);
    const events = logs.filter((l) => l.id === id).map((l) => l.event);
    assert.deepEqual(events, ["queued", "claimed", "result_ready", "done"]);
    pass("删除审计：对象全删、记录无残留键、事件序列完整");

    // ------------------------------------------------ fail path
    const failId = "tryon-0000e2e2";
    await createRequest(failId, "person-b", "item-b");
    await cliOk(["claim", failId]);
    await cliOk(["download", failId]);
    await cliOk(["fail", failId, "--reason", "单品照看不清，这次没生成成功，可以重拍后再发"]);
    assert.equal(await appStatus(failId), "failed");
    assert.equal(store.objects.size, 0);
    assert.ok(!existsSync(join(stateDir, failId)));
    assert.ok(!existsSync(join(stateDir, `${failId}.json`)));
    pass("fail 路径：状态 failed，队列与本地照片全删");

    // -------------------------------------- claim-next + renew (#444)
    const emptyNext = await cliOk(["claim-next"]);
    assert.ok(emptyNext.stdout.includes("队列为空"));
    pass("claim-next 空队列正常返回，不报错");

    const nextId = "tryon-0000e2ec";
    await createRequest(nextId, "person-d", "item-d");
    const nextOut = await cliOk(["claim-next"]);
    assert.ok(nextOut.stdout.includes(nextId));
    const nextStateFile = join(stateDir, `${nextId}.json`);
    const nextState = JSON.parse(readFileSync(nextStateFile, "utf8"));
    assert.ok(nextState.claimId);
    assert.equal(await appStatus(nextId), "claimed");
    pass("claim-next 原子领取最旧排队请求，claimId 保管在状态文件");

    await new Promise((r) => setTimeout(r, 20));
    const renewOut = await cliOk(["renew", nextId]);
    assert.ok(renewOut.stdout.includes("已续租"));
    const renewedState = JSON.parse(readFileSync(nextStateFile, "utf8"));
    assert.ok(Date.parse(renewedState.leaseExpiresAt) >
      Date.parse(nextState.leaseExpiresAt), "lease extended in state file");
    assert.equal(renewedState.claimId, nextState.claimId,
      "renewal keeps the same claim generation");
    pass("renew 续租成功，新租约写回状态文件，claimId 不变");

    await cliOk(["fail", nextId, "--reason", "本地验证收尾，标记失败清照片"]);
    assert.equal(await appStatus(nextId), "failed");
    assert.equal(store.objects.size, 0);
    pass("claim-next 领取的请求可正常 fail 清理");

    // ------------------------------------------------ cancel race
    const cancelId = "tryon-0000e2e3";
    await createRequest(cancelId, "person-c", "item-c");
    await cliOk(["claim", cancelId]);
    await cliOk(["download", cancelId]);
    const cancel = await app(`/v1/requests/${cancelId}/cancel`, { method: "POST" });
    assert.equal(cancel.status, 200);
    const lateFile = join(work, `${cancelId}-result.webp`);
    writeFileSync(lateFile, webp("late"));
    const late = await cli(["result", cancelId, lateFile]);
    assert.equal(late.status, 3, `expected conflict exit 3, got ${late.status}: ${late.stderr}`);
    await cliOk(["cleanup", cancelId]);
    assert.ok(!existsSync(join(stateDir, cancelId)));
    assert.ok(!existsSync(join(stateDir, `${cancelId}.json`)));
    assert.equal(store.objects.size, 0);
    pass("取消竞态：迟到回传 409 退出码 3，cleanup 删本地，对象全删");

    // ------------------------------------------------ negatives
    const noSwitch = await cli(["list"], { TRYON_ALLOW_LOCAL_HTTP: "" });
    assert.equal(noSwitch.status, 1);
    assert.ok(noSwitch.stderr.includes("TRYON_ALLOW_LOCAL_HTTP"));
    const remoteHttp = await cli(["list"], { TRYON_QUEUE_BASE: "http://queue.example.com" });
    assert.equal(remoteHttp.status, 1);
    assert.ok(remoteHttp.stderr.includes("HTTPS"));
    const noToken = await cli(["list"], { TRYON_OPERATOR_TOKEN: "" });
    assert.equal(noToken.status, 1);
    const argvToken = await cli(["list", "--token", "x"]);
    assert.equal(argvToken.status, 1);
    pass("负例：localhost HTTP 无显式开关拒绝、远程 HTTP 拒绝、无令牌拒绝、argv 传令牌拒绝");

    const repoId = "tryon-0000e2e4";
    await createRequest(repoId, "person-d", "item-d");
    await cliOk(["claim", repoId]);
    const repoDir = await cli(["download", repoId, "--dir", HERE]);
    assert.equal(repoDir.status, 1);
    assert.ok(repoDir.stderr.includes("git 仓库"));
    await cliOk(["fail", repoId, "--reason", "本地验证结束，清理演示请求"]);
    assert.equal(store.objects.size, 0);
    pass("负例：已领取状态下下载到仓库目录仍被拒，演示请求已清理");

    const stateInRepo = join(HERE, "state-should-not-exist");
    const guardId = "tryon-0000e2e5";
    await createRequest(guardId, "person-e", "item-e");
    const guarded = await cli(["claim", guardId], { TRYON_OPERATOR_STATE_DIR: stateInRepo });
    const leaked = existsSync(stateInRepo);
    if (leaked) rmSync(stateInRepo, { recursive: true, force: true });
    assert.equal(guarded.status, 1);
    assert.ok(guarded.stderr.includes("git 仓库"));
    assert.equal(leaked, false, "no state written inside repo");
    assert.equal(await appStatus(guardId), "queued", "claim refused before server call");
    await cliOk(["claim", guardId]);
    await cliOk(["fail", guardId, "--reason", "本地验证结束，清理演示请求"]);
    assert.equal(store.objects.size, 0);
    pass("负例：状态目录在仓库内时 claim 在调用服务端前被拒，claimId 不落仓库");

    const linkState = join(work, "link-to-repo-state");
    symlinkSync(HERE, linkState);
    const linkId = "tryon-0000e2e6";
    await createRequest(linkId, "person-f", "item-f");
    const linkGuarded = await cli(["claim", linkId], { TRYON_OPERATOR_STATE_DIR: linkState });
    assert.equal(linkGuarded.status, 1);
    assert.ok(linkGuarded.stderr.includes("git 仓库"));
    assert.equal(await appStatus(linkId), "queued", "symlink claim refused before server call");
    await cliOk(["claim", linkId]);
    await cliOk(["fail", linkId, "--reason", "本地验证结束，清理演示请求"]);
    assert.equal(store.objects.size, 0);
    pass("负例：状态目录是仓库外符号链接指向仓库内时同样被拒");

    // File-level symlink: download dir outside the repo, but the target
    // filename inside it is a symlink into the repo. Writing must not
    // follow it; the link itself is replaced by a regular file.
    const fileLinkId = "tryon-0000e2e7";
    const { person: fileLinkPerson } = await createRequest(fileLinkId, "person-g", "item-g");
    await cliOk(["claim", fileLinkId]);
    const customDir = join(work, "custom-download");
    mkdirSync(customDir);
    const repoTarget = join(HERE, "symlink-target-should-not-exist.png");
    symlinkSync(repoTarget, join(customDir, "input-0-person.png"));
    await cliOk(["download", fileLinkId, "--dir", customDir]);
    const landedInRepo = existsSync(repoTarget);
    if (landedInRepo) rmSync(repoTarget, { force: true });
    assert.equal(landedInRepo, false, "photo bytes must not follow file symlink into repo");
    const landed = join(customDir, "input-0-person.png");
    assert.equal(lstatSync(landed).isSymbolicLink(), false);
    assert.equal(sha(readFileSync(landed)), sha(fileLinkPerson));
    await cliOk(["fail", fileLinkId, "--reason", "本地验证结束，清理演示请求"]);
    assert.equal(existsSync(landed), false, "custom-dir downloads cleaned on fail");
    assert.equal(store.objects.size, 0);
    pass("负例：下载文件名是符号链接指向仓库时不跟随写入，链接被普通文件替代");

    // Mid-download failure: first input lands in a custom dir, second
    // input object is gone server-side. The landed file must be rolled
    // back, not left unregistered in the custom dir.
    const partialId = "tryon-0000e2e8";
    await createRequest(partialId, "person-h", "item-h");
    await cliOk(["claim", partialId]);
    const partialDir = join(work, "partial-download");
    mkdirSync(partialDir);
    const partialRecord = await store.get(partialId);
    store.objects.delete(partialRecord.inputs[1].key);
    const partial = await cli(["download", partialId, "--dir", partialDir]);
    assert.notEqual(partial.status, 0);
    assert.deepEqual(readdirSync(partialDir), [], "half-downloaded photos rolled back");
    await cliOk(["fail", partialId, "--reason", "本地验证结束，清理演示请求"]);
    assert.equal(store.objects.size, 0);
    pass("负例：自定义目录下载中途失败时已落地照片回滚删除，不留残留");

    // Lease expiry + re-claim: previous round downloaded to a custom
    // dir. Re-claiming must delete those old photos before overwriting
    // state, or their paths are lost and cleanup can never find them.
    const reclaimId = "tryon-0000e2e9";
    await createRequest(reclaimId, "person-i", "item-i");
    await cliOk(["claim", reclaimId]);
    const reclaimDir = join(work, "reclaim-download");
    mkdirSync(reclaimDir);
    await cliOk(["download", reclaimId, "--dir", reclaimDir]);
    assert.equal(readdirSync(reclaimDir).length, 2);
    // Expire the lease on both sides (server record + local state).
    store.records.get(reclaimId).leaseExpiresAt = Date.now() - 1000;
    const reclaimStateFile = join(stateDir, `${reclaimId}.json`);
    const reclaimState = JSON.parse(readFileSync(reclaimStateFile, "utf8"));
    reclaimState.leaseExpiresAt = new Date(Date.now() - 1000).toISOString();
    writeFileSync(reclaimStateFile, JSON.stringify(reclaimState));
    await cliOk(["claim", reclaimId]);
    assert.deepEqual(readdirSync(reclaimDir), [], "old custom-dir photos deleted on re-claim");
    assert.equal(await appStatus(reclaimId), "claimed");
    await cliOk(["fail", reclaimId, "--reason", "本地验证结束，清理演示请求"]);
    assert.equal(store.objects.size, 0);
    pass("负例：租约到期重领成功后删除旧一轮自定义目录照片，不留孤儿");

    // Re-claim refused (local lease looks expired, server lease still
    // valid): old photos and state must stay registered for cleanup.
    const refusedId = "tryon-0000e2ea";
    await createRequest(refusedId, "person-j", "item-j");
    await cliOk(["claim", refusedId]);
    const refusedDir = join(work, "refused-download");
    mkdirSync(refusedDir);
    await cliOk(["download", refusedId, "--dir", refusedDir]);
    const refusedStateFile = join(stateDir, `${refusedId}.json`);
    const refusedState = JSON.parse(readFileSync(refusedStateFile, "utf8"));
    refusedState.leaseExpiresAt = new Date(Date.now() - 1000).toISOString();
    writeFileSync(refusedStateFile, JSON.stringify(refusedState));
    const refused = await cli(["claim", refusedId]);
    assert.equal(refused.status, 3);
    assert.equal(readdirSync(refusedDir).length, 2, "old photos kept when re-claim refused");
    await cliOk(["cleanup", refusedId]);
    assert.deepEqual(readdirSync(refusedDir), [], "cleanup still finds registered photos");
    const refusedCancel = await app(`/v1/requests/${refusedId}/cancel`, { method: "POST" });
    assert.equal(refusedCancel.status, 200);
    assert.equal(store.objects.size, 0);
    pass("负例：重领被拒时旧照片与状态保留登记，cleanup 仍可清理");

    // Re-claim succeeds but old-photo cleanup fails (registered path is
    // now a non-empty directory): new claimId must still be saved and
    // the old path stay registered for later deletion.
    const stuckId = "tryon-0000e2eb";
    await createRequest(stuckId, "person-k", "item-k");
    await cliOk(["claim", stuckId]);
    const stuckDir = join(work, "stuck-download");
    mkdirSync(stuckDir);
    await cliOk(["download", stuckId, "--dir", stuckDir]);
    const stuckStateFile = join(stateDir, `${stuckId}.json`);
    const stuckBefore = JSON.parse(readFileSync(stuckStateFile, "utf8"));
    const stuckPath = join(stuckDir, "input-0-person.png");
    rmSync(stuckPath, { force: true });
    mkdirSync(stuckPath);
    writeFileSync(join(stuckPath, "keep.txt"), "x");
    store.records.get(stuckId).leaseExpiresAt = Date.now() - 1000;
    stuckBefore.leaseExpiresAt = new Date(Date.now() - 1000).toISOString();
    writeFileSync(stuckStateFile, JSON.stringify(stuckBefore));
    const stuckClaim = await cliOk(["claim", stuckId]);
    assert.ok(stuckClaim.stderr.includes("清理失败"));
    const stuckAfter = JSON.parse(readFileSync(stuckStateFile, "utf8"));
    assert.ok(stuckAfter.claimId && stuckAfter.claimId !== stuckBefore.claimId);
    assert.ok(stuckAfter.downloaded.some((d) => d.file === stuckPath),
      "old path stays registered after cleanup failure");
    rmSync(stuckPath, { recursive: true, force: true });
    await cliOk(["fail", stuckId, "--reason", "本地验证结束，清理演示请求"]);
    assert.deepEqual(readdirSync(stuckDir), []);
    assert.equal(store.objects.size, 0);
    pass("负例：重领成功但旧照片清理失败时新 claimId 已保管，旧路径保留登记");

    // ------------------------------------------------ secret hygiene
    const allOutput = cliOutputs.join("\n");
    assert.ok(!allOutput.includes(operatorToken), "operator token leaked to CLI output");
    assert.ok(!allOutput.includes(appToken), "app token leaked to CLI output");
    assert.ok(!allOutput.includes(state.claimId), "claimId leaked to CLI output");
    assert.ok(!JSON.stringify(logs).includes(operatorToken));
    pass("密钥卫生：全部 CLI 输出与服务日志不含令牌与 claimId");

    console.log(`\n本地端到端自检全部通过（${step} 项）。未部署 Cloudflare，未用真实照片。`);
  } finally {
    server.close();
    rmSync(work, { recursive: true, force: true });
  }
}

main().catch((e) => {
  console.error(`FAIL: ${e.message}`);
  process.exitCode = 1;
});
