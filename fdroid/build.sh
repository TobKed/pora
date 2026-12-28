#!/bin/bash
# Makes the F-Droid source from the APKs of all GitHub releases, in the folder $1.
# Needs: fdroid and gh, FDROID_KEYSTORE (the path of the key) and FDROID_KEYSTORE_PASSWORD.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
app=io.github.tobked.pora
out="$1"

mkdir -p "$out/repo" "$out/metadata/$app"
cp "$here/config.yml" "$out/"
chmod 600 "$out/config.yml"
cp "$here/$app.yml" "$out/metadata/"
cp -R "$here/../fastlane/metadata/android/en-US" "$out/metadata/$app/"
cp "$here/../fastlane/metadata/android/en-US/images/icon.png" "$out/icon.png"

cd "$out/repo"
tags=$(gh release list --repo TobKed/pora --exclude-drafts --exclude-pre-releases --limit 100 --json tagName --jq '.[].tagName')
[ -n "$tags" ] || { echo "GitHub has no release."; exit 1; }
builds=""
current=0
for tag in $tags; do
  apk="pora-${tag#v}.apk"
  gh release download "$tag" --repo TobKed/pora --pattern "$apk" --pattern "$apk.sha256"
  shasum -a 256 -c "$apk.sha256"
  rm "$apk.sha256"
  # The F-Droid app shows the date of the file as the date of the version.
  date=$(gh release view "$tag" --repo TobKed/pora --json publishedAt --jq .publishedAt)
  TZ=UTC touch -t "$(tr -d 'TZ:-' <<<"$date" | sed 's/..$/.&/')" "$apk"
  # The release notes need the number of each version.
  code=$(gh api "repos/TobKed/pora/contents/gradle.properties?ref=$tag" -H 'Accept: application/vnd.github.raw' | sed -n 's/^app.versionCode=//p')
  builds="  - {versionName: '${tag#v}', versionCode: ${code:?}, commit: $tag}"$'\n'"$builds"
  [ "$code" -le "$current" ] || current=$code
done

cd ..
printf 'Builds:\n%sCurrentVersionCode: %s\n' "$builds" "$current" >> "metadata/$app.yml"
fdroid update --use-date-from-apk
rm -r repo/status # Only notes about this computer.
