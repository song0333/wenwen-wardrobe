#!/usr/bin/env bash
set -euo pipefail

# 把源码仓库已发布的 APK 和签名清单同步到公开更新渠道。
# 用法：scripts/publish-update-channel.sh v0.1.0-test.5
#
# 防倒退口径（Issue #285 终审修复）：
# - 不再用 raw.githubusercontent 读渠道清单、读失败回退 0 放行。
#   raw 有 CDN 缓存且失败被吞，会把已有更高版本覆盖成旧版。
# - 先克隆更新仓，以克隆到的 channels/<渠道>/manifest.json 为准
#   判断倒退；清单文件存在但解析失败/字段不合法一律报错退出，
#   不覆盖。清单文件不存在才是渠道首次发布。
# - 推送被并发提交顶掉（non-fast-forward）时重新拉取、重新判断
#   倒退后再决定补推还是跳过，不拿旧克隆硬覆盖并发的新清单；
#   并发版本同 versionCode 不同版本名同样拒绝覆盖。
# - 同步前用 verify-release-assets.py 校验源码三件资产同一批
#   （清单字段、渠道、versionCode 推导、APK 哈希/大小、签名），
#   clobber 半成品混批资产绝不进渠道。EXPECTED_CHANNEL 环境变量
#   强制期望渠道：自动发版链路传 test，清单写 stable 直接拒绝，
#   自动链路永远写不了朋友机 stable 渠道。本地手动不设则按
#   清单渠道走（仍校验渠道与版本类型一致）。
# - 更新仓 Release 先转草稿再 clobber、传完转回正式；中途失败
#   留草稿不留混批正式资产。已有资产只有与源码三件逐字节同批
#   才跳过上传：渠道未引用本版时旧资产自洽但与源码新批次
#   失配必须 clobber 换新，否则渠道清单（源码新批次）会指向
#   更新仓里不存在的那批 APK。渠道清单在上传完成后才提交，
#   顺序保证清单与更新仓资产始终同批。
# - 例外（Wangmin P1）：渠道清单已引用本版时，更新仓 Release
#   是现行渠道下载源，绝不原地换批。转草稿会让现行 APK 立刻
#   404；保持公开逐件 clobber 同样有失配窗口：清单签名先换、
#   APK 后换时更新仓清单与 APK 不同批，APK 换完、渠道清单
#   提交前渠道旧清单又与新 APK 哈希失配，任一顺序都存在
#   渠道清单与 APK 对不上的窗口。所以渠道引用本版且更新仓
#   资产与源码不同批（或资产不完整、Release 缺失，无法证明
#   同批）时 fail-closed：任何写之前拒绝原地换批、要求发新
#   版本（新 tag），渠道与更新仓资产都不动，可用渠道不被
#   打坏。只有更新仓三件与源码逐字节同批才放行（正式版无
#   写、草稿只转正式，随后渠道清单提交把旧批次清单换新批，
#   关闭的是既有失配、不新造窗口）。判断同批时下载更新仓
#   资产失败（网络等）与下载成功但字节不同是两回事：下载
#   失败无法判断批次，直接报错退出、绝不误判不同批去覆盖
#   本来同批的渠道引用 Release，下轮重试。
# - 源码 Release 必须是正式版：草稿暂存中途失败留下的草稿
#   资产再自洽也不许进公开渠道，同步前先查 isDraft 拒绝。
# - 更新仓同 tag 资产修改互斥（Wangmin P1）：自动链路与手动
#   运行共用本脚本，先在更新仓抢锁 ref
#   refs/locks/publish-<tag>（空 lease 原子创建，只在锁不存在
#   时成功），持锁期间才下载源码资产（等锁期间源码换批不拿
#   旧快照回滚渠道）、草稿暂存/clobber/转正式/提交渠道
#   清单，退出时带 lease 核对删锁。另一路持锁时等待，超时
#   报错绝不无锁发布——两路交错切草稿会把对方传一半的混批
#   资产转成公开正式版。
# - 永不自动打破过期锁（Wangmin P1 锁接管在途写入）：锁龄
#   超过 PUBLISH_LOCK_STALE_SECONDS（默认 1800）未续租也
#   绝不接管。持锁进程可能只是被暂停（runner 冻结、
#   网络分区，心跳同停），已经发出的在途写入（上传、推渠道
#   清单）无法靠写前隔离校验拦住；接管后原持锁者恢复，
#   在途写入会与接管者交错。锁龄超阈值 fail-closed 立即
#   报错并给出人工清理办法：人先确认自动与手动发布都不在
#   跑，再删锁 ref 后重跑。宁可停发等人工，不冒交错写风险。
# - 疑似死锁阈值配置 fail-closed（Codex 终审 P1）：
#   PUBLISH_LOCK_STALE_SECONDS 设了就必须是无前导零的正
#   整数秒（默认 1800、空值同默认、上限 10 位防算术溢出）。
#   0 会让活锁一被等待就误判疑似死锁；负数、非数字原先被
#   静默改回默认照常发布，掩盖配置错误；08 这类前导零值
#   进 bash 算术按八进制解析，续租间隔推导报错、心跳根本
#   没启动却照常发布，慢上传必被等锁方误判。非法值启动即
#   报错拒绝：不抢锁、不改资产、不推渠道，不回退默认值。
# - 锁续租与隔离（Wangmin P2，续租保留）：持锁期间后台心跳
#   按 PUBLISH_LOCK_RENEW_SECONDS（默认疑似死锁阈值的三分
#   之一、上限 300 秒）带 lease 核对续租锁提交时间，锁龄
#   始终新鲜，等锁方能分清活锁与疑似死锁、慢上传不被误判
#   疑似死锁 fail-closed。每一步远端写之前（转草稿、上传、
#   新建、转正式、推渠道清单）再核对锁 ref 仍是自己持有的
#   那把（隔离校验），锁已被人工删除或读不到就报错停写，
#   丢锁后禁止任何写、含回滚写：本脚本不做失败回滚，失败
#   留草稿或原状由持锁的下轮运行补齐，绝不无锁回滚与另一
#   路交错（Wangmin P1）。退出先停心跳再带 lease 删锁，只
#   删自己那把；删锁失败留下的锁同样等人工清理，不自动打破。
# - 并发重试重判核对批次：并发已发布同版但清单是旧批次时
#   不能当已同步退出（本路已把更新仓资产换新批，渠道旧清单
#   会指向不存在的 APK），清单与签名逐字节同批才算已同步，
#   不同批继续提交本路新批次清单。
TAG="${1:?用法: scripts/publish-update-channel.sh <tag>}"
VERSION="${TAG#v}"
APK="wenwen-wardrobe-v${VERSION}.apk"
SOURCE_REPO="${SOURCE_REPO:-song0333/wenwen-wardrobe}"
UPDATE_REPO="${UPDATE_REPO:-song0333/wenwen-wardrobe-updates}"
# 疑似死锁阈值先校验再做任何事（Codex 终审 P1，见文件头）：
# 非法值 fail-closed 拒绝发布，不静默回退默认、不抢锁。
LOCK_STALE_SECONDS="${PUBLISH_LOCK_STALE_SECONDS:-1800}"
if [[ ! "$LOCK_STALE_SECONDS" =~ ^[1-9][0-9]{0,9}$ ]]; then
  printf 'PUBLISH_LOCK_STALE_SECONDS 不合法（%q）：必须是无前导零的正整数秒（默认 1800），拒绝发布，渠道与资产不动；改对配置后重跑\n' \
    "$LOCK_STALE_SECONDS" >&2
  exit 1
