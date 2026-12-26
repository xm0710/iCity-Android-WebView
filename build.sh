#!/bin/bash
set -e

# 可通过环境变量覆盖（默认值兼容原构建容器）
PROJ="${PROJ:-$(cd "$(dirname "$0")" && pwd -W 2>/dev/null || pwd)}"
SDK="${ANDROID_SDK:-${ANDROID_HOME:-/opt/android-sdk}}"
BT="${BUILD_TOOLS:-$SDK/build-tools/34.0.0}"
PLATFORM="${ANDROID_PLATFORM:-$SDK/platforms/android-34}"
VERSION_CODE="${VERSION_CODE:-60}"
VERSION_NAME="${VERSION_NAME:-0.49.10}"
OUT="$PROJ/build"

AAPT2="$BT/aapt2"
[ -f "$BT/aapt2.exe" ] && AAPT2="$BT/aapt2.exe"
D8="$BT/d8"
[ -f "$BT/d8.bat" ] && D8="$BT/d8.bat"
ZIPALIGN="$BT/zipalign"
[ -f "$BT/zipalign.exe" ] && ZIPALIGN="$BT/zipalign.exe"
APKSIGNER="$BT/apksigner"
[ -f "$BT/apksigner.bat" ] && APKSIGNER="$BT/apksigner.bat"

JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
KEYTOOL="${JAVA_HOME:+$JAVA_HOME/bin/}keytool"
JAR="${JAVA_HOME:+$JAVA_HOME/bin/}jar"

echo "===== [1/6] 编译资源 (aapt2 compile) ====="
rm -rf "$OUT" && mkdir -p "$OUT/compiled" "$OUT/classes"
"$AAPT2" compile --dir "$PROJ/res" -o "$OUT/compiled/res.zip"

echo "===== [2/6] 链接资源 + 生成 R.java (aapt2 link) ====="
"$AAPT2" link \
  -o "$OUT/base.apk" \
  -I "$PLATFORM/android.jar" \
  --manifest "$PROJ/AndroidManifest.xml" \
  --java "$OUT/gen" \
  --min-sdk-version 21 \
  --target-sdk-version 34 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  "$OUT/compiled/res.zip"

echo "===== [3/6] 编译 Java (javac) ====="
"$JAVAC" -source 8 -target 8 -encoding UTF-8 \
  -classpath "$PLATFORM/android.jar" \
  -d "$OUT/classes" \
  "$OUT/gen/com/icity/app/R.java" \
  $(find "$PROJ/java" -name "*.java") 2>&1 | grep -vE "bootstrap class path|source value 8|target value 8|To suppress warnings|deprecated API|Recompile with|warning" || true
# 确认所有 class 都已生成，否则中止
if [ ! -f "$OUT/classes/com/icity/app/MainActivity.class" ] || \
   [ ! -f "$OUT/classes/com/icity/app/WidgetProvider.class" ] || \
   [ ! -f "$OUT/classes/com/icity/app/WidgetConfigActivity.class" ] || \
   [ ! -f "$OUT/classes/com/icity/app/Updater.class" ]; then
  echo "Java 编译失败，中止构建"; exit 1
fi

echo "===== [4/6] 转换为 DEX (d8) ====="
"$JAR" cf "$OUT/classes.jar" -C "$OUT/classes" .
"$D8" --lib "$PLATFORM/android.jar" \
  --min-api 21 \
  --output "$OUT/classes" \
  "$OUT/classes.jar"

echo "===== [5/6] 打包 DEX 进 APK ====="
cd "$OUT/classes"
cp "$OUT/base.apk" "$OUT/icity-unsigned.apk"
if command -v zip >/dev/null 2>&1; then
  zip -q "$OUT/icity-unsigned.apk" classes.dex
else
  "$JAR" --update --file "$OUT/icity-unsigned.apk" classes.dex
fi
cd "$PROJ"

echo "===== [6/6] zipalign 对齐 + 签名 ====="
"$ZIPALIGN" -f -p 4 "$OUT/icity-unsigned.apk" "$OUT/icity-aligned.apk"

# 生成调试签名密钥（与 1.0 相同，已存在则复用，保证可覆盖安装）
if [ ! -f "$PROJ/debug.keystore" ]; then
  "$KEYTOOL" -genkeypair -v \
    -keystore "$PROJ/debug.keystore" \
    -storepass android \
    -alias androiddebugkey \
    -keypass android \
    -keyalg RSA \
    -keysize 2048 \
    -dname "CN=Android Debug,O=Android,C=US" \
    -validity 10000 >/dev/null 2>&1
fi

"$APKSIGNER" sign \
  --ks "$PROJ/debug.keystore" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --out "$PROJ/icity.apk" \
  "$OUT/icity-aligned.apk"

echo "===== 验证签名 ====="
"$APKSIGNER" verify --print-certs "$PROJ/icity.apk"

echo "===== 完成 ====="
ls -lh "$PROJ/icity.apk"
echo "APK 路径: $PROJ/icity.apk"
