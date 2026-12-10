#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "${ROOT_DIR}"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"

./scripts/build-release.sh

VERSION_NAME="$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n 1)"
TAG="v${VERSION_NAME}"
RELEASE_DIR="${ROOT_DIR}/.private/releases"
APK_FILE="${RELEASE_DIR}/ReedFlow-${TAG}-android-arm64-v8a.apk"
SHA_FILE="${APK_FILE}.sha256"

"${ANDROID_HOME}/build-tools/36.0.0/apksigner" verify "${APK_FILE}"

# Keep the R8 mapping next to the private APK copy: stack traces from Settings → About → Crash
# reports are obfuscated and can only be read with the mapping of the exact build.
MAPPING_FILE="${ROOT_DIR}/app/build/outputs/mapping/githubRelease/mapping.txt"
if [[ -f "${MAPPING_FILE}" ]]; then
  cp "${MAPPING_FILE}" "${RELEASE_DIR}/ReedFlow-${TAG}-mapping.txt"
fi

HEAD_SHA="$(git rev-parse HEAD)"
REMOTE_SHA="$(gh api repos/geekhuashan/reedflow/commits/main --jq '.sha')"
if [[ "${HEAD_SHA}" != "${REMOTE_SHA}" ]]; then
  echo "Error: local HEAD (${HEAD_SHA}) differs from origin/main (${REMOTE_SHA}). Push audited main first." >&2
  exit 1
fi

NOTES_FILE="${ROOT_DIR}/docs/release-notes/${TAG}.md"
if [[ -f "${NOTES_FILE}" ]]; then
  NOTES="$(cat "${NOTES_FILE}")

SHA-256 (\`$(basename "${APK_FILE}")\`): $(awk '{print $1}' "${SHA_FILE}")"
else
NOTES="ReedFlow ${TAG} (arm64-v8a Android OTA Release)

- Signed with persistent local Upload Key (in-place cover update supported)
- Built-in Source Han Sans + on-demand Chinese and English fonts
- Device-local font import and independent reader body bold/italic controls
- Native Miniflux REST API v1 + Local RSS/OPML + Feedbin + Inoreader
- SHA-256: $(awk '{print $1}' "${SHA_FILE}")"
fi

# Every new build is published as the repository's "latest" release (not a pre-release): GitHub
# lists the latest release first, and older in-app updaters (before v0.1-beta.15) only read the
# first entry of the release list.

if gh release view "${TAG}" --repo geekhuashan/reedflow >/dev/null 2>&1; then
  gh release upload "${TAG}" "${APK_FILE}" "${SHA_FILE}" --clobber --repo geekhuashan/reedflow
else
  gh release create "${TAG}" "${APK_FILE}" "${SHA_FILE}" \
    --repo geekhuashan/reedflow \
    --target "${HEAD_SHA}" \
    --title "ReedFlow ${TAG}" \
    --notes "${NOTES}" \
    --latest
fi

gh release edit "${TAG}" --repo geekhuashan/reedflow --prerelease=false --latest >/dev/null
LATEST_TAG="$(gh api repos/geekhuashan/reedflow/releases/latest --jq '.tag_name')"
if [[ "${LATEST_TAG}" != "${TAG}" ]]; then
  echo "Latest release is ${LATEST_TAG}, expected ${TAG}: in-app updates would not see this build." >&2
  exit 1
fi
gh release view "${TAG}" --repo geekhuashan/reedflow --json url,tagName,assets --jq '.'
