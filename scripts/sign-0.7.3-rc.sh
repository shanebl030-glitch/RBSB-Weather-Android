#!/usr/bin/env bash
# One command for Shane: signs the 0.7.3 release candidate AND the 0.7.2.1 rollback with his release
# key on his own Linux Mint computer, using sign-candidate.sh (the same signing as the Release
# workflow). Asks for the key's password once. Makes two clearly named files:
#   READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk          install this over 0.7.2
#   ROLLBACK-ONLY-IF-NEEDED_RBSB-Weather-Android_0.7.2.1.apk keep this; only if 0.7.3 has a problem
# Run it in the folder with the downloaded files:   bash sign-0.7.3-rc.sh
# Created By Shane BlackbuRn
set -euo pipefail
cd "$(dirname "$0")"

IN_073=NOT-INSTALLABLE_needs-signing_0.7.3.apk
IN_0721=NOT-INSTALLABLE_needs-signing_0.7.2.1-rollback.apk
SHA_073=3c83d1679e7a0d9798297da2ce72d03bf427770c02e9e655aa71eaebef46a81f
SHA_0721=36df135ab542e628b8ddf59b17f862a6c39a9093ac2e3650e042abf62633e504
OUT_073=READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk
OUT_0721=ROLLBACK-ONLY-IF-NEEDED_RBSB-Weather-Android_0.7.2.1.apk

echo "RBSB-Weather for Android: signing 0.7.3 and the 0.7.2.1 rollback with your release key"
echo "Created By Shane BlackbuRn"
echo
for f in sign-candidate.sh rbsb-test.keystore "$IN_073" "$IN_0721"; do
  [ -f "$f" ] || { echo "Missing in this folder: $f"; echo "Put all the downloaded files in one folder and run this again."; exit 1; }
done
for f in "$OUT_073" "$OUT_0721"; do
  [ ! -e "$f" ] || { echo "$f is already here (signed before). Move or delete it first if you want to sign again."; exit 1; }
done

if ! command -v apksigner >/dev/null; then
  echo "Installing the signing tool (apksigner) from Linux Mint's software sources."
  echo "Your Linux password may be asked for."
  sudo apt install -y apksigner
fi

KS="${RBSB_KEYSTORE:-$HOME/rbsb-release-key/rbsb-release.p12}"
if [ ! -f "$KS" ]; then
  echo "Your release key isn't at $KS."
  read -r -p "Type or drag in the full path to rbsb-release.p12: " KS
  KS="${KS//\'/}"; KS="${KS%"${KS##*[![:space:]]}"}"
  [ -f "$KS" ] || { echo "Not found: $KS"; exit 1; }
fi
export RBSB_KEYSTORE="$KS"

read -r -s -p "Password for your release key ($(basename "$KS")): " RBSB_SP; echo
export RBSB_SP
trap 'unset RBSB_SP' EXIT
echo

# the rollback first: a READY-TO-INSTALL file only appears once the way back exists
echo "### 1 of 2: the 0.7.2.1 rollback"
bash sign-candidate.sh "$IN_0721" "$SHA_0721" "$OUT_0721" || { echo; echo "Stopped: nothing was signed. Nothing to install. Send Claude the message above."; exit 1; }
echo
echo "### 2 of 2: 0.7.3"
bash sign-candidate.sh "$IN_073" "$SHA_073" "$OUT_073" || { echo; echo "Stopped: 0.7.3 was not signed. Nothing to install. Send Claude the message above."; exit 1; }
unset RBSB_SP

echo
echo "=================================================================="
echo " Done. Both are signed with your release key and checked."
echo
echo "  $OUT_073"
echo "      -> copy to your phone and install (tap Update). Don't uninstall 0.7.2."
echo "  $OUT_0721"
echo "      -> keep on this computer; only needed if 0.7.3 has a problem."
echo
echo " Checksums are in the .sha256 files next to them."
echo "=================================================================="
