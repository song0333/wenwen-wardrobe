#!/usr/bin/env bash
# publish-update-channel.sh 自测（Issue #285 终审 P1）。
# 假 gh 提供源码 Release 下载与更新仓 Release 上传，更新仓用本地裸仓。
# 覆盖：正常发布、渠道更高不倒退、渠道清单损坏报错不覆盖、
# 并发推送顶掉后重判不覆盖更高版本。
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
cat > "$TMP/bin/gh" <<'GHEOF'
#!/usr/bin/env bash
# 假 gh：release download 拷资产；view 恒不存在；create/upload 记录并可注入并发
set -euo pipefail
case "$1 $2" in
  "release download")
    dir=""; prev=""
    for a in "$@"; do [ "$prev" = "--dir" ] && dir="$a"; prev="$a"; done
    cp "$FAKE_ASSETS"/* "$dir"/ ;;
  "release view") exit 1 ;;
  "release create"|"release upload")
    echo "$@" >> "$FAKE_GH_LOG"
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
  *) echo "假 gh 未实现: $*" >&2; exit 1 ;;
esac
GHEOF
chmod +x "$TMP/bin/gh"
export PATH="$TMP/bin:$PATH"
export FAKE_ASSETS="$TMP/assets"
export FAKE_GH_LOG="$TMP/gh.log"

make_assets() { # version code
  rm -f "$TMP/assets"/*
  echo apk > "$TMP/assets/wenwen-wardrobe-v$1.apk"
  printf '{"channel":"test","versionName":"%s","versionCode":%s}\n' "$1" "$2" \
    > "$TMP/assets/manifest.json"
  echo sig > "$TMP/assets/manifest.json.sig"
}

make_updates_repo() { # existing-manifest-content-or-empty
  rm -rf "$TMP/updates.git" "$TMP/seed"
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
}

channel_version() {
  git --git-dir="$TMP/updates.git" show main:channels/test/manifest.json 2>/dev/null \
    | python3 -c 'import json,sys; print(json.load(sys.stdin)["versionName"])' 2>/dev/null || echo none
}

# 1 正常发布：渠道旧版被新版替换
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.32 100320
: > "$FAKE_GH_LOG"
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out1" 2>&1
check "正常发布新版" "$?"
[ "$(channel_version)" = "0.1.0-test.32" ]; check "渠道清单已更新" "$?"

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
: > "$FAKE_GH_LOG"; rm -f "$FAKE_GH_LOG.concurrent-done"
FAKE_CONCURRENT_MANIFEST="$TMP/concurrent.json" \
  scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out6" 2>&1
check "并发顶掉后退出0" "$?"
[ "$(channel_version)" = "0.1.0-test.33" ]; check "并发更高版本不被覆盖" "$?"

# 7 待发清单与 tag 版本不一致：报错
make_updates_repo '{"channel":"test","versionName":"0.1.0-test.31","versionCode":100310}'
make_assets 0.1.0-test.99 100990
scripts/publish-update-channel.sh v0.1.0-test.32 >"$TMP/out7" 2>&1
[ "$?" -ne 0 ]; check "清单版本与tag不一致报错" "$?"
[ "$(channel_version)" = "0.1.0-test.31" ]; check "不一致时渠道不变" "$?"

if [ "$FAILED" -ne 0 ]; then
  for f in "$TMP"/out*; do echo "--- $f"; cat "$f"; done
fi
exit "$FAILED"