fi
WORK_DIR="$(mktemp -d)"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# 同 tag 互斥锁（见文件头）：LOCK_HELD_SHA 非空表示本进程持锁，
# 退出时只删自己那把锁（lease 核对），不删别人的。
LOCK_REF="refs/locks/publish-$TAG"
LOCK_HELD_SHA=""
LOCK_OWNER=""
LOCK_HEARTBEAT_PID=""
# 当前持有锁的 sha 落文件：后台续租进程更新它，主进程的隔离
# 校验与退出删锁都读文件，拿到续租后的最新 sha。
LOCK_SHA_FILE="$WORK_DIR/lock-held-sha"
record_lock_sha() { # sha
  LOCK_HELD_SHA="$1"
  printf '%s\n' "$1" > "$LOCK_SHA_FILE.tmp"
  mv "$LOCK_SHA_FILE.tmp" "$LOCK_SHA_FILE"
}
current_lock_sha() {
  if [ -f "$LOCK_SHA_FILE" ]; then
    cat "$LOCK_SHA_FILE"
  else
    printf '%s\n' "$LOCK_HELD_SHA"
  fi
}
cleanup() {
  # 先立停止标记，再与续租共用 flock 串行删锁：续租推送在途
  # 时等它推完并落文件后再读最新 sha 删除，不会被续租在删锁
  # 后又把锁推回来留残留（Wangmin P2 隔离）。
  touch "$WORK_DIR/lock-stop" 2>/dev/null || true
  if [ -d "$WORK_DIR/channel/.git" ]; then
    (
      flock -w 60 -x 9 || exit 1
      held_sha=""
      [ -f "$LOCK_SHA_FILE" ] && held_sha="$(cat "$LOCK_SHA_FILE")"
      [ -n "$held_sha" ] || exit 0
      git -C "$WORK_DIR/channel" push -q \
        --force-with-lease="$LOCK_REF:$held_sha" \
        origin ":$LOCK_REF" 2>/dev/null
    ) 9>"$WORK_DIR/lock-flock" \
      || echo "警告：释放 $TAG 发布锁失败，锁将保留在更新仓；确认无发布在跑后按人工清理办法删锁 ref 再重跑" >&2
  fi
  if [ -n "$LOCK_HEARTBEAT_PID" ]; then
    kill "$LOCK_HEARTBEAT_PID" 2>/dev/null || true
    wait "$LOCK_HEARTBEAT_PID" 2>/dev/null || true
  fi
  if [ -s "$WORK_DIR/heartbeat.log" ]; then
    cat "$WORK_DIR/heartbeat.log" >&2
  fi
  rm -rf "$WORK_DIR"
}
trap cleanup EXIT
# flock 只在 Linux 有（CI 与本机）；手动在 macOS 跑时退化为
# 无本地串行，续租/删锁仍带 lease 核对，残留锁等人工清理。
if ! command -v flock >/dev/null 2>&1; then
  flock() { return 0; }
