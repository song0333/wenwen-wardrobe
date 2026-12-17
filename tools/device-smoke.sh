#!/usr/bin/env bash
# 文文衣橱真机性能冒烟：冷启动、衣橱网格帧、内存、安装包体积。
# 预算真源：docs/ENGINEERING-SPECS.md 性能预算、docs/TEST-PLAN.md 第五节。
# 用法见 docs/DEVICE-SELF-CHECK.md。本脚本只做冒烟，不替代 Macrobenchmark。
set -u

PACKAGE="com.wenwen.wardrobe"
ACTIVITY=".MainActivity"
APK=""
RUNS=5
SERIAL=""
SKIP_DEVICE=0
INTERACTIVE_GRID=0
STRICT=0

COLD_BUDGET_MS="${COLD_BUDGET_MS:-2000}"
MEM_BUDGET_MB="${MEM_BUDGET_MB:-400}"
APK_BUDGET_MB="${APK_BUDGET_MB:-60}"
# 网格冒烟线：对应定版预算「60 帧不掉帧」。掉帧占比和 p95 任一超线判失败。
JANK_BUDGET_PCT="${JANK_BUDGET_PCT:-5}"
P95_BUDGET_MS="${P95_BUDGET_MS:-16}"

PASS=0
FAIL=0
WARN=0
SKIP=0

usage() {
  cat <<'EOF'
用法：tools/device-smoke.sh [选项]

  --apk PATH          要查体积的 APK。不给则找 app/build/outputs/apk/debug 下最新的
  --runs N            冷启动次数，默认 5。发版前建议 10，看中位数
  --serial SERIAL     指定 adb 设备。只连一台时不用给
  --interactive-grid  交互测网格帧：脚本清零帧统计后，你手动滚动衣橱网格约 10 秒再回车
  --skip-device       只查 APK 体积，不连真机
  --strict            有 SKIP 也判失败。发版前用这个，不许跳项蒙混过关
  -h, --help          显示本说明

退出码：0 全过，1 有失败（或 strict 下有跳过），2 用法错误或设备不可用。
预算可用环境变量覆盖：COLD_BUDGET_MS、MEM_BUDGET_MB、APK_BUDGET_MB、
JANK_BUDGET_PCT、P95_BUDGET_MS。覆盖只为排查，汇报结果时写明用的数值。
EOF
}

result() { # result 状态 名称 明细
  printf '[%s] %s：%s\n' "$1" "$2" "$3"
  case "$1" in
    PASS) PASS=$((PASS + 1)) ;;
    FAIL) FAIL=$((FAIL + 1)) ;;
    WARN) WARN=$((WARN + 1)) ;;
    SKIP) SKIP=$((SKIP + 1)) ;;
  esac
}

median() { # stdin 一行一个整数，输出中位数（偶数个取中间两数平均，向下取整）
  sort -n | awk '{ a[NR] = $1 } END {
    if (NR == 0) exit 1
    if (NR % 2 == 1) print a[(NR + 1) / 2]
    else print int((a[NR / 2] + a[NR / 2 + 1]) / 2)
  }'
}

while [ $# -gt 0 ]; do
  case "$1" in
    --apk) APK="${2:-}"; shift 2 ;;
    --runs) RUNS="${2:-}"; shift 2 ;;
    --serial) SERIAL="${2:-}"; shift 2 ;;
    --interactive-grid) INTERACTIVE_GRID=1; shift ;;
    --skip-device) SKIP_DEVICE=1; shift ;;
    --strict) STRICT=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "未知选项：$1" >&2; usage >&2; exit 2 ;;
  esac
done

case "$RUNS" in
  ''|*[!0-9]*) echo "--runs 必须是正整数，收到：$RUNS" >&2; exit 2 ;;
esac
[ "$RUNS" -ge 1 ] || { echo "--runs 必须是正整数，收到：$RUNS" >&2; exit 2; }

echo "文文衣橱真机性能冒烟"
echo "预算：冷启动中位数 <= ${COLD_BUDGET_MS}ms，内存 <= ${MEM_BUDGET_MB}MB，安装包 <= ${APK_BUDGET_MB}MB，网格掉帧 <= ${JANK_BUDGET_PCT}% 且 p95 <= ${P95_BUDGET_MS}ms"
echo

