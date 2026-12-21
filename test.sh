#!/bin/bash
# iCity 测试脚本：JVM 逻辑/结构测试（零依赖） + APK 成品核对。
# 用法：bash test.sh
# 可选环境变量：JAVA_HOME / ANDROID_SDK / BUILD_TOOLS（同 build.sh）

PROJ="$(cd "$(dirname "$0")" && pwd -W 2>/dev/null || pwd)"
SDK="${ANDROID_SDK:-${ANDROID_HOME:-/opt/android-sdk}}"
BT="${BUILD_TOOLS:-$SDK/build-tools/34.0.0}"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
OUT="$PROJ/build/test-classes"

AAPT2="$BT/aapt2"
[ -f "$BT/aapt2.exe" ] && AAPT2="$BT/aapt2.exe"
APKSIGNER="$BT/apksigner"
[ -f "$BT/apksigner.bat" ] && APKSIGNER="$BT/apksigner.bat"

echo "===== [1/2] 编译并运行 JVM 测试 ====="
rm -rf "$OUT" && mkdir -p "$OUT"
"$JAVAC" -encoding UTF-8 -d "$OUT" \
  "$PROJ"/tests/shim/org/json/*.java \
  "$PROJ/java/com/icity/app/UpdateChecker.java" \
  "$PROJ/java/com/icity/app/ActionConfig.java" \
  "$PROJ/java/com/icity/app/MarkdownNotes.java" \
  "$PROJ/java/com/icity/app/ProfileSync.java" \
  "$PROJ/java/com/icity/app/Diary.java" \
  "$PROJ/java/com/icity/app/DiaryScraper.java" \
  "$PROJ/java/com/icity/app/WebThemeCss.java" \
  "$PROJ/java/com/icity/app/ThemeColors.java" \
  "$PROJ/java/com/icity/app/Inspiration.java" \
  "$PROJ/java/com/icity/app/LocalEcho.java" \
  "$PROJ"/tests/src/com/icity/app/*.java || { echo "测试代码编译失败"; exit 1; }
"$JAVA" -cp "$OUT" -Dicity.root="$PROJ" com.icity.app.TestMain
RC=$?

echo
echo "===== [2/2] APK 成品核对 ====="
APK="$PROJ/icity.apk"
FAIL=0
if [ ! -f "$APK" ]; then
  echo "  FAIL  找不到 icity.apk（先跑 bash build.sh）"; FAIL=1
else
  BADGE="$("$AAPT2" dump badging "$APK" 2>/dev/null)"
  LABEL="$(echo "$BADGE" | sed -n "s/.*application-label:'\(.*\)'/\1/p" | head -1)"
  VNAME="$(echo "$BADGE" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1)"
  [ "$LABEL" = "iCity" ] && echo "  PASS  APK 应用名 = $LABEL" || { echo "  FAIL  APK 应用名 = $LABEL"; FAIL=1; }
  MANIFEST_V="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$PROJ/AndroidManifest.xml" | head -1)"
  [ "$VNAME" = "$MANIFEST_V" ] && echo "  PASS  APK versionName = $VNAME 与 Manifest 一致" || { echo "  FAIL  APK versionName=$VNAME Manifest=$MANIFEST_V"; FAIL=1; }
  CERTS="$("$APKSIGNER" verify --print-certs "$APK" 2>/dev/null | grep 'certificate SHA-256 digest' | head -1)"
  echo "$CERTS" | grep -qi "7c904c520d83c5014fdff43c78ffcb7b7389cb1335ca6b27094a4a3f2a6f329c" \
    && echo "  PASS  签名证书指纹不变（可覆盖安装）" \
    || { echo "  FAIL  签名证书指纹改变：$CERTS"; FAIL=1; }
fi

echo
if [ "$RC" -ne 0 ] || [ "$FAIL" -ne 0 ]; then
  echo "测试未通过"; exit 1
fi
echo "全部通过"
