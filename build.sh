#!/bin/bash
# 手动构建脚本：aapt2 + javac + d8 + zipalign + apksigner，无 Gradle。
# 环境变量：VERSION_NAME VERSION_CODE KEYSTORE KEYSTORE_PASSWORD KEY_ALIAS KEY_PASSWORD OUT_APK
set -euo pipefail
cd "$(dirname "$0")"

VERSION_NAME="${VERSION_NAME:-0.1.0-test.2}"
VERSION_CODE="${VERSION_CODE:-1002}"
OUT_APK="${OUT_APK:-ai-wardrobe-v${VERSION_NAME}.apk}"

# 定位 JDK
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
  if [ -x "$HOME/workspace/.tools/android/jdk/bin/javac" ]; then
    JAVA_HOME="$HOME/workspace/.tools/android/jdk"
  else
    JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
  fi
fi
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

# 定位 Android SDK
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] || [ ! -d "$SDK/build-tools" ]; then
  if [ -d "$HOME/workspace/.tools/android/sdk/build-tools" ]; then
    SDK="$HOME/workspace/.tools/android/sdk"
  elif [ -d /usr/local/lib/android/sdk/build-tools ]; then
    SDK=/usr/local/lib/android/sdk
  else
    echo "找不到 Android SDK" >&2; exit 1
  fi
fi
BT="$(ls -d "$SDK"/build-tools/*/ | sort -V | tail -1)"
BT="${BT%/}"
PF="$SDK/platforms/android-34/android.jar"
if [ ! -f "$PF" ]; then
  yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" "platforms;android-34" "build-tools;34.0.0" >/dev/null
  BT="$SDK/build-tools/34.0.0"
fi
echo "JDK=$JAVA_HOME SDK=$SDK BT=$BT 版本=$VERSION_NAME ($VERSION_CODE)"

rm -rf build && mkdir -p build/classes build/dex
# 版本号注入 manifest 副本，不改仓库源文件
sed -e "s/android:versionCode=\"[0-9]*\"/android:versionCode=\"$VERSION_CODE\"/" \
    -e "s/android:versionName=\"[^\"]*\"/android:versionName=\"$VERSION_NAME\"/" \
    AndroidManifest.xml > build/AndroidManifest.xml

"$BT/aapt2" link -o build/base.apk -I "$PF" --manifest build/AndroidManifest.xml \
  -A assets --min-sdk-version 26 --target-sdk-version 34
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 -cp "$PF" \
  -d build/classes src/com/marley/wardrobe/MainActivity.java
"$BT/d8" --lib "$PF" --min-api 26 --output build/dex build/classes/com/marley/wardrobe/*.class
(cd build && zip -q base.apk -j dex/classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk

if [ -n "${KEYSTORE:-}" ]; then
  "$BT/apksigner" sign --ks "$KEYSTORE" \
    --ks-pass "pass:$KEYSTORE_PASSWORD" --key-pass "pass:$KEY_PASSWORD" \
    --ks-key-alias "$KEY_ALIAS" --out "$OUT_APK" build/aligned.apk
else
  # 无正式密钥时用 debug 签名，仅供 CI 检查和本地调试，禁止发给朋友
  if [ ! -f build/debug.keystore ]; then
    "$JAVA_HOME/bin/keytool" -genkeypair -keystore build/debug.keystore \
      -storepass android -keypass android -alias androiddebugkey \
      -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
  fi
  "$BT/apksigner" sign --ks build/debug.keystore --ks-pass pass:android \
    --key-pass pass:android --out "$OUT_APK" build/aligned.apk
  echo "警告：debug 签名包，不可覆盖升级正式版"
fi

"$BT/apksigner" verify --verbose "$OUT_APK" | head -5
"$BT/aapt2" dump badging "$OUT_APK" | head -3
ls -la "$OUT_APK"
echo "APK=$OUT_APK"
