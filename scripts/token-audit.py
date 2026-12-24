#!/usr/bin/env python3
"""硬编码审计（Issue #491/#524）：扫描 ui/theme 外 dp/sp/alpha 裸值，
并拦截 Typography 第四字号档（#524 三档收敛：只许 24/15/13sp）。
例外口径（docs/TOKEN-AUDIT.md）：1.dp 发丝线、0.dp、TodayArtwork 图示
绘制 alpha、graphicsLayer alpha 公式不计违规；其余裸值判失败防回潮。
"""
import pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
UI = ROOT / "app/src/main/java/com/wenwen/wardrobe"

def audit(ui=UI):
    bad, exempt = [], {"hairline": 0, "zero": 0, "artwork_alpha": 0, "alpha_formula": 0}
    for p in sorted(ui.rglob("*.kt")):
        if "ui/theme" in str(p):
            continue
        for i, line in enumerate(p.read_text().splitlines(), 1):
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
    tokens = UI / "ui/theme/DesignTokens.kt"
    for i, line in enumerate(tokens.read_text().splitlines(), 1):
        m = re.search(r"fontSize = ([\d.]+)\.sp", line)
        if m and float(m.group(1)) not in (24.0, 15.0, 13.0):
            bad.append(f"{tokens.relative_to(ROOT)}:{i} fontSize {m.group(1)}.sp 第四档")
    return bad, exempt

if __name__ == "__main__":
    bad, exempt = audit()
    print(f"token-audit exempt={exempt} violations={len(bad)}")
    for b in bad: print("VIOLATION", b)
    sys.exit(1 if bad else 0)
