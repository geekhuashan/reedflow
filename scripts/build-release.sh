#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "${ROOT_DIR}"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"

KEYSTORE_DIR="${ROOT_DIR}/.private/android-keystore"
KEYSTORE_FILE="${KEYSTORE_DIR}/reedflow-upload.p12"
PROPS_FILE="${KEYSTORE_DIR}/keystore.properties"
RELEASE_OUT_DIR="${ROOT_DIR}/.private/releases"

mkdir -p "${KEYSTORE_DIR}" "${RELEASE_OUT_DIR}"
chmod 700 "${ROOT_DIR}/.private" "${KEYSTORE_DIR}" "${RELEASE_OUT_DIR}"

if [[ ! -f "${KEYSTORE_FILE}" || ! -f "${PROPS_FILE}" ]]; then
  echo "Generating local Google Play Upload Key in .private/android-keystore/ ..."
  GENERATED_SECRET="$(openssl rand -hex 24)"
  "${JAVA_HOME}/bin/keytool" -genkeypair \
    -v \
    -storetype PKCS12 \
    -keystore "${KEYSTORE_FILE}" \
    -alias "reedflow-upload" \
    -keyalg RSA \
    -keysize 4096 \
    -validity 10000 \
    -storepass "${GENERATED_SECRET}" \
    -keypass "${GENERATED_SECRET}" \
    -dname "CN=ReedFlow Upload Key, OU=Mobile, O=Huashan, L=Shanghai, ST=Shanghai, C=CN"

  cat > "${PROPS_FILE}" <<EOF
storeFile=.private/android-keystore/reedflow-upload.p12
storeSecret=${GENERATED_SECRET}
keyAlias=reedflow-upload
keySecret=${GENERATED_SECRET}
EOF
  chmod 600 "${KEYSTORE_FILE}" "${PROPS_FILE}"
fi

echo "Building signed Google Play App Bundle (.aab) and Release APK ..."
./gradlew bundleRelease assembleRelease

cp -f app/build/outputs/bundle/release/app-release.aab "${RELEASE_OUT_DIR}/reedflow-release.aab"
cp -f app/build/outputs/apk/release/app-release.apk "${RELEASE_OUT_DIR}/reedflow-release.apk"

echo "Done:"
echo "  AAB (Google Play): ${RELEASE_OUT_DIR}/reedflow-release.aab"
echo "  APK (Direct Test): ${RELEASE_OUT_DIR}/reedflow-release.apk"
