#!/usr/bin/env bash
# Run from repository root. Fail closed on extra permissions or stale artifacts.
set -euo pipefail
apk=${1:?APK path required}
variant=${2:?build variant required}
out=${3:?output directory required}
package=space.trendflux.winflux.agent
case "$variant" in
  debug) package+=.debug ;;
  release) ;;
  *) exit 1 ;;
esac
build=android-direct/app/build.gradle.kts
version=$(sed -n 's/^ *versionName = "\([^"]*\)"$/\1/p' "$build")
code=$(sed -n 's/^ *versionCode = \([0-9]*\)$/\1/p' "$build")
[[ -n "$version" && -n "$code" ]]
aapt="$ANDROID_HOME/build-tools/35.0.0/aapt2"
mkdir -p "$out"
"$aapt" dump badging "$apk" > "$out/BADGING.txt"
grep -F "package: name='$package' versionCode='$code' versionName='$version'" "$out/BADGING.txt"
if [[ "$variant" == release ]] && grep -q '^application-debuggable' "$out/BADGING.txt"; then
  echo 'Release APK cannot be debuggable' >&2
  exit 1
fi

"$aapt" dump permissions "$apk" | tee "$out/PERMISSIONS.txt"
# Check every uses-permission entry, including uses-permission-sdk-23.
awk -F "'" -v internal="$package.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" '
  /^[[:space:]]*uses-permission/ {
    if ($2 == "android.permission.INTERNET") internet=1
    else if ($2 != internal) { print "Unexpected permission", $0 > "/dev/stderr"; exit 1 }
  }
  END { if (!internet) exit 1 }
' "$out/PERMISSIONS.txt"
