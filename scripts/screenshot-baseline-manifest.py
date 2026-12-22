#!/usr/bin/env python3
"""截图基准冻结 manifest（Issue #387）。

catalog（docs/screenshot-baseline/catalog.json）是受版本控制的数据源：
154 张预期路径、producer、分组、风险标签、相对冻结起点 S 的来源。
本脚本负责计算与校验，不维护名单：
  --write  按 catalog 与磁盘文件生成 baseline-manifest.json（确定性输出，
           相同输入字节相同，不写生成时间）
  --check  校验 catalog 集合 = 磁盘 PNG 集合 = 截图测试 capture 引用集合
           （三集合非空，零基准/零引用明确失败），manifest 与重算结果
           逐字段一致，尺寸 361x800；并核对治理口径（Issue #358）：
           Roborazzi 根插件/应用依赖/FREEZE 登记/manifest 环境四处版本
           一致、FREEZE 张数与 expectedImageCount 一致、截图测试
           changeThreshold 全为 0f（零差异）。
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


def governance_errors(catalog, root=ROOT):
    """Issue #358 治理守卫：版本漂移、阈值回退、零清单明确失败。

    解析不到一律报错（未知格式不静默通过）。root 可注入供自测。
    """
    errors = []
    if not catalog.get("images") or not catalog.get("expectedImageCount"):
        errors.append("catalog 为空或 expectedImageCount 为 0：零基准明确失败")
    app_gradle = (root / "app/build.gradle.kts").read_text(encoding="utf-8")
    dep_versions = re.findall(
        r"io\.github\.takahirom\.roborazzi:roborazzi[a-z-]*:([0-9.]+)", app_gradle)
    if not dep_versions:
        errors.append("app/build.gradle.kts 解析不到 Roborazzi 依赖版本")
    elif len(set(dep_versions)) != 1:
        errors.append(f"Roborazzi 依赖版本不一致：{sorted(set(dep_versions))}")
    dep = dep_versions[0] if dep_versions else None
    root_gradle = (root / "build.gradle.kts").read_text(encoding="utf-8")
    m = re.search(r'id\("io\.github\.takahirom\.roborazzi"\)\s+version\s+"([0-9.]+)"',
                  root_gradle)
    if not m:
        errors.append("build.gradle.kts 解析不到 Roborazzi 插件版本")
    elif dep and m.group(1) != dep:
        errors.append(f"Roborazzi 插件版本 {m.group(1)} != 依赖版本 {dep}")
    freeze = (root / "docs/SCREENSHOT-BASELINE-FREEZE.md").read_text(encoding="utf-8")
    freeze_versions = re.findall(r"Roborazzi\s+([0-9]+\.[0-9]+\.[0-9]+)", freeze)
    if not freeze_versions:
        errors.append("FREEZE 文档解析不到 Roborazzi 登记版本")
    elif dep and any(v != dep for v in freeze_versions):
        errors.append(f"FREEZE Roborazzi 登记版本 {sorted(set(freeze_versions))} "
                      f"!= 依赖版本 {dep}（版本漂移，同步 FREEZE）")
    cm = re.search(r"(\d+)\s*张 Roborazzi", freeze)
    if not cm:
        errors.append("FREEZE 文档解析不到基准张数")
    elif int(cm.group(1)) != catalog.get("expectedImageCount"):
        errors.append(f"FREEZE 张数 {cm.group(1)} != expectedImageCount "
                      f"{catalog.get('expectedImageCount')}")
    thresholds = []
    for rel in TEST_FILES:
        text = (root / rel).read_text(encoding="utf-8")
        thresholds += re.findall(r"changeThreshold\s*=\s*([0-9.]+)f", text)
    if not thresholds:
        errors.append("截图测试解析不到 changeThreshold（零阈值声明缺失）")
    elif any(float(v) != 0.0 for v in thresholds):
        errors.append(f"changeThreshold 必须全为 0f（零差异口径 #358），实际 {thresholds}")
    return errors



def capture_refs(texts):
    """从截图测试源码提取 capture 引用集合。

    param-sheet 8 张是动态拼接文件名，只有源码真有拼接模式时才展开；
    无任何文件引用返回空集，由 check 明确判零测试失败（预置名单
    不能掩盖零引用，Issue #358 终审 P1）。
    """
    refs = set()
    for text in texts:
        refs |= set(re.findall(r"src/test/screenshots/([a-z0-9-]+\.png)", text))
        if "src/test/screenshots/param-sheet-$" in text:
            refs |= PARAM_SHEET
    return refs


def check(catalog):
    errors = governance_errors(catalog)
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
    refs = capture_refs([(ROOT / rel).read_text(encoding="utf-8")
                         for rel in TEST_FILES])
    if not refs:
        errors.append("截图测试 capture 引用为空：零测试明确失败")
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
