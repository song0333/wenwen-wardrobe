#!/usr/bin/env python3
"""本地预检门禁（Issue #454 PR A）。

非对称双重约束的本地层：推送前在 tona（或本地）对当前确切 SHA 跑适用
检查，产出绑定 head/base 的 receipt；仓库 CI 仍是最终裁判，receipt 不能
替代远程五项必需检查。判定口径与 .github/workflows/ci.yml 的 Detect
changes 同源：路径分类正则与 CI 一致，改一处须同步另一处。

用法：
  python3 scripts/preflight.py                 # Layer 0 静态预检 + receipt
  python3 scripts/preflight.py --with-gradle   # 追加 Lint + 目标测试（tona）
  python3 scripts/preflight.py --verify-receipt  # pre-push hook 调用
退出码：0 通过；1 阻塞（输出 [BLOCKED] 与分类）；2 用法/环境错误。
"""
import argparse
import hashlib
import json
import os
import re
import shlex
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RECEIPT = ROOT / ".preflight" / "receipt.json"
VERSION = "2"

# 与 ci.yml Detect changes 同口径（改动须两处同步，Issue #454 单一真源目标）
SCREENSHOT_RE = re.compile(
    r"^(app/src/main/|app/src/test/screenshots/"
    r"|app/src/test/java/com/wenwen/wardrobe/.*(Test|Screenshot)"
    r"|visual-baseline/|design-sheets/|assets/"
    r"|docs/pr-evidence/[^/]*-elements-[^/]*\.json$"
    r"|\.github/workflows/|scripts/"
    r"|app/build\.gradle\.kts$|build\.gradle\.kts$|settings\.gradle\.kts$"
    r"|gradle\.properties$|gradle/wrapper/|gradle/libs\.versions\.toml$)")
UI_RE = re.compile(
    r"^(app/src/main/java/com/wenwen/wardrobe/MainActivity\.kt$"
    r"|app/src/main/java/com/wenwen/wardrobe/ui/(today|shuffle|components|theme)/"
    r"|app/src/main/java/com/wenwen/wardrobe/ui/navigation/(WenwenShell|WenwenRoute|RecommendationHost)\.kt$"
    r"|app/src/main/java/com/wenwen/wardrobe/domain/rules/RecommendationRules\.kt$"
    r"|app/src/main/java/com/wenwen/wardrobe/ui/match/MatchModels\.kt$"
    r"|app/src/main/res/(drawable|drawable-nodpi|mipmap-anydpi-v26|values|values-night)/"
    r"|app/src/main/AndroidManifest\.xml$"
    r"|app/build\.gradle\.kts$|build\.gradle\.kts$|settings\.gradle\.kts$"
    r"|gradle\.properties$|gradle/wrapper/gradle-wrapper\.properties$"
    r"|gradle/libs\.versions\.toml$|local-screenshots/"
    r"|scripts/(screenshot-fingerprint|ci-screenshot-compare|make-screenshot-manifest)\.py$)")
NON_CODE_RE = re.compile(
    r"^(docs/|assets/|visual-baseline/|design-sheets/|\.github/"
    r"|\.coderabbit\.yaml$|scripts/|LICENSE$)|\.md$")
HOTSPOT_RE = re.compile(
    r"^(\.github/workflows/|app/src/test/java/com/wenwen/wardrobe/ScreenshotTest\.kt$"
    r"|app/src/test/screenshots/|docs/screenshot-baseline/"
    r"|local-screenshots/manifest\.json$|scripts/(preflight|screenshot-baseline-manifest"
    r"|screenshot-fingerprint|ci-screenshot-compare)\.py$)")


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True,
                          text=True).stdout.strip()


def classify(changed):
    return {
        "screenshot": any(SCREENSHOT_RE.search(p) for p in changed),
        "ui": any(UI_RE.search(p) for p in changed),
        "code": any(not NON_CODE_RE.search(p) for p in changed),
        "hotspot": any(HOTSPOT_RE.search(p) for p in changed),
    }


FALLBACK_TESTS = [
    "com.wenwen.wardrobe.*ControllerTest",
    "com.wenwen.wardrobe.*ScreenTest",
    "com.wenwen.wardrobe.data.*",
    "com.wenwen.wardrobe.domain.*",
    "com.wenwen.wardrobe.update.*",
]


