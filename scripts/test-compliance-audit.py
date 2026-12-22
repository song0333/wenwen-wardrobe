#!/usr/bin/env python3
"""compliance-audit 自测（Issue #480）：机器锚点解析与豁免判定。"""
import importlib.util, sys
from pathlib import Path
spec = importlib.util.spec_from_file_location(
    "audit", Path(__file__).parent / "compliance-audit.py")
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
fails = []
def eq(name, got, want):
    if got != want: fails.append(f"{name}: got={got} want={want}")
    else: print(f"PASS {name}")
H = "a" * 40
code = ["app/src/main/java/com/wenwen/wardrobe/ui/tryon/TryOnScreen.kt"]
docs = ["docs/PREFLIGHT.md", "scripts/preflight.py"]
def anchor(head=H, g="pass", l="pass", t="pass", p="screenshot"):
    return f"preflight-receipt: head={head} profile={p} gradle={g} lint={l} target-tests={t}"
eq("code-pass", m.audit_pr(H, anchor(), code)[0], True)
eq("code-exempt-blocked", m.audit_pr(H, anchor(g="exempt", l="exempt", t="exempt"), code)[0], False)
eq("code-missing-blocked", m.audit_pr(H, anchor(g="missing"), code)[0], False)
eq("stale-head-blocked", m.audit_pr(H, anchor(head="b"*40), code)[0], False)
eq("no-anchor-blocked", m.audit_pr(H, "已预检 profile=code head=" + H, code)[0], False)
eq("wrong-profile-blocked", m.audit_pr(H, anchor(p="docs"), code)[0], False)
eq("docs-exempt-pass", m.audit_pr(H, anchor(g="exempt", l="exempt", t="exempt", p="hotspot-full"), docs)[0], True)
print("FAILURES:", fails) if fails else print("all compliance-audit self-tests PASS")
sys.exit(1 if fails else 0)
