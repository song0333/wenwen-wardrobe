#!/usr/bin/env bash
# 提交 PR 前本地截模拟器整屏图：含状态栏和导航栏，亮暗各一张。
# 本地先截、先看，CI 模拟器只在界面变更或手动触发时跑，不用每轮等 CI。
#
# 用法：
#   scripts/local-emulator-screenshots.sh                  # 构建当前代码，截改后图
#   scripts/local-emulator-screenshots.sh --base origin/main
#                                                          # 再从基点构建改前图，同设备先后截
#   scripts/local-emulator-screenshots.sh --apk app.apk    # 用现成 APK，不构建
#   scripts/local-emulator-screenshots.sh --device emulator-5554 --out /tmp/shots
#
# 设备：优先用 --device，其次已连接的模拟器或真机；都没有时尝试启动本地 AVD。
# 定义对齐规范：1264x2800、453dpi、361dp 宽、手势导航、状态栏演示模式固定。
set -euo pipefail
cd "$(dirname "$0")/.."

BASE=""
APK=""
DEVICE=""
OUT_DIR="build/local-emulator-screenshots"
while [ $# -gt 0 ]; do
  case "$1" in
    --base) BASE="$2"; shift 2 ;;
    --apk) APK="$2"; shift 2 ;;
    --device) DEVICE="$2"; shift 2 ;;
    --out) OUT_DIR="$2"; shift 2 ;;
    -h|--help) sed -n '2,16p' "$0"; exit 0 ;;
    *) echo "未知参数：$1" >&2; exit 2 ;;
  esac
done
mkdir -p "$OUT_DIR"

SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -n "$SDK_ROOT" ]; then
  export PATH="$SDK_ROOT/platform-tools:$SDK_ROOT/emulator:$PATH"
fi
command -v adb >/dev/null || { echo "找不到 adb，先装 Android SDK platform-tools" >&2; exit 1; }

build_apk() { # build_apk <源码目录> <输出APK>
  (cd "$1" && ./gradlew :app:assembleDebug --no-daemon -q)
  cp "$1/app/build/outputs/apk/debug/app-debug.apk" "$2"
}

AFTER_APK="$APK"
if [ -z "$AFTER_APK" ]; then
  AFTER_APK="$OUT_DIR/after.apk"
  echo "构建改后包..."
  build_apk "$PWD" "$AFTER_APK"
fi
[ -f "$AFTER_APK" ] || { echo "APK 不存在：$AFTER_APK" >&2; exit 1; }

BEFORE_APK=""
if [ -n "$BASE" ]; then
  BEFORE_APK="$OUT_DIR/before.apk"
  WORKTREE="$(mktemp -d)/before-src"
  git worktree add --detach "$WORKTREE" "$BASE" >/dev/null
  trap 'git worktree remove --force "$WORKTREE" >/dev/null 2>&1 || true' EXIT
  echo "构建改前包（$BASE）..."
  build_apk "$WORKTREE" "$BEFORE_APK"
fi

# 选设备：参数 > 已连接设备 > 启动本地 AVD
if [ -z "$DEVICE" ]; then
  DEVICE="$(adb devices | awk '$2=="device"{print $1; exit}')"
fi
if [ -z "$DEVICE" ]; then
  command -v emulator >/dev/null || { echo "没有已连接设备，也找不到 emulator 命令" >&2; exit 1; }
  AVD_NAME="${WENWEN_AVD:-wenwen-local}"
  echo "启动模拟器 $AVD_NAME..."
  emulator -avd "$AVD_NAME" -no-audio -no-boot-anim -port 5554 \
    > "$OUT_DIR/emulator.log" 2>&1 &
  DEVICE="emulator-5554"
fi

adb -s "$DEVICE" wait-for-device
for _ in $(seq 1 60); do
  [ "$(adb -s "$DEVICE" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 5
done
[ "$(adb -s "$DEVICE" shell getprop sys.boot_completed | tr -d '\r')" = "1" ] || {
  echo "设备启动超时：$DEVICE" >&2; exit 1;
}
echo "设备 $DEVICE，尺寸 $(adb -s "$DEVICE" shell wm size | tr -d '\r')，密度 $(adb -s "$DEVICE" shell wm density | tr -d '\r')"

# 关动画，状态栏演示模式固定时钟电量图标，截图才可比
adb -s "$DEVICE" shell settings put global window_animation_scale 0
adb -s "$DEVICE" shell settings put global transition_animation_scale 0
adb -s "$DEVICE" shell settings put global animator_duration_scale 0
adb -s "$DEVICE" shell settings put global sysui_demo_allowed 1
adb -s "$DEVICE" shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb -s "$DEVICE" shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930 >/dev/null
adb -s "$DEVICE" shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null
adb -s "$DEVICE" shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true >/dev/null
adb -s "$DEVICE" shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null

capture() { # capture <APK> <标签>
  adb -s "$DEVICE" install -r "$1" >/dev/null
  for mode in light dark; do
    if [ "$mode" = dark ]; then
      adb -s "$DEVICE" shell cmd uimode night yes >/dev/null
    else
      adb -s "$DEVICE" shell cmd uimode night no >/dev/null
    fi
    adb -s "$DEVICE" shell am force-stop com.wenwen.wardrobe
    adb -s "$DEVICE" shell am start -n com.wenwen.wardrobe/.MainActivity >/dev/null
    # 等进程起来再截，不靠固定 sleep 凑
    for _ in $(seq 1 30); do
      adb -s "$DEVICE" shell pidof com.wenwen.wardrobe >/dev/null 2>&1 && break
      sleep 1
    done
    sleep 2
    adb -s "$DEVICE" exec-out screencap -p > "$OUT_DIR/$2-$mode.png"
    echo "已截 $OUT_DIR/$2-$mode.png"
  done
}

[ -n "$BEFORE_APK" ] && capture "$BEFORE_APK" before
capture "$AFTER_APK" after

adb -s "$DEVICE" shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null || true
echo "完成。图在 $OUT_DIR，PR 描述里嵌入改前改后亮暗四张。"
