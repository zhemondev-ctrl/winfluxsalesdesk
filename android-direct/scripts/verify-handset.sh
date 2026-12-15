#!/usr/bin/env bash
# Read-only. Run after managed installation on one authorized USB pilot phone.
# Pass only public fingerprints obtained independently from the release owner.
set -euo pipefail
apk=${1:?Expected a company release APK}
expected=${2:?Expected the approved APK SHA-256}
cert=${3:?Expected the pinned company certificate SHA-256}
[[ "$expected" =~ ^[0-9a-fA-F]{64}$ && "$cert" =~ ^[0-9a-fA-F]{64}$ ]] || {
  echo "Expected two SHA-256 values with 64 hexadecimal digits" >&2; exit 1
}
sdk=${ANDROID_HOME:?Android SDK required}
adb="$sdk/platform-tools/adb"
bt="$sdk/build-tools/35.0.0"
package=space.trendflux.winflux.agent
digest() { sha256sum -- "$1" | cut -d' ' -f1; }
[[ "$(digest "$apk")" == "${expected,,}" ]] || { echo "APK checksum mismatch" >&2; exit 1; }
signers=$("$bt/apksigner" verify --print-certs "$apk")
actual=$(sed -n 's/^Signer #[0-9]* certificate SHA-256 digest: //p' <<<"$signers")
[[ "${actual,,}" == "${cert,,}" ]] || { echo "Company signer mismatch" >&2; exit 1; }
badging=$("$bt/aapt2" dump badging "$apk")
grep -Fq "package: name='$package' " <<<"$badging" || { echo "Unexpected package" >&2; exit 1; }
if grep -q '^application-debuggable' <<<"$badging"; then echo "Debug build rejected" >&2; exit 1; fi
[[ "$("$adb" -d get-state)" == device ]] || { echo "Connect one authorized USB phone" >&2; exit 1; }
[[ "$("$adb" -d shell getprop ro.kernel.qemu | tr -d '\r')" != 1 ]] || exit 1
paths=$("$adb" -d shell pm path "$package" | tr -d '\r')
[[ "$paths" =~ ^package:(/data/app/[-a-zA-Z0-9_=~+./]+/base\.apk)$ ]] || {
  echo "Expected the single approved APK on the pilot phone" >&2; exit 1
}
installed=$("$adb" -d exec-out cat "${BASH_REMATCH[1]}" | sha256sum | cut -d' ' -f1)
[[ "$installed" == "${expected,,}" ]] || { echo "Installed APK mismatch" >&2; exit 1; }
echo "Verified package $package and installed APK SHA-256 $installed"
echo "Certificate SHA-256 $actual"
echo "Manual handset and role acceptance still required."