def target_tests(changed):
    """按改动映射目标测试：改测试取类名，改主代码取同名 Test（存在才取），
    映射不到回退包级模式。返回 Gradle --tests 模式列表。"""
    tests_root = ROOT / "app/src/test/java"
    found = []
    for path in changed:
        if not path.endswith(".kt"):
            continue
        if "/src/test/" in path:
            rel = path.split("app/src/test/java/", 1)[-1]
            found.append(rel[:-3].replace("/", "."))
        elif "/src/main/" in path:
            stem = Path(path).stem
            for cand in (f"{stem}Test.kt", f"{stem}ScreenTest.kt"):
                hits = sorted(tests_root.rglob(cand))
                if hits:
                    rel = hits[0].relative_to(tests_root)
                    found.append(str(rel)[:-3].replace("/", "."))
                    break
    return sorted(set(found)) or list(FALLBACK_TESTS)


def anchor_line(head, profile, gradle_required, results):
    def state(name):
        if not gradle_required:
            return "exempt"
        hit = [c for c in results if c["name"] == name]
        return "pass" if hit and hit[0]["ok"] else "missing"
    gradle = "pass" if (state("lintDebug") == "pass"
                        and state("testDebugUnitTest(target)") == "pass") else (
        "exempt" if not gradle_required else "missing")
    return (f"preflight-receipt: head={head} profile={profile} "
            f"gradle={gradle} lint={state('lintDebug')} "
            f"target-tests={state('testDebugUnitTest(target)')}")


def gradle_category(tail, default):
    text = " ".join(tail).lower()
    if any(k in text for k in ("could not resolve", "could not download",
                               "connection", "forcefetch", "compilation error",
                               "compiledebugkotlin", "compiledebugjavawithjavac")):
        return "BUILD_FAILURE"
    return default