fi

# 校验三件资产同一批。VERIFY_PUBLIC_KEY_SPKI_BASE64 只供自测
# 注入测试公钥，生产不设置、用脚本内置的 App 同一把公钥。
verify_assets() { # dir
  local args=(--tag "$TAG" --dir "$1")
  if [ -n "${EXPECTED_CHANNEL:-}" ]; then
    args+=(--expected-channel "$EXPECTED_CHANNEL")
  fi
  if [ -n "${VERIFY_PUBLIC_KEY_SPKI_BASE64:-}" ]; then
    args+=(--public-key-spki-base64 "$VERIFY_PUBLIC_KEY_SPKI_BASE64")
  fi
  python3 "$SCRIPT_DIR/verify-release-assets.py" "${args[@]}"
}

# 自动发版（Issue #285）：更新仓写操作用 UPDATES_REPO_TOKEN（细粒度 PAT，
# 只给 wenwen-wardrobe-updates contents 写权限）；本地手动运行不设此变量，
# 沿用本机 gh 登录。令牌只进环境变量，不打印、不入仓。
# UPDATES_REPO_CLONE_URL 只供自测指向本地裸仓，生产不设置。
if [ -n "${UPDATES_REPO_CLONE_URL:-}" ]; then
  CHANNEL_CLONE_URL="$UPDATES_REPO_CLONE_URL"
elif [ -n "${UPDATES_REPO_TOKEN:-}" ]; then
  # GH_TOKEN 先不切换：源码 Release 读取要用原令牌（自动链路
  # 的 github.token 或本机登录），更新仓令牌只给更新仓。克隆
  # 与锁推送走下面带令牌的 URL，源码下载完再切 GH_TOKEN。
  CHANNEL_CLONE_URL="https://x-access-token:${UPDATES_REPO_TOKEN}@github.com/${UPDATE_REPO}.git"
else
  CHANNEL_CLONE_URL="https://github.com/${UPDATE_REPO}.git"
fi

git clone --depth 1 "$CHANNEL_CLONE_URL" "$WORK_DIR/channel"
cd "$WORK_DIR/channel"
git config user.name song0333
git config user.email 241665633+song0333@users.noreply.github.com

# 人工清理办法（永不自动打破过期锁的出口）：人确认自动与
# 手动发布都不在跑之后，删锁 ref 再重跑。脚本自己绝不删
# 别人的锁。
print_manual_lock_cleanup() {
  echo "人工清理：先确认 $TAG 的自动发版工作流与手动 publish 都不在运行，再删锁后重跑：" >&2
  echo "  gh api -X DELETE repos/${UPDATE_REPO}/git/refs/locks/publish-${TAG}" >&2
}

