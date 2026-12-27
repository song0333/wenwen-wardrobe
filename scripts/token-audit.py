#!/usr/bin/env python3
"""硬编码审计（Issue #491/#524/#577）：扫描 ui/theme 外 dp/sp/alpha 裸值，
拦截 Typography 第四字号档（#524 三档收敛：只许 24/15/13sp）与
letterSpacing（#577：中文不加非零字距、不写装饰性 0.sp），并按
docs/AGENT-RULES.md SCAN-COPY-01 括号配平跨行扫描页面
.copy(fontSize/fontWeight/fontFamily)：固定字重必须走复合档，
只许状态条件字重（fontWeight = if ...）白名单 B 类保留。
例外口径（docs/TOKEN-AUDIT.md）：1.dp 发丝线、0.dp、TodayArtwork 图示
绘制 alpha、graphicsLayer alpha 公式不计违规；其余裸值判失败防回潮。
SCAN-COLOR-01（Issue #578 片1 接线）：ui/theme 外禁裸 Color(...) 构造、
Compose 具名原始颜色（Color.Black/Red 等）与 MaterialTheme.colorScheme
直引（danger 片迁移后全禁，含 error）；允许 Color.Unspecified 无色哨兵与
android.graphics.Color 全大写平台常量（如系统栏 TRANSPARENT）。
颜色只引用语义令牌，压暗/阴影基色走 overlayBase 动态 alpha。
描边借名拦截（Issue #578 片2）：.border/BorderStroke/HorizontalDivider
调用内禁借 bottomBarBorder，通用描边走 outlineSubtle/outlineStrong；
WenwenBottomBar 自身 bottomBarBorder 为组件专属语义，精确白名单。
旧名回潮拦截（Issue #614 片6）：accentCamel/accentPink/iconBackground/
bottomBarAdd/accentSoftPressed 全仓 Kotlin（含 ui/theme 与测试）禁出现，
等值承接 accent/surfaceMuted/IllustrationColors.camel；accent 只作
大面积填充与描边，Text 小字禁 accent（须 accentStrong），既有 4 处
参考图口径小字精确白名单登记，新增判违规。暗色判定禁颜色等值比较
（colors == darkColors 等），须走 LocalWenwenDarkTheme；
固定亮暗直引（照片/相机/全屏/图示）登记见 SEMANTIC-TOKEN-GAPS。
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
UI = ROOT / "app/src/main/java/com/wenwen/wardrobe"

# B 类状态条件字重精确白名单（docs/AGENT-RULES.md WL 编号）：文件 + 基底档 +
# 归一化覆盖参数三者全对才豁免，任意 if 条件不豁免（#577 1b 终审 P1）。
COPY_WHITELIST = {
    ("ui/components/SharedComponents.kt", "caption",
     "fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal"),
    ("ui/components/WenwenBottomBar.kt", "label",
     "fontWeight = if (isVisualSelected) { FontWeight.Bold } else { FontWeight.Normal }"),
    ("ui/flowimport/CaptureFlowScreen.kt", "body",
     "fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal"),
    ("ui/flowimport/FlowImportCommon.kt", "labelLarge",
     "fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal"),
    ("ui/flowimport/PendingConfirmScreen.kt", "caption",
     "fontWeight = if (uncertain) FontWeight.SemiBold else FontWeight.Normal"),
    ("ui/flowselector/FlowSelectorCommon.kt", "labelLarge",
     "fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal"),
    ("ui/shuffle/ShuffleScreen.kt", "labelLine",
     "fontWeight = if (slot == selectedSlot) { FontWeight.SemiBold } else { FontWeight.Normal }"),
    ("ui/tagparams/TagParamsComponents.kt", "body",
     "fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal"),
    ("ui/wardrobe/WardrobeScreen.kt", "captionCompact",
     "fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal"),
}

def strip_comments_strings(text):
    """注释与字符串字面量替换为空格（保留换行与偏移），防扫描误报。

    处理行注释、嵌套块注释、普通字符串（转义）、三引号字符串与字符字面量；
    字符串模板内的代码一并抹除，模板里写样式 copy 不在审计口径内。
    """
    out, i, n = list(text), 0, len(text)
    def blank(a, b):
        for k in range(a, min(b, n)):
            if out[k] != "\n":
                out[k] = " "
    while i < n:
        if text.startswith("//", i):
            j = text.find("\n", i)
            j = n if j < 0 else j
            blank(i, j); i = j
        elif text.startswith("/*", i):
            depth, j = 1, i + 2
            while j < n and depth:
                if text.startswith("/*", j): depth += 1; j += 2
                elif text.startswith("*/", j): depth -= 1; j += 2
                else: j += 1
            blank(i, j); i = j
        elif text.startswith('\'\'\'', i) or text.startswith('"""', i):
            quote = text[i:i + 3]
            j = text.find(quote, i + 3)
            j = n if j < 0 else j + 3
            blank(i, j); i = j
        elif text[i] in "\"'":
            quote, j = text[i], i + 1
            while j < n and text[j] != quote and text[j] != "\n":
                j += 2 if text[j] == "\\" else 1
            j = min(j + 1, n)
            blank(i, j); i = j
        else:
            i += 1
    return "".join(out)

