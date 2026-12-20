#!/usr/bin/env bash
set -euo pipefail

# detect 判定待发后、构建前，把全部待发 tag 按版本升序一次打齐
# （Issue #285 终审 P1：失败低版被高版渠道越过永久漏发）。
# 用法：scripts/create-pending-tags.sh '<matrix_json>'
# matrix_json 形如 [{"tag":"v0.1.0-test.32","sha":"<绑定提交>"},...]
#
# 为什么预打全部 tag：某版构建失败时 tag 已在，下一次 detect 按
# 「tag 在但 Release 不完整」重新纳入补齐，哪怕高版已先同步渠道
# 把渠道推过它。若逐腿建 tag 且低版在建 tag 前失败、高版先发完，
# 低版无 tag 又低于已有最高 tag，会被防倒退规则永久挡住。
# 升序逐个推送、任一失败立即停（set -e），高版 tag 不会越过
# 失败的低版先落地。已有 tag 绝不移位，直接跳过。
MATRIX_JSON="${1:?用法: scripts/create-pending-tags.sh '<matrix_json>'}"
REMOTE="${PENDING_TAGS_REMOTE:-origin}"

# matrix 占位元素 tag=none 不是真版本，跳过。
while IFS=$'\t' read -r TAG SHA; do
  [ "$TAG" = "none" ] && continue
  # 每推一个前刷新远程 tag：手动刚打的同名 tag 以远程为准不移位。
  git fetch -q --tags "$REMOTE"
  if git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then
    echo "$TAG 已存在，不移位"
    continue
  fi
  if [ -z "$SHA" ]; then
    echo "$TAG 未提供绑定提交，拒绝打到当前提交凑数" >&2
    exit 1
  fi
  git config user.name song0333
  git config user.email 241665633+song0333@users.noreply.github.com
  git tag "$TAG" "$SHA"
  git push "$REMOTE" "$TAG"
  echo "已创建 $TAG 绑定提交 $SHA"
done < <(printf '%s' "$MATRIX_JSON" | python3 -c '
import json, sys
for entry in json.load(sys.stdin):
    print(entry["tag"] + "\t" + entry.get("sha", ""))
')
