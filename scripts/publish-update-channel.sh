#!/usr/bin/env bash
set -euo pipefail

# 把源码仓库已发布的 APK 和签名清单同步到公开更新渠道。
# 用法：scripts/publish-update-channel.sh v0.1.0-test.5
TAG="${1:?用法: scripts/publish-update-channel.sh <tag>}"
VERSION="${TAG#v}"
APK="wenwen-wardrobe-v${VERSION}.apk"
SOURCE_REPO="song0333/wenwen-wardrobe"
UPDATE_REPO="song0333/wenwen-wardrobe-updates"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

gh release download "$TAG" --repo "$SOURCE_REPO" --dir "$WORK_DIR" \
  --pattern "$APK" --pattern manifest.json --pattern manifest.json.sig

# 自动发版（Issue #285）：更新仓写操作用 UPDATES_REPO_TOKEN（细粒度 PAT，
# 只给 wenwen-wardrobe-updates contents 写权限）；本地手动运行不设此变量，
# 沿用本机 gh 登录。令牌只进环境变量，不打印、不入仓。
if [ -n "${UPDATES_REPO_TOKEN:-}" ]; then
  export GH_TOKEN="$UPDATES_REPO_TOKEN"
  CHANNEL_CLONE_URL="https://x-access-token:${UPDATES_REPO_TOKEN}@github.com/${UPDATE_REPO}.git"
else
  CHANNEL_CLONE_URL="https://github.com/${UPDATE_REPO}.git"
fi

CHANNEL="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["channel"])' "$WORK_DIR/manifest.json")"
case "$CHANNEL" in
  stable|test) ;;
  *) echo "未知更新渠道: $CHANNEL" >&2; exit 1 ;;
esac

# 防倒退：渠道已有更高 versionCode 时不覆盖（补发旧版/矩阵乱序时保护新清单）
EXISTING_CODE="$(curl -fsSL "https://raw.githubusercontent.com/${UPDATE_REPO}/main/channels/${CHANNEL}/manifest.json" 2>/dev/null | python3 -c 'import json,sys; print(json.load(sys.stdin).get("versionCode",0))' 2>/dev/null || echo 0)"
NEW_CODE="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["versionCode"])' "$WORK_DIR/manifest.json")"
if [ "$EXISTING_CODE" -gt "$NEW_CODE" ]; then
  echo "渠道已有更高 versionCode $EXISTING_CODE，跳过 $TAG（$NEW_CODE）渠道清单覆盖"
  exit 0
fi

if gh release view "$TAG" --repo "$UPDATE_REPO" >/dev/null 2>&1; then
  gh release upload "$TAG" --repo "$UPDATE_REPO" --clobber \
    "$WORK_DIR/$APK" "$WORK_DIR/manifest.json" "$WORK_DIR/manifest.json.sig"
else
  gh release create "$TAG" --repo "$UPDATE_REPO" \
    --title "$TAG" \
    --notes "文文衣橱 $VERSION。安装包和更新清单已签名校验。" \
    "$WORK_DIR/$APK" "$WORK_DIR/manifest.json" "$WORK_DIR/manifest.json.sig"
fi

git clone --depth 1 "$CHANNEL_CLONE_URL" "$WORK_DIR/channel"
mkdir -p "$WORK_DIR/channel/channels/$CHANNEL"
cp "$WORK_DIR/manifest.json" "$WORK_DIR/channel/channels/$CHANNEL/manifest.json"
cp "$WORK_DIR/manifest.json.sig" "$WORK_DIR/channel/channels/$CHANNEL/manifest.json.sig"
cd "$WORK_DIR/channel"
git config user.name song0333
git config user.email 241665633+song0333@users.noreply.github.com
git add "channels/$CHANNEL/manifest.json" "channels/$CHANNEL/manifest.json.sig"
if git diff --cached --quiet; then
  echo "公开更新渠道已是 $TAG，无需重复提交"
else
  git commit -m "chore(update): publish $TAG to $CHANNEL channel"
  git push origin main
fi

echo "已发布 $TAG 到公开更新渠道 $CHANNEL"