# ---- 安装包体积 ----
check_apk() {
  local apk="$APK"
  if [ -z "$apk" ]; then
    apk="$(ls -t app/build/outputs/apk/debug/*.apk 2>/dev/null | head -n 1)"
  fi
  if [ -z "$apk" ] || [ ! -f "$apk" ]; then
    result SKIP "安装包体积" "没找到 APK。先构建，或用 --apk 指定路径"
    return
  fi
  local bytes mb_x10 budget_bytes
  bytes="$(stat -c %s "$apk" 2>/dev/null || stat -f %z "$apk")"
  mb_x10=$((bytes * 10 / 1024 / 1024))
  budget_bytes=$((APK_BUDGET_MB * 1024 * 1024))
  local detail="$apk，$((mb_x10 / 10)).$((mb_x10 % 10))MB，预算 ${APK_BUDGET_MB}MB"
  if [ "$bytes" -le "$budget_bytes" ]; then
    result PASS "安装包体积" "$detail"
  elif printf '%s' "$apk" | grep -q '/debug/'; then
    # 定版预算管发给朋友的正式包。debug 包体积只作参考，不判失败。
    result WARN "安装包体积" "$detail。debug 包超预算只提醒，发版前拿正式包再测"
  else
    result FAIL "安装包体积" "$detail"
  fi
}

# ---- 真机部分 ----
adb_cmd() {
  if [ -n "$SERIAL" ]; then adb -s "$SERIAL" "$@"; else adb "$@"; fi
}

check_device_ready() {
  if ! command -v adb >/dev/null 2>&1; then
    echo "找不到 adb。装 Android platform-tools，并把 adb 放进 PATH。" >&2
    exit 2
  fi
  local state
  state="$(adb_cmd get-state 2>/dev/null || true)"
  if [ "$state" != "device" ]; then
    echo "adb 设备不可用（状态：${state:-无}）。连上真机、解锁、允许 USB 调试后重试；多台设备用 --serial 指定。" >&2
    exit 2
  fi
  local model release sdk font_scale size density
  model="$(adb_cmd shell getprop ro.product.model | tr -d '\r')"
  release="$(adb_cmd shell getprop ro.build.version.release | tr -d '\r')"
  sdk="$(adb_cmd shell getprop ro.build.version.sdk | tr -d '\r')"
  font_scale="$(adb_cmd shell settings get system font_scale | tr -d '\r')"
  size="$(adb_cmd shell wm size | tr -d '\r' | tail -n 1)"
  density="$(adb_cmd shell wm density | tr -d '\r' | tail -n 1)"
  # 不打印设备序列号，结果要贴进 PR 和发版记录，序列号不入仓不外传。
  echo "设备：$model，Android $release（SDK $sdk），字体缩放 $font_scale，$size，$density"
  local version
  version="$(adb_cmd shell dumpsys package "$PACKAGE" 2>/dev/null | grep -m1 'versionName=' | sed 's/^ *//' | tr -d '\r')"
  if [ -z "$version" ]; then
    echo "设备上没装 $PACKAGE。先装要测的包再跑。" >&2
    exit 2
  fi
  echo "已装版本：$version"
  echo
}

check_cold_start() {
  local times="" i out total
  for i in $(seq 1 "$RUNS"); do
    adb_cmd shell am force-stop "$PACKAGE" >/dev/null
    sleep 1
    out="$(adb_cmd shell am start -W -n "$PACKAGE/$ACTIVITY" 2>&1 | tr -d '\r')"
    total="$(printf '%s\n' "$out" | sed -n 's/^TotalTime: *\([0-9][0-9]*\).*/\1/p')"
    if [ -z "$total" ]; then
      result FAIL "冷启动" "第 $i 次没读到 TotalTime，am start 输出：$(printf '%s' "$out" | head -n 3 | tr '\n' ' ')"
      return
    fi
    echo "冷启动第 $i/$RUNS 次：${total}ms"
    times="$times$total
"
  done
  local med
  med="$(printf '%s' "$times" | median)"
  # TotalTime 是首帧画完的时间，不等于今日页可点。清单里还要手点一次确认可交互。
  if [ "$med" -le "$COLD_BUDGET_MS" ]; then
    result PASS "冷启动" "中位数 ${med}ms，预算 ${COLD_BUDGET_MS}ms，共 $RUNS 次"
  else
    result FAIL "冷启动" "中位数 ${med}ms，预算 ${COLD_BUDGET_MS}ms，共 $RUNS 次"
  fi
}

