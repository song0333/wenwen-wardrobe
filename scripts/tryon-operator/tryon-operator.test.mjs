// Unit tests for the operator CLI pure helpers (#266).
// Run: node --test scripts/tryon-operator/tryon-operator.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, mkdirSync, rmSync, symlinkSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import {
  CliError, detectImageType, formatShortCode, isInsideGitWorktree,
  parseArgs, salvageDownloadedPaths, validateBaseUrl,
  validateConfigCodeResponse,
} from "./tryon-operator.mjs";

test("https base accepted and normalized", () => {
  assert.equal(
    validateBaseUrl("https://queue.example.workers.dev/"),
    "https://queue.example.workers.dev");
  assert.equal(
    validateBaseUrl("https://queue.example.com/prefix"),
    "https://queue.example.com/prefix");
});

test("missing base rejected, no default", () => {
  assert.throws(() => validateBaseUrl(""), CliError);
  assert.throws(() => validateBaseUrl(undefined), CliError);
});

test("remote http rejected even with local switch", () => {
  assert.throws(
    () => validateBaseUrl("http://queue.example.com", { allowLocalHttp: true }),
    /HTTPS/);
  assert.throws(
    () => validateBaseUrl("http://192.168.1.10:8787", { allowLocalHttp: true }),
    /HTTPS/);
});

test("loopback http only with explicit switch", () => {
  assert.throws(() => validateBaseUrl("http://127.0.0.1:8787"), /TRYON_ALLOW_LOCAL_HTTP/);
  assert.throws(() => validateBaseUrl("http://localhost:8787"), /TRYON_ALLOW_LOCAL_HTTP/);
  assert.equal(
    validateBaseUrl("http://127.0.0.1:8787", { allowLocalHttp: true }),
    "http://127.0.0.1:8787");
});

test("userinfo, query and fragment rejected", () => {
  assert.throws(() => validateBaseUrl("https://user:pass@queue.example.com"), CliError);
  assert.throws(() => validateBaseUrl("https://queue.example.com/?token=x"), CliError);
  assert.throws(() => validateBaseUrl("https://queue.example.com/#x"), CliError);
});

test("image magic sniffing", () => {
  assert.equal(detectImageType(new Uint8Array([0xff, 0xd8, 0xff, 0xe0])).ext, "jpg");
  assert.equal(
    detectImageType(new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0, 0, 0, 0])).ext, "png");
  const webp = new Uint8Array([
    ...new TextEncoder().encode("RIFF"), 0, 0, 0, 0,
    ...new TextEncoder().encode("WEBP"),
  ]);
  assert.equal(detectImageType(webp).ext, "webp");
  assert.equal(detectImageType(new TextEncoder().encode("not an image")), null);
  assert.equal(detectImageType(new Uint8Array([])), null);
});

test("argv cannot carry token or claimId", () => {
  assert.throws(() => parseArgs(["list", "--token", "x"]), CliError);
  assert.throws(() => parseArgs(["claim", "tryon-00000001", "--claim-id", "x"]), CliError);
  const parsed = parseArgs(["fail", "tryon-00000001", "--reason", "看不清"]);
  assert.equal(parsed.command, "fail");
  assert.equal(parsed.flags.reason, "看不清");
});

test("git worktree detection", () => {
  const root = mkdtempSync(join(tmpdir(), "tryon-operator-test-"));
  try {
    assert.equal(isInsideGitWorktree(root), false);
    mkdirSync(join(root, ".git"));
    mkdirSync(join(root, "sub"));
    assert.equal(isInsideGitWorktree(join(root, "sub")), true);
    // Symlink outside the repo pointing in must also be refused, and a
    // not-yet-existing child of that symlink judged by its real target.
    const outside = mkdtempSync(join(tmpdir(), "tryon-operator-link-"));
    try {
      const link = join(outside, "link-to-repo");
      symlinkSync(join(root, "sub"), link);
      assert.equal(isInsideGitWorktree(link), true);
      assert.equal(isInsideGitWorktree(join(link, "state")), true);
      assert.equal(isInsideGitWorktree(outside), false);
    } finally {
      rmSync(outside, { recursive: true, force: true });
    }
  } finally {
    rmSync(root, { recursive: true, force: true });
  }
});

test("corrupt state salvage keeps custom-dir photo paths deletable", () => {
  const raw = '{"id":"tryon-00000001","claimId":"x","downloaded":[' +
    '{"file":"/tmp/custom/input-0-person.png"},' +
    '{"file":"/tmp/custom/input-1-item.jpg"}]}garbage{';
  assert.deepEqual(salvageDownloadedPaths(raw), [
    { file: "/tmp/custom/input-0-person.png" },
    { file: "/tmp/custom/input-1-item.jpg" },
  ]);
  assert.deepEqual(salvageDownloadedPaths("not json at all"), []);
  assert.deepEqual(salvageDownloadedPaths('{"file":"/tmp/a\\"b.png"}'),
    [{ file: '/tmp/a"b.png' }], "escaped quotes survive salvage");
});

test("config-code helpers: short code grouping and payload validation", () => {
  assert.equal(formatShortCode("12345678"), "1234 5678");
  const qrCode = "A".repeat(22);
  const good = {
    qrCode, shortCode: "12345678",
    qrPayload: `wenwen-tryon://config-code?v=1&c=${qrCode}`,
    expiresAt: "2026-12-30T00:00:00.000Z",
  };
  assert.equal(validateConfigCodeResponse(good), good);
  // A payload carrying a u parameter (or any other host) is refused
  // before anything is printed for the friend.
  assert.throws(() => validateConfigCodeResponse({
    ...good,
    qrPayload: `wenwen-tryon://config-code?v=1&u=https://evil.example&c=${qrCode}`,
  }), CliError);
  assert.throws(() => validateConfigCodeResponse(
    { ...good, shortCode: "1234567" }), CliError);
  assert.throws(() => validateConfigCodeResponse(
    { ...good, qrCode: "short" }), CliError);
  const parsed = parseArgs(["config-code-reset", "--kind", "all"]);
  assert.equal(parsed.command, "config-code-reset");
  assert.equal(parsed.flags.kind, "all");
});
