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
eq("ui-today", m.classify(["app/src/main/java/com/wenwen/wardrobe/ui/today/TodayScreen.kt"])["ui"], True)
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
    eq("receipt-ok", m.verify_receipt("a" * 40), 0)
    m.RECEIPT.write_text(json.dumps({"head": "a" * 40, "blocked": ["ARTIFACT_SET"], "dirty": False, "profile": "code"}))
    eq("receipt-failed", m.verify_receipt("a" * 40), 1)
m.RECEIPT = orig
print("FAILURES:", fails) if fails else print("all preflight self-tests PASS")
sys.exit(1 if fails else 0)
