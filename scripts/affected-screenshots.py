#!/usr/bin/env python3
"""截图增量映射（Issue #454）：改动文件 -> 受影响页面分组与录制测试。

用法:
  affected-screenshots.py --base origin/main   # 输出分组与 --tests 参数
  affected-screenshots.py --files a.kt b.kt
共享层（theme/components/navigation/构建/截图基础设施）改动回退全量，
宁多跑不漏跑。全量仍是合入前最后一轮门禁，本工具只加速中间轮次。
"""
import argparse, json, subprocess, sys
from pathlib import Path
ROOT = Path(__file__).resolve().parent.parent
PAGE_DIRS = {
    "today": "今日", "shuffle": ("今日", "搭配"),  # 今日只洗牌 #521 "wardrobe": "衣橱", "detail": "衣橱",
    "favorites": "搭配", "likes": "搭配", "match": "搭配", "myoutfits": "搭配",
    "flowselector": "搭配", "tryon": "试穿", "imports": "录入", "museimport": "录入",
    "flowimport": "录入", "flowedit": "录入", "tagparams": "录入",
    "settings": "设置", "settingsdetail": "设置", "update": "设置", "style": "风格",
}
FULL_PREFIXES = ("app/src/main/java/com/wenwen/wardrobe/ui/theme/",
                 "app/src/main/java/com/wenwen/wardrobe/ui/components/",
                 "app/src/main/java/com/wenwen/wardrobe/ui/navigation/",
                 "app/src/main/java/com/wenwen/wardrobe/ui/layout/",
                 "app/src/main/res/", "app/src/test/", "scripts/",
                 ".github/workflows/", "gradle/", "assets/")
FULL_FILES = {"app/build.gradle.kts", "build.gradle.kts", "settings.gradle.kts",
              "gradle.properties", "app/src/main/AndroidManifest.xml",
              "app/src/main/java/com/wenwen/wardrobe/MainActivity.kt"}

def affected(changed):
    groups, full = set(), False
    for p in changed:
        if p in FULL_FILES or p.startswith(FULL_PREFIXES):
            full = True; continue
        parts = p.split("/")
        if len(parts) > 7 and parts[7] == "ui" and parts[8] in PAGE_DIRS:
            mapped = PAGE_DIRS[parts[8]]
            groups.update(mapped if isinstance(mapped, tuple) else (mapped,))
        elif p.startswith("app/src/main/"):
            full = True  # domain/data 等共享逻辑，保守全量
    return full, groups

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="origin/main")
    ap.add_argument("--files", nargs="*")
    a = ap.parse_args()
    changed = a.files if a.files else subprocess.run(
        ["git", "diff", "--name-only", f"{a.base}...HEAD"], cwd=ROOT,
        capture_output=True, text=True).stdout.split()
    full, groups = affected(changed)
    catalog = json.loads((ROOT / "docs/screenshot-baseline/catalog.json").read_text())["images"]
    sel = catalog if full else [i for i in catalog if i["group"] in groups]
    print(f"full={str(full).lower()} groups={','.join(sorted(groups)) or '-'} "
          f"screenshots={len(sel)}/{len(catalog)}")
    for i in sel:
        print(f"--tests com.wenwen.wardrobe.{i['producer']}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
