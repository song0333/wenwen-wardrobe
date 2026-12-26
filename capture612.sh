#!/bin/bash
set -euo pipefail
mkdir -p capture-out
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell wm size 1264x2800
adb shell wm density 560
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings put system font_scale 1.0
for mode in light dark; do
  if [ "$mode" = dark ]; then adb shell cmd uimode night yes; else adb shell cmd uimode night no; fi
  adb shell am force-stop com.wenwen.wardrobe
  adb shell am start -n com.wenwen.wardrobe/.MainActivity
  sleep 12
  adb shell settings put global sysui_demo_allowed 1
  adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930 >/dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false >/dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true >/dev/null
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null
  sleep 4
  adb exec-out screencap -p > "capture-out/after-$mode.png"
  ls -la "capture-out/after-$mode.png"
done
adb shell am broadcast -a com.android.systemui.demo -e command exit >/dev/null || true
echo CAPTURE612_DONE
