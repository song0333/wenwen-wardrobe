set -euo pipefail
mkdir -p shots
adb shell wm size 1264x2800
adb shell wm density 560
adb shell settings put system font_scale 1.0
adb install app/build/outputs/apk/debug/app-debug.apk
for mode in light dark; do
  if [ "$mode" = dark ]; then adb shell cmd uimode night yes; else adb shell cmd uimode night no; fi
  adb shell am force-stop com.wenwen.wardrobe
  adb shell am start -n com.wenwen.wardrobe/.MainActivity
  sleep 15
  adb shell settings put global sysui_demo_allowed 1
  adb shell am broadcast -a com.android.systemui.demo -e command enter
  adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930
  adb shell am broadcast -a com.android.systemui.demo -e command battery -e level 100 -e plugged false
  adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4 -e fully true
  adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
  sleep 3
  adb exec-out screencap -p > shots/after-$mode.png
  ls -lh shots/after-$mode.png
done
