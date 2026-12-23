#!/usr/bin/env python3
"""preflight 自测：分类口径与 receipt 过期拦截（Issue #454）。"""
import importlib.util, json, subprocess, sys
from pathlib import Path
spec = importlib.util.spec_from_file_location("preflight", Path(__file__).parent / "preflight.py")
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
fails = []
def eq(name, got, want):
    if got != want: fails.append(f"{name}: got={got} want={want}")
    else: print(f"PASS {name}")
eq("docs-only", m.classify(["docs/X.md"]), {"screenshot": False, "ui": False, "code": False, "hotspot": False})
eq("ui-today", m.classify(["app/src/main/java/com/wenwen/wardrobe/ui/today/TodayModels.kt"])["ui"], True)
eq("ui-shuffle-today", m.classify(["app/src/main/java/com/wenwen/wardrobe/ui/shuffle/ShuffleScreen.kt"])["ui"], True)
eq("scripts", m.classify(["scripts/foo.py"])["code"], False)
eq("hotspot-manifest", m.classify(["docs/screenshot-baseline/baseline-manifest.json"])["hotspot"], True)
eq("kotlin-code", m.classify(["app/src/main/java/com/wenwen/wardrobe/domain/X.kt"])["code"], True)
# receipt 过期/缺失拦截
orig = m.RECEIPT
import tempfile
with tempfile.TemporaryDirectory() as d:
    m.RECEIPT = Path(d) / "receipt.json"
    eq("receipt-missing", m.verify_receipt("a" * 40), 1)
    m.RECEIPT.write_text(json.dumps({"head": "b" * 40, "blocked": [], "dirty": False, "profile": "code"}))
    eq("receipt-stale", m.verify_receipt("a" * 40), 1)
    m.RECEIPT.write_text(json.dumps({"head": "a" * 40, "blocked": [], "dirty": False, "profile": "code"}))
    eq("receipt-forged", m.verify_receipt("a" * 40), 1)
    import hashlib
    root = Path(__file__).parent.parent
    head = subprocess.run(["git", "rev-parse", "HEAD"], cwd=root,
                          capture_output=True, text=True).stdout.strip()
    base = subprocess.run(["git", "rev-parse", "HEAD^"], cwd=root,
                          capture_output=True, text=True).stdout.strip()
    changed = subprocess.run(["git", "diff", "--name-only", f"{base}...{head}"], cwd=root,
                             capture_output=True, text=True).stdout.split()
    scope = m.classify(changed)
    profile = ("hotspot-full" if scope["hotspot"] else "screenshot" if scope["screenshot"]
               else "code" if scope["code"] else "docs")
    m.RECEIPT.write_text(json.dumps({
        "version": m.VERSION, "head": head, "base": base, "profile": profile,
        "scope": scope, "changed": changed, "dirty": False,
        "with_gradle": True, "gradle_required": scope["code"],
        "target_tests": ["com.wenwen.wardrobe.XTest"],
        "checks": [{"name": "lintDebug", "ok": True},
                   {"name": "testDebugUnitTest(target)", "ok": True}],
        "blocked": [],
        "script_sha256": hashlib.sha256((Path(__file__).parent / "preflight.py").read_bytes()).hexdigest()}))
    eq("receipt-ok", m.verify_receipt(head), 0)
    m.RECEIPT.write_text(json.dumps({"head": "a" * 40, "blocked": ["ARTIFACT_SET"], "dirty": False, "profile": "code"}))
    eq("receipt-failed", m.verify_receipt("a" * 40), 1)
m.RECEIPT = orig

# Issue #480：目标测试映射与锚点行
eq("target-test-file", m.target_tests(
    ["app/src/test/java/com/wenwen/wardrobe/TryOnFullscreen439Test.kt"]),
   ["com.wenwen.wardrobe.TryOnFullscreen439Test"])
eq("target-fallback", m.target_tests(["app/src/main/res/values/strings.xml"]),
   m.FALLBACK_TESTS)
eq("anchor-docs", m.anchor_line("a"*40, "docs", False, []),
   f"preflight-receipt: head={'a'*40} profile=docs gradle=exempt lint=exempt target-tests=exempt")
eq("anchor-code-pass", m.anchor_line("a"*40, "code", True,
   [{"name": "lintDebug", "ok": True},
    {"name": "testDebugUnitTest(target)", "ok": True}]),
   f"preflight-receipt: head={'a'*40} profile=code gradle=pass lint=pass target-tests=pass")
eq("anchor-code-missing", "gradle=missing" in m.anchor_line("a"*40, "code", True, []), True)
print("FAILURES:", fails) if fails else print("all preflight self-tests PASS (480)")
sys.exit(1 if fails else 0)