sample_memory_mb() { # 输出当前 TOTAL PSS 的 MB 整数，读不到输出空
  adb_cmd shell dumpsys meminfo "$PACKAGE" 2>/dev/null | tr -d '\r' |
    awk '/TOTAL PSS:/ { print int($3 / 1024); exit }
         /^ *TOTAL:/ { print int($2 / 1024); exit }'
}

check_memory() {
  local mb
  mb="$(sample_memory_mb)"
  if [ -z "$mb" ]; then
    result FAIL "内存" "读不到 dumpsys meminfo 的 TOTAL PSS，确认 App 还在前台运行"
    return
  fi
  # 这里是冷启动后的常驻值。批量导入的峰值要在导入过程中另测，见清单。
  if [ "$mb" -le "$MEM_BUDGET_MB" ]; then
    result PASS "内存" "冷启动后 TOTAL PSS ${mb}MB，预算 ${MEM_BUDGET_MB}MB"
  else
    result FAIL "内存" "冷启动后 TOTAL PSS ${mb}MB，预算 ${MEM_BUDGET_MB}MB"
  fi
}

check_grid() {
  if [ "$INTERACTIVE_GRID" -ne 1 ]; then
    result SKIP "衣橱网格帧" "没开 --interactive-grid。网格帧要人手滚动，脚本不假装测过"
    return
  fi
  adb_cmd shell dumpsys gfxinfo "$PACKAGE" reset >/dev/null 2>&1
  echo "现在在真机上打开衣橱页，上下快速滚动网格约 10 秒，滚完回终端按回车。"
  printf '滚完按回车继续...'
  read -r _ || true
  local stats total janky p95
  stats="$(adb_cmd shell dumpsys gfxinfo "$PACKAGE" 2>/dev/null | tr -d '\r')"
  total="$(printf '%s\n' "$stats" | sed -n 's/^Total frames rendered: *\([0-9][0-9]*\).*/\1/p' | head -n 1)"
  janky="$(printf '%s\n' "$stats" | sed -n 's/^Janky frames: *\([0-9][0-9]*\) (\([0-9.]*\)%).*/\2/p' | head -n 1)"
  p95="$(printf '%s\n' "$stats" | sed -n 's/^95th percentile: *\([0-9][0-9]*\)ms.*/\1/p' | head -n 1)"
  if [ -z "$total" ] || [ "$total" -eq 0 ] || [ -z "$janky" ] || [ -z "$p95" ]; then
    result FAIL "衣橱网格帧" "帧统计读不全（总帧 ${total:-无}，掉帧 ${janky:-无}%，p95 ${p95:-无}ms）。确认滚动时 App 在前台"
    return
  fi
  local over=0
  awk -v j="$janky" -v b="$JANK_BUDGET_PCT" 'BEGIN { exit !(j > b) }' && over=1
  [ "$p95" -gt "$P95_BUDGET_MS" ] && over=1
  local detail="总帧 $total，掉帧 ${janky}%（冒烟线 ${JANK_BUDGET_PCT}%），p95 ${p95}ms（冒烟线 ${P95_BUDGET_MS}ms）"
  if [ "$over" -eq 0 ]; then
    result PASS "衣橱网格帧" "$detail"
  else
    result FAIL "衣橱网格帧" "$detail"
  fi
  local mb
  mb="$(sample_memory_mb)"
  [ -n "$mb" ] && echo "滚动后内存 TOTAL PSS：${mb}MB（预算 ${MEM_BUDGET_MB}MB，超了按失败处理，见清单）"
}

check_apk
if [ "$SKIP_DEVICE" -eq 1 ]; then
  result SKIP "真机检查" "用了 --skip-device，冷启动、内存、网格帧都没测"
else
  check_device_ready
  check_cold_start
  check_memory
  check_grid
fi

echo
echo "汇总：PASS $PASS，FAIL $FAIL，WARN $WARN，SKIP $SKIP"
if [ "$FAIL" -gt 0 ]; then exit 1; fi
if [ "$STRICT" -eq 1 ] && [ "$SKIP" -gt 0 ]; then
  echo "strict 模式：有跳过项，判失败。补测后再发版。"
  exit 1
fi
exit 0