def copy_args(text):
    """括号配平枚举全部 .copy(...)：(行号, 参数串, 基底档名或 None)。

    先抹注释与字符串；基底档取 .copy 前紧邻的 Typography.<档名>。
    """
    clean = strip_comments_strings(text)
    for m in re.finditer(r"\.copy\(", clean):
        start, depth, i = m.end() - 1, 0, m.end() - 1
        while i < len(clean):
            if clean[i] == "(":
                depth += 1
            elif clean[i] == ")":
                depth -= 1
                if depth == 0:
                    break
            i += 1
        base = re.search(r"Typography\.(\w+)\s*$", clean[:m.start()])
        yield (clean[:m.start()].count("\n") + 1, clean[start + 1:i],
               base.group(1) if base else None)

def is_copy_whitelisted(rel_path, base, args):
    norm = " ".join(args.split()).replace("( ", "(").replace(" )", ")").rstrip(",")
    return (rel_path, base, norm) in COPY_WHITELIST

def color_scan(rel_path, text):
    """SCAN-COLOR-01：返回 (违规列表, 例外计数 dict)。

    先抹注释与字符串防误报，全文扫描容忍跨行/空格。禁：Color(...)
    构造、Compose 具名原始颜色 Color.<CamelCase>（Unspecified 除外）、
    colorScheme.<角色> 直引（含 error，danger 片已全禁）。
    允许：Color.Unspecified 无色哨兵（计 color_unspecified）；
    android.graphics.Color 平台常量——全限定名，或文件 import
    android.graphics.Color 时的全大写常量（如系统栏 TRANSPARENT，
    计 android_color_const）。无 import 的全大写名与 Foo.Color.RED
    等限定名不放行，防借平台名漏检。
    """
    bad, exempt = [], {"color_unspecified": 0, "android_color_const": 0}
    clean = strip_comments_strings(text)
    android_imported = bool(re.search(
        r"^\s*import\s+android\.graphics\.Color\s*$", clean, re.M))
    def line_of(pos):
        return clean[:pos].count("\n") + 1
    # 全限定平台常量先计数并抹除，避免与未限定扫描重复判定
    chars = list(clean)
    for m in re.finditer(r"android\s*\.\s*graphics\s*\.\s*Color\s*\.\s*([A-Z_]\w*)", clean):
        if m.group(1).isupper():
            exempt["android_color_const"] += 1
        else:
            bad.append(f"{rel_path}:{line_of(m.start())} 原始颜色 "
                       f"android.graphics.Color.{m.group(1)}，须走语义令牌")
        for k in range(m.start(), m.end()):
            if chars[k] != "\n":
                chars[k] = " "
    clean = "".join(chars)
    for m in re.finditer(r"\bColor\s*\(", clean):
        # 含全限定 androidx.compose.ui.graphics.Color(...) 构造
        bad.append(f"{rel_path}:{line_of(m.start())} 裸 Color(...) 构造，须走语义令牌")
    for m in re.finditer(r"(?<![\w.])(?<!\.\s)Color\s*\.\s*([A-Za-z_]\w*)", clean):
        name = m.group(1)
        if name == "Unspecified":
            exempt["color_unspecified"] += 1
        elif name.isupper() and android_imported:
            exempt["android_color_const"] += 1
        else:
            bad.append(f"{rel_path}:{line_of(m.start())} 原始颜色 Color.{name}，须走语义令牌")
    # 限定名原始颜色（Foo.Color.RED 等）同样禁；android 全限定已抹除
    for m in re.finditer(r"[\w]+\s*\.\s*Color\s*\.\s*([A-Za-z_]\w*)", clean):
        bad.append(f"{rel_path}:{line_of(m.start())} 原始颜色限定名 "
                   f"Color.{m.group(1)}，须走语义令牌")
    for m in re.finditer(r"colorScheme\s*\.\s*(\w+)", clean):
        bad.append(f"{rel_path}:{line_of(m.start())} 直引 colorScheme.{m.group(1)}，须走语义令牌")
    for m in re.finditer(r"(==|!=)\s*WenwenTokens\s*\.\s*(?:lightColors|darkColors)\b"
                         r"|WenwenTokens\s*\.\s*(?:lightColors|darkColors)(?:\s*\.\s*\w+)?\s*(==|!=)", clean):
        bad.append(f"{rel_path}:{line_of(m.start())} 颜色等值判亮暗，须走 LocalWenwenDarkTheme")
    return bad, exempt

