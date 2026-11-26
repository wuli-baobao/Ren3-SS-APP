#!/bin/bash
#
# SS+ APP 构建入口（唯一入口）
#
#   bash scripts/build.sh            # release（默认，正式签名）
#   bash scripts/build.sh debug      # debug（调试签名）
#
# 需要准备三个环境变量（不设置就用下面的默认值）：
#
#   JAVA_HOME      指向 JDK 17，例如 /usr/lib/jvm/java-17-openjdk
#   ANDROID_HOME   指向 Android SDK（要有 platform 34、build-tools 33.0.1）
#   GRADLE_HOME    指向 Gradle 8.5（工程没有带 gradle wrapper）
#
#   也可以用 TOOLS_DIR 一次性指到一个工具目录：
#   TOOLS_DIR=/opt/tools bash scripts/build.sh
#
# 产物：
#   build-output/ssplus.apk      APK
#   build-output/ssplus.zip      APK 的 zip 包装
#
set -e

# 工程根目录 = 本脚本所在目录的上一级
APP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
T="${TOOLS_DIR:-/workspace/.tools}"

VARIANT="${1:-release}"
case "$VARIANT" in
  release) TASK=":app:assembleRelease"; APK_IN="app/build/outputs/apk/release/app-release.apk" ;;
  debug)   TASK=":app:assembleDebug";   APK_IN="app/build/outputs/apk/debug/app-debug.apk" ;;
  *) echo "未知参数：$VARIANT（可用：release / debug）"; exit 1 ;;
esac

# 路径里如果有中文，Gradle 需要 UTF-8 环境（否则会报 NoClassDefFoundError: org/slf4j/LoggerFactory）
export LANG="${LANG:-C.UTF-8}"
export LC_ALL="${LC_ALL:-C.UTF-8}"

export JAVA_HOME="${JAVA_HOME:-$T/jdk}"
export ANDROID_HOME="${ANDROID_HOME:-$T/android-sdk}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export GRADLE_HOME="${GRADLE_HOME:-$T/gradle-8.5}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$GRADLE_HOME/bin:$PATH"

cd "$APP_DIR"

if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
  echo "找不到 gradle：$GRADLE_HOME/bin/gradle"
  echo "请设置 GRADLE_HOME 指向 Gradle 8.5，或用 TOOLS_DIR 一次性指定工具目录。"
  exit 1
fi

echo "=== 1. 环境检查 ==="
echo "JAVA_HOME   = $JAVA_HOME"
echo "ANDROID_HOME= $ANDROID_HOME"
echo "GRADLE_HOME = $GRADLE_HOME"

echo "=== 2. clean ==="
gradle :app:clean --no-daemon

echo "=== 3. 构建（$VARIANT）==="
gradle "$TASK" --no-daemon

echo "=== 4. 取出 APK ==="
OUT="$APP_DIR/build-output"
mkdir -p "$OUT"
cp -f "$APK_IN" "$OUT/ssplus.apk"

echo "=== 5. 打包 zip ==="
rm -f "$OUT/ssplus.zip"
cd "$OUT" && zip -j ssplus.zip ssplus.apk

echo
echo "=== 构建完成（$VARIANT）==="
ls -la "$OUT/ssplus.apk" "$OUT/ssplus.zip"
