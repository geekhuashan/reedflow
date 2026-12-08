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
  echo "Generating local Upload Key in .private/android-keystore/ ..."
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

VERSION_NAME="$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)"
VERSION_NAME="${VERSION_NAME:-1.0.0}"

echo "Building GitHub arm64-v8a OTA APK (assembleGithubRelease) & Google Play AAB (bundlePlayRelease) for v${VERSION_NAME} ..."
./gradlew assembleGithubRelease bundlePlayRelease

APK_OUT="${RELEASE_OUT_DIR}/ReedFlow-v${VERSION_NAME}-android-arm64-v8a.apk"
SHA_OUT="${APK_OUT}.sha256"
AAB_OUT="${RELEASE_OUT_DIR}/ReedFlow-v${VERSION_NAME}-google-play.aab"

cp -f app/build/outputs/apk/github/release/app-github-release.apk "${APK_OUT}"
cp -f app/build/outputs/bundle/playRelease/app-play-release.aab "${AAB_OUT}"

(cd "${RELEASE_OUT_DIR}" && shasum -a 256 "$(basename "${APK_OUT}")" > "$(basename "${SHA_OUT}")")

echo "Done:"
echo "  GitHub arm64-v8a APK : ${APK_OUT}"
echo "  SHA-256 Checksum     : ${SHA_OUT}"
echo "  Google Play Bundle   : ${AAB_OUT}"
