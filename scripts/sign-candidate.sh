#!/usr/bin/env bash
# Signs an RBSB-Weather for Android build with Shane's release key ON HIS OWN COMPUTER, the same way
# the Release workflow does (the test key hands over to the release key: APK Signature Scheme v3
# rotation, same capabilities), so the result installs over the released app as a normal update and
# keeps its data. For release candidates and the rollback build, which are built from branches
# without merging into main. The key never leaves the computer and nothing is uploaded.
#
#   bash sign-candidate.sh <input.apk> <its SHA-256> <output.apk>
#
# <input.apk> is the test-signed APK built by GitHub Actions; its SHA-256 (from the build's log)
# makes sure it's exactly that file. The keystore is ~/rbsb-release-key/rbsb-release.p12 unless
# RBSB_KEYSTORE says otherwise. The password is asked for once and not stored anywhere.
# Needs: apksigner (Linux Mint: sudo apt install apksigner) and sha256sum.
#
# It stops, writing nothing, if: the input isn't the expected file, isn't signed with the test key,
# or the result isn't signed with the release certificate below (02f6fc5f...), with the test key in
# its lineage and the same capabilities as the 0.7.2 release.
# Created By Shane BlackbuRn
set -euo pipefail

IN="${1:-}"; WANT="${2:-}"; OUT="${3:-}"
[ -n "$IN" ] && [ -n "$WANT" ] && [ -n "$OUT" ] || { sed -n 2,20p "$0" | sed 's/^# \{0,1\}//'; exit 2; }
HERE="$(cd "$(dirname "$0")" && pwd)"
KS="${RBSB_KEYSTORE:-$HOME/rbsb-release-key/rbsb-release.p12}"
ALIAS="${RBSB_KEY_ALIAS:-rbsb-release}"
RELEASE_CERT="${RBSB_RELEASE_CERT:-02f6fc5fb6aed7bc036d51bb95f05de73d3ba7571f5b9665711efbb5dc7a2a60}"
TEST_CERT=a9618b324c0ed08d0850953843fe7d6ea4aef6353ccaaffc3e6e53ad4a36e87c
TEST_KS=""
for f in "$HERE/rbsb-test.keystore" "$HERE/../keystore/rbsb-test.keystore"; do [ -f "$f" ] && { TEST_KS="$f"; break; }; done
AS="${APKSIGNER:-$(command -v apksigner || true)}"

say() { echo "== $*"; }
stop() { echo "STOPPED: $*" >&2; exit 1; }
norm() { echo "$1" | tr -d ': ' | tr 'A-F' 'a-f'; }

[ -n "$AS" ] || stop "apksigner not found. On Linux Mint: sudo apt install apksigner"
[ -n "$TEST_KS" ] || stop "rbsb-test.keystore (the public test key) not found next to this script"
[ -f "$KS" ] || stop "release keystore not found: $KS (set RBSB_KEYSTORE to its path)"
[ -f "$IN" ] || stop "input APK not found: $IN"
[ ! -e "$OUT" ] || stop "$OUT already exists; move it away first"

say "1. The input is the expected build"
GOT=$(sha256sum "$IN" | awk '{print $1}')
[ "$GOT" = "$(norm "$WANT")" ] || stop "SHA-256 of $IN is $GOT, expected $WANT"
echo "SHA-256 OK: $GOT"
IN_CERT=$("$AS" verify --print-certs "$IN" 2>/dev/null | grep -m1 "Signer #1 certificate SHA-256 digest" | awk '{print $NF}')
[ "$(norm "$IN_CERT")" = "$TEST_CERT" ] || stop "the input isn't a test-key build (signer: ${IN_CERT:-none})"
echo "Input signed with the test key, as expected"

T=$(mktemp -d); trap 'rm -rf "$T"; unset RBSB_SP' EXIT
if [ -z "${RBSB_SP:-}" ]; then
  read -r -s -p "Password for $(basename "$KS"): " RBSB_SP; echo
fi
export RBSB_SP
[ -n "$RBSB_SP" ] || stop "no password given"

say "2. Signing (test key hands over to the release key, as in the Release workflow)"
"$AS" rotate --out "$T/lineage.bin" \
  --old-signer --ks "$TEST_KS" --ks-pass pass:rbsbtest --ks-key-alias rbsbtest \
    --set-installed-data true --set-permission true --set-rollback false --set-shared-uid false --set-auth false \
  --new-signer --ks "$KS" --ks-pass env:RBSB_SP --ks-key-alias "$ALIAS" --key-pass env:RBSB_SP
MIN=(); "$AS" sign --help 2>&1 | grep -q -- "--rotation-min-sdk-version" && MIN=(--rotation-min-sdk-version 28)
"$AS" sign --ks "$TEST_KS" --ks-pass pass:rbsbtest --ks-key-alias rbsbtest \
  --next-signer --ks "$KS" --ks-pass env:RBSB_SP --ks-key-alias "$ALIAS" --key-pass env:RBSB_SP \
  --lineage "$T/lineage.bin" "${MIN[@]}" --out "$T/signed.apk" "$IN"
unset RBSB_SP

say "3. Checking the result"
"$AS" verify --verbose --print-certs --min-sdk-version 29 "$T/signed.apk" > "$T/v.txt" 2>/dev/null || { cat "$T/v.txt"; stop "the signed APK doesn't verify"; }
grep -q "Verified using v3 scheme (APK Signature Scheme v3): true" "$T/v.txt" || stop "no v3 signature"
S=$(grep -m1 "Signer #1 certificate SHA-256 digest" "$T/v.txt" | awk '{print $NF}')
[ "$(norm "$S")" != "$TEST_CERT" ] || stop "signed with the TEST key"
[ "$(norm "$S")" = "$(norm "$RELEASE_CERT")" ] || stop "signed with an unexpected key ($S), expected $RELEASE_CERT"
"$AS" lineage --in "$T/signed.apk" --print-certs -v > "$T/l.txt" 2>/dev/null
L=$(grep "certificate SHA-256 digest" "$T/l.txt" | awk '{print $NF}' | tr '\n' ' ')
[ "$L" = "$TEST_CERT $(norm "$RELEASE_CERT") " ] || stop "unexpected lineage: $L"
CAPS=$(awk '/^Signer #1 in lineage/{s=1} /^Signer #2 in lineage/{s=0} s && /^Has /' "$T/l.txt" | tr -s ' ' | tr '\n' ';')
[ "$CAPS" = "Has installed data capability: true;Has shared UID capability : false;Has permission capability : true;Has rollback capability : false;Has auth capability : false;" ] \
  || stop "the test key's capabilities differ from the 0.7.2 release: $CAPS"
echo "SIGNER OK: release certificate $S"
echo "LINEAGE OK: test key -> release key, same capabilities as the 0.7.2 release"

mv "$T/signed.apk" "$OUT"
( cd "$(dirname "$OUT")" && sha256sum "$(basename "$OUT")" | tee "$(basename "$OUT").sha256" )
say "Done: $OUT (not uploaded anywhere)"
