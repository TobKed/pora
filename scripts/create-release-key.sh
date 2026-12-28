#!/bin/bash
# Makes the key that signs the releases, and stores it as a secret of the GitHub repository.
# Run it one time only. Android accepts an update only if the same key signed it.
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077

dir=".pora-release-key"
key="$dir/release.p12"
if [ -e "$key" ]; then echo "A key exists already: $key"; exit 1; fi

keytool="${JAVA_HOME:-$HOME/Library/Android/jdk-21/Contents/Home}/bin/keytool"
[ -x "$keytool" ] || { echo "Set JAVA_HOME to a JDK first."; exit 1; }
gh auth status >/dev/null || { echo "Sign in with 'gh auth login' first."; exit 1; }

# A new key would make all updates of the installed app impossible.
# The list has its own line, so an error of GitHub stops the script.
secrets=$(gh secret list)
if grep -q KEYSTORE <<<"$secrets"; then echo "GitHub has a key already. Nothing changed."; exit 1; fi

mkdir -p "$dir"
openssl rand -hex 24 | tr -d '\n' > "$dir/password.txt"
"$keytool" -genkeypair -keystore "$key" -storetype PKCS12 -storepass:file "$dir/password.txt" \
  -alias pora -keyalg RSA -keysize 4096 -validity 20000 -dname "CN=Pora"

base64 < "$key" | tr -d '\n' | gh secret set KEYSTORE_BASE64
gh secret set KEYSTORE_PASSWORD < "$dir/password.txt"

echo
echo "Done. Copy the folder $PWD/$dir to a safe place, for example your password manager."
echo "If you lose it, you cannot publish updates for the installed app."
"$keytool" -list -v -keystore "$key" -storepass:file "$dir/password.txt" -alias pora | grep 'SHA256:'