def run_check(name, category, cmd, results):
    t0 = time.time()
    try:
        proc = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True)
        out, rc = proc.stdout + proc.stderr, proc.returncode
    except OSError as e:
        out, rc = f"command failed to start: {e}", 127
    ok = rc == 0
    results.append({"name": name, "category": category, "ok": ok,
                    "seconds": round(time.time() - t0, 2),
                    "tail": out.strip().splitlines()[-20:]})
    print(f"  {'PASS' if ok else 'FAIL'} {name} ({results[-1]['seconds']}s)")
    if not ok:
        for line in results[-1]["tail"]:
            print(f"    {line}")
    return ok


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="origin/main")
    ap.add_argument("--with-gradle", action="store_true",
                    help="追加 Lint + 目标测试（tona 上跑；hub 内存小默认不跑）")
    ap.add_argument("--verify-receipt", action="store_true")
    ap.add_argument("--ci-layer0", action="store_true",
                    help="CI 静态层调用：CI 自身跑 Lint/Test job，此处只验 Layer 0 分类与四件套，不要求本地 gradle receipt")
    ap.add_argument("--allow-dirty", action="store_true",
                    help="允许工作区有未提交改动（仅本地试跑，receipt 标 dirty）")
    args = ap.parse_args()

    head = git("rev-parse", "HEAD")
    if args.verify_receipt:
        return verify_receipt(head)

    base = git("rev-parse", args.base)
    if not base:
        print(f"[BLOCKED] BASE_UNKNOWN: 找不到 base {args.base}，先 git fetch")
        return 1
    changed = [p for p in git("diff", "--name-only", f"{base}...{head}").splitlines() if p]
    dirty = [p for p in git("status", "--porcelain").splitlines()
             if p and ".preflight/" not in p]
    scope = classify(changed)
    profile = ("hotspot-full" if scope["hotspot"] else
               "screenshot" if scope["screenshot"] else
               "code" if scope["code"] else "docs")
    print(f"preflight head={head[:12]} base={base[:12]} profile={profile} "
          f"changed={len(changed)} scope={scope}")

    results, blocked = [], []
    if dirty and not args.allow_dirty:
        blocked.append(("HEAD_CHANGED", f"工作区有 {len(dirty)} 处未提交改动，"
                        "receipt 无法绑定确切 SHA；先提交或 stash"))
    # Layer 0：秒级静态检查，口径与 CI Screenshot tests job 一致
    if not run_check("token-audit", "ASSERTION_FAILURE",
                     ["python3", "scripts/token-audit.py"], results):
        blocked.append(("ASSERTION_FAILURE",
                        "硬编码裸值回潮：ui/theme 外 dp/sp/alpha 须引用令牌，"
                        "例外口径见 docs/TOKEN-AUDIT.md"))
    if scope["screenshot"] or scope["hotspot"]:
        if not run_check("screenshot-baseline-manifest --check", "ARTIFACT_SET",
                         ["python3", "scripts/screenshot-baseline-manifest.py", "--check"], results):
            blocked.append(("ARTIFACT_SET", "四件套不一致：catalog/磁盘PNG/capture引用/manifest "
                            "任一对不上。修复：python3 scripts/screenshot-baseline-manifest.py --write "
                            "后逐张核对差异再提交"))
        if not run_check("test-screenshot-baseline-manifest", "ARTIFACT_SET",
                         ["python3", "scripts/test-screenshot-baseline-manifest.py"], results):
            blocked.append(("ARTIFACT_SET", "截图治理守卫自测失败（版本漂移/阈值/零清单口径），见上方输出"))
        if not run_check("check-screenshot-size", "ARTIFACT_SET",
                         ["python3", "scripts/check-screenshot-size.py"], results):
            blocked.append(("ARTIFACT_SET", "截图尺寸不合规，见上方输出"))
        if not run_check("test-screenshot-fingerprint", "MANIFEST_STALE",
                         ["python3", "scripts/test-screenshot-fingerprint.py"], results):
            blocked.append(("MANIFEST_STALE", "今日页指纹口径自测失败，见上方输出"))
        if not run_check("ci-screenshot-compare", "MANIFEST_STALE",
                         ["python3", "scripts/ci-screenshot-compare.py",
                          "--ui-changed", str(scope["ui"]).lower(),
                          "--base-sha", base], results):
            blocked.append(("MANIFEST_STALE", "本地整屏截图/指纹与基准不一致；UI 改动先用 "
                            "scripts/local-emulator-screenshots.sh 重截并刷 manifest"))
    if any(p.startswith("scripts/") for p in changed):
        py = [str(p) for p in sorted((ROOT / "scripts").glob("*.py"))]
        if not run_check("scripts py_compile", "LINT_FAILURE",
                         ["python3", "-m", "py_compile", *py], results):
            blocked.append(("LINT_FAILURE", "scripts 有 Python 语法错误"))
        if not run_check("test-preflight", "ASSERTION_FAILURE",
                         ["python3", "scripts/test-preflight.py"], results):
            blocked.append(("ASSERTION_FAILURE", "preflight 自测失败"))
        if not run_check("test-compliance-audit", "ASSERTION_FAILURE",
                         ["python3", "scripts/test-compliance-audit.py"], results):
            blocked.append(("ASSERTION_FAILURE", "compliance-audit 自测失败"))
    gradle_required = scope["code"] and not args.ci_layer0
    mapped_tests = target_tests(changed) if gradle_required else []
    if gradle_required and not args.with_gradle:
        blocked.append(("GRADLE_REQUIRED",
                        "代码改动必须推前跑 Lint + 目标测试："
                        "python3 scripts/preflight.py --with-gradle（tona 上跑）；"
                        "docs-only 改动才豁免"))
    if args.with_gradle and scope["code"]:
        # tona 网络受限 wrapper 下载会失败，可用 PREFLIGHT_GRADLE_CMD 指向
        # 本地 gradle + mirror init（2026-12-22 tona 首跑实测）。
        gradle = shlex.split(os.environ.get("PREFLIGHT_GRADLE_CMD", "./gradlew"))
        if not run_check("lintDebug", "LINT_FAILURE",
                         [*gradle, ":app:lintDebug", "--no-daemon"], results):
            blocked.append((gradle_category(results[-1]["tail"], "LINT_FAILURE"), "Lint/构建失败，见上方输出"))
        test_cmd = [*gradle, ":app:testDebugUnitTest"]
        for pat in mapped_tests:
            test_cmd += ["--tests", pat]
        test_cmd.append("--no-daemon")
        print(f"  target tests ({len(mapped_tests)}): {', '.join(mapped_tests)}")
        if not run_check("testDebugUnitTest(target)", "ASSERTION_FAILURE",
                         test_cmd, results):
            blocked.append((gradle_category(results[-1]["tail"], "ASSERTION_FAILURE"), "目标测试失败；断言须随行为同提交更新，构建类失败先修编译/依赖"))

    if not results:
        results.append({"name": "classification", "category": "ARTIFACT_SET",
                        "ok": True, "seconds": 0.0,
                        "tail": [f"profile={profile} 无适用 Layer 0 检查，分类校验通过"]})
    head_after = git("rev-parse", "HEAD")
    if head_after != head:
        blocked.append(("HEAD_CHANGED", f"预检中途 HEAD 变化 {head[:12]} -> {head_after[:12]}，重跑"))

    receipt = {
        "version": VERSION, "head": head, "base": base, "profile": profile,
        "scope": scope, "changed": changed, "dirty": bool(dirty),
        "with_gradle": args.with_gradle, "gradle_required": gradle_required,
        "target_tests": mapped_tests,
        "anchor": anchor_line(head, profile, gradle_required, results),
        "checks": results,
        "blocked": [c for c, _ in blocked],
        "script_sha256": hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
        "created_at": int(time.time()),
    }
    RECEIPT.parent.mkdir(exist_ok=True)
    RECEIPT.write_text(json.dumps(receipt, ensure_ascii=False, indent=2))
    if blocked:
        print("[BLOCKED]")
        for cat, msg in blocked:
            print(f"  {cat}: {msg}")
        print(f"receipt: {RECEIPT}（未通过，不得推送）")
        return 1
    print(f"preflight PASS receipt={RECEIPT}")
    print(receipt["anchor"])
    return 0