# 抢同 tag 发布锁（Wangmin P1）：锁是更新仓 refs/locks/ 下的
# ref，指向一个只含锁信息的提交。空 lease 推送只在锁 ref
# 不存在时成功，原子互斥自动与手动两路；锁被占就等待轮询；
# 锁龄超疑似死锁阈值永不自动打破，fail-closed 报错等人工
# 清理（持锁进程可能只是暂停，在途写入无法隔离）；等待
# 超时或锁推送因权限/网络失败且无锁存在时同样报错退出，
# 绝不无锁改资产。
acquire_publish_lock() {
  local timeout="${PUBLISH_LOCK_TIMEOUT_SECONDS:-300}"
  local poll="${PUBLISH_LOCK_POLL_SECONDS:-5}"
  local stale="$LOCK_STALE_SECONDS"
  local deadline=$(( $(date +%s) + timeout ))
  LOCK_OWNER="${GITHUB_RUN_ID:-manual}-$$-$RANDOM"
  local owner="$LOCK_OWNER"
  local tree parent_args lock_sha remote_sha remote_epoch now
  local empty_retries=0
  while :; do
    # 每轮重建锁提交：提交时间即抢锁时间，锁龄判断以它为准，
    # 等待期间不把自己的锁龄算老。
    if git rev-parse -q --verify HEAD >/dev/null; then
      tree="$(git rev-parse 'HEAD^{tree}')"
      parent_args=(-p HEAD)
    else
      tree="$(git mktree </dev/null)"
      parent_args=()
    fi
    lock_sha="$(printf 'publish lock %s owner %s\n' "$TAG" "$owner" \
      | git commit-tree "$tree" "${parent_args[@]}")"
    if git push -q --force-with-lease="$LOCK_REF:" origin \
        "$lock_sha:$LOCK_REF" 2>"$WORK_DIR/lock-push.err"; then
      record_lock_sha "$lock_sha"
      echo "已取得 $TAG 发布锁（$LOCK_REF）"
      return
    fi
    remote_sha="$(git ls-remote origin "$LOCK_REF" 2>/dev/null \
      | awk '{print $1}')"
    if [ -z "$remote_sha" ]; then
      # 抢锁失败后锁恰被对方释放时也会读到空：重试抢锁，
      # 不误判权限错误。连续读空仍抢不到才是权限/网络问题。
      empty_retries=$((empty_retries + 1))
      if [ "$empty_retries" -le 3 ] && [ "$(date +%s)" -lt "$deadline" ]; then
        sleep 1
        continue
      fi
      cat "$WORK_DIR/lock-push.err" >&2
      echo "取得 $TAG 发布锁失败且更新仓无锁存在（权限或网络问题），拒绝无锁发布" >&2
      exit 1
    fi
    empty_retries=0
    # 锁被占：读锁提交时间算锁龄（续租会推进提交时间，活锁
    # 锁龄始终新鲜）。读不到或解析失败（空、非数字、带前导零
    # 的非规范十进制如 08/0008/010）就当活锁等待，不猜死锁，
    # 也不能让坏值进算术：bash 把前导零按八进制解析，08 会
    # 算术报错打崩脚本、010 会误算成 8。git %ct 只产规范
    # 十进制（0 本身除外无前导零），前导零必是坏数据。锁龄
    # 恰等于阈值不算超阈值（下面只判大于）；锁提交时间在
    # 未来（时钟偏差）锁龄为负，同样按活锁等待超时处理。
    remote_epoch=""
    if git fetch -q --depth 1 origin "$LOCK_REF" 2>/dev/null; then
      remote_epoch="$(git show -s --format=%ct FETCH_HEAD 2>/dev/null || true)"
    fi
    case "$remote_epoch" in ''|*[!0-9]*|0?*) remote_epoch="" ;; esac
    now="$(date +%s)"
    if [ -n "$remote_epoch" ] && [ $((now - remote_epoch)) -gt "$stale" ]; then
      # 永不自动打破（Wangmin P1 在途写入）：锁龄超阈值只说明
      # 心跳停了，持锁进程可能只是暂停、稍后恢复，在途写入
      # 无法隔离。fail-closed 停发，人工确认后删锁。
      echo "$TAG 发布锁已 $((now - remote_epoch)) 秒未续租（疑似死锁阈值 ${stale} 秒），永不自动打破过期锁：持锁进程可能只是暂停，在途写入无法隔离，接管会交错写。拒绝无锁发布，渠道与资产不动" >&2
      print_manual_lock_cleanup
      exit 1
    fi
    if [ "$now" -ge "$deadline" ]; then
      echo "$TAG 发布锁被另一路同步占用，等待 ${timeout} 秒超时，拒绝无锁发布；等对方完成后再重跑" >&2
      print_manual_lock_cleanup
      exit 1
    fi
    echo "$TAG 发布锁被占用，等待对方同步完成后重试"
    sleep "$poll"
  done
}

