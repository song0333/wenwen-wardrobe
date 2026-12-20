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
#   才跳过上传：旧资产自洽但与源码新批次失配时必须 clobber
#   换新，否则渠道清单（源码新批次）会指向更新仓里不存在的
#   那批 APK。渠道清单在上传完成后才提交，顺序保证清单与
#   更新仓资产始终同批。
# - 源码 Release 必须是正式版：草稿暂存中途失败留下的草稿
#   资产再自洽也不许进公开渠道，同步前先查 isDraft 拒绝。
# - 更新仓同 tag 资产修改互斥（Wangmin P1）：自动链路与手动
#   运行共用本脚本，先在更新仓抢锁 ref
#   refs/locks/publish-<tag>（空 lease 原子创建，只在锁不存在
#   时成功），持锁期间才下载源码资产（等锁期间源码换批不拿
#   旧快照回滚渠道）、草稿暂存/clobber/转正式/提交渠道
#   清单，退出时带 lease 核对删锁。另一路持锁时等待，超时
#   报错绝不无锁发布——两路交错切草稿会把对方传一半的混批
#   资产转成公开正式版。持锁进程被杀留下的锁超过
#   PUBLISH_LOCK_STALE_SECONDS（默认 1800）按过期打破接管，
#   打破同样带 lease 核对，不抢活锁。
# - 并发重试重判核对批次：并发已发布同版但清单是旧批次时
#   不能当已同步退出（本路已把更新仓资产换新批，渠道旧清单
#   会指向不存在的 APK），清单与签名逐字节同批才算已同步，
#   不同批继续提交本路新批次清单。
TAG="${1:?用法: scripts/publish-update-channel.sh <tag>}"
VERSION="${TAG#v}"
APK="wenwen-wardrobe-v${VERSION}.apk"
SOURCE_REPO="${SOURCE_REPO:-song0333/wenwen-wardrobe}"
UPDATE_REPO="${UPDATE_REPO:-song0333/wenwen-wardrobe-updates}"
WORK_DIR="$(mktemp -d)"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# 同 tag 互斥锁（见文件头）：LOCK_HELD_SHA 非空表示本进程持锁，
# 退出时只删自己那把锁（lease 核对），不删别人的。
LOCK_REF="refs/locks/publish-$TAG"
LOCK_HELD_SHA=""
cleanup() {
  if [ -n "$LOCK_HELD_SHA" ] && [ -d "$WORK_DIR/channel/.git" ]; then
    git -C "$WORK_DIR/channel" push -q \
      --force-with-lease="$LOCK_REF:$LOCK_HELD_SHA" \
      origin ":$LOCK_REF" 2>/dev/null \
      || echo "警告：释放 $TAG 发布锁失败，锁将按过期规则被下轮接管" >&2
  fi
  rm -rf "$WORK_DIR"
}
trap cleanup EXIT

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

# 抢同 tag 发布锁（Wangmin P1）：锁是更新仓 refs/locks/ 下的
# ref，指向一个只含锁信息的提交。空 lease 推送只在锁 ref
# 不存在时成功，原子互斥自动与手动两路；锁被占就等待轮询，
# 过期锁（持锁进程被杀）带 lease 核对打破接管；超时或锁
# 推送因权限/网络失败且无锁存在时报错退出，绝不无锁改资产。
acquire_publish_lock() {
  local timeout="${PUBLISH_LOCK_TIMEOUT_SECONDS:-300}"
  local poll="${PUBLISH_LOCK_POLL_SECONDS:-5}"
  local stale="${PUBLISH_LOCK_STALE_SECONDS:-1800}"
  local deadline=$(( $(date +%s) + timeout ))
  local owner="${GITHUB_RUN_ID:-manual}-$$-$RANDOM"
  local tree parent_args lock_sha remote_sha remote_epoch now
  while :; do
    # 每轮重建锁提交：提交时间即抢锁时间，过期判断以它为准，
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
      LOCK_HELD_SHA="$lock_sha"
      echo "已取得 $TAG 发布锁（$LOCK_REF）"
      return
    fi
    remote_sha="$(git ls-remote origin "$LOCK_REF" 2>/dev/null \
      | awk '{print $1}')"
    if [ -z "$remote_sha" ]; then
      cat "$WORK_DIR/lock-push.err" >&2
      echo "取得 $TAG 发布锁失败且更新仓无锁存在（权限或网络问题），拒绝无锁发布" >&2
      exit 1
    fi
    # 锁被占：读锁提交时间判过期。读不到就当活锁等待，
    # 不猜过期去抢。
    remote_epoch=""
    if git fetch -q --depth 1 origin "$LOCK_REF" 2>/dev/null; then
      remote_epoch="$(git show -s --format=%ct FETCH_HEAD 2>/dev/null || true)"
    fi
    now="$(date +%s)"
    if [ -n "$remote_epoch" ] && [ $((now - remote_epoch)) -gt "$stale" ]; then
      echo "$TAG 发布锁已过期（$((now - remote_epoch)) 秒，持锁进程可能被杀），打破接管"
      if git push -q --force-with-lease="$LOCK_REF:$remote_sha" origin \
          "$lock_sha:$LOCK_REF" 2>"$WORK_DIR/lock-push.err"; then
        LOCK_HELD_SHA="$lock_sha"
        echo "已接管 $TAG 发布锁（$LOCK_REF）"
        return
      fi
      echo "过期锁已被另一路接管，继续等待"
    fi
    if [ "$now" -ge "$deadline" ]; then
      echo "$TAG 发布锁被另一路同步占用，等待 ${timeout} 秒超时，拒绝无锁发布；等对方完成或锁过期后重跑" >&2
      exit 1
    fi
    echo "$TAG 发布锁被占用，等待对方同步完成后重试"
    sleep "$poll"
  done
}

