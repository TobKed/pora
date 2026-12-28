#!/bin/bash
# Makes the key that signs the list of versions in Pora's own F-Droid source, and stores it as a secret
# of the GitHub repository. Run it one time only: people who added the source trust only this key.
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077

dir=".pora-fdroid-key"
key="$dir/fdroid.p12"
if [ -e "$key" ]; then echo "A key exists already: $key"; exit 1; fi
git check-ignore -q "$dir/" || { echo "Git does not ignore $dir."; exit 1; }

keytool="${JAVA_HOME:-$HOME/Library/Android/jdk-21/Contents/Home}/bin/keytool"
[ -x "$keytool" ] || { echo "Set JAVA_HOME to a JDK first."; exit 1; }
gh auth status >/dev/null || { echo "Sign in with 'gh auth login' first."; exit 1; }

secrets=$(gh secret list)
if grep -q FDROID_KEYSTORE <<<"$secrets"; then echo "GitHub has a key already. Nothing changed."; exit 1; fi

mkdir -p "$dir"
openssl rand -hex 24 | tr -d '\n' > "$dir/password.txt"
"$keytool" -genkeypair -keystore "$key" -storetype PKCS12 -storepass:file "$dir/password.txt" \
  -alias pora-fdroid -keyalg RSA -keysize 4096 -validity 20000 -dname "CN=Pora F-Droid source"

base64 < "$key" | tr -d '\n' | gh secret set FDROID_KEYSTORE_BASE64
gh secret set FDROID_KEYSTORE_PASSWORD < "$dir/password.txt"

echo
echo "Done. Copy the folder $PWD/$dir to a safe place, for example your password manager."
echo "If you lose it, people must remove the source and add it again."
"$keytool" -list -v -keystore "$key" -storepass:file "$dir/password.txt" -alias pora-fdroid | grep 'SHA256:'