# 持锁续租（Wangmin P2，保留）：后台心跳带 lease 核对把锁
# ref 推进到新提交（提交时间即锁龄），锁龄始终新鲜，慢上传
# 不被等锁方误判疑似死锁 fail-closed。lease 对不上说明锁
# 已丢失（被人工删除或改动），心跳停下，主进程下一次隔离
# 校验会报错停写。续租只做 commit-tree 加
# push，不碰工作区与 index，与主进程的渠道提交不冲突。
start_lock_heartbeat() {
  local stale="$LOCK_STALE_SECONDS"
  local renew="${PUBLISH_LOCK_RENEW_SECONDS:-}"
  case "$renew" in *[!0-9]*) renew="" ;; esac
  if [ -z "$renew" ] || [ "$renew" -eq 0 ]; then
    renew=$((stale / 3))
    [ "$renew" -gt 300 ] && renew=300
    [ "$renew" -lt 1 ] && renew=1
  fi
  (
    trap - EXIT
    sleep_pid=""
    trap 'kill "$sleep_pid" 2>/dev/null; exit 0' TERM
    while :; do
      sleep "$renew" &
      sleep_pid=$!
      wait "$sleep_pid" 2>/dev/null || true
      [ -f "$WORK_DIR/lock-stop" ] && exit 0
      # 续租临界区与退出删锁共用 flock 串行（见 cleanup）。
      (
        flock -x 9
        [ -f "$WORK_DIR/lock-stop" ] && exit 0
        held="$(cat "$LOCK_SHA_FILE" 2>/dev/null)" || exit 0
        [ -n "$held" ] || exit 0
        tree="$(git rev-parse "$held^{tree}" 2>/dev/null)" || exit 0
        new_sha="$(printf 'publish lock %s owner %s renewed\n' \
          "$TAG" "$LOCK_OWNER" | git commit-tree "$tree" -p "$held" \
          2>/dev/null)" || exit 0
        if git push -q --force-with-lease="$LOCK_REF:$held" origin \
            "$new_sha:$LOCK_REF" 2>/dev/null; then
          printf '%s\n' "$new_sha" > "$LOCK_SHA_FILE.tmp"
          mv "$LOCK_SHA_FILE.tmp" "$LOCK_SHA_FILE"
        else
          remote_sha="$(git ls-remote origin "$LOCK_REF" 2>/dev/null \
            | awk '{print $1}')"
          if [ -n "$remote_sha" ] && [ "$remote_sha" != "$held" ]; then
            echo "警告：$TAG 发布锁已丢失（被人工删除或改动），停止续租"
            touch "$WORK_DIR/lock-stop"
          else
            echo "警告：$TAG 发布锁续租失败，下个周期重试"
          fi
        fi
      ) 9>"$WORK_DIR/lock-flock"
      [ -f "$WORK_DIR/lock-stop" ] && exit 0
    done
  ) >>"$WORK_DIR/heartbeat.log" 2>&1 &
  LOCK_HEARTBEAT_PID=$!
}

# 隔离校验（Wangmin P2）：写操作前核对锁 ref 仍指向自己持有
# 的 sha。续租可能恰在校验中间推进锁 sha，读到变化就重读
# 再判，不误报丢失；确认不是自己的锁或读不到锁状态就报错
# 停写，绝不与另一路交错改资产/推渠道。
assert_publish_lock_held() { # context
  local context="$1" held remote_sha attempt
  for attempt in 1 2 3; do
    held="$(current_lock_sha)"
    if [ -z "$held" ]; then
      echo "未持有 $TAG 发布锁，拒绝$context" >&2
      exit 1
    fi
    if ! remote_sha="$(git ls-remote origin "$LOCK_REF" 2>/dev/null \
        | awk '{print $1}')"; then
      echo "读 $TAG 发布锁状态失败，无法确认隔离，拒绝$context" >&2
      exit 1
    fi
    [ "$remote_sha" = "$held" ] && return
    [ "$(current_lock_sha)" != "$held" ] && continue
    echo "$TAG 发布锁已丢失（锁 ref 已被人工删除或改动），拒绝$context，避免与另一路交错写" >&2
    exit 1
  done
  echo "$TAG 发布锁状态持续变化，无法确认隔离，拒绝$context" >&2
  exit 1
}

acquire_publish_lock
start_lock_heartbeat
# 等锁期间渠道可能已被对方推进，克隆已过期：刷新到最新 main
# 再判断倒退，不拿旧克隆覆盖对方刚发布的清单。更新仓尚无
# main（首次发布）时跳过刷新，推送时新建。
set +e
git ls-remote --exit-code origin refs/heads/main >/dev/null 2>&1
LS_REMOTE_RC=$?
set -e
if [ "$LS_REMOTE_RC" -eq 0 ]; then
  git fetch -q --depth 1 origin main
  git reset --hard -q FETCH_HEAD
elif [ "$LS_REMOTE_RC" -ne 2 ]; then
  echo "读更新仓 main 失败，拒绝在未知渠道状态下发布" >&2
  exit 1
