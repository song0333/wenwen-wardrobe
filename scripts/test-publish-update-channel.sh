#!/usr/bin/env bash
# publish-update-channel.sh 自测（Issue #285 终审修复）。
# 假 gh 提供源码 Release 下载与更新仓 Release 状态，更新仓用本地裸仓，
# 待发资产用测试 Ed25519 钥匙真签名。覆盖：正常发布、防倒退、
# 渠道清单损坏报错、并发顶掉重判（含同 code 异名拒绝）、
# EXPECTED_CHANNEL 强制 test、clobber 混批资产拒绝进渠道、
# 更新仓已有资产一致跳过上传、草稿暂存顺序。
set -uo pipefail
cd "$(dirname "$0")/.."
ROOT="$(pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
export GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
FAILED=0
check() { # name ok
  if [ "$2" = "0" ]; then echo "PASS $1"; else echo "FAIL $1"; FAILED=1; fi
}

mkdir -p "$TMP/bin" "$TMP/assets"
openssl genpkey -algorithm ed25519 -out "$TMP/key.pem" 2>/dev/null
VERIFY_PUBLIC_KEY_SPKI_BASE64="$(openssl pkey -in "$TMP/key.pem" -pubout -outform DER 2>/dev/null | base64 -w0)"
export VERIFY_PUBLIC_KEY_SPKI_BASE64
export FAKE_KEY="$TMP/key.pem"

cat > "$TMP/bin/gh" <<'GHEOF'
#!/usr/bin/env bash
# 假 gh：源码 view 按 FAKE_SOURCE_DRAFT 报草稿、download 拷
# FAKE_ASSETS；更新仓 view/download/create/upload/edit 维护
# FAKE_UPDATE_DIR 状态；create/upload 可注入并发提交
set -euo pipefail
repo=""; dir=""; prev=""
for a in "$@"; do
  [ "$prev" = "--repo" ] && repo="$a"
  [ "$prev" = "--dir" ] && dir="$a"
  prev="$a"
