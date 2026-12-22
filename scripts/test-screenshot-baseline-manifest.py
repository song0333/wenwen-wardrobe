#!/usr/bin/env python3
"""screenshot-baseline-manifest 治理守卫自测（Issue #358）。

覆盖：一致通过、FREEZE 版本漂移失败、插件/依赖版本不一致失败、
changeThreshold 非零失败、零 catalog 失败、解析不到失败。
用临时目录造最小夹具，不碰真实基准。
"""
import importlib.util
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location(
    "manifest", ROOT / "scripts/screenshot-baseline-manifest.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)

CATALOG = {"expectedImageCount": 2, "images": [{"path": "a.png"}, {"path": "b.png"}]}


def fixture(root, freeze_version="1.76.0", plugin="1.76.0", dep="1.76.0",
            threshold="0", count=2):
    (root / "app/src/test/java/com/wenwen/wardrobe").mkdir(parents=True)
    (root / "docs").mkdir(parents=True)
    (root / "build.gradle.kts").write_text(
        f'id("io.github.takahirom.roborazzi") version "{plugin}" apply false\n')
    (root / "app/build.gradle.kts").write_text(
        f'testImplementation("io.github.takahirom.roborazzi:roborazzi:{dep}")\n'
        f'testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:{dep}")\n')
    (root / "docs/SCREENSHOT-BASELINE-FREEZE.md").write_text(
        f"{count} 张 Roborazzi 基准图，Roborazzi {freeze_version}，零差异。\n")
    for name in ("ScreenshotTest.kt", "AsyncPhotoScreenshotTest.kt"):
        (root / f"app/src/test/java/com/wenwen/wardrobe/{name}").write_text(
            f"compareOptions = RoborazziOptions.CompareOptions(changeThreshold = {threshold}f)\n")


def run(**kw):
    with tempfile.TemporaryDirectory() as d:
        root = Path(d)
        fixture(root, **kw)
        return mod.governance_errors(CATALOG, root=root)


assert run() == [], run()
assert any("漂移" in e for e in run(freeze_version="1.32.0")), run(freeze_version="1.32.0")
assert any("插件版本" in e for e in run(plugin="1.32.0"))
assert any("changeThreshold" in e for e in run(threshold="0.01"))
assert any("张数" in e for e in run(count=183))
empty = mod.governance_errors({"expectedImageCount": 0, "images": []},
                              root=ROOT)
assert any("零基准" in e for e in empty), empty
assert mod.capture_refs(["", ""]) == set(), "零引用必须为空集"
assert mod.capture_refs(['"src/test/screenshots/today-light.png"']) == {"today-light.png"}
dyn = mod.capture_refs(['"src/test/screenshots/param-sheet-$state-"'])
assert dyn == mod.PARAM_SHEET and len(dyn) == 8, dyn
print("test-screenshot-baseline-manifest: PASS (9 cases)")
