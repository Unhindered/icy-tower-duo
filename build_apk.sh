#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK_DIR="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="${SDK_DIR}/build-tools/35.0.0"
PLATFORM_JAR="${SDK_DIR}/platforms/android-35/android.jar"

AAPT2="${BUILD_TOOLS}/aapt2"
D8="${BUILD_TOOLS}/d8"
ZIPALIGN="${BUILD_TOOLS}/zipalign"
APKSIGNER="${BUILD_TOOLS}/apksigner"

BUILD_DIR="${PROJECT_DIR}/build"
RES_COMPILED="${BUILD_DIR}/res_compiled"
GEN_SRC="${BUILD_DIR}/gen"
CLASSES_DIR="${BUILD_DIR}/classes"
DEX_DIR="${BUILD_DIR}/dex"
KEYSTORE="${PROJECT_DIR}/icytower-duo.jks"
DIST_DIR="${PROJECT_DIR}/dist"

rm -rf "${BUILD_DIR}"
mkdir -p "${RES_COMPILED}" "${GEN_SRC}" "${CLASSES_DIR}" "${DEX_DIR}" "${DIST_DIR}"

echo "[1/6] Generating signing keystore (if needed)..."
if [ ! -f "${KEYSTORE}" ]; then
    keytool -genkeypair -v \
        -keystore "${KEYSTORE}" \
        -alias icytower \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -storepass icytowerduo \
        -keypass icytowerduo \
        -dname "CN=Icy Tower Duo, OU=Games, O=CoupleEdition, L=Istanbul, C=TR" >/dev/null 2>&1
fi

echo "[2/6] Compiling Android resources with aapt2..."
"${AAPT2}" compile --dir "${PROJECT_DIR}/app/src/main/res" -o "${RES_COMPILED}/resources.zip"

echo "[3/6] Linking resources and manifest..."
"${AAPT2}" link \
    -o "${BUILD_DIR}/unaligned.apk" \
    -I "${PLATFORM_JAR}" \
    --manifest "${PROJECT_DIR}/app/src/main/AndroidManifest.xml" \
    --java "${GEN_SRC}" \
    --min-sdk-version 26 \
    --target-sdk-version 35 \
    --version-code 1 \
    --version-name "1.0.0" \
    "${RES_COMPILED}/resources.zip"

echo "[4/6] Compiling Java sources..."
JAVA_FILES=$(find "${PROJECT_DIR}/app/src/main/java" "${GEN_SRC}" -name '*.java')
javac --release 11 \
    -classpath "${PLATFORM_JAR}" \
    -d "${CLASSES_DIR}" \
    -Xlint:deprecation \
    ${JAVA_FILES}

echo "[5/6] Converting bytecode to DEX with d8..."
CLASS_FILES=$(find "${CLASSES_DIR}" -name '*.class')
"${D8}" \
    --min-api 26 \
    --lib "${PLATFORM_JAR}" \
    --output "${DEX_DIR}" \
    ${CLASS_FILES}

echo "[6/6] Packaging, zipaligning, and signing APK..."
(cd "${DEX_DIR}" && zip -q -u "${BUILD_DIR}/unaligned.apk" classes*.dex)
"${ZIPALIGN}" -f -p 4 "${BUILD_DIR}/unaligned.apk" "${BUILD_DIR}/aligned.apk"
"${APKSIGNER}" sign \
    --ks "${KEYSTORE}" \
    --ks-key-alias icytower \
    --ks-pass pass:icytowerduo \
    --key-pass pass:icytowerduo \
    --out "${DIST_DIR}/IcyTowerDuo-v1.0.apk" \
    "${BUILD_DIR}/aligned.apk"

"${APKSIGNER}" verify --verbose "${DIST_DIR}/IcyTowerDuo-v1.0.apk" >/dev/null
ls -lh "${DIST_DIR}/IcyTowerDuo-v1.0.apk"
echo "SUCCESS: Built ${DIST_DIR}/IcyTowerDuo-v1.0.apk"