def border_scan(rel_path, text):
    """描边借名拦截：返回违规列表。括号配平枚举描边/分隔调用，
    参数内出现 bottomBarBorder 判违规（iconBackground 旧名由 legacy_scan 全禁）；
    WenwenBottomBar.kt 内底栏胶囊那一处精确调用（文件+归一化参数
    全对）为组件专属语义放行，同文件新增借名仍判违规。"""
    bad = []
    clean = strip_comments_strings(text)
    whitelist_used = False
    for m in re.finditer(r"\.(border)\s*\(|(?<![\w.])(BorderStroke|HorizontalDivider|VerticalDivider)\s*\(", clean):
        i, depth, j = m.end() - 1, 0, m.end() - 1
        while j < len(clean):
            if clean[j] == "(":
                depth += 1
            elif clean[j] == ")":
                depth -= 1
                if depth == 0:
                    break
            j += 1
        args = clean[i:j + 1]
        line = clean[:m.start()].count("\n") + 1
        if re.search(r"\bbottomBarBorder\b", args):
            norm = " ".join(args.split()).replace("( ", "(").replace(" )", ")")
            whitelisted = (
                not whitelist_used
                and rel_path.endswith("ui/components/WenwenBottomBar.kt")
                and norm == "(1.dp, if (solid) colors.bottomBarSolidBorder "
                            "else colors.bottomBarBorder, shape,)")
            if whitelisted:
                whitelist_used = True
            if not whitelisted:
                bad.append(f"{rel_path}:{line} 描边借 bottomBarBorder，须走 outlineSubtle")
    return bad

LEGACY_NAMES = ("accentCamel", "accentPink", "iconBackground",
                "bottomBarAdd", "accentSoftPressed")
# accent 小字既有例外（#614）：参考图口径等值迁移 accent，改
# accentStrong 属改色须单独专项；文件加归一化 Text 参数精确白名单，
# 每处只放行一次，新增 accent 小字判违规。
ACCENT_TEXT_WHITELIST = {
    ("ui/flowselector/ItemSelectorScreen.kt",
     'if (locked) "解锁" else "锁定"'),
    ("ui/notice/TopNotice.kt", "showing.actionLabel"),
    ("ui/settingsdetail/ReminderUpdateAboutScreens.kt", "it"),
    ("ui/tryon/TryOnResultFullscreen.kt", '"去应用设置检查"'),
}

def legacy_scan(rel_path, text):
    """旧名字段回潮：注释与字符串先抹除，标识符出现即违规。"""
    clean = strip_comments_strings(text)
    bad = []
    for name in LEGACY_NAMES:
        for m in re.finditer(rf"\b{name}\b", clean):
            line = clean[:m.start()].count("\n") + 1
            bad.append(f"{rel_path}:{line} 旧名 {name} 已删除（#614），"
                       "须走语义令牌 accent/surfaceMuted")
    return bad

