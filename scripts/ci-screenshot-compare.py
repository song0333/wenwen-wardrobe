#!/usr/bin/env python3
"""远程截图对比-only：不渲染，只校验本地提交的截图。

今日页渲染输入变更的 PR 必须提交 local-screenshots/manifest.json 和
after-light.png / after-dark.png（1264x2800，361x800dp 口径）。
校验：输入指纹与当前代码一致、图片哈希与 manifest 一致、尺寸合规，
再与基准图逐像素对比（通道差 >12 计差异，零容忍，同既有口径）。
基准取 PR 基点版本；PR 同时改基准时改与 PR 内基准比并打印警告，
基准更新须人工评审确认，不自动放行视觉变化。
非 UI 变更只校验基准尺寸并自比一遍证明对比管线可用。
长按预览基准（app/src/test/screenshots/wardrobe-longpress-preview-*.png）
与全仓 ScreenshotTest 基准同一口径：CI 不渲染 Roborazzi（对比-only，
见 ci.yml），基准由本地/tona recordRoborazzi 录制入仓，CI 校验
361x800 尺寸（check-screenshot-size.py）并在本脚本核对存在与尺寸；
基准相对 PR 基点变化时打印警告，须人工评审改前改后对比，不自动放行。
今日页整屏图是唯一逐像素对比对象（local-screenshots 候选对基准）。
信任边界：manifest 防误提交过期图，不证明截图真来自对应代码。
"""
import argparse
import hashlib
import json
import struct
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from importlib import import_module
fingerprint = import_module("screenshot-fingerprint").fingerprint

ROOT = Path(__file__).resolve().parent.parent
BASELINE_DIR = ROOT / "app/src/androidTest/screenshots/fullscreen"
LOCAL_DIR = ROOT / "local-screenshots"
SIZE = (1264, 2800)
CHANNEL_DELTA = 12


