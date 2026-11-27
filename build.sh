#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

VERSION="1.0.0"
PLUGIN_NAME="saascity-jetbrains"
JAR_NAME="${PLUGIN_NAME}-${VERSION}.jar"
OUT_ZIP="${SCRIPT_DIR}/../../public/downloads/${PLUGIN_NAME}-${VERSION}.zip"

if command -v javac >/dev/null 2>&1 && javac -version >/dev/null 2>&1; then
    JAVAC_BIN="$(command -v javac)"
    JAR_BIN="$(command -v jar)"
    JAVA_BIN="$(command -v java)"
elif [ -x "/opt/homebrew/opt/openjdk@17/bin/javac" ]; then
    JAVAC_BIN="/opt/homebrew/opt/openjdk@17/bin/javac"
    JAR_BIN="/opt/homebrew/opt/openjdk@17/bin/jar"
    JAVA_BIN="/opt/homebrew/opt/openjdk@17/bin/java"
else
    echo "Error: JDK 17+ (javac/jar) not found." >&2
    exit 1
fi

rm -rf build
mkdir -p build/stubs build/classes "build/dist/${PLUGIN_NAME}/lib"

# 1. Compile minimal IntelliJ OpenAPI signature stubs (never packaged in the plugin JAR)
find compile-stubs -name "*.java" > build/stubs-sources.txt
"$JAVAC_BIN" --release 17 -d build/stubs @build/stubs-sources.txt

# 2. Compile plugin classes against OpenAPI stubs
find src/main/java -name "*.java" > build/plugin-sources.txt
"$JAVAC_BIN" --release 17 -cp build/stubs -d build/classes @build/plugin-sources.txt

# 3. Copy META-INF resources (plugin.xml + 40x40 pluginIcon.svg)
cp -R src/main/resources/META-INF build/classes/

# 4. Run offline self-test on JSON parser and report formatter
"$JAVA_BIN" -cp build/classes io.saascity.jetbrains.SaasCityClient --self-test

# 5. Package main JAR and JetBrains Marketplace distribution ZIP
"$JAR_BIN" --create --file "build/dist/${PLUGIN_NAME}/lib/${JAR_NAME}" -C build/classes .

mkdir -p "$(dirname "$OUT_ZIP")"
rm -f "$OUT_ZIP"
(
    cd build/dist
    zip -rX "$OUT_ZIP" "${PLUGIN_NAME}" -x ".*" "*/.*"
)

rm -rf build
echo "Built ${OUT_ZIP}"
