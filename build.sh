#!/bin/bash
# 命令行打包脚本：不依赖 Gradle，使用 Android SDK 自带工具
# 流程：aapt2 编译资源 -> 链接 APK -> javac 编译 -> d8 转 dex -> 打包 -> 对齐 -> 签名
set -euo pipefail

# 工具路径
SDK="$HOME/Library/Android/sdk"
BUILD_TOOLS="$SDK/build-tools/34.0.0"
PLATFORM_JAR="$SDK/platforms/android-34/android.jar"
JAVA_HOME="$HOME/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home"

export PATH="$JAVA_HOME/bin:$PATH"

cd "$(dirname "$0")"

# 清理旧产物
rm -rf build
mkdir -p build/compiled build/gen build/classes build/dex

# 1. 编译资源
"$BUILD_TOOLS/aapt2" compile --dir res -o build/compiled/res.zip

# 2. 链接资源并生成 R.java
"$BUILD_TOOLS/aapt2" link \
    -o build/base.apk \
    -I "$PLATFORM_JAR" \
    --manifest AndroidManifest.xml \
    -R build/compiled/res.zip \
    --java build/gen \
    --min-sdk-version 31 \
    --target-sdk-version 31 \
    --auto-add-overlay

# 3. 编译 Java 源码（包含自动生成的 R.java）
find src build/gen -name '*.java' > build/sources.txt
# 注意：这里不用 -bootclasspath android.jar，否则 JDK 找不到 LambdaMetafactory，
# 导致 Java 8 的 lambda 无法编译；把 android.jar 放在 classpath 即可。
javac -source 8 -target 8 -Xlint:-options \
    -classpath "$PLATFORM_JAR" \
    -d build/classes \
    @build/sources.txt

# 4. 转成 dex
"$BUILD_TOOLS/d8" --lib "$PLATFORM_JAR" --min-api 31 \
    --output build/dex \
    $(find build/classes -name '*.class')

# 5. 把 classes.dex 塞进 APK
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)

# 6. 4 字节对齐
"$BUILD_TOOLS/zipalign" -f 4 build/unsigned.apk build/aligned.apk

# 7. 没有调试签名就生成一个
if [ ! -f debug.keystore ]; then
    keytool -genkeypair -v \
        -keystore debug.keystore \
        -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi

# 8. 签名
"$BUILD_TOOLS/apksigner" sign \
    --ks debug.keystore \
    --ks-pass pass:android \
    --key-pass pass:android \
    --out build/nightmode.apk \
    build/aligned.apk

echo "打包完成: $(pwd)/build/nightmode.apk"
