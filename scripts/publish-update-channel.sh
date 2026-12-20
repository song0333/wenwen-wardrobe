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
#   倒退后再决定补推还是跳过，不拿旧克隆硬覆盖并发的新清单。
TAG="${1:?用法: scripts/publish-update-channel.sh <tag>}"
VERSION="${TAG#v}"
APK="wenwen-wardrobe-v${VERSION}.apk"
SOURCE_REPO="${SOURCE_REPO:-song0333/wenwen-wardrobe}"
UPDATE_REPO="${UPDATE_REPO:-song0333/wenwen-wardrobe-updates}"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

gh release download "$TAG" --repo "$SOURCE_REPO" --dir "$WORK_DIR" \
  --pattern "$APK" --pattern manifest.json --pattern manifest.json.sig

# 自动发版（Issue #285）：更新仓写操作用 UPDATES_REPO_TOKEN（细粒度 PAT，
# 只给 wenwen-wardrobe-updates contents 写权限）；本地手动运行不设此变量，
# 沿用本机 gh 登录。令牌只进环境变量，不打印、不入仓。
# UPDATES_REPO_CLONE_URL 只供自测指向本地裸仓，生产不设置。
if [ -n "${UPDATES_REPO_CLONE_URL:-}" ]; then
  CHANNEL_CLONE_URL="$UPDATES_REPO_CLONE_URL"
elif [ -n "${UPDATES_REPO_TOKEN:-}" ]; then
  export GH_TOKEN="$UPDATES_REPO_TOKEN"
  CHANNEL_CLONE_URL="https://x-access-token:${UPDATES_REPO_TOKEN}@github.com/${UPDATE_REPO}.git"
else
  CHANNEL_CLONE_URL="https://github.com/${UPDATE_REPO}.git"
fi

# 校验待发清单本身：渠道合法、版本与 tag 一致、versionCode 是整数。
# 校验不过直接失败，不往渠道写任何东西。
MANIFEST_STATE="$(python3 - "$WORK_DIR/manifest.json" "$VERSION" <<'PYEOF'
import json, sys
manifest = json.load(open(sys.argv[1], encoding="utf-8"))
channel = manifest.get("channel")
if channel not in ("stable", "test"):
    sys.exit(f"未知更新渠道: {channel!r}")
if manifest.get("versionName") != sys.argv[2]:
    sys.exit(f"清单 versionName {manifest.get('versionName')!r} 与 tag 版本 {sys.argv[2]!r} 不一致")
code = manifest.get("versionCode")
if not isinstance(code, int) or isinstance(code, bool):
    sys.exit(f"清单 versionCode 不是整数: {code!r}")
print(channel, code)
PYEOF
)"
read -r CHANNEL NEW_CODE <<<"$MANIFEST_STATE"

git clone --depth 1 "$CHANNEL_CLONE_URL" "$WORK_DIR/channel"
cd "$WORK_DIR/channel"
git config user.name song0333
git config user.email 241665633+song0333@users.noreply.github.com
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
  if gh release view "$TAG" --repo "$UPDATE_REPO" >/dev/null 2>&1; then
    gh release upload "$TAG" --repo "$UPDATE_REPO" --clobber \
      "$WORK_DIR/$APK" "$WORK_DIR/manifest.json" "$WORK_DIR/manifest.json.sig"
  else
    gh release create "$TAG" --repo "$UPDATE_REPO" \
      --title "$TAG" \
      --notes "文文衣橱 $VERSION。安装包和更新清单已签名校验。" \
      "$WORK_DIR/$APK" "$WORK_DIR/manifest.json" "$WORK_DIR/manifest.json.sig"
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
    echo "并发同步已发布 $TAG，无需重复提交"
    exit 0
  fi
done

echo "已发布 $TAG 到公开更新渠道 $CHANNEL"
