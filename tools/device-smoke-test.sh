#!/usr/bin/env bash
# device-smoke.sh 的自测：只测不连真机的路径（APK 体积、参数校验）。
# 真机路径没法在 CI 里测，靠 docs/DEVICE-SELF-CHECK.md 双机手测。
set -u
cd "$(dirname "$0")/.." || exit 2

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
FAILED=0

expect_exit() { # expect_exit 期望码 说明 命令...
  local want="$1" desc="$2"
  shift 2
  "$@" >"$TMP/out" 2>&1
  local got=$?
  if [ "$got" -eq "$want" ]; then
    echo "ok - $desc"
  else
    echo "FAIL - $desc：期望退出码 $want，实际 $got"
    cat "$TMP/out"
    FAILED=1
  fi
}

# 小包：体积过，skip-device 时真机项跳过，整体退出 0
head -c 1048576 /dev/zero >"$TMP/small.apk"
expect_exit 0 "小 APK 体积通过" \
  bash tools/device-smoke.sh --skip-device --apk "$TMP/small.apk"

# strict 下有 SKIP 判失败，不许跳项过关
expect_exit 1 "strict 下跳过判失败" \
  bash tools/device-smoke.sh --skip-device --strict --apk "$TMP/small.apk"

# 正式包超 60MB：判失败（稀疏文件，不占真实磁盘）
truncate -s 61M "$TMP/big.apk"
expect_exit 1 "正式包超预算判失败" \
  bash tools/device-smoke.sh --skip-device --apk "$TMP/big.apk"

# debug 包超预算：只提醒不判失败，定版预算管正式包
mkdir -p "$TMP/debug"
truncate -s 61M "$TMP/debug/big.apk"
expect_exit 0 "debug 包超预算只提醒" \
  bash tools/device-smoke.sh --skip-device --apk "$TMP/debug/big.apk"

# APK 不存在：体积项 SKIP，非 strict 退出 0，输出里要写明跳过
expect_exit 0 "APK 不存在记 SKIP" \
  bash tools/device-smoke.sh --skip-device --apk "$TMP/nope.apk"
grep -q '\[SKIP\] 安装包体积' "$TMP/out" || {
  echo "FAIL - APK 不存在时输出没写明 SKIP"
  FAILED=1
}

# 参数校验
expect_exit 2 "未知选项报错" bash tools/device-smoke.sh --bogus
expect_exit 2 "--runs 非数字报错" bash tools/device-smoke.sh --runs abc
expect_exit 0 "--help 正常" bash tools/device-smoke.sh --help

if [ "$FAILED" -ne 0 ]; then
  echo "device-smoke 自测失败"
  exit 1
fi
echo "device-smoke 自测全部通过"
