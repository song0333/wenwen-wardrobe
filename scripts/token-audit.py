#!/usr/bin/env python3
"""第三波 E6 硬编码审计（Issue #491）：扫描 ui/theme 外 dp/sp/alpha 裸值。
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
    return bad, exempt

if __name__ == "__main__":
    bad, exempt = audit()
    print(f"token-audit exempt={exempt} violations={len(bad)}")
    for b in bad: print("VIOLATION", b)
    sys.exit(1 if bad else 0)