acquire_publish_lock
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

upload_update_release() {
  if gh release view "$TAG" --repo "$UPDATE_REPO" --json isDraft,assets \
      > "$WORK_DIR/update-release.json" 2>/dev/null; then
    # 已有正式资产且与源码三件逐字节同批：跳过上传不覆盖。
    # 只验自洽不够（终审 P1）：更新仓旧批次自洽、源码已重打
    # 新批次时跳过上传，渠道清单随后会写成源码新批次，指向
    # 更新仓里不存在的那批 APK。不同批就往下草稿暂存 clobber。
    if python3 - "$WORK_DIR/update-release.json" "$APK" <<'PYEOF'
import json, sys
release = json.load(open(sys.argv[1], encoding="utf-8"))
names = {a["name"] for a in release["assets"]}
need = {sys.argv[2], "manifest.json", "manifest.json.sig"}
raise SystemExit(0 if not release["isDraft"] and need <= names else 1)
PYEOF
    then
      mkdir -p "$WORK_DIR/update-check"
      if gh release download "$TAG" --repo "$UPDATE_REPO" \
          --dir "$WORK_DIR/update-check" \
          --pattern "$APK" --pattern manifest.json \
          --pattern manifest.json.sig >/dev/null 2>&1 \
          && cmp -s "$WORK_DIR/$APK" "$WORK_DIR/update-check/$APK" \
          && cmp -s "$WORK_DIR/manifest.json" \
             "$WORK_DIR/update-check/manifest.json" \
          && cmp -s "$WORK_DIR/manifest.json.sig" \
             "$WORK_DIR/update-check/manifest.json.sig"; then
        echo "更新仓 $TAG 资产与源码同批，跳过上传"
        return
      fi
      echo "更新仓 $TAG 已有资产与源码不同批，草稿暂存后 clobber 换新"
    fi
    # 草稿暂存：先转草稿再 clobber，传完转回正式。中途失败留
    # 草稿，下次运行重新补齐，不留新旧混批的正式资产。
    gh release edit "$TAG" --repo "$UPDATE_REPO" --draft=true >/dev/null
    gh release upload "$TAG" --repo "$UPDATE_REPO" --clobber \
      "$WORK_DIR/$APK" "$WORK_DIR/manifest.json" "$WORK_DIR/manifest.json.sig"
    gh release edit "$TAG" --repo "$UPDATE_REPO" --draft=false >/dev/null
  else
    gh release create "$TAG" --repo "$UPDATE_REPO" --draft \
      --title "$TAG" \
      --notes "文文衣橱 $VERSION。安装包和更新清单已签名校验。" \
      "$WORK_DIR/$APK" "$WORK_DIR/manifest.json" "$WORK_DIR/manifest.json.sig"
    gh release edit "$TAG" --repo "$UPDATE_REPO" --draft=false >/dev/null
  fi
}

# 先判断倒退再上传：渠道已有更高版本时只补齐更新仓的版本 Release
# 资产（历史版本可查），渠道清单不动。
CHANNEL_STATE="$(read_channel_state)"
read -r EXISTING_CODE EXISTING_NAME <<<"$CHANNEL_STATE"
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
