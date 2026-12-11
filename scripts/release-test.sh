#!/usr/bin/env bash
# Builds a signed release APK and stages it in a local clone of ysocialoss/android-testing-releases,
# with an updated latest.json. Installed test builds older than this one block until updated.
#
# Changelog: the entries under "unreleased" in the clone's changelog.json become this build's
# release there, shown in the app's "What's new" popup after the update. Write them before running.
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

# Ships the unreleased changelog entries with this build. Staging the same versionCode again
# keeps the entries it already shipped and adds any new unreleased ones.
python3 - "$code" "$name" "$releases/changelog.json" <<'PY'
import json, os, sys
from datetime import datetime, timezone
code, name, path = int(sys.argv[1]), sys.argv[2], sys.argv[3]
data = {"unreleased": [], "releases": []}
if os.path.exists(path):
    with open(path) as f:
        data.update(json.load(f))
unreleased = data.get("unreleased") or []
existing = next((r for r in data["releases"] if r["versionCode"] == code), None)
if unreleased:
    if existing is None:
        existing = {"versionCode": code, "versionName": name, "entries": []}
        data["releases"].append(existing)
    existing["entries"] += unreleased
    existing["versionName"] = name
    existing["date"] = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    data["unreleased"] = []
    print(f"Changelog: {len(unreleased)} entries ship with {name}.")
elif existing is None:
    print(f"Warning: no unreleased entries in changelog.json; testers get a generic \"What's new\" for {name}.", file=sys.stderr)
data["releases"].sort(key=lambda r: r["versionCode"], reverse=True)
with open(path, "w") as f:
    json.dump({"unreleased": data["unreleased"], "releases": data["releases"]}, f, indent=2, ensure_ascii=False)
    f.write("\n")
PY

echo "Staged $name ($code) in $releases:"
echo "  $apk"
echo "  latest.json"
echo "  changelog.json"
if $publish; then
  scripts/publish-test.sh
else
  echo "Publish it: scripts/publish-test.sh"
fi