fi

# 源码资产在锁内下载（Wangmin P1 互斥范围）：等锁期间源码可能
# 已换批，锁外先下载的旧快照会在对方发布新批后把渠道回滚到
# 旧批。持锁后再查草稿、下载、校验，拿到的就是当前批次。
# 源码草稿不进公开渠道（终审 P1）：release 草稿暂存中途失败时
# 草稿里可能已有自洽三件，gh release download 照样能下。先查
# isDraft，非正式版或读不到一律拒绝同步，不猜。
if ! gh release view "$TAG" --repo "$SOURCE_REPO" --json isDraft \
    > "$WORK_DIR/source-release.json" 2>"$WORK_DIR/source-view.err"; then
  cat "$WORK_DIR/source-view.err" >&2
  echo "读不到源码 Release $TAG，拒绝同步到公开渠道" >&2
  exit 1
fi
python3 - "$WORK_DIR/source-release.json" "$TAG" <<'PYEOF'
import json, sys
release = json.load(open(sys.argv[1], encoding="utf-8"))
if release.get("isDraft"):
    sys.exit(f"源码 Release {sys.argv[2]} 还是草稿，拒绝进公开渠道；"
             "等它转正式后下轮补同步")
PYEOF

gh release download "$TAG" --repo "$SOURCE_REPO" --dir "$WORK_DIR" \
  --pattern "$APK" --pattern manifest.json --pattern manifest.json.sig

# 源码读完，切到更新仓令牌做更新仓 Release 写操作。
if [ -n "${UPDATES_REPO_TOKEN:-}" ]; then
  export GH_TOKEN="$UPDATES_REPO_TOKEN"
fi

# 校验待发三件资产同一批（渠道、版本、versionCode 推导、APK
# 哈希/大小、签名全对）。校验不过直接失败，不往渠道写任何东西。
verify_assets "$WORK_DIR"
MANIFEST_STATE="$(python3 - "$WORK_DIR/manifest.json" <<'PYEOF'
import json, sys
manifest = json.load(open(sys.argv[1], encoding="utf-8"))
print(manifest["channel"], manifest["versionCode"])
PYEOF
)"
read -r CHANNEL NEW_CODE <<<"$MANIFEST_STATE"

CHANNEL_MANIFEST="channels/$CHANNEL/manifest.json"

# 读克隆到的渠道现状：文件不存在=首次发布（0）；存在但坏了=报错，
# 绝不回退 0 放行覆盖。输出 "<versionCode> <versionName>"。
read_channel_state() {
  if [ ! -f "$CHANNEL_MANIFEST" ]; then
    echo "0 -"
    return
  fi
  python3 - "$CHANNEL_MANIFEST" <<'PYEOF'
import json, sys
try:
    manifest = json.load(open(sys.argv[1], encoding="utf-8"))
except Exception as exc:
    sys.exit(f"渠道现有清单解析失败，拒绝覆盖: {exc}")
code = manifest.get("versionCode")
name = manifest.get("versionName")
if not isinstance(code, int) or isinstance(code, bool) or not isinstance(name, str):
    sys.exit(f"渠道现有清单字段不合法，拒绝覆盖: versionCode={code!r} versionName={name!r}")
print(code, name)
PYEOF
}

# 渠道清单是否已引用本版（在读完渠道现状后赋值）：引用时
# 更新仓 Release 是现行渠道的下载源，原地换批无论转草稿
# 还是保持公开逐件 clobber 都有渠道清单与 APK 失配窗口，
# 不同批一律 fail-closed 拒绝、要求新版本（Wangmin P1）。
CHANNEL_REFERENCES_TAG=0

refuse_channel_referenced_rebatch() { # reason
  echo "渠道已引用 $TAG 且$1，拒绝原地换批：原地替换必有渠道清单与 APK 失配窗口，会打坏可用渠道；请发新版本（递增版本号、用新 tag）再同步。渠道与更新仓资产未动" >&2
  exit 1
}

