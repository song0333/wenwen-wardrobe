#!/usr/bin/env bash
# create-pending-tags.sh 自测（Issue #285 终审 P1）。
# 本地裸仓当远程：升序打齐、已有 tag 不移位、低版失败高版不越过。
set -uo pipefail
cd "$(dirname "$0")/.."
ROOT="$(pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
export GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t
FAILED=0
check() { if [ "$2" = "0" ]; then echo "PASS $1"; else echo "FAIL $1"; FAILED=1; fi; }

git init -q --bare -b main "$TMP/remote.git"
git clone -q "$TMP/remote.git" "$TMP/work" 2>/dev/null
cd "$TMP/work"
echo a > code.txt && git add . && git commit -qm a
SHA32="$(git rev-parse HEAD)"
echo b > code.txt && git add . && git commit -qm b
SHA33="$(git rev-parse HEAD)"
git push -q origin main

# 1 全部待发 tag 一次打齐，各绑自己的提交
"$ROOT/scripts/create-pending-tags.sh" \
  "[{\"tag\":\"v0.1.0-test.32\",\"sha\":\"$SHA32\"},{\"tag\":\"v0.1.0-test.33\",\"sha\":\"$SHA33\"}]" \
  >"$TMP/out1" 2>&1
check "待发 tag 打齐退出0" "$?"
[ "$(git --git-dir="$TMP/remote.git" rev-list -n 1 v0.1.0-test.32)" = "$SHA32" ]
check "低版 tag 绑自己提交" "$?"
[ "$(git --git-dir="$TMP/remote.git" rev-list -n 1 v0.1.0-test.33)" = "$SHA33" ]
check "高版 tag 绑自己提交" "$?"

# 2 已有 tag 不移位：再跑一遍且 sha 不同，tag 保持原提交
"$ROOT/scripts/create-pending-tags.sh" \
  "[{\"tag\":\"v0.1.0-test.32\",\"sha\":\"$SHA33\"}]" >"$TMP/out2" 2>&1
check "已有 tag 重跑退出0" "$?"
[ "$(git --git-dir="$TMP/remote.git" rev-list -n 1 v0.1.0-test.32)" = "$SHA32" ]
check "已有 tag 不移位" "$?"

# 3 低版绑定提交无效失败时立即停，高版 tag 不越过低版落地
"$ROOT/scripts/create-pending-tags.sh" \
  "[{\"tag\":\"v0.1.0-test.34\",\"sha\":\"0000000000000000000000000000000000000000\"},{\"tag\":\"v0.1.0-test.35\",\"sha\":\"$SHA33\"}]" \
  >"$TMP/out3" 2>&1
[ "$?" -ne 0 ]; check "低版 tag 失败报错" "$?"
git --git-dir="$TMP/remote.git" rev-parse -q --verify refs/tags/v0.1.0-test.35 >/dev/null 2>&1
[ "$?" -ne 0 ]; check "高版 tag 不越过失败低版" "$?"

# 4 占位 matrix 不打 tag
"$ROOT/scripts/create-pending-tags.sh" '[{"tag":"none","sha":""}]' >"$TMP/out4" 2>&1
check "占位 matrix 跳过" "$?"

if [ "$FAILED" -ne 0 ]; then
  for f in "$TMP"/out*; do echo "--- $f"; cat "$f"; done
fi
exit "$FAILED"