def verify_receipt(head):
    if not RECEIPT.exists():
        print("[BLOCKED] RECEIPT_MISSING: 无预检记录，先跑 python3 scripts/preflight.py")
        return 1
    try:
        r = json.loads(RECEIPT.read_text())
    except Exception:
        print("[BLOCKED] RECEIPT_FAILED: receipt 不是合法 JSON，重跑预检")
        return 1
    problems = []
    if r.get("head") != head:
        problems.append(f"receipt 绑 {str(r.get('head'))[:12]}，当前 head {head[:12]}")
    if r.get("version") != VERSION:
        problems.append("receipt version 不符")
    if r.get("script_sha256") != hashlib.sha256(Path(__file__).read_bytes()).hexdigest():
        problems.append("receipt 脚本哈希与当前 preflight.py 不符")
    base = r.get("base") or ""
    if base == head:
        problems.append("receipt base 与 head 相同，无改动范围")
    if not base or subprocess.run(["git", "merge-base", "--is-ancestor", base, head],
                                  cwd=ROOT).returncode != 0:
        problems.append("receipt base 不是 head 的祖先")
    else:
        changed = [x for x in git("diff", "--name-only", f"{base}...{head}").splitlines() if x]
        if r.get("changed") != changed:
            problems.append("receipt 改动范围与 base...head 不符")
        scope = classify(changed)
        profile = ("hotspot-full" if scope["hotspot"] else
                   "screenshot" if scope["screenshot"] else
                   "code" if scope["code"] else "docs")
        if r.get("profile") != profile or r.get("scope") != scope:
            problems.append("receipt profile/scope 与改动分类不符")
    checks = r.get("checks")
    if not checks or not all(c.get("ok") for c in checks):
        problems.append("receipt 检查项缺失或有失败")
    # Issue #480：code 改动必须含 gradle 目标测试通过记录，docs-only 豁免
    try:
        scope_now = classify([x for x in git(
            "diff", "--name-only", f"{base}...{head}").splitlines() if x]) if base else {}
    except Exception:
        scope_now = {}
    if scope_now.get("code"):
        names = {c.get("name"): c.get("ok") for c in (checks or [])}
        if not r.get("with_gradle") or not r.get("gradle_required"):
            problems.append("code 改动 receipt 未跑 --with-gradle（GRADLE_REQUIRED）")
        for need in ("lintDebug", "testDebugUnitTest(target)"):
            if not names.get(need):
                problems.append(f"receipt 缺 {need} 通过记录")
        if not r.get("target_tests"):
            problems.append("receipt 缺 target_tests 映射记录")
    if r.get("blocked") or r.get("dirty"):
        problems.append(f"上次预检未通过 {r.get('blocked')} dirty={r.get('dirty')}")
    if problems:
        print("[BLOCKED] RECEIPT_FAILED: " + "；".join(problems) + "，重跑预检")
        return 1
    print(f"receipt OK head={head[:12]} profile={r['profile']}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
