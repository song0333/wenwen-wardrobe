#!/usr/bin/env python3
"""截图基准冻结 manifest（Issue #387）。

catalog（docs/screenshot-baseline/catalog.json）是受版本控制的数据源：
154 张预期路径、producer、分组、风险标签、相对冻结起点 S 的来源。
本脚本负责计算与校验，不维护名单：
  --write  按 catalog 与磁盘文件生成 baseline-manifest.json（确定性输出，
           相同输入字节相同，不写生成时间）
  --check  校验 catalog 集合 = 磁盘 PNG 集合 = 截图测试 capture 引用集合，
           manifest 与重算结果逐字段一致，尺寸 361x800，core-gate 64 张。
CI 只跑 --check，不自动刷新 manifest 把过期状态修好。
"""
import hashlib
import json
import re
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CATALOG = ROOT / "docs/screenshot-baseline/catalog.json"
MANIFEST = ROOT / "docs/screenshot-baseline/baseline-manifest.json"
SHOTS = ROOT / "app/src/test/screenshots"
TEST_FILES = [
    "app/src/test/java/com/wenwen/wardrobe/ScreenshotTest.kt",
    "app/src/test/java/com/wenwen/wardrobe/AsyncPhotoScreenshotTest.kt",
]
# param-sheet 8 张动态文件名拼接，显式展开登记（与 catalog producer 对应）
PARAM_SHEET = {
    f"param-sheet-{state}-{theme}.png"
    for state in ("expanded", "full", "notfull", "hint")
    for theme in ("light", "dark")
}


def png_size(path):
    head = path.read_bytes()[:24]
    return struct.unpack(">II", head[16:24]) if head[:8] == b"\x89PNG\r\n\x1a\n" else None


def dependency_version(pattern):
    text = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    m = re.search(pattern, text)
    return m.group(1) if m else "unknown"


def build_manifest(catalog):
    images = []
    for entry in sorted(catalog["images"], key=lambda e: e["path"]):
        path = ROOT / entry["path"]
        data = path.read_bytes()
        size = png_size(path)
        images.append({
            **entry,
            "sha256": hashlib.sha256(data).hexdigest(),
            "width": size[0] if size else None,
            "height": size[1] if size else None,
        })
    return {
        "schemaVersion": 1,
        "issue": "#387",
        "sourceBaseSha": catalog["sourceBaseSha"],
        "expectedImageCount": catalog["expectedImageCount"],
        "coreGateCount": catalog["coreGateCount"],
        "environment": {
            "sdk": 34,
            "qualifiers": "en-rUS-w361dp-h800dp-port-mdpi",
            "densityDpi": 160,
            "density": 1.0,
            "fontScale": 1.0,
            "widthPx": 361,
            "heightPx": 800,
            "orientation": "portrait",
            "configLocale": "en-US",
            "jvmLocale": "en-US",
            "timeZone": "UTC",
            "graphicsMode": "NATIVE",
            "robolectric": dependency_version(r"org\.robolectric:robolectric:([0-9.]+)"),
            "roborazzi": dependency_version(r"roborazzi:roborazzi:([0-9.]+)"),
            "jdk": "temurin 17 (CI setup-java); tona openjdk 17.0.13 预检",
            "runner": "ubuntu-24.04 (GitHub hosted; image version 见 CI run 日志留档)",
            "contractSource": "ScreenshotBaselineEnvironment.kt",
        },
        "images": images,
    }


def check(catalog):
    errors = []
    catalog_names = {Path(e["path"]).name for e in catalog["images"]}
    if len(catalog_names) != len(catalog["images"]):
        errors.append("catalog 路径有重复")
    if len(catalog_names) != catalog["expectedImageCount"]:
        errors.append(f"catalog {len(catalog_names)} 张 != expectedImageCount {catalog['expectedImageCount']}")
    core = sum("core-gate" in e["riskTags"] for e in catalog["images"])
    if core != catalog["coreGateCount"]:
        errors.append(f"core-gate {core} 张 != coreGateCount {catalog['coreGateCount']}")
    disk_names = {p.name for p in SHOTS.glob("*.png")}
    if disk_names != catalog_names:
        errors.append(f"磁盘与 catalog 不一致：缺 {sorted(catalog_names - disk_names)} 多 {sorted(disk_names - catalog_names)}")
    refs = set(PARAM_SHEET)
    for rel in TEST_FILES:
        refs |= set(re.findall(r"src/test/screenshots/([a-z0-9-]+\.png)",
                                (ROOT / rel).read_text(encoding="utf-8")))
    if refs != catalog_names:
        errors.append(f"测试 capture 引用与 catalog 不一致：缺 {sorted(catalog_names - refs)} 多 {sorted(refs - catalog_names)}")
    for entry in catalog["images"]:
        path = ROOT / entry["path"]
        if path.exists() and png_size(path) != (361, 800):
            errors.append(f"{entry['path']} 尺寸不是 361x800")
    if not MANIFEST.exists():
        errors.append("baseline-manifest.json 不存在，先 --write 生成并提交")
    elif not errors:
        expected = build_manifest(catalog)
        actual = json.loads(MANIFEST.read_text(encoding="utf-8"))
        if actual != expected:
            errors.append("baseline-manifest.json 与重算不一致（过期或被手改），"
                          "确认基准变更有据后 --write 重新生成")
    return errors


def main():
    mode = sys.argv[1] if len(sys.argv) > 1 else "--check"
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    if mode == "--write":
        manifest = build_manifest(catalog)
        MANIFEST.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
                            encoding="utf-8")
        print(f"已生成 {MANIFEST.relative_to(ROOT)}：{len(manifest['images'])} 张")
        return 0
    if mode == "--check":
        errors = check(catalog)
        for e in errors:
            print(f"FAIL {e}", file=sys.stderr)
        if errors:
            return 1
        print(f"截图基准 manifest 校验通过：{catalog['expectedImageCount']} 张，"
              f"core-gate {catalog['coreGateCount']} 张，集合与哈希一致")
        return 0
    print(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main())
