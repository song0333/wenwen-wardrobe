#!/usr/bin/env python3
"""模拟器整屏截图对比和系统栏断言。

对比：改后图和入仓基准逐像素比，状态栏左右图标区和底部手势条区遮罩
（时钟、电量、手势条每次运行都可能变），其余区域差异比例超阈值判失败。
断言：状态栏中部和屏幕底部两角的颜色必须等于页面底色，证明沉浸铺满、
底栏下方没有异色轨道；状态栏图标亮色下要有深色像素、暗色下要有浅色像素。
基准缺失直接失败，不许现录现过；先从 CI 产物下载改后图，人工确认后入仓。
"""
import argparse
import sys
from pathlib import Path

from PIL import Image

PAGE_BG = {"light": (255, 255, 255), "dark": (0x10, 0x0E, 0x0C)}
TOLERANCE = {"light": 10, "dark": 16}
DIFF_RATIO_LIMIT = 0.002  # 遮罩外差异像素占比上限 0.2%
CHANNEL_DELTA = 12


def median_color(img, box):
    crop = img.crop(box).convert("RGB")
    pixels = list(crop.getdata())
    return tuple(sorted(p[c] for p in pixels)[len(pixels) // 2] for c in range(3))


def close(color, target, tolerance):
    return all(abs(color[c] - target[c]) <= tolerance for c in range(3))


def check_mode(mode, baseline_path, actual_path, diff_path):
    errors = []
    if not baseline_path.exists():
        return [f"{mode}: 基准缺失 {baseline_path}，从 CI 产物下载改后图人工确认后入仓"]
    base = Image.open(baseline_path).convert("RGB")
    actual = Image.open(actual_path).convert("RGB")
    if base.size != actual.size:
        return [f"{mode}: 尺寸不一致 基准{base.size} 实际{actual.size}"]
    w, h = actual.size
    dp = w / 361.0  # 361dp 宽定版

    # 系统栏断言
    top_center = median_color(actual, (int(w / 2 - 20 * dp), int(8 * dp),
                                       int(w / 2 + 20 * dp), int(20 * dp)))
    if not close(top_center, PAGE_BG[mode], TOLERANCE[mode]):
        errors.append(f"{mode}: 状态栏中部颜色 {top_center} 不是页面底色 {PAGE_BG[mode]}，灰条可能还在")
    for name, box in {
        "左下角": (int(4 * dp), int(h - 10 * dp), int(12 * dp), int(h - 2 * dp)),
        "右下角": (int(w - 12 * dp), int(h - 10 * dp), int(w - 4 * dp), int(h - 2 * dp)),
    }.items():
        corner = median_color(actual, box)
        if not close(corner, PAGE_BG[mode], TOLERANCE[mode]):
            errors.append(f"{mode}: {name}颜色 {corner} 不是页面底色 {PAGE_BG[mode]}，底栏下方可能有轨道条")
    icon_zone = actual.crop((0, 0, int(90 * dp), int(28 * dp))).convert("L")
    if mode == "light":
        count = sum(1 for v in icon_zone.getdata() if v < 80)
        if count < 50:
            errors.append(f"{mode}: 状态栏左区深色像素只有 {count}，亮色下图标应为深色")
    else:
        count = sum(1 for v in icon_zone.getdata() if v > 180)
        if count < 50:
            errors.append(f"{mode}: 状态栏左区浅色像素只有 {count}，暗色下图标应为浅色")

    # 基准对比，遮罩易变区
    def masked(x, y):
        if y < 32 * dp and (x < 90 * dp or x > w - 90 * dp):
            return True
        if y > h - 24 * dp and abs(x - w / 2) < 60 * dp:
            return True
        return False

    base_px, actual_px = base.load(), actual.load()
    diff = Image.new("RGB", (w, h), (0, 0, 0))
    diff_px = diff.load()
    total = changed = 0
    for y in range(h):
        for x in range(w):
            if masked(x, y):
                continue
            total += 1
            if any(abs(base_px[x, y][c] - actual_px[x, y][c]) > CHANNEL_DELTA for c in range(3)):
                changed += 1
                diff_px[x, y] = (255, 0, 0)
    ratio = changed / total if total else 0
    print(f"{mode}: 差异像素 {changed}/{total} = {ratio:.4%}，上限 {DIFF_RATIO_LIMIT:.2%}")
    if ratio > DIFF_RATIO_LIMIT:
        diff_path.parent.mkdir(parents=True, exist_ok=True)
        diff.save(diff_path)
        errors.append(f"{mode}: 与基准差异 {ratio:.4%} 超阈值，差异图 {diff_path}")
    return errors


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--baseline-dir", required=True)
    parser.add_argument("--actual-dir", required=True)
    parser.add_argument("--diff-dir", default="emulator-screenshots/diff")
    args = parser.parse_args()
    errors = []
    for mode in ("light", "dark"):
        errors += check_mode(
            mode,
            Path(args.baseline_dir) / f"scaffold-{mode}.png",
            Path(args.actual_dir) / f"after-{mode}.png",
            Path(args.diff_dir) / f"diff-{mode}.png",
        )
    if errors:
        print("模拟器整屏截图检查失败：")
        for e in errors:
            print("-", e)
        return 1
    print("模拟器整屏截图检查通过：沉浸铺满、底栏无轨道、与基准一致")
    return 0


if __name__ == "__main__":
    sys.exit(main())
