#!/usr/bin/env python3
"""auto-release.yml / release.yml 关键口径回归检查（Issue #285 终审）。

工作流 YAML 本身跑不了单测，这里锁住终审逐条修复的接线，防止
以后改工作流时悄悄退回：自动链路强制 test、手动与自动同一
并发组、detect 预打 tag 且用资产一致性口径筛完整 Release、
发布草稿暂存。逻辑本身由各脚本自测覆盖。
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
auto = (ROOT / ".github/workflows/auto-release.yml").read_text(encoding="utf-8")
release = (ROOT / ".github/workflows/release.yml").read_text(encoding="utf-8")
publish = (ROOT / "scripts/publish-update-channel.sh").read_text(encoding="utf-8")

failed = 0


def check(name, ok):
    global failed
    print(f"{'PASS' if ok else 'FAIL'} {name}")
    failed += 0 if ok else 1


# P1 自动链路强制 test 渠道，写不了 stable。
check("auto 传 expected_channel test", "expected_channel: test" in auto)
check("auto 渠道同步 EXPECTED_CHANNEL test",
      "EXPECTED_CHANNEL: test" in auto)
check("release 校验期望渠道与 tag 类型",
      "自动发版只发 test 渠道" in release)
check("publish 脚本强制期望渠道", "EXPECTED_CHANNEL" in publish)

# P1 手动 tag 与自动调用同一并发组。
check("并发组手动自动一致",
      "group: release-${{ inputs.tag || github.ref_name }}" in release)
check("并发组不再用 github.ref 全称",
      "release-${{ inputs.tag || github.ref }}" not in release)

# P1 失败低版不永久漏发：detect 预打全部待发 tag。
check("detect 预打待发 tag", "create-pending-tags.sh" in auto)
check("detect 有打 tag 写权限", "contents: write" in auto)
check("矩阵腿互不取消", auto.count("fail-fast: false") >= 2)

# P1/P2 完整性同一口径：detect 用一致性脚本，不再任意 .apk 算齐。
check("detect 用完整性脚本筛 Release",
      "list-complete-releases.py" in auto)
check("detect 不再任意 apk 算齐", 'endswith(".apk")' not in auto)
check("release 跳过构建前验资产一致",
      "verify-release-assets.py" in release)

# P1 clobber 半成品：发布草稿暂存，传完转正式。
check("release 新建草稿暂存", "--draft \\" in release)
check("release clobber 前转草稿", "--draft=true" in release)
check("release 传完转正式", "--draft=false" in release)
check("publish 更新仓草稿暂存", "--draft=true" in publish)

raise SystemExit(1 if failed else 0)
