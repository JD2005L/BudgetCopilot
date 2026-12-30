#!/usr/bin/env bash
# Fails if an APK asks for a permission or names an internet address that isn't on the public lists
# (tools/permissions.txt and tools/addresses.txt), or isn't the version in version.properties.
#   check-apk.sh FILE.apk               any build
#   check-apk.sh FILE.apk --published   also: signed with the release key (tools/signer.txt)
set -euo pipefail
apk=$(realpath "$1"); mode=${2:-}
cd "$(dirname "$0")/.."
sdk=${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}/build-tools/37.0.0
lines() { grep -v '^#' "$1" | sed '/^$/d' | sort -u; }

info=$("$sdk/aapt2" dump badging "$apk")
. <(grep -E '^version(Code|Name)=[0-9.]+$' version.properties)
grep -qF "package: name='io.github.jd2005l.budgetcopilot' versionCode='$versionCode' versionName='$versionName'" <<<"$info" ||
  { echo "Not BudgetCopilot $versionName ($versionCode)"; exit 1; }

asked=$(grep -oP "^uses-permission: name='\K[^']+" <<<"$info" | sort -u)
extra=$(comm -23 <(echo "$asked") <(lines tools/permissions.txt))
[ -z "$extra" ] || { echo "Permissions that aren't on the list:"; echo "$extra"; exit 1; }

manifest=$("$sdk/aapt2" dump xmltree --file AndroidManifest.xml "$apk")
grep -q 'usesCleartextTraffic(.*=false' <<<"$manifest" || { echo "It may use addresses without https"; exit 1; }

tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
unzip -q "$apk" -d "$tmp"
found=$(find "$tmp" -type f -exec sh -c 'strings -a -n 8 "$@"; strings -a -n 8 -e l "$@"' _ {} + |
  grep -oiE 'https?://[a-z0-9.-]+' | tr 'A-Z' 'a-z' | sed -E 's#^https?://##' | sort -u || true)
extra=$(comm -23 <(echo "$found") <(sed 's/ .*//' tools/addresses.txt | lines /dev/stdin))
[ -z "$extra" ] || { echo "Internet addresses that aren't on the list:"; echo "$extra"; exit 1; }

if [ "$mode" = --published ]; then
  signer=$("$sdk/apksigner" verify --print-certs "$apk" | grep -oP 'certificate SHA-256 digest: \K[0-9a-f]{64}' | sort -u)
  [ "$signer" = "$(lines tools/signer.txt)" ] || { echo "Not signed with the release key"; exit 1; }
fi
echo "BudgetCopilot $versionName: permissions, addresses${mode:+ and signature} are as published"
