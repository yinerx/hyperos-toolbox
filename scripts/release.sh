#!/usr/bin/env bash
# 本地发版：构建签名 APK，生成 latest.json，并发布 GitHub Release（两个附件：APK + latest.json）。
# 用法：scripts/release.sh "更新说明"
# 需要：gradle.properties-local（签名）、已登录的 gh CLI、JDK 21、ANDROID_HOME。
set -euo pipefail
cd "$(dirname "$0")/.."

REPO="yinerx/hyperos-toolbox"
NOTES="${1:-}"
CODE=$(sed -nE 's/^ *versionCode = ([0-9]+).*/\1/p' app/build.gradle.kts)
NAME=$(sed -nE 's/^ *versionName = "([^"]+)".*/\1/p' app/build.gradle.kts)
TAG="v$NAME"
APK_NAME="hyperos-toolbox-$NAME.apk"
OUT=release-out
[ -n "$NOTES" ] || { echo "请写更新说明：scripts/release.sh \"……\"" >&2; exit 1; }

./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
mkdir -p "$OUT"
cp app/build/outputs/apk/release/app-release.apk "$OUT/$APK_NAME"
"${ANDROID_HOME}/build-tools/$(ls "${ANDROID_HOME}/build-tools" | sort -V | tail -1)/apksigner" verify "$OUT/$APK_NAME"

URL="https://github.com/$REPO/releases/download/$TAG/$APK_NAME"
VERSION_CODE="$CODE" VERSION_NAME="$NAME" CHANGELOG="$NOTES" APK_URL="$URL" python3 - "$OUT/latest.json" <<'PY'
import json, os, sys
json.dump({
    "versionCode": int(os.environ["VERSION_CODE"]),
    "versionName": os.environ["VERSION_NAME"],
    "changelog": os.environ["CHANGELOG"],
    "downloadUrl": os.environ["APK_URL"],
}, open(sys.argv[1], "w", encoding="utf-8"), ensure_ascii=False, indent=2)
PY
printf '%s\n\nversionCode: %s\n' "$NOTES" "$CODE" > "$OUT/body.md"

gh release create "$TAG" "$OUT/$APK_NAME" "$OUT/latest.json" \
  --repo "$REPO" --title "$NAME" --notes-file "$OUT/body.md" --latest
echo "已发布 https://github.com/$REPO/releases/tag/$TAG"
