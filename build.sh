#!/bin/bash
# ClassReminder 手工构建脚本（无需 Gradle）
# 依赖：Android SDK（build-tools 35.0.0、platforms/android-34）、JDK 17+、Python 3、Git Bash
# 可用环境变量覆盖：ANDROID_SDK、JAVA_HOME、PYTHON、KS_PASS
set -e

SDK="${ANDROID_SDK:-/d/android-sdk}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-34/android.jar"
PROJ="$(cd "$(dirname "$0")" && pwd)"
BUILD="$PROJ/build"
DIST="$PROJ/dist"
PY="${PYTHON:-/c/Users/黄/.dsh/dsh-runtimes/dsh-primary-runtime/dependencies/python/python.exe}"
KS_PASS="${KS_PASS:-123456}"

JAVA_HOME="${JAVA_HOME:-/d/jave21/jdk-21.0.12.1}"
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$DIST"

echo "== 1/6 resources =="
"$BT/aapt2.exe" compile --dir "$PROJ/res" -o "$BUILD/res.zip"

echo "== 2/6 link =="
( cd "$PROJ" && "$BT/aapt2.exe" link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml \
  --java build/gen --min-sdk-version 24 --target-sdk-version 34 build/res.zip )

echo "== 3/6 javac =="
find "$PROJ/src" -name "*.java" | while IFS= read -r f; do echo "\"$(cygpath -m "$f")\""; done > "$BUILD/srcs.txt"
find "$BUILD/gen" -name "*.java" | while IFS= read -r f; do echo "\"$(cygpath -m "$f")\""; done >> "$BUILD/srcs.txt"
( cd "$BUILD" && javac -encoding UTF-8 -source 8 -target 8 -classpath "$JAR" -d "$BUILD/classes" "@srcs.txt" )

echo "== 4/6 d8 =="
( cd "$BUILD/classes" && jar cf "$BUILD/classes.jar" -C . . )
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --lib "$JAR" --min-api 24 --output "$BUILD/dex" "$BUILD/classes.jar"

echo "== 5/6 assemble =="
( cd "$PROJ" && "$PY" -c "import zipfile,sys; z=zipfile.ZipFile(sys.argv[1],'a'); z.write(sys.argv[2],'classes.dex'); z.close()" build/base.apk build/dex/classes.dex )
( cd "$PROJ" && "$BT/zipalign.exe" -f 4 build/base.apk build/aligned.apk )

echo "== 6/6 sign =="
if [ ! -f "$PROJ/release.keystore" ]; then
  keytool -genkeypair -keystore "$PROJ/release.keystore" -alias classreminder -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KS_PASS" -keypass "$KS_PASS" -dname "CN=ClassReminder, OU=Personal, O=Personal, L=Guangzhou, ST=Guangdong, C=CN"
fi
( cd "$PROJ" && java -jar "$BT/lib/apksigner.jar" sign --ks release.keystore --ks-pass pass:"$KS_PASS" --key-pass pass:"$KS_PASS" \
  --ks-key-alias classreminder --out dist/ClassReminder.apk build/aligned.apk )
( cd "$PROJ" && java -jar "$BT/lib/apksigner.jar" verify dist/ClassReminder.apk )

echo "OK: $DIST/ClassReminder.apk"
ls -la "$DIST/ClassReminder.apk"
