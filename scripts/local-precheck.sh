#!/usr/bin/env bash
# push 前本地一键预检：lint + 单测 + 本地截图对比，治截图失败进 CI 重跑。
# UI 改动时先用 scripts/local-emulator-screenshots.sh 截亮暗整屏图，
# 放进 local-screenshots/after-light.png 与 after-dark.png，再跑本脚本。
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew :app:lintDebug :app:testDebugUnitTest --no-daemon
python3 scripts/check-screenshot-size.py
if [ -f local-screenshots/after-light.png ]; then
  python3 scripts/make-screenshot-manifest.py
  python3 scripts/ci-screenshot-compare.py --ui-changed true
else
  echo "无本地截图，跳过截图对比（UI 改动须先本地截图）"
fi
echo "本地预检通过"
