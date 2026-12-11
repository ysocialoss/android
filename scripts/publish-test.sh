#!/usr/bin/env bash
# Publishes the test build staged by release-test.sh: commits the APK, latest.json and changelog.json in the
# android-testing-releases clone and pushes them to main in one commit. Once pushed, installed
# older test builds block until updated (within ~5 minutes, GitHub's raw cache).
#
#   scripts/publish-test.sh
#
# YSOCIAL_RELEASES_DIR  path of the releases clone (default: ../android-testing-releases next to this repo)
set -euo pipefail

cd "$(dirname "$0")/.."
releases="${YSOCIAL_RELEASES_DIR:-../android-testing-releases}"

[[ -d "$releases/.git" ]] || { echo "No git clone at $releases (set YSOCIAL_RELEASES_DIR)" >&2; exit 1; }
[[ -f "$releases/latest.json" ]] || { echo "Nothing staged: run scripts/release-test.sh first" >&2; exit 1; }

read -r code name url < <(python3 -c '
import json, sys
d = json.load(open(sys.argv[1]))
print(d["versionCode"], d["versionName"], d["url"])
' "$releases/latest.json")
apk="apks/ysocial-$code.apk"
[[ -f "$releases/$apk" ]] || { echo "latest.json names $apk, which isn't in $releases" >&2; exit 1; }

git -C "$releases" add latest.json "$apk"
[[ -f "$releases/changelog.json" ]] && git -C "$releases" add changelog.json
if git -C "$releases" diff --cached --quiet; then
  echo "Build $name is already committed; pushing in case it isn't on GitHub yet."
else
  git -C "$releases" commit -m "Build $name" --quiet
fi
git -C "$releases" push origin HEAD:main

echo "Published $name ($code)."
echo "  Manifest: https://raw.githubusercontent.com/ysocialoss/android-testing-releases/main/latest.json"
echo "  APK:      $url"
