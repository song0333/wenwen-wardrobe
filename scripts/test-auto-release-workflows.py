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

# P1 低版同步失败被高版渠道越过不退出补齐集：detect 查更新仓
# 逐版完整性与清单批次，不只看源码完整与渠道 versionCode。
check("detect 查更新仓逐版完整性",
      "--repo song0333/wenwen-wardrobe-updates" in auto)
check("detect 传更新仓完整列表",
      "--updates-releases-file /tmp/updates-complete-releases.txt" in auto)
check("detect 带清单批次哈希比对",
      auto.count("--with-manifest-digest") >= 2)
# P1 更新仓旧资产自洽复用但渠道清单新批次失配：复用只认与
# 源码逐字节同批，不同批 clobber 换新后才提交渠道清单。
check("publish 复用逐字节同批", "cmp -s" in publish)
check("publish 不同批 clobber 换新", "不同批" in publish)
# P1 源码草稿不进公开渠道：同步前查 isDraft 拒绝。
check("publish 校验源码非草稿", "isDraft" in publish
      and "拒绝进公开渠道" in publish)
# Wangmin P1 同版换批渠道清单提交失败退出补齐：detect 必须拿到
# 渠道清单原文哈希与源码批次核对，只传 versionCode 不够。
check("detect 传渠道清单批次哈希",
      "--channel-manifest-digest" in auto)
check("detect 算渠道清单原文哈希", "sha256sum /tmp/channel-manifest.json" in auto)
# Wangmin P1 更新仓同 tag 资产修改无互斥：自动 publish-channel
# 与手动 tag 发版同一并发组，publish 脚本（自动与手动共用）再用
# 更新仓锁 ref 互斥同 tag 资产修改，草稿切换不被另一路公开半成品。
check("publish-channel 与手动发版同一并发组",
      "group: release-${{ matrix.tag }}" in auto)
check("publish 脚本同 tag 锁 ref", "refs/locks/publish-" in publish)
check("publish 锁释放带 lease 核对", "--force-with-lease" in publish)
# Wangmin P1 渠道引用版原地换批窗口失配：渠道已引用本版且
# 不同批时 fail-closed 拒绝原地换批、要求新版本，不转草稿、
# 不保持公开逐件 clobber；下载现有资产失败不误判不同批。
check("publish 渠道引用不同批拒绝原地换批",
      "CHANNEL_REFERENCES_TAG" in publish
      and "refuse_channel_referenced_rebatch" in publish
      and "拒绝原地换批" in publish and "新版本" in publish)
# Wangmin P1 丢锁回滚写入：每一步远端写前隔离校验，丢锁后
# 禁止任何写含回滚，脚本无回滚上传路径。
check("publish 丢锁后禁止任何写含回滚",
      publish.count("assert_publish_lock_held") >= 8
      and "无回滚写" in publish
      and "回滚更新仓" not in publish)
check("publish 下载失败不误判不同批",
      "拒绝误判不同批覆盖" in publish)
# Wangmin P2 锁续租隔离：持锁后台续租，写前隔离校验。
check("publish 锁续租与隔离校验",
      "start_lock_heartbeat" in publish
      and "assert_publish_lock_held" in publish
      and "PUBLISH_LOCK_RENEW_SECONDS" in publish)
# Wangmin P1 锁接管在途写入：永不自动打破过期锁，锁龄超阈值
# fail-closed 等人工清理，脚本无打破接管路径。
check("publish 永不自动打破过期锁人工清理",
      "永不自动打破过期锁" in publish
      and "print_manual_lock_cleanup" in publish
      and "git/refs/locks/publish-" in publish
      and "打破接管" not in publish
      and "已接管" not in publish)

# Codex 终审 P1：PUBLISH_LOCK_STALE_SECONDS 非法值（0、负数、
# 前导零 08、非数字、超大溢出）启动即 fail-closed 拒绝，
# 不静默回退默认 1800；校验在抢锁与克隆之前、只校验一次，
# 抢锁与续租共用同一已校验值。
check("publish 非法STALE阈值fail-closed",
      "LOCK_STALE_SECONDS" in publish
      and "^[1-9][0-9]{0,9}$" in publish
      and "PUBLISH_LOCK_STALE_SECONDS 不合法" in publish
      and "stale=1800" not in publish
      and publish.index("LOCK_STALE_SECONDS")
      < publish.index("git clone"))

# 锁龄边界：恰等于阈值（只判大于）、未来时间戳、解析失败
# （空/非数字/前导零 08/0008/010 先清成读不到）都按活锁
# 等待，不误判疑似死锁，坏值不进算术：bash 前导零按八进制
# 解析，08 报错打崩、010 误算成 8。行为由 publish 自测第
# 26 节实测，这里只钉接线口径防回退。
check("publish 锁龄边界等于阈值未来解析失败含前导零按活锁等待",
      "case \"$remote_epoch\" in ''|*[!0-9]*|0?*) remote_epoch=\"\" ;; esac"
      in publish
      and "-gt \"$stale\"" in publish
      and "-ge \"$stale\"" not in publish)

raise SystemExit(1 if failed else 0)
