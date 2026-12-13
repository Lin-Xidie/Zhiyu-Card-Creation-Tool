#!/usr/bin/env bash
# 织语角色卡工坊 · 原生版打包（aapt2 + javac + d8 + zipalign + apksigner）
# 用法：ANDROID_JAR=/path/android.jar KEYSTORE=~/zy.keystore bash build.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
ANDROID_JAR="${ANDROID_JAR:?请设置 ANDROID_JAR（API 23+）}"
KEYSTORE="${KEYSTORE:?请设置 KEYSTORE（签名 keystore）}"
KS_ALIAS="${KS_ALIAS:-zhiyu}"
KS_PASS="${KS_PASS:-android}"
VERSION_NAME="${VERSION_NAME:-1.62}"
VERSION_CODE="${VERSION_CODE:-6}"
OUT="$ROOT/build"

rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/pkg"

echo "==> 编译资源"
aapt2 compile --dir "$ROOT/res" -o "$OUT/res.zip"

echo "==> 链接清单"
aapt2 link -o "$OUT/base.apk" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -I "$ANDROID_JAR" -R "$OUT/res.zip" --java "$OUT/gen" \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --auto-add-overlay

echo "==> 编译 Java"
javac -source 8 -target 8 -classpath "$ANDROID_JAR" -d "$OUT/classes" \
  "$ROOT"/src/com/zhiyu/nativeapp/*.java "$OUT/gen/com/zhiyu/nativeapp/R.java"

echo "==> dex"
D8="${D8:-$(command -v d8 || true)}"
if [ -z "$D8" ]; then
  for p in "${ANDROID_HOME:-}/build-tools"/*/d8 "${ANDROID_SDK_ROOT:-}/build-tools"/*/d8 /opt/android-sdk/*/*/d8 "$HOME"/Android/Sdk/build-tools/*/d8; do
    [ -x "$p" ] && D8="$p" && break
  done
fi
[ -n "$D8" ] || { echo "缺少 d8（Android build-tools）"; exit 1; }
"$D8" --min-api 24 --lib "$ANDROID_JAR" --output "$OUT/dex" "$OUT"/classes/com/zhiyu/nativeapp/*.class

echo "==> 合并（必须以 base.apk 为底，保持 resources.arsc 未压缩）"
cp "$OUT/base.apk" "$OUT/app.apk"
cp "$OUT/dex/classes.dex" "$OUT/pkg/"
cp -r "$ROOT/assets" "$OUT/pkg/"
( cd "$OUT/pkg" && zip -qr "$OUT/app.apk" classes.dex assets )

if unzip -lv "$OUT/app.apk" | grep "resources.arsc" | grep -qv "Stored"; then
  echo "错误：resources.arsc 被压缩，安装会被系统拒绝"; exit 1
fi

echo "==> 对齐 / 签名"
zipalign -f 4 "$OUT/app.apk" "$OUT/aligned.apk"
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --ks-key-alias "$KS_ALIAS" --v1-signing-enabled true --v2-signing-enabled true \
  --min-sdk-version 21 --out "$OUT/Zhiyu-Native-v$VERSION_NAME.apk" "$OUT/aligned.apk"
apksigner verify --min-sdk-version 21 "$OUT/Zhiyu-Native-v$VERSION_NAME.apk"
echo "==> 完成：$OUT/Zhiyu-Native-v$VERSION_NAME.apk"
