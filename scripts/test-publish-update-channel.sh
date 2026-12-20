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
  unset FAKE_CONCURRENT_MANIFEST EXPECTED_CHANNEL FAKE_SOURCE_DRAFT || true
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

if [ "$FAILED" -ne 0 ]; then
  for f in "$TMP"/out*; do echo "--- $f"; cat "$f"; done
fi
exit "$FAILED"
