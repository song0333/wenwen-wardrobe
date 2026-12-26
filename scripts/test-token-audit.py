#!/usr/bin/env python3
import importlib.util, pathlib
spec = importlib.util.spec_from_file_location("token_audit", pathlib.Path(__file__).with_name("token-audit.py"))
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
bad, exempt = m.audit()
assert not bad, bad
assert exempt == {"hairline": 48, "zero": 10, "artwork_alpha": 8, "alpha_formula": 4, "copy_conditional": 9, "color_unspecified": 2, "android_color_const": 2}, exempt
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

# SCAN-COLOR-01（#578 片1）：禁项命中、允许项不误杀、注释字符串不误报
color_samples = [
    ("val c = Color(0xFF112233)", 1),
    ("val c = Color.Black.copy(alpha = 0.5f)", 1),
    ("val c = Color.Red", 1),
    ("val c = MaterialTheme.colorScheme.primary", 1),
    ("val c = MaterialTheme.colorScheme.outline", 1),
    ("val c = Color.Unspecified", 0),
    ("import android.graphics.Color\nwindow.statusBarColor = Color.TRANSPARENT", 0),
    ("window.statusBarColor = Color.TRANSPARENT", 1),
    ("val c = Foo.Color.RED", 1),
    ("val c = android.graphics.Color.TRANSPARENT", 0),
    ("val c = Color . Black", 1),
    ("val c = MaterialTheme.colorScheme\n    .primary", 1),
    ("val c = Color(1f, 0f, 0f)", 1),
    ("val c = androidx.compose.ui.graphics.Color(0xFF112233)", 1),
    ("val c = Foo . Color . RED", 1),
    ("val c = colors.overlayBase.copy(alpha = p)", 0),
    ("val c = colors.danger", 0),
    ("val dark = colors == WenwenTokens.darkColors", 1),
    ("val dark = colors.surface == WenwenTokens.darkColors.surface", 1),
    ("val dark = WenwenTokens.darkColors == colors", 1),
    ("val dark = LocalWenwenDarkTheme.current", 0),
    ("val c = WenwenTokens.darkColors.surface", 0),
    ("// Color(0xFF000000) 与 Color.Black 只在注释", 0),
    ('val s = "Color.Red"', 0),
]
for src, want in color_samples:
    hits, _ = m.color_scan("ui/x/X.kt", src)
    assert len(hits) == want, (src, hits)
# error 已全禁（danger 片迁移完成）
hits, ex = m.color_scan("ui/x/X.kt", "color = MaterialTheme.colorScheme.error")
assert len(hits) == 1, (hits, ex)
hits, ex = m.color_scan("ui/x/X.kt", "tint = Color.Unspecified")
assert not hits and ex["color_unspecified"] == 1, (hits, ex)
# 描边借名拦截（#578 片2）
border_samples = [
    ("Modifier.border(1.dp, colors.bottomBarBorder, shape)", "ui/x/X.kt", 1),
    ("HorizontalDivider(color = colors.bottomBarBorder)", "ui/x/X.kt", 1),
    ("Modifier.border(\n 1.dp,\n if (x) colors.accent else colors.surfaceMuted)", "ui/x/X.kt", 0),
    ("Modifier.border(1.dp, colors.outlineStrong, shape)", "ui/x/X.kt", 0),
    ("Modifier.border(1.dp, colors.outlineSubtle, shape)", "ui/x/X.kt", 0),
    ("Modifier.background(colors.surfaceMuted)", "ui/x/X.kt", 0),
    ("Modifier.border(1.dp, if (solid) colors.bottomBarSolidBorder else colors.bottomBarBorder, shape,)", "ui/components/WenwenBottomBar.kt", 0),
    ("Modifier.border(1.dp, colors.bottomBarBorder, shape)", "ui/components/WenwenBottomBar.kt", 1),
    ("Modifier.border(1.dp, if (solid) colors.bottomBarSolidBorder else colors.bottomBarBorder, shape,)\nModifier.border(1.dp, if (solid) colors.bottomBarSolidBorder else colors.bottomBarBorder, shape,)", "ui/components/WenwenBottomBar.kt", 1),
    ("// Modifier.border(1.dp, colors.bottomBarBorder)", "ui/x/X.kt", 0),
]
for src, rel, want in border_samples:
    hits = m.border_scan(rel, src)
    assert len(hits) == want, (src, hits)
# 旧名回潮与 accent 小字拦截（#614 片6）
for name in m.LEGACY_NAMES:
    hits = m.legacy_scan("ui/x/X.kt", f"val c = colors.{name}")
    assert len(hits) == 1, (name, hits)
assert not m.legacy_scan("ui/x/X.kt", "// accentPink 只在注释")
assert not m.legacy_scan("ui/x/X.kt", 'val s = "iconBackground"')
accent_samples = [
    ('Text("x", color = colors.accent)', "ui/x/X.kt", 1),
    ('Text("x", color = colors.accentStrong)', "ui/x/X.kt", 0),
    ('Text("x", color = colors.textPrimary, modifier = Modifier.background(colors.accent))', "ui/x/X.kt", 0),
    ('Text("解锁", color = colors.accent)', "ui/flowselector/ItemSelectorScreen.kt", 1),
    ('Text(if (locked) "解锁" else "锁定", color = colors.accent)', "ui/flowselector/ItemSelectorScreen.kt", 0),
    ('Text(if (locked) "解锁" else "锁定", color = colors.accent)\nText(if (locked) "解锁" else "锁定", color = colors.accent)', "ui/flowselector/ItemSelectorScreen.kt", 1),
]
for src, rel, want in accent_samples:
    hits = m.accent_text_scan(rel, src)
    assert len(hits) == want, (src, hits)
assert m.accent_text_scan("ui/x/X.kt", 'androidx.compose.material3.Text("x", color = colors.accent)')
assert m.accent_text_scan("ui/x/X.kt", 'Text("x", color = when (s) { 1 -> colors.accent else -> colors.textPrimary })')
assert m.accent_text_scan("ui/x/X.kt", 'Text("x", color = (colors.accent))')
print("test-token-audit PASS", exempt)
