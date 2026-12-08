#!/usr/bin/env bash
# Builds a signed release APK and stages it in a local clone of ysocialoss/android-testing-releases,
# with an updated latest.json. Installed test builds older than this one block until updated.
#
#   scripts/release-test.sh [--publish] ["notes shown on the update screen"]
#
# YSOCIAL_RELEASES_DIR  path of the releases clone (default: ../android-testing-releases next to this repo)
#
# Without --publish nothing is committed or pushed: check the result, then run scripts/publish-test.sh.
set -euo pipefail

cd "$(dirname "$0")/.."
releases="${YSOCIAL_RELEASES_DIR:-../android-testing-releases}"
raw_base="https://raw.githubusercontent.com/ysocialoss/android-testing-releases/main"
publish=false
if [[ "${1:-}" == "--publish" ]]; then publish=true; shift; fi
notes="${1:-}"

[[ -d "$releases/.git" ]] || { echo "No git clone at $releases (set YSOCIAL_RELEASES_DIR)" >&2; exit 1; }
[[ -f keystore.properties ]] || { echo "keystore.properties missing: the APK would be unsigned" >&2; exit 1; }
if [[ -n "$(git status --porcelain)" ]]; then
  echo "Warning: uncommitted changes; this build shares its versionCode with HEAD." >&2
fi

./gradlew :app:assembleRelease

out=app/build/outputs/apk/release
read -r code name file < <(python3 -c '
import json, sys
e = json.load(open(sys.argv[1]))["elements"][0]
print(e["versionCode"], e["versionName"], e["outputFile"])
' "$out/output-metadata.json")

mkdir -p "$releases/apks"
apk="apks/ysocial-$code.apk"
cp "$out/$file" "$releases/$apk"

python3 -c '
import json, sys
code, name, url, notes, path = sys.argv[1:]
data = {"versionCode": int(code), "versionName": name, "url": url}
if notes:
    data["notes"] = notes
with open(path, "w") as f:
    json.dump(data, f, indent=2)
    f.write("\n")
' "$code" "$name" "$raw_base/$apk" "$notes" "$releases/latest.json"

echo "Staged $name ($code) in $releases:"
echo "  $apk"
echo "  latest.json"
if $publish; then
  scripts/publish-test.sh
else
  echo "Publish it: scripts/publish-test.sh"
fi