def png_size(path):
    head = path.read_bytes()[:24]
    if head[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    return struct.unpack(">II", head[16:24])


def sha256(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def baseline_from_base(base_sha, mode, tmp):
    rel = f"app/src/androidTest/screenshots/fullscreen/today-{mode}-full.png"
    out = tmp / f"base-{mode}.png"
    r = subprocess.run(["git", "show", f"{base_sha}:{rel}"],
                       cwd=ROOT, capture_output=True)
    if r.returncode != 0:
        return None
    out.write_bytes(r.stdout)
    return out


def compare(base_path, actual_path, diff_path):
    from PIL import Image
    base = Image.open(base_path).convert("RGB")
    actual = Image.open(actual_path).convert("RGB")
    if base.size != actual.size:
        return f"尺寸不一致 基准{base.size} 实际{actual.size}"
    w, h = actual.size
    bp, ap = base.load(), actual.load()
    diff = Image.new("RGB", (w, h), (0, 0, 0))
    dp = diff.load()
    changed = 0
    for y in range(h):
        for x in range(w):
            if any(abs(bp[x, y][c] - ap[x, y][c]) > CHANNEL_DELTA for c in range(3)):
                changed += 1
                dp[x, y] = (255, 0, 0)
    ratio = changed / (w * h)
    print(f"差异像素 {changed}/{w*h} = {ratio:.4%}，上限 0.00%")
    if changed:
        diff_path.parent.mkdir(parents=True, exist_ok=True)
        diff.save(diff_path)
        return f"与基准差异 {ratio:.4%} 超阈值，差异图 {diff_path}"
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--ui-changed", default="false")
    ap.add_argument("--base-sha", default="")
    ap.add_argument("--diff-dir", default="emulator-screenshots/diff")
    args = ap.parse_args()
    errors = []
    tmp = ROOT / "emulator-screenshots" / "base"
    tmp.mkdir(parents=True, exist_ok=True)

    for mode in ("light", "dark"):
        p = BASELINE_DIR / f"today-{mode}-full.png"
        if not p.exists() or png_size(p) != SIZE:
            errors.append(f"{mode}: 基准缺失或尺寸不是 {SIZE}：{p}")
        # 长按预览基准与全仓 ScreenshotTest 基准同一口径（见文件头）：
        # 存在加 361x800 尺寸校验，相对基点变化只警告不自动放行。
        preview = ROOT / "app/src/test/screenshots" / \
            f"wardrobe-longpress-preview-{mode}.png"
        if not preview.exists() or png_size(preview) != (361, 800):
            errors.append(f"{mode}: 长按预览基准缺失或尺寸不是 (361, 800)：{preview}")
        # 主题字体基准（Issue #122）同口径：存在加尺寸校验，CI Test
        # 作业另有 recordRoborazzi 渲染逐字节对比持续门禁。
        for percent in (100, 140):
            theme_font = ROOT / "app/src/test/screenshots" / \
                f"theme-font-{mode}-{percent}.png"
            if not theme_font.exists() or png_size(theme_font) != (361, 800):
                errors.append(
                    f"{mode}-{percent}: 主题字体基准缺失或尺寸不是 (361, 800)：{theme_font}")
    if args.base_sha:
        r = subprocess.run(
            ["git", "diff", "--name-only", f"{args.base_sha}...HEAD", "--",
             "app/src/test/screenshots/wardrobe-longpress-preview-light.png",
             "app/src/test/screenshots/wardrobe-longpress-preview-dark.png"],
            cwd=ROOT, capture_output=True, text=True)
        if r.stdout.strip():
            print("警告：本 PR 修改长按预览基准图，基准更新须人工评审确认"
                  "改前改后对比与真实 Dialog 亮暗证据")

    if args.ui_changed != "true":
        # 非 UI 变更：基准自比，证明对比管线可用，不要求本地截图
        for mode in ("light", "dark"):
            p = BASELINE_DIR / f"today-{mode}-full.png"
            if p.exists():
                e = compare(p, p, Path(args.diff_dir) / f"diff-{mode}.png")
                if e:
                    errors.append(f"{mode}: 自比失败 {e}")
        print("非 UI 变更：基准尺寸与对比管线校验完成")
    else:
        manifest_path = LOCAL_DIR / "manifest.json"
        if not manifest_path.exists():
            errors.append("UI 输入已变更但缺 local-screenshots/manifest.json，"
                          "先跑 scripts/local-precheck.sh 在本地截图再提交")
            manifest = {}
        else:
            manifest = json.loads(manifest_path.read_text())
            if manifest.get("schema") != 2:
                errors.append("manifest schema 不是 2，跑 scripts/make-screenshot-manifest.py 重新生成")
            if manifest.get("today_input_fingerprint") != fingerprint():
                errors.append("manifest 今日页输入指纹与当前代码不一致，截图已过期，本地重截")
            if manifest.get("size") != list(SIZE):
                errors.append(f"manifest 尺寸口径不是 {SIZE}")
        baseline_changed = False
        if args.base_sha:
            r = subprocess.run(
                ["git", "diff", "--name-only", f"{args.base_sha}...HEAD", "--",
                 "app/src/androidTest/screenshots/fullscreen/"],
                cwd=ROOT, capture_output=True, text=True)
            baseline_changed = bool(r.stdout.strip())
        if baseline_changed:
            print("警告：本 PR 同时修改基准图，基准更新须人工评审确认改前改后对比")
        for mode in ("light", "dark"):
            actual = LOCAL_DIR / f"after-{mode}.png"
            if not actual.exists():
                errors.append(f"{mode}: 缺本地截图 {actual}")
                continue
            if png_size(actual) != SIZE:
                errors.append(f"{mode}: 本地截图尺寸不是 {SIZE}")
            entry = (manifest.get("images") or {}).get(mode) or {}
            if entry.get("sha256") != sha256(actual):
                errors.append(f"{mode}: 图片哈希与 manifest 不一致")
            base = None
            if args.base_sha and not baseline_changed:
                base = baseline_from_base(args.base_sha, mode, tmp)
            if base is None:
                base = BASELINE_DIR / f"today-{mode}-full.png"
            e = compare(base, actual, Path(args.diff_dir) / f"diff-{mode}.png")
            if e:
                errors.append(f"{mode}: {e}")

    if errors:
        print("截图对比校验失败：")
        for e in errors:
            print("-", e)
        return 1
    print("截图对比校验通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())