upload_update_release() {
  if gh release view "$TAG" --repo "$UPDATE_REPO" --json isDraft,assets \
      > "$WORK_DIR/update-release.json" 2>/dev/null; then
    local release_state is_draft assets_complete
    release_state="$(python3 - "$WORK_DIR/update-release.json" "$APK" <<'PYEOF2'
import json, sys
release = json.load(open(sys.argv[1], encoding="utf-8"))
names = {a["name"] for a in release["assets"]}
need = {sys.argv[2], "manifest.json", "manifest.json.sig"}
print(1 if release["isDraft"] else 0,
      1 if need <= names else 0)
PYEOF2
)"
    read -r is_draft assets_complete <<<"$release_state"
    # 已有三件资产：下载下来与源码逐字节核对。同批才跳过上传
    # 不覆盖。只验自洽不够（终审 P1）：更新仓旧批次自洽、源码
    # 已重打新批次时跳过上传，渠道清单随后会写成源码新批次，
    # 指向更新仓里不存在的那批 APK。下载失败与不同批分开判
    # （Wangmin P1）：下载失败（网络等）无法判断批次，直接
    # 报错退出不动任何资产，绝不误判不同批去草稿覆盖本来
    # 同批、可能正被渠道引用的 Release；下轮重试再判断。
    if [ "$assets_complete" = "1" ]; then
      mkdir -p "$WORK_DIR/update-check"
      if ! gh release download "$TAG" --repo "$UPDATE_REPO" \
          --dir "$WORK_DIR/update-check" \
          --pattern "$APK" --pattern manifest.json \
          --pattern manifest.json.sig \
          >"$WORK_DIR/update-download.log" 2>&1; then
        cat "$WORK_DIR/update-download.log" >&2
        echo "下载更新仓 $TAG 现有资产失败，无法判断是否与源码同批，拒绝误判不同批覆盖；渠道与更新仓资产不动，下轮重试" >&2
        exit 1
      fi
      if cmp -s "$WORK_DIR/$APK" "$WORK_DIR/update-check/$APK" \
          && cmp -s "$WORK_DIR/manifest.json" \
             "$WORK_DIR/update-check/manifest.json" \
          && cmp -s "$WORK_DIR/manifest.json.sig" \
             "$WORK_DIR/update-check/manifest.json.sig"; then
        if [ "$is_draft" = "1" ]; then
          # 草稿资产已同批（上轮传完没转正式）：只转正式不重传。
          assert_publish_lock_held "把更新仓 $TAG 转正式"
          gh release edit "$TAG" --repo "$UPDATE_REPO" --draft=false >/dev/null
          echo "更新仓 $TAG 草稿资产与源码同批，已转正式"
        else
          echo "更新仓 $TAG 资产与源码同批，跳过上传"
        fi
        return
      fi
      # 渠道已引用本版且不同批（Wangmin P1）：任何写之前
      # fail-closed 拒绝原地换批、要求新版本，不转草稿、不
      # 保持公开逐件 clobber、不回滚，可用渠道原样保留。
      # 草稿状态同样拒绝：渠道清单仍指向本版，换批转正式
      # 到渠道清单提交之间同样失配。
      if [ "$CHANNEL_REFERENCES_TAG" = "1" ]; then
        refuse_channel_referenced_rebatch "更新仓资产与源码不同批"
      fi
      echo "更新仓 $TAG 已有资产与源码不同批，需要换新"
    elif [ "$CHANNEL_REFERENCES_TAG" = "1" ]; then
      # 资产不完整无法证明与源码同批：同样 fail-closed，
      # 不猜批次去覆盖渠道正在引用的 Release。
      refuse_channel_referenced_rebatch \
        "更新仓资产不完整、无法证明与源码同批"
    fi
    # 草稿暂存：先转草稿再 clobber，传完转回正式。中途失败留
    # 草稿，下次运行重新补齐，不留新旧混批的正式资产。渠道
    # 未引用本版时转草稿不影响现行渠道下载。每一步远端写
    # 之前都做隔离校验，丢锁后禁止任何写、含回滚写（本脚本
    # 无回滚写，失败留草稿由持锁下轮补齐）。
    if [ "$is_draft" = "0" ]; then
      assert_publish_lock_held "把更新仓 $TAG 转草稿暂存"
      gh release edit "$TAG" --repo "$UPDATE_REPO" --draft=true >/dev/null
    fi
    assert_publish_lock_held "上传更新仓 $TAG 资产"
    gh release upload "$TAG" --repo "$UPDATE_REPO" --clobber \
      "$WORK_DIR/$APK" "$WORK_DIR/manifest.json" "$WORK_DIR/manifest.json.sig"
    assert_publish_lock_held "把更新仓 $TAG 转正式"
    gh release edit "$TAG" --repo "$UPDATE_REPO" --draft=false >/dev/null
  else
    # Release 缺失或读不到：渠道已引用本版时无法证明同批，
    # fail-closed 拒绝新建覆盖，要求新版本；渠道未引用才新建。
    if [ "$CHANNEL_REFERENCES_TAG" = "1" ]; then
      refuse_channel_referenced_rebatch \
        "更新仓 Release 缺失或读不到、无法证明与源码同批"
    fi
    assert_publish_lock_held "新建更新仓 $TAG Release"
    gh release create "$TAG" --repo "$UPDATE_REPO" --draft \
      --title "$TAG" \
      --notes "文文衣橱 $VERSION。安装包和更新清单已签名校验。" \
      "$WORK_DIR/$APK" "$WORK_DIR/manifest.json" "$WORK_DIR/manifest.json.sig"
    assert_publish_lock_held "把更新仓 $TAG 转正式"
    gh release edit "$TAG" --repo "$UPDATE_REPO" --draft=false >/dev/null
  fi
}