done
case "$1 $2" in
  "release download")
    if [ "$repo" = "song0333/wenwen-wardrobe-updates" ]; then
      if [ -n "${FAKE_UPDATE_DOWNLOAD_FAIL:-}" ]; then
        echo "fake download network failure" >&2
        exit 1
      fi
      cp "$FAKE_UPDATE_DIR/assets"/* "$dir"/
    else
      cp "$FAKE_ASSETS"/* "$dir"/
    fi ;;
  "release view")
    if [ "$repo" != "song0333/wenwen-wardrobe-updates" ]; then
      if [ -n "${FAKE_SOURCE_DRAFT:-}" ]; then
        echo '{"isDraft": true}'
      else
        echo '{"isDraft": false}'
      fi
      exit 0
    fi
    [ -f "$FAKE_UPDATE_DIR/exists" ] || exit 1
    python3 - "$FAKE_UPDATE_DIR" <<'PYEOF'
import json, os, sys
state = sys.argv[1]
assets = [{"name": n} for n in sorted(os.listdir(f"{state}/assets"))]
print(json.dumps({"isDraft": os.path.exists(f"{state}/draft"),
                  "assets": assets}))
PYEOF
    ;;
  "release create"|"release upload")
    echo "$@" >> "$FAKE_GH_LOG"
    if [ -n "${FAKE_UPLOAD_FAIL_ON:-}" ] && [ ! -f "$FAKE_GH_LOG.upload-failed" ]; then
      for a in "$@"; do
        if [ "$(basename -- "$a")" = "$FAKE_UPLOAD_FAIL_ON" ]; then
          touch "$FAKE_GH_LOG.upload-failed"
          echo "fake upload failure on $a" >&2
          exit 1
        fi
      done
    fi
    [ -n "${FAKE_UPLOAD_DELAY:-}" ] && sleep "$FAKE_UPLOAD_DELAY"
    mkdir -p "$FAKE_UPDATE_DIR/assets"
    touch "$FAKE_UPDATE_DIR/exists"
    for a in "$@"; do
      [ -f "$a" ] && cp "$a" "$FAKE_UPDATE_DIR/assets/"
      [ "$a" = "--draft" ] && touch "$FAKE_UPDATE_DIR/draft"
    done
    if [ -n "${FAKE_CONCURRENT_MANIFEST:-}" ] && [ ! -f "$FAKE_GH_LOG.concurrent-done" ]; then
      touch "$FAKE_GH_LOG.concurrent-done"
      work="$(mktemp -d)"
      git clone -q "$UPDATES_REPO_CLONE_URL" "$work/c"
      mkdir -p "$work/c/channels/test"
      cp "$FAKE_CONCURRENT_MANIFEST" "$work/c/channels/test/manifest.json"
      echo sig > "$work/c/channels/test/manifest.json.sig"
      git -C "$work/c" add -A
      git -C "$work/c" commit -qm concurrent
      git -C "$work/c" push -q origin HEAD:main
      rm -rf "$work"
    fi ;;
  "release edit")
    echo "$@" >> "$FAKE_GH_LOG"
    for a in "$@"; do
      if [ "$a" = "--draft=true" ]; then touch "$FAKE_UPDATE_DIR/draft"; fi
      if [ "$a" = "--draft=false" ]; then rm -f "$FAKE_UPDATE_DIR/draft"; fi
    done ;;
  *) echo "假 gh 未实现: $*" >&2; exit 1 ;;
esac
GHEOF
chmod +x "$TMP/bin/gh"
# 假 git/date 只为锁龄边界用例（第 26 节）注入确定性输入：
# FAKE_LOCK_EPOCH_OUTPUT 设定时，读锁提交时间那一次 git show
# 返回指定原文（模拟时间戳解析失败）；FAKE_NOW_EPOCH 设定时，
# date +%s 从该值起每次调用递增 1 秒（真实时钟测“锁龄恰等于
# 阈值”必然竞态）。未设定时全部透传真实命令，不影响其它用例。
REAL_GIT="$(command -v git)"
REAL_DATE="$(command -v date)"
cat > "$TMP/bin/git" <<GITEOF
#!/usr/bin/env bash
if [ -n "\${FAKE_LOCK_EPOCH_OUTPUT+x}" ] \
    && [ "\$*" = "show -s --format=%ct FETCH_HEAD" ]; then
  printf '%s\n' "\$FAKE_LOCK_EPOCH_OUTPUT"
  exit 0
fi
exec "$REAL_GIT" "\$@"
GITEOF
cat > "$TMP/bin/date" <<DATEEOF
#!/usr/bin/env bash
if [ -n "\${FAKE_NOW_EPOCH:-}" ] && [ "\${1:-}" = "+%s" ]; then
  n="\$(cat "\$FAKE_NOW_FILE")"
  echo "\$((n + 1))" > "\$FAKE_NOW_FILE"
  echo "\$((FAKE_NOW_EPOCH + n))"
  exit 0
fi
exec "$REAL_DATE" "\$@"
DATEEOF
chmod +x "$TMP/bin/git" "$TMP/bin/date"
export PATH="$TMP/bin:$PATH"
export FAKE_ASSETS="$TMP/assets"
export FAKE_GH_LOG="$TMP/gh.log"
export FAKE_UPDATE_DIR="$TMP/update-state"

make_assets() { # version code [channel] [manifest-version] [apk-content]
  local version="$1" code="$2" channel="${3:-test}" manifest_version="${4:-$1}"
  rm -f "$TMP/assets"/*
  echo "${5:-apk-$version}" > "$TMP/assets/wenwen-wardrobe-v$version.apk"
  python3 - "$TMP/assets" "$version" "$code" "$channel" "$manifest_version" <<'PYEOF'
import hashlib, json, sys
from pathlib import Path
assets, version, code, channel, manifest_version = sys.argv[1:6]
apk = Path(assets, f"wenwen-wardrobe-v{version}.apk").read_bytes()
manifest = {
    "schemaVersion": 1, "packageName": "com.wenwen.wardrobe",
    "channel": channel, "versionName": manifest_version,
    "versionCode": int(code), "minSdk": 33,
    "apkUrl": "https://github.com/song0333/wenwen-wardrobe-updates"
              f"/releases/download/v{manifest_version}/"
              f"wenwen-wardrobe-v{manifest_version}.apk",
    "apkSize": len(apk), "sha256": hashlib.sha256(apk).hexdigest(),
    "releaseNotes": "说明", "publishedAt": "2026-12-20T00:00:00Z",
    "mandatory": False,
}
Path(assets, "manifest.json").write_text(
    json.dumps(manifest, ensure_ascii=False, indent=2) + "\n",
    encoding="utf-8")
PYEOF
  openssl pkeyutl -sign -inkey "$FAKE_KEY" -rawin \
    -in "$TMP/assets/manifest.json" -out "$TMP/sig.bin"
  base64 -w0 "$TMP/sig.bin" > "$TMP/assets/manifest.json.sig"
  echo >> "$TMP/assets/manifest.json.sig"
}

make_updates_repo() { # existing-manifest-content-or-empty
  rm -rf "$TMP/updates.git" "$TMP/seed" "$FAKE_UPDATE_DIR"
  mkdir -p "$FAKE_UPDATE_DIR"
  git init -q --bare -b main "$TMP/updates.git"
  git clone -q "$TMP/updates.git" "$TMP/seed" 2>/dev/null
  if [ -n "$1" ]; then
    mkdir -p "$TMP/seed/channels/test"
    printf '%s\n' "$1" > "$TMP/seed/channels/test/manifest.json"
    echo sig > "$TMP/seed/channels/test/manifest.json.sig"
  else
    echo readme > "$TMP/seed/README.md"
  fi
  git -C "$TMP/seed" add -A
  git -C "$TMP/seed" commit -qm seed
  git -C "$TMP/seed" push -q origin HEAD:main
  export UPDATES_REPO_CLONE_URL="$TMP/updates.git"
  : > "$FAKE_GH_LOG"; rm -f "$FAKE_GH_LOG.concurrent-done"
  unset FAKE_CONCURRENT_MANIFEST EXPECTED_CHANNEL FAKE_SOURCE_DRAFT \
    FAKE_UPLOAD_DELAY FAKE_UPDATE_DOWNLOAD_FAIL FAKE_UPLOAD_FAIL_ON \
    PUBLISH_LOCK_TIMEOUT_SECONDS PUBLISH_LOCK_POLL_SECONDS \
    PUBLISH_LOCK_STALE_SECONDS PUBLISH_LOCK_RENEW_SECONDS \
    FAKE_NOW_EPOCH FAKE_LOCK_EPOCH_OUTPUT || true
  rm -f "$FAKE_GH_LOG.upload-failed"
}

channel_version() {
  git --git-dir="$TMP/updates.git" show main:channels/test/manifest.json 2>/dev/null \
    | python3 -c 'import json,sys; print(json.load(sys.stdin)["versionName"])' 2>/dev/null || echo none
}

# 1 正常发布：渠道旧版被新版替换，更新仓 Release 草稿暂存后转正式
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out1" 2>&1
check "正常发布新版" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "渠道清单已更新" "$?"
grep -q "release create .*--draft" "$FAKE_GH_LOG" \
  && grep -q "release edit .*--draft=false" "$FAKE_GH_LOG"
check "更新仓草稿暂存后转正式" "$?"
[ ! -f "$FAKE_UPDATE_DIR/draft" ]; check "更新仓最终非草稿" "$?"

# 2 渠道已有更高版本：不倒退覆盖，退出 0
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.33","versionCode":100330}'
make_assets 0.1.0-test.32 100320
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out2" 2>&1
check "渠道更高时退出0" "$?"
[ "$(channel_version)" = "0.1.0-test.33" ]; check "渠道更高不倒退" "$?"

# 3 渠道清单损坏：报错退出，绝不回退 0 覆盖
make_updates_repo 'not-json{'
make_assets 0.1.0-test.32 100320
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out3" 2>&1
[ "$?" -ne 0 ]; check "渠道清单损坏报错" "$?"
git --git-dir="$TMP/updates.git" show main:channels/test/manifest.json | grep -q 'not-json'
check "损坏清单未被覆盖" "$?"

# 4 渠道清单字段不合法（versionCode 非整数）：报错不覆盖
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.33","versionCode":"100330"}'
make_assets 0.1.0-test.32 100320
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out4" 2>&1
[ "$?" -ne 0 ]; check "渠道清单字段不合法报错" "$?"
[ "$(channel_version)" = "0.1.0-test.33" ]; check "字段不合法未被覆盖" "$?"

# 5 首次发布：渠道无清单文件可正常发布
make_updates_repo ''
make_assets 0.1.0-test.32 100320
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out5" 2>&1
check "渠道首次发布" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "首次发布清单落地" "$?"

# 6 并发：克隆判断后、推送前并发发布了更高版本，
#    推送被顶掉后重判跳过，最终渠道保持更高版本。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
printf '{"channel":"test","versionName":"0.1.0-test.33","versionCode":100330}\n' \
  > "$TMP/concurrent.json"
FAKE_CONCURRENT_MANIFEST="$TMP/concurrent.json" \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out6" 2>&1
check "并发顶掉后退出0" "$?"
[ "$(channel_version)" = "0.1.0-test.33" ]; check "并发更高版本不被覆盖" "$?"

# 7 待发清单与 tag 版本不一致：报错
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320 test 0.1.0-test.99
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out7" 2>&1
[ "$?" -ne 0 ]; check "清单版本与tag不一致报错" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "不一致时渠道不变" "$?"

# 8 终审 P1：自动链路强制 test，清单写 stable 拒绝且不写 stable 渠道
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320 stable
EXPECTED_CHANNEL=test \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out8" 2>&1
[ "$?" -ne 0 ]; check "强制test时stable清单报错" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "强制test时渠道不变" "$?"
git --git-dir="$TMP/updates.git" show main:channels/stable/manifest.json >/dev/null 2>&1
[ "$?" -ne 0 ]; check "未写stable渠道" "$?"

# 9 终审 P1：clobber 混批资产（APK 与清单哈希对不上）拒绝进渠道
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
echo tampered-apk > "$TMP/assets/wenwen-wardrobe-v0.1.0-test.32.apk"
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out9" 2>&1
[ "$?" -ne 0 ]; check "混批资产报错" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "混批资产渠道不变" "$?"
[ ! -s "$FAKE_GH_LOG" ]; check "混批资产未上传更新仓" "$?"

# 10 终审 P2：并发重试同 versionCode 不同版本名拒绝覆盖
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
printf '{"channel":"test","versionName":"0.1.0-test.32.0","versionCode":100320}\n' \
  > "$TMP/concurrent.json"
FAKE_CONCURRENT_MANIFEST="$TMP/concurrent.json" \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out10" 2>&1
[ "$?" -ne 0 ]; check "并发同code异名报错" "$?"
[ "$(channel_version)" = "0.1.0-test.32.0" ]; check "并发同code异名不覆盖" "$?"

# 11 更新仓已有资产一致：跳过上传不 clobber，渠道照常推进
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
mkdir -p "$FAKE_UPDATE_DIR/assets"
cp "$TMP/assets"/* "$FAKE_UPDATE_DIR/assets/"
touch "$FAKE_UPDATE_DIR/exists"
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out11" 2>&1
check "已有资产一致退出0" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "已有资产一致渠道推进" "$?"
grep -qE "release (create|upload)" "$FAKE_GH_LOG"
[ "$?" -ne 0 ]; check "已有资产一致不重复上传" "$?"

# 12 终审 P1：更新仓旧资产自洽但与源码新批次失配，必须
# clobber 换新，渠道清单与更新仓 APK 同批。渠道已是本版旧
# 清单时也不能因同版跳过，清单要跟上新批次。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-old-batch
mkdir -p "$FAKE_UPDATE_DIR/assets"
cp "$TMP/assets"/* "$FAKE_UPDATE_DIR/assets/"
touch "$FAKE_UPDATE_DIR/exists"
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-new-batch-rebuilt
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out12" 2>&1
check "旧批次自洽仍换新退出0" "$?"
grep -q "release upload .*--clobber" "$FAKE_GH_LOG"
check "旧批次失配触发 clobber 上传" "$?"
cmp -s "$TMP/assets/wenwen-wardrobe-v0.1.0-test.32.apk" \
  "$FAKE_UPDATE_DIR/assets/wenwen-wardrobe-v0.1.0-test.32.apk"
check "更新仓 APK 已换源码新批次" "$?"
cmp -s "$TMP/assets/manifest.json" "$FAKE_UPDATE_DIR/assets/manifest.json"
check "更新仓清单已换源码新批次" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "旧批次换新渠道推进" "$?"
CHANNEL_SHA="$(git --git-dir="$TMP/updates.git" show main:channels/test/manifest.json \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["sha256"])')"
UPDATE_SHA="$(sha256sum "$FAKE_UPDATE_DIR/assets/wenwen-wardrobe-v0.1.0-test.32.apk" | awk '{print $1}')"
[ "$CHANNEL_SHA" = "$UPDATE_SHA" ]; check "渠道清单与更新仓 APK 同批" "$?"
[ ! -f "$FAKE_UPDATE_DIR/draft" ]; check "换新后更新仓非草稿" "$?"

# 13 终审 P1：源码 Release 是草稿（草稿暂存中途失败）时拒绝
# 进公开渠道，渠道与更新仓都不动。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
FAKE_SOURCE_DRAFT=1 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out13" 2>&1
[ "$?" -ne 0 ]; check "源码草稿拒绝同步" "$?"
grep -q "草稿" "$TMP/out13"; check "源码草稿报错说明" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "源码草稿渠道不变" "$?"
[ ! -s "$FAKE_GH_LOG" ]; check "源码草稿未上传更新仓" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
[ "$?" -ne 0 ]; check "源码草稿拒绝后锁已释放" "$?"

# 14 Wangmin P1：并发已发布同版旧批次时不能当已同步退出。
# 本路已把更新仓资产 clobber 成新批次，渠道清单若停在旧批次
# 就指向不存在的 APK；重试重判必须核对清单批次，不同批继续
# 提交本路新批次清单。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
printf '{"channel":"test","versionName":"0.1.0-test.32","versionCode":100320,"sha256":"%s"}\n' \
  "$(printf '0%.0s' $(seq 64))" > "$TMP/concurrent.json"
FAKE_CONCURRENT_MANIFEST="$TMP/concurrent.json" \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out14" 2>&1
check "并发同版旧批次退出0" "$?"
CHANNEL_SHA="$(git --git-dir="$TMP/updates.git" show main:channels/test/manifest.json \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["sha256"])')"
SOURCE_SHA="$(python3 -c 'import json; print(json.load(open("'"$TMP"'/assets/manifest.json"))["sha256"])')"
[ "$CHANNEL_SHA" = "$SOURCE_SHA" ]
check "并发同版旧批次渠道换新批次" "$?"

# 15 Wangmin P1：更新仓同 tag 资产修改互斥。另一路（自动或
# 手动）持锁时本路等待超时报错，绝不无锁改资产/切草稿，
# 也不能删掉别人的锁。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
LOCK_SHA="$(echo "publish lock v0.1.0-test.32" | git -C "$TMP/seed" \
  commit-tree 'HEAD^{tree}' -p HEAD)"
git -C "$TMP/seed" push -q origin "$LOCK_SHA:refs/locks/publish-v0.1.0-test.32"
PUBLISH_LOCK_TIMEOUT_SECONDS=2 PUBLISH_LOCK_POLL_SECONDS=1 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out15" 2>&1
[ "$?" -ne 0 ]; check "同tag锁被占报错不无锁发布" "$?"
grep -q "锁" "$TMP/out15"; check "锁被占报错说明" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "锁被占渠道不变" "$?"
[ ! -s "$FAKE_GH_LOG" ]; check "锁被占未改更新仓资产" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
check "别人的锁未被删除" "$?"

# 16 Wangmin P1 锁接管在途写入：过期锁永不自动打破。持锁
# 进程可能只是暂停（心跳同停），在途写入无法靠写前隔离校验
# 拦住，接管后原持锁者恢复会与接管者交错写。锁龄超阈值
# fail-closed 报错、给出人工清理办法，渠道与资产不动、锁
# 原样保留；人工确认无发布在跑并删锁后重跑才发布。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
LOCK_SHA="$(echo "publish lock v0.1.0-test.32 stale" | \
  GIT_AUTHOR_DATE='2020-01-01T00:00:00Z' \
  GIT_COMMITTER_DATE='2020-01-01T00:00:00Z' \
  git -C "$TMP/seed" commit-tree 'HEAD^{tree}' -p HEAD)"
git -C "$TMP/seed" push -q origin "$LOCK_SHA:refs/locks/publish-v0.1.0-test.32"
PUBLISH_LOCK_TIMEOUT_SECONDS=5 PUBLISH_LOCK_POLL_SECONDS=1 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out16" 2>&1
[ "$?" -ne 0 ]; check "过期锁永不自动打破拒绝发布" "$?"
grep -q "永不自动打破" "$TMP/out16" && grep -q "人工清理" "$TMP/out16" \
  && grep -q "git/refs/locks/publish-v0.1.0-test.32" "$TMP/out16"
check "过期锁报错给出人工清理办法" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "过期锁拒绝渠道不变" "$?"
[ ! -s "$FAKE_GH_LOG" ]; check "过期锁拒绝未改更新仓资产" "$?"
[ "$(git --git-dir="$TMP/updates.git" rev-parse refs/locks/publish-v0.1.0-test.32)" = "$LOCK_SHA" ]
check "过期锁原样保留未被接管" "$?"
# 人工清理：确认无发布在跑后删锁 ref，重跑发布成功且无残留锁。
git -C "$TMP/seed" push -q origin ":refs/locks/publish-v0.1.0-test.32"
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out16b" 2>&1
check "人工删锁后重跑发布" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "人工删锁后渠道推进" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
[ "$?" -ne 0 ]; check "人工删锁发布后锁已清理" "$?"

# 17 两路同 tag 并发发布（自动与手动同走本脚本）：第二路必须
# 等第一路草稿暂存上传完成才进临界区，不重复 clobber、
# 不把半成品转公开；最终非草稿、渠道同批、无残留锁。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
FAKE_UPLOAD_DELAY=3 scripts/publish-update-channel.sh v0.1.0-test.32 \
  >"$TMP/out17a" 2>&1 &
FIRST_PID=$!
for _ in $(seq 50); do
  grep -q "release create" "$FAKE_GH_LOG" 2>/dev/null && break
  sleep 0.2
done
PUBLISH_LOCK_TIMEOUT_SECONDS=30 PUBLISH_LOCK_POLL_SECONDS=1 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out17b" 2>&1
SECOND_RC=$?
wait "$FIRST_PID"; FIRST_RC=$?
check "并发同tag第一路退出0" "$FIRST_RC"
check "并发同tag第二路等待后退出0" "$SECOND_RC"
[ "$(grep -cE 'release (create|upload)' "$FAKE_GH_LOG")" = "1" ]
check "并发同tag只上传一次不互踩草稿" "$?"
[ ! -f "$FAKE_UPDATE_DIR/draft" ]; check "并发同tag最终非草稿" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "并发同tag渠道推进" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
[ "$?" -ne 0 ]; check "并发同tag无残留锁" "$?"

# 18 Wangmin P1：渠道已引用本版、更新仓旧批次、源码新批次时
# fail-closed 拒绝原地换批并要求新版本：转草稿会 404、保持
# 公开逐件 clobber 有渠道清单与 APK 失配窗口，两种都不做。
# 拒绝发生在任何写之前，可用渠道与更新仓旧批次原样保留。
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-old-batch
OLD_CHANNEL_MANIFEST="$(cat "$TMP/assets/manifest.json")"
OLD_SHA="$(python3 -c 'import json; print(json.load(open("'"$TMP"'/assets/manifest.json"))["sha256"])')"
rm -rf "$TMP/old-assets"; mkdir -p "$TMP/old-assets"
cp "$TMP/assets"/* "$TMP/old-assets/"
make_updates_repo "$OLD_CHANNEL_MANIFEST"
mkdir -p "$FAKE_UPDATE_DIR/assets"
cp "$TMP/old-assets"/* "$FAKE_UPDATE_DIR/assets/"
touch "$FAKE_UPDATE_DIR/exists"
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-new-batch-rebuilt
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out18" 2>&1
[ "$?" -ne 0 ]; check "渠道引用不同批拒绝原地换批" "$?"
grep -q "拒绝原地换批" "$TMP/out18" && grep -q "新版本" "$TMP/out18"
check "拒绝换批要求新版本说明" "$?"
[ ! -s "$FAKE_GH_LOG" ]; check "拒绝换批未写更新仓资产" "$?"
cmp -s "$TMP/old-assets/wenwen-wardrobe-v0.1.0-test.32.apk" \
  "$FAKE_UPDATE_DIR/assets/wenwen-wardrobe-v0.1.0-test.32.apk"
check "拒绝换批更新仓 APK 停旧批次" "$?"
cmp -s "$TMP/old-assets/manifest.json" "$FAKE_UPDATE_DIR/assets/manifest.json"
check "拒绝换批更新仓清单停旧批次" "$?"
CHANNEL_SHA="$(git --git-dir="$TMP/updates.git" show main:channels/test/manifest.json \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["sha256"])')"
[ "$CHANNEL_SHA" = "$OLD_SHA" ]; check "拒绝换批渠道清单停旧批次可用" "$?"
[ ! -f "$FAKE_UPDATE_DIR/draft" ]; check "拒绝换批Release非草稿" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
[ "$?" -ne 0 ]; check "拒绝换批锁已释放" "$?"

# 19 Wangmin P1：渠道已引用本版但更新仓资产不完整或 Release
# 缺失时无法证明与源码同批，同样 fail-closed 拒绝原地换批，
# 不猜批次覆盖渠道正在引用的下载源，要求新版本。
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-old-batch
OLD_CHANNEL_MANIFEST="$(cat "$TMP/assets/manifest.json")"
OLD_SHA="$(python3 -c 'import json; print(json.load(open("'"$TMP"'/assets/manifest.json"))["sha256"])')"
rm -rf "$TMP/old-assets"; mkdir -p "$TMP/old-assets"
cp "$TMP/assets"/* "$TMP/old-assets/"
make_updates_repo "$OLD_CHANNEL_MANIFEST"
mkdir -p "$FAKE_UPDATE_DIR/assets"
cp "$TMP/old-assets/wenwen-wardrobe-v0.1.0-test.32.apk" "$FAKE_UPDATE_DIR/assets/"
touch "$FAKE_UPDATE_DIR/exists"
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-new-batch-rebuilt
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out19a" 2>&1
[ "$?" -ne 0 ]; check "渠道引用资产不完整拒绝换批" "$?"
grep -q "拒绝原地换批" "$TMP/out19a"; check "资产不完整拒绝说明" "$?"
[ ! -s "$FAKE_GH_LOG" ]; check "资产不完整未写更新仓" "$?"
cmp -s "$TMP/old-assets/wenwen-wardrobe-v0.1.0-test.32.apk" \
  "$FAKE_UPDATE_DIR/assets/wenwen-wardrobe-v0.1.0-test.32.apk"
check "资产不完整更新仓 APK 不动" "$?"
CHANNEL_SHA="$(git --git-dir="$TMP/updates.git" show main:channels/test/manifest.json \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["sha256"])')"
[ "$CHANNEL_SHA" = "$OLD_SHA" ]; check "资产不完整渠道清单不动" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
[ "$?" -ne 0 ]; check "资产不完整拒绝后锁已释放" "$?"
make_updates_repo "$OLD_CHANNEL_MANIFEST"
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-new-batch-rebuilt
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out19b" 2>&1
[ "$?" -ne 0 ]; check "渠道引用Release缺失拒绝换批" "$?"
[ ! -s "$FAKE_GH_LOG" ]; check "Release缺失未新建覆盖" "$?"
CHANNEL_SHA="$(git --git-dir="$TMP/updates.git" show main:channels/test/manifest.json \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["sha256"])')"
[ "$CHANNEL_SHA" = "$OLD_SHA" ]; check "Release缺失渠道清单不动" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
[ "$?" -ne 0 ]; check "Release缺失拒绝后锁已释放" "$?"

# 20 Wangmin P1：下载更新仓现有资产失败不能误判不同批。
# 渠道引用同版同批时下载网络失败直接报错，绝不草稿覆盖，
# 渠道与更新仓不动，锁释放。
make_assets 0.1.0-test.32 100320
OLD_CHANNEL_MANIFEST="$(cat "$TMP/assets/manifest.json")"
make_updates_repo "$OLD_CHANNEL_MANIFEST"
mkdir -p "$FAKE_UPDATE_DIR/assets"
cp "$TMP/assets"/* "$FAKE_UPDATE_DIR/assets/"
touch "$FAKE_UPDATE_DIR/exists"
FAKE_UPDATE_DOWNLOAD_FAIL=1 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out20" 2>&1
[ "$?" -ne 0 ]; check "下载失败报错不误判不同批" "$?"
grep -q "下载更新仓" "$TMP/out20"; check "下载失败报错说明" "$?"
[ ! -s "$FAKE_GH_LOG" ]; check "下载失败未改更新仓资产" "$?"
[ ! -f "$FAKE_UPDATE_DIR/draft" ]; check "下载失败Release非草稿" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "下载失败渠道不变" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
[ "$?" -ne 0 ]; check "下载失败锁已释放" "$?"

# 21 Wangmin P2 续租保留：持锁慢上传超过疑似死锁阈值时后台
# 续租保持锁龄新鲜，活锁不被等锁方误判疑似死锁 fail-closed；
# 第二路等第一路完成才进，只上传一次。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
FAKE_UPLOAD_DELAY=7 PUBLISH_LOCK_STALE_SECONDS=4 \
  PUBLISH_LOCK_RENEW_SECONDS=1 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out21a" 2>&1 &
FIRST_PID=$!
for _ in $(seq 50); do
  grep -q "release create" "$FAKE_GH_LOG" 2>/dev/null && break
  sleep 0.2
done
LOCK_SHA_BEFORE="$(git --git-dir="$TMP/updates.git" rev-parse refs/locks/publish-v0.1.0-test.32)"
sleep 2.5
LOCK_SHA_AFTER="$(git --git-dir="$TMP/updates.git" rev-parse refs/locks/publish-v0.1.0-test.32)"
[ -n "$LOCK_SHA_BEFORE" ] && [ "$LOCK_SHA_BEFORE" != "$LOCK_SHA_AFTER" ]
check "持锁期间锁已续租" "$?"
PUBLISH_LOCK_TIMEOUT_SECONDS=30 PUBLISH_LOCK_POLL_SECONDS=1 \
  PUBLISH_LOCK_STALE_SECONDS=4 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out21b" 2>&1
SECOND_RC=$?
wait "$FIRST_PID"; FIRST_RC=$?
check "续租第一路退出0" "$FIRST_RC"
check "续租第二路等待后退出0" "$SECOND_RC"
[ "$(grep -cE 'release (create|upload)' "$FAKE_GH_LOG")" = "1" ]
check "活锁续租不误判疑似死锁只上传一次" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "续租渠道推进" "$?"
git --git-dir="$TMP/updates.git" show-ref --verify -q \
  refs/locks/publish-v0.1.0-test.32
[ "$?" -ne 0 ]; check "续租发布后无残留锁" "$?"

# 22 Wangmin P2 隔离校验（纵深防御）：持锁期间锁被人工误删
# 或改动（模拟人工清理误操作后另一路抢锁），推渠道清单前
# 核对锁已丢失就停写，渠道不被原持锁者推进，也不删对方锁。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
FAKE_UPLOAD_DELAY=3 PUBLISH_LOCK_RENEW_SECONDS=60 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out22" 2>&1 &
FIRST_PID=$!
for _ in $(seq 50); do
  grep -q "release create" "$FAKE_GH_LOG" 2>/dev/null && break
  sleep 0.2
done
THIEF_SHA="$(echo "publish lock v0.1.0-test.32 thief" | git -C "$TMP/seed" \
  commit-tree 'HEAD^{tree}' -p HEAD)"
git -C "$TMP/seed" push -q -f origin "$THIEF_SHA:refs/locks/publish-v0.1.0-test.32"
wait "$FIRST_PID"; FIRST_RC=$?
[ "$FIRST_RC" -ne 0 ]; check "锁丢失隔离校验报错停写" "$?"
grep -q "锁已丢失" "$TMP/out22"; check "锁丢失报错说明" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "锁丢失渠道未被推进" "$?"
[ "$(git --git-dir="$TMP/updates.git" rev-parse refs/locks/publish-v0.1.0-test.32)" = "$THIEF_SHA" ]
check "对方的锁未被删除" "$?"


# 23 Wangmin P1 丢锁停写：新建草稿上传期间锁被人工误改，
# 上传返回后转正式前的隔离校验必须停写——不转正式、不推
# 渠道、不删对方的锁，草稿留给持锁下轮补齐。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
FAKE_UPLOAD_DELAY=3 PUBLISH_LOCK_RENEW_SECONDS=60 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out23" 2>&1 &
FIRST_PID=$!
for _ in $(seq 50); do
  grep -q "release create" "$FAKE_GH_LOG" 2>/dev/null && break
  sleep 0.2
done
THIEF_SHA="$(echo "publish lock v0.1.0-test.32 thief" | git -C "$TMP/seed" \
  commit-tree 'HEAD^{tree}' -p HEAD)"
git -C "$TMP/seed" push -q -f origin "$THIEF_SHA:refs/locks/publish-v0.1.0-test.32"
wait "$FIRST_PID"; FIRST_RC=$?
[ "$FIRST_RC" -ne 0 ]; check "丢锁后转正式前停写报错" "$?"
grep -q "锁已丢失" "$TMP/out23"; check "丢锁停写报错说明" "$?"
grep -q -- "--draft=false" "$FAKE_GH_LOG"
[ "$?" -ne 0 ]; check "丢锁后未转正式" "$?"
[ -f "$FAKE_UPDATE_DIR/draft" ]; check "丢锁后留草稿待下轮补齐" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "丢锁后渠道未被推进" "$?"
[ "$(git --git-dir="$TMP/updates.git" rev-parse refs/locks/publish-v0.1.0-test.32)" = "$THIEF_SHA" ]
check "丢锁后对方的锁未被删除" "$?"

# 24 Wangmin P1 丢锁禁止回滚写：已有 Release 草稿暂存 clobber
# 上传期间锁被人工误改，上传返回后隔离校验停写，且绝不回滚
# 旧批次与另一路交错——更新仓停在已上传的新批次草稿，
# 不转正式、不推渠道、不删对方的锁。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-old-batch
mkdir -p "$FAKE_UPDATE_DIR/assets"
cp "$TMP/assets"/* "$FAKE_UPDATE_DIR/assets/"
touch "$FAKE_UPDATE_DIR/exists"
make_assets 0.1.0-test.32 100320 test 0.1.0-test.32 apk-new-batch-rebuilt
FAKE_UPLOAD_DELAY=3 PUBLISH_LOCK_RENEW_SECONDS=60 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out24" 2>&1 &
FIRST_PID=$!
for _ in $(seq 50); do
  grep -q "release upload" "$FAKE_GH_LOG" 2>/dev/null && break
  sleep 0.2
done
THIEF_SHA="$(echo "publish lock v0.1.0-test.32 thief" | git -C "$TMP/seed" \
  commit-tree 'HEAD^{tree}' -p HEAD)"
git -C "$TMP/seed" push -q -f origin "$THIEF_SHA:refs/locks/publish-v0.1.0-test.32"
wait "$FIRST_PID"; FIRST_RC=$?
[ "$FIRST_RC" -ne 0 ]; check "丢锁后 clobber 路径停写报错" "$?"
grep -q "锁已丢失" "$TMP/out24"; check "丢锁禁止回滚报错说明" "$?"
grep -q -- "--draft=false" "$FAKE_GH_LOG"
[ "$?" -ne 0 ]; check "丢锁后未转正式不推渠道" "$?"
[ "$(grep -c "release upload" "$FAKE_GH_LOG")" = "1" ]
check "丢锁后无回滚上传" "$?"
cmp -s "$TMP/assets/wenwen-wardrobe-v0.1.0-test.32.apk" \
  "$FAKE_UPDATE_DIR/assets/wenwen-wardrobe-v0.1.0-test.32.apk"
check "丢锁后不回滚旧批次" "$?"
[ -f "$FAKE_UPDATE_DIR/draft" ]; check "丢锁后混批风险留草稿" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "丢锁回滚渠道未被推进" "$?"
[ "$(git --git-dir="$TMP/updates.git" rev-parse refs/locks/publish-v0.1.0-test.32)" = "$THIEF_SHA" ]
check "丢锁回滚对方的锁未被删除" "$?"


# 25 Codex 终审 P1：PUBLISH_LOCK_STALE_SECONDS 非法值必须
# fail-closed。0 会让活锁一被等就误判疑似死锁；负数与非数字
# 原先被静默改回默认 1800 照常发布，掩盖配置错误；08 这类
# 前导零值进 bash 算术按八进制解析，续租间隔推导 $((08/3))
# 报错、心跳没启动却照常发布；超大值溢出算术与整数比较。
# 非法值一律启动即拒绝：不抢锁、不改资产、不推渠道，
# 不静默回退默认值。
for bad_stale in 0 -1 08 00 +8 abc 1.5 99999999999999999999999; do
  make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
  make_assets 0.1.0-test.32 100320
  PUBLISH_LOCK_STALE_SECONDS="$bad_stale" \
    scripts/publish-update-channel.sh v0.1.0-test.32 \
    >"$TMP/out25" 2>&1
  [ "$?" -ne 0 ]; check "非法STALE=$bad_stale 拒绝发布" "$?"
  grep -q "PUBLISH_LOCK_STALE_SECONDS" "$TMP/out25" \
    && grep -q "不合法" "$TMP/out25"
  check "非法STALE=$bad_stale 报错说明" "$?"
  [ "$(channel_version)" = "0.1.0-test.31" ]
  check "非法STALE=$bad_stale 渠道不变" "$?"
  [ ! -s "$FAKE_GH_LOG" ]; check "非法STALE=$bad_stale 未改资产" "$?"
  git --git-dir="$TMP/updates.git" show-ref --verify -q \
    refs/locks/publish-v0.1.0-test.32
  [ "$?" -ne 0 ]; check "非法STALE=$bad_stale 未抢锁" "$?"
done
# 合法边界：最小正整数 1、空值走默认 1800、10 位上限值都
# 正常发布（续租间隔给足避免心跳竞态，只验阈值本身合法）。
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
PUBLISH_LOCK_STALE_SECONDS=1 PUBLISH_LOCK_RENEW_SECONDS=60 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out25b" 2>&1
check "合法STALE=1 正常发布" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "合法STALE=1 渠道推进" "$?"
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
PUBLISH_LOCK_STALE_SECONDS= \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out25c" 2>&1
check "STALE空值走默认正常发布" "$?"
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
PUBLISH_LOCK_STALE_SECONDS=9999999999 \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out25d" 2>&1
check "合法STALE=9999999999 正常发布" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]
check "合法STALE上限渠道推进" "$?"



# 26 锁龄边界（终审补测）：恰等于阈值、锁时间戳在未来、
# 时间戳解析失败（含前导零），都不许误判疑似死锁 fail-closed，只能按
# 活锁等待、等待超时报错；渠道与资产不动、别人的锁保留。
# 假 date 从 FAKE_NOW_EPOCH 起每次调用递增 1 秒：脚本先取
# 一次算等待截止、再取一次算锁龄，所以首轮锁龄判断的
# now = FAKE_NOW_EPOCH + 1。等待超时设 1 秒，首轮判断完
# 即超时退出，各例都确定性落在超时分支而非疑似死锁分支。
lock_boundary_case() { # name lock-epoch stale [fake-epoch-output...]
  local name="$1" lock_epoch="$2" stale="$3"
  make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
  make_assets 0.1.0-test.32 100320
  LOCK_SHA="$(echo "publish lock v0.1.0-test.32 boundary" | \
    GIT_AUTHOR_DATE="@$lock_epoch +0000" \
    GIT_COMMITTER_DATE="@$lock_epoch +0000" \
    git -C "$TMP/seed" commit-tree 'HEAD^{tree}' -p HEAD)"
  git -C "$TMP/seed" push -q origin \
    "$LOCK_SHA:refs/locks/publish-v0.1.0-test.32"
  echo 0 > "$TMP/fake-now-count"
  if [ "$#" -ge 4 ]; then
    FAKE_NOW_EPOCH=1800000000 FAKE_NOW_FILE="$TMP/fake-now-count" \
      FAKE_LOCK_EPOCH_OUTPUT="$4" \
      PUBLISH_LOCK_TIMEOUT_SECONDS=1 PUBLISH_LOCK_POLL_SECONDS=1 \
      PUBLISH_LOCK_STALE_SECONDS="$stale" \
      scripts/publish-update-channel.sh v0.1.0-test.32 \
      >"$TMP/out26" 2>&1
  else
    FAKE_NOW_EPOCH=1800000000 FAKE_NOW_FILE="$TMP/fake-now-count" \
      PUBLISH_LOCK_TIMEOUT_SECONDS=1 PUBLISH_LOCK_POLL_SECONDS=1 \
      PUBLISH_LOCK_STALE_SECONDS="$stale" \
      scripts/publish-update-channel.sh v0.1.0-test.32 \
      >"$TMP/out26" 2>&1
  fi
  [ "$?" -ne 0 ]; check "$name 等待超时报错不无锁发布" "$?"
  grep -q "等待 1 秒超时" "$TMP/out26" \
    && ! grep -q "永不自动打破" "$TMP/out26"
  check "$name 按活锁等待不误判疑似死锁" "$?"
  [ "$(channel_version)" = "0.1.0-test.31" ]
  check "$name 渠道不变" "$?"
  [ ! -s "$FAKE_GH_LOG" ]; check "$name 未改更新仓资产" "$?"
  [ "$(git --git-dir="$TMP/updates.git" rev-parse refs/locks/publish-v0.1.0-test.32)" = "$LOCK_SHA" ]
  check "$name 别人的锁原样保留" "$?"
}
# 锁龄恰等于阈值：now=1800000001，锁龄 1800 = 阈值 1800，
# 只判大于才算超阈值，等于不算。
lock_boundary_case "锁龄等于阈值" 1799998201 1800
# 锁时间戳在未来（时钟偏差）：锁龄为负，不误判疑似死锁。
lock_boundary_case "锁时间戳在未来" 1800003600 1800
# 时间戳解析失败：非数字与空输出都当读不到按活锁等待，
# 非数字绝不能进算术把脚本打崩（旧代码 set -u 下直接报错
# 退出、连等待超时说明都没有）。阈值设 1：若误把解析失败
# 当锁龄 0 时代，立刻就会误判疑似死锁。
lock_boundary_case "锁时间戳非数字" 1799998201 1 not-a-number
lock_boundary_case "锁时间戳空输出" 1799998201 1 ""
# 前导零非规范十进制同属解析失败：bash 算术按八进制解析，
# 08/0008 会报错打崩脚本、010 会误算成 8（锁龄差 2 秒）。
# git %ct 只产规范十进制，前导零必是坏数据，当读不到按活锁
# 等待；阈值设 1，若误当 1970 年代锁龄立刻误判疑似死锁。
lock_boundary_case "锁时间戳前导零08" 1799998201 1 08
lock_boundary_case "锁时间戳前导零0008" 1799998201 1 0008
lock_boundary_case "锁时间戳前导零010" 1799998201 1 010

if [ "$FAILED" -ne 0 ]; then
  for f in "$TMP"/out*; do echo "--- $f"; cat "$f"; done
fi
exit "$FAILED"
