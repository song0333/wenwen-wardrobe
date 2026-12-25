#!/usr/bin/env bash
# E2E 冒烟入口（Issue #562）：生成种子包、推送到设备 Downloads、
# 按文件名顺序串行跑 e2e/flows 全部流程（01 清数据种子入库，
# 其余依赖这份衣橱，不能并行），JUnit 报告落 e2e-report/。
# 前置：设备已连接且已装 debug 包，maestro 在 PATH。
set -uo pipefail
cd "$(dirname "$0")/.."
export MAESTRO_CLI_NO_ANALYTICS=1
mkdir -p e2e-report
python3 e2e/fixtures/make_seed_package.py e2e-report/seed.wenwen-muse || exit 1
adb push e2e-report/seed.wenwen-muse /sdcard/Download/seed.wenwen-muse || exit 1
fail=0
for flow in e2e/flows/*.yaml; do
  name="$(basename "$flow" .yaml)"
  echo "== $name"
  if ! time maestro test "$flow" --format junit --output "e2e-report/$name.xml"; then
    fail=1
  fi
done
exit "$fail"
