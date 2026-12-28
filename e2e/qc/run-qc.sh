#!/usr/bin/env bash
# QC 仿真集入口（Issue #665）：审计脱敏与哈希、生成 54 件合成包、
# 推送 Downloads、按文件名顺序串行跑四条 QC 旅程（QC-01 清数据
# 入库 48 件，其余依赖这份衣橱）。JUnit 报告落 e2e-report/qc-*.xml，
# 与七条冒烟同汇总。非必需检查，升必需须用户新批准（#564 口径）。
# 失败定位：报告文件名含旅程 ID，样本版本见 e2e/qc/qc-manifest.json。
set -uo pipefail
cd "$(dirname "$0")/../.."
export MAESTRO_CLI_NO_ANALYTICS=1
mkdir -p e2e-report
python3 e2e/qc/audit_qc.py || exit 1
python3 e2e/qc/make_qc_package.py e2e-report/wenwen-qc54.wenwen-muse || exit 1
adb push e2e-report/wenwen-qc54.wenwen-muse /sdcard/Download/wenwen-qc54.wenwen-muse || exit 1
# 文件选择器按 MediaStore 索引列文件：刚推送的包未扫描时选择器里
# 看不见（CI 首跑实测），主动触发扫描并等索引落定
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
  -d file:///sdcard/Download/wenwen-qc54.wenwen-muse >/dev/null 2>&1 || true
sleep 5
fail=0
for flow in e2e/qc/flows/*.yaml; do
  name="$(basename "$flow" .yaml)"
  echo "== $name"
  if ! time maestro test "$flow" --format junit --output "e2e-report/$name.xml"; then
    fail=1
    adb exec-out screencap -p > "e2e-report/$name-fail.png" || true
  fi
done
exit "$fail"