def accent_text_scan(rel_path, text):
    """Text 小字禁 accent：括号配平枚举 Text(...)，参数内出现
    .accent（不含 accentStrong/accentSoft）判违规；白名单按
    文件加首参归一化文本精确放行一次。drawArc 等描边图形不在内。"""
    bad, used = [], set()
    clean = strip_comments_strings(text)
    # 首参文本需原文（含字符串），在原文同偏移取
    for m in re.finditer(r"(?:[\w]+\s*\.\s*)*Text\s*\(", clean):
        i, depth, j = m.end() - 1, 0, m.end() - 1
        while j < len(clean):
            if clean[j] == "(": depth += 1
            elif clean[j] == ")":
                depth -= 1
                if depth == 0: break
            j += 1
        args = clean[i:j + 1]
        cm = re.search(r"color\s*=", args)
        if not cm:
            continue
        seg, depth = args[cm.end():], 0
        for k, ch in enumerate(seg):
            if ch in "([{": depth += 1
            elif ch in ")]}": depth -= 1
            elif ch == "," and depth == 0:
                seg = seg[:k]; break
        if not re.search(r"\.accent(?![A-Za-z])", seg):
            continue
        raw = text[i:j + 1]
        first = raw[1:].split(",", 1)[0].strip()
        first = " ".join(first.split())
        # 命名参数 text = ... 取值
        first = re.sub(r"^text\s*=\s*", "", first)
        key = (rel_path, first)
        if key in ACCENT_TEXT_WHITELIST and key not in used:
            used.add(key); continue
        line = clean[:m.start()].count("\n") + 1
        bad.append(f"{rel_path}:{line} Text 小字用 accent，须走 accentStrong")
    return bad


def audit(ui=UI):
    bad, exempt = [], {"hairline": 0, "zero": 0, "artwork_alpha": 0,
                       "alpha_formula": 0, "copy_conditional": 0,
                       "color_unspecified": 0, "android_color_const": 0}
    for p in sorted(ui.rglob("*.kt")):
        if "ui/theme" in str(p):
            continue
        text = p.read_text()
        for i, line in enumerate(text.splitlines(), 1):
            for v in re.findall(r"(-?[\d.]+)\.dp", line):
                if float(v) == 1: exempt["hairline"] += 1
                elif float(v) == 0: exempt["zero"] += 1
                else: bad.append(f"{p.relative_to(ROOT)}:{i} {v}.dp")
            for v in re.findall(r"(-?[\d.]+)\.sp", line):
                bad.append(f"{p.relative_to(ROOT)}:{i} {v}.sp")
            if re.search(r"alpha = [0-9]|\.alpha\([0-9]", line) and "graphicsLayer" not in line:
                if p.name == "TodayArtwork.kt": exempt["artwork_alpha"] += 1
                else: bad.append(f"{p.relative_to(ROOT)}:{i} alpha")
            if "graphicsLayer { alpha =" in line:
                exempt["alpha_formula"] += 1
        rel = str(p.relative_to(UI))
        color_bad, color_exempt = color_scan(str(p.relative_to(ROOT)), text)
        bad += color_bad
        bad += border_scan(str(p.relative_to(ROOT)), text)
        bad += accent_text_scan(rel, text)
        for k, v in color_exempt.items():
            exempt[k] += v
        for i, args, base in copy_args(text):
            if re.search(r"font(Size|Family)\s*=", args):
                bad.append(f"{p.relative_to(ROOT)}:{i} copy(fontSize/fontFamily) 须走令牌档")
            elif re.search(r"fontWeight\s*=", args):
                if is_copy_whitelisted(rel, base, args):
                    exempt["copy_conditional"] += 1
                else:
                    bad.append(f"{p.relative_to(ROOT)}:{i} copy(fontWeight) 非白名单，须走复合档")
    # 旧名全仓禁回潮：主题定义与测试同样扫描（#614）
    for p in sorted((ROOT / "app/src").rglob("*.kt")):
        bad += legacy_scan(str(p.relative_to(ROOT)), p.read_text())
    tokens = UI / "ui/theme/DesignTokens.kt"
    mirror = ROOT / "docs/DesignTokens.kt"
    if not mirror.exists() or mirror.read_bytes() != tokens.read_bytes():
        bad.append("docs/DesignTokens.kt 与 ui/theme/DesignTokens.kt "
                   "镜像不一致（#614 机器校验，逐字一致）")
    for i, line in enumerate(tokens.read_text().splitlines(), 1):
        m = re.search(r"fontSize = ([\d.]+)\.sp", line)
        if m and float(m.group(1)) not in (24.0, 15.0, 13.0):
            bad.append(f"{tokens.relative_to(ROOT)}:{i} fontSize {m.group(1)}.sp 第四档")
        if re.search(r"letterSpacing\s*=", line):
            bad.append(f"{tokens.relative_to(ROOT)}:{i} letterSpacing 不许写（#577）")
    return bad, exempt

if __name__ == "__main__":
    bad, exempt = audit()
    print(f"token-audit exempt={exempt} violations={len(bad)}")
    for b in bad: print("VIOLATION", b)
    sys.exit(1 if bad else 0)
