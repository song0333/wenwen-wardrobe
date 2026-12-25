#!/usr/bin/env python3
import importlib.util, pathlib
spec = importlib.util.spec_from_file_location("token_audit", pathlib.Path(__file__).with_name("token-audit.py"))
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
bad, exempt = m.audit()
assert not bad, bad
assert exempt == {"hairline": 48, "zero": 9, "artwork_alpha": 8, "alpha_formula": 4, "copy_conditional": 9}, exempt
# 终审 P1 回归：注释/字符串里的 copy 不误报，任意 if 不豁免，精确白名单才豁免
samples = [
    ("// x.copy(fontWeight = FontWeight.SemiBold)", 0),
    ('val s = "x.copy(fontWeight = FontWeight.SemiBold)"', 0),
    ("/* x.copy(fontWeight = FontWeight.SemiBold) */", 0),
    ("val s = \"\"\"x.copy(fontWeight = FontWeight.SemiBold)\"\"\"", 0),
    ("WenwenTokens.Typography.body.copy(fontWeight = FontWeight.SemiBold)", 1),
    ("WenwenTokens.Typography.body.copy(fontWeight = if (x) FontWeight.SemiBold else FontWeight.Normal)", 1),
]
for src, want in samples:
    hits = [(ln, a, b) for ln, a, b in m.copy_args(src) if "fontWeight" in a]
    assert len(hits) == want, (src, hits)
assert m.is_copy_whitelisted(
    "ui/components/SharedComponents.kt", "caption",
    "fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,")
assert not m.is_copy_whitelisted(
    "ui/components/SharedComponents.kt", "body",
    "fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal")
assert not m.is_copy_whitelisted(
    "ui/other/Other.kt", "caption",
    "fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal")
print("test-token-audit PASS", exempt)
