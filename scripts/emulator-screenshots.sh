#!/usr/bin/env bash
# CI 模拟器整屏截图：含状态栏和导航栏，亮暗各一张。
# 用法：emulator-screenshots.sh <改前APK> <改后APK> <输出目录>
# 改前改后装在同一台模拟器上先后截，同定义：同一设备、同一页面、同一演示数据。
set -euo pipefail

BEFORE_APK="$1"
AFTER_APK="$2"
OUT_DIR="$3"
mkdir -p "$OUT_DIR"

SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/usr/local/lib/android/sdk}}"
export ANDROID_SDK_ROOT="$SDK_ROOT" ANDROID_HOME="$SDK_ROOT"
export PATH="$SDK_ROOT/platform-tools:$SDK_ROOT/emulator:$SDK_ROOT/cmdline-tools/latest/bin:$PATH"
# avdmanager 新版默认把 AVD 放 ~/.config/.android/avd，emulator 只找 ~/.android/avd，
# 两边对不上会报 Unknown AVD name。统一指定目录，创建和启动都用同一处。
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"

# 规范定版 API 33，和 Ace 2 Pro 一致，最低版本先过
SYSTEM_IMAGE="system-images;android-33;google_apis;x86_64"
AVD_NAME="wenwen-ci"

# 装系统镜像（已装则跳过）。设备尺寸对齐 Magic6：1264x2800、density 560、361dp 宽。
if [ ! -d "$SDK_ROOT/system-images/android-33/google_apis/x86_64" ]; then
  yes | sdkmanager --licenses >/dev/null || true
  sdkmanager "$SYSTEM_IMAGE" "platform-tools" "emulator"
fi

if ! avdmanager list avd | grep -q "Name: $AVD_NAME"; then
  echo no | avdmanager create avd -n "$AVD_NAME" -k "$SYSTEM_IMAGE" -d pixel_6 --force
  # 新版工具把 AVD 放在 ~/.config/.android/avd，旧版在 ~/.android/avd，两处都找
  CONFIG="$(find "$HOME/.android/avd" "$HOME/.config/.android/avd" -path "*/$AVD_NAME.avd/config.ini" 2>/dev/null | head -n 1 || true)"
  [ -n "$CONFIG" ] || { echo "找不到 AVD config.ini"; avdmanager list avd; exit 1; }
  {
    echo "hw.lcd.width=1264"
    echo "hw.lcd.height=2800"
    echo "hw.lcd.density=560"
    echo "hw.ramSize=4096"
    echo "hw.cpu.ncore=4"
    echo "disk.dataPartition.size=2G"
    echo "hw.gpu.enabled=yes"
    echo "hw.gpu.mode=swiftshader_indirect"
    echo "hw.keyboard=yes"
  } >> "$CONFIG"
fi

ls -l /dev/kvm || echo "没有 /dev/kvm，模拟器只能软件模拟"
emulator -accel-check || true
emulator -avd "$AVD_NAME" -no-window -no-audio -no-boot-anim \
  -gpu swiftshader_indirect -no-snapshot -wipe-data -port 5554 \
  -cores 4 -memory 4096 -accel on \
  > "$OUT_DIR/emulator.log" 2>&1 &
EMULATOR_PID=$!
trap 'adb -s emulator-5554 emu kill >/dev/null 2>&1 || kill $EMULATOR_PID >/dev/null 2>&1 || true' EXIT

timeout 120 adb -s emulator-5554 wait-for-device || {
  echo "模拟器设备没上线"; tail -n 50 "$OUT_DIR/emulator.log"; exit 1;
}
for _ in $(seq 1 180); do
  kill -0 "$EMULATOR_PID" 2>/dev/null || {
    echo "模拟器进程已退出"; tail -n 50 "$OUT_DIR/emulator.log"; exit 1;
  }
  if [ "$(adb -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
    break
  fi
  sleep 5
done
[ "$(adb -s emulator-5554 shell getprop sys.boot_completed | tr -d '\r')" = "1" ] || {
  echo "模拟器启动超时"; tail -n 50 "$OUT_DIR/emulator.log"; exit 1;
}

# 关动画，状态栏进演示模式固定时钟和图标，截图才可比。
adb -s emulator-5554 shell settings put global window_animation_scale 0
adb -s emulator-5554 shell settings put global transition_animation_scale 0
adb -s emulator-5554 shell settings put global animator_duration_scale 0
# 固定字体缩放 1.0、时区、手势导航，和整屏基准定义一致
adb -s emulator-5554 shell settings put system font_scale 1.0
adb -s emulator-5554 shell settings put global time_zone Asia/Shanghai
adb -s emulator-5554 shell setprop persist.sys.timezone Asia/Shanghai || true
adb -s emulator-5554 shell cmd overlay enable com.android.internal.systemui.navbar.gestural >/dev/null 2>&1 || true
adb -s emulator-5554 shell settings put secure navigation_mode 2
adb -s emulator-5554 shell settings put global sysui_demo_allowed 1
adb -s emulator-5554 shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb -s emulator-5554 shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930 >/dev/null
adb -s emulator-5554 shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null
adb -s emulator-5554 shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true >/dev/null
adb -s emulator-5554 shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null

capture() {
  local apk="$1" label="$2"
  # 全新安装，不带上一版的进程和数据状态
  adb -s emulator-5554 uninstall com.wenwen.wardrobe >/dev/null 2>&1 || true
  adb -s emulator-5554 install "$apk" >/dev/null
  for mode in light dark; do
    if [ "$mode" = dark ]; then
      adb -s emulator-5554 shell cmd uimode night yes >/dev/null
    else
      adb -s emulator-5554 shell cmd uimode night no >/dev/null
    fi
    # 启动偶发卡死时重试一次，第二次还不行才判失败
    found=0
    for attempt in 1 2; do
    adb -s emulator-5554 shell am force-stop com.wenwen.wardrobe
    adb -s emulator-5554 logcat -c || true
    adb -s emulator-5554 shell am start -W -n com.wenwen.wardrobe/.MainActivity >/dev/null
    # 等今日页真正画出来再截。先等界面树里出现今日页标题；
    # 模拟器偶发 SystemUI 卡顿会让界面树导出一直失败，这时退到
    # 系统日志的 Displayed 记录（首帧已画完）再等画面稳定。
    for _ in $(seq 1 30); do
      adb -s emulator-5554 shell rm -f /sdcard/window_dump.xml
      adb -s emulator-5554 shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
      if adb -s emulator-5554 shell cat /sdcard/window_dump.xml 2>/dev/null | grep -q "今日搭配"; then
        found=1
        break
      fi
      if adb -s emulator-5554 logcat -d 2>/dev/null | grep -q "Displayed com.wenwen.wardrobe/.MainActivity"; then
        sleep 8
        found=1
        break
      fi
      sleep 2
    done
    if [ "$found" = 1 ]; then break; fi
    echo "$label-$mode 第 $attempt 次启动没画出来，重试"
    done
    if [ "$found" != 1 ]; then
      echo "今日页没画出来，放弃截图"
      adb -s emulator-5554 logcat -d > "$OUT_DIR/logcat-$label-$mode.txt" || true
      exit 1
    fi
    adb -s emulator-5554 shell pidof com.wenwen.wardrobe >/dev/null
    sleep 3
    adb -s emulator-5554 exec-out screencap -p > "$OUT_DIR/$label-$mode.png"
    echo "captured $label-$mode.png"
  done
}

capture "$BEFORE_APK" before
capture "$AFTER_APK" after

adb -s emulator-5554 shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null || true
ls -la "$OUT_DIR"
