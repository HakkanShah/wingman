#!/bin/bash
# Builds the APK here and publishes it as a GitHub release, which is where installed apps look for updates.
# Before running: raise versionCode and versionName, add the version to CHANGELOG.md, push to main.
set -euo pipefail
cd "$(dirname "$0")"
repo=HakkanShah/wingman
signer=be1467bfe1e622ae817c346f374d964e4acd4db378a700338157db5387da26f2 # the certificate every installed app was signed with
version=$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts)
notes=$(awk -v h="## $version" '$0 == h {on=1; next} /^## / {on=0} on' CHANGELOG.md)
[ -n "$notes" ] || { echo "CHANGELOG.md says nothing about $version"; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "There are changes that are not committed"; exit 1; }
[ "$(git rev-parse HEAD)" = "$(git ls-remote origin refs/heads/main | cut -f1)" ] || { echo "main on GitHub is not this commit"; exit 1; }

./gradlew --offline :core:test :app:lintDebug :app:assembleDebug
apk=app/build/outputs/apk/debug/app-debug.apk
sdk=$(sed -n 's/^sdk.dir=//p' local.properties)
# An app signed with another key cannot replace the installed one, so such a release would strand everybody.
"$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)/apksigner" verify --print-certs "$apk" | grep -qi "SHA-256 digest: $signer" || { echo "This machine has a different signing key"; exit 1; }

out=$(mktemp -d)/Wingman-$version.apk
cp "$apk" "$out"
# A draft first: installed apps must never see a release whose file is still on its way.
id=$(gh api "repos/$repo/releases" -f tag_name="v$version" -f target_commitish="$(git rev-parse HEAD)" -f name="Wingman $version" -f body="$notes" -F draft=true --jq .id)
curl -fsS -H "Authorization: Bearer ${GH_TOKEN:-$(gh auth token)}" -H "Content-Type: application/vnd.android.package-archive" --data-binary "@$out" "https://uploads.github.com/repos/$repo/releases/$id/assets?name=Wingman-$version.apk" > /dev/null
gh api -X PATCH "repos/$repo/releases/$id" -F draft=false -f make_latest=true --jq '.html_url, (.assets[] | "\(.name) \(.size) \(.digest)")'