# 先判断倒退再上传：渠道已有更高版本时只补齐更新仓的版本 Release
# 资产（历史版本可查），渠道清单不动。
CHANNEL_STATE="$(read_channel_state)"
read -r EXISTING_CODE EXISTING_NAME <<<"$CHANNEL_STATE"
if [ "$EXISTING_CODE" -eq "$NEW_CODE" ] && [ "$EXISTING_NAME" = "$VERSION" ]; then
  CHANNEL_REFERENCES_TAG=1
fi
if [ "$EXISTING_CODE" -gt "$NEW_CODE" ]; then
  upload_update_release
  echo "渠道已有更高版本 $EXISTING_NAME（versionCode $EXISTING_CODE），跳过 $TAG（$NEW_CODE）渠道清单覆盖"
  exit 0
fi
if [ "$EXISTING_CODE" -eq "$NEW_CODE" ] && [ "$EXISTING_NAME" != "$VERSION" ] && [ "$EXISTING_NAME" != "-" ]; then
  echo "渠道现有 versionCode 与 $TAG 相同但版本名是 $EXISTING_NAME，拒绝覆盖" >&2
  exit 1
fi

upload_update_release

# 提交渠道清单；并发推送顶掉时拉最新、重判倒退，最多试 3 次。
attempt=1
while :; do
  mkdir -p "channels/$CHANNEL"
  cp "$WORK_DIR/manifest.json" "$CHANNEL_MANIFEST"
  cp "$WORK_DIR/manifest.json.sig" "channels/$CHANNEL/manifest.json.sig"
  git add "$CHANNEL_MANIFEST" "channels/$CHANNEL/manifest.json.sig"
  if git diff --cached --quiet; then
    echo "公开更新渠道已是 $TAG，无需重复提交"
    break
  fi
  git commit -q -m "chore(update): publish $TAG to $CHANNEL channel"
  assert_publish_lock_held "提交渠道清单"
  if git push origin HEAD:main 2>"$WORK_DIR/push.log"; then
    break
  fi
  cat "$WORK_DIR/push.log" >&2
  if [ "$attempt" -ge 3 ]; then
    echo "渠道推送连续 $attempt 次失败，放弃本次同步（下次运行会补齐）" >&2
    exit 1
  fi
  attempt=$((attempt + 1))
  echo "渠道推送被并发提交顶掉，拉取最新后重新判断（第 $attempt 次尝试）"
  git fetch --depth 1 origin main
  git reset --hard -q FETCH_HEAD
  CHANNEL_STATE="$(read_channel_state)"
  read -r EXISTING_CODE EXISTING_NAME <<<"$CHANNEL_STATE"
  if [ "$EXISTING_CODE" -gt "$NEW_CODE" ]; then
    echo "并发同步已发布更高版本 $EXISTING_NAME（versionCode $EXISTING_CODE），跳过 $TAG 渠道清单覆盖"
    exit 0
  fi
  if [ "$EXISTING_CODE" -eq "$NEW_CODE" ] && [ "$EXISTING_NAME" = "$VERSION" ]; then
    # 同版还要核对批次（Wangmin P1）：并发清单是旧批次时不能
    # 当已同步退出，本路已把更新仓资产换成新批次，渠道旧
    # 清单会指向不存在的 APK。清单与签名逐字节同批才算同步
    # 完成，不同批落到下一轮循环提交本路新批次清单。
    if cmp -s "$CHANNEL_MANIFEST" "$WORK_DIR/manifest.json" \
        && cmp -s "channels/$CHANNEL/manifest.json.sig" \
           "$WORK_DIR/manifest.json.sig"; then
      echo "并发同步已发布 $TAG 且同批，无需重复提交"
      exit 0
    fi
    echo "并发同步已发布 $TAG 但渠道清单是旧批次，继续提交新批次清单"
    continue
  fi
  if [ "$EXISTING_CODE" -eq "$NEW_CODE" ]; then
    echo "并发同步已发布同 versionCode 不同版本 $EXISTING_NAME，拒绝覆盖 $TAG" >&2
    exit 1
  fi
done

echo "已发布 $TAG 到公开更新渠道 $CHANNEL"
