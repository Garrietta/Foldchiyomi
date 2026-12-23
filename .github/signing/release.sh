#!/usr/bin/env bash
# Puts the build on GitHub, where the app looks for updates (AppUpdateChecker.kt).
set -euo pipefail
apks=app/build/outputs/apk/foss
version=$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' app/build.gradle.kts)
# The same number as BuildConfig.COMMIT_COUNT
build=$(git rev-list --count HEAD)
tag=build-$build

mkdir -p release
for abi in arm64-v8a universal; do
  cp "$apks/app-$abi-foss.apk" "release/Foldchiyomi-$version-build-$build-$abi.apk"
done

# What changed is what the commits since the last build say, apart from those only about the building itself
previous=$(git tag --list 'build-*' --sort=-version:refname --merged HEAD | grep -vx "$tag" | head -n 1 || true)
range=${previous:+$previous..HEAD}
git log --no-merges --format='- %s' ${range:---max-count=8} | grep -v -e '\[skip ci\]' -e '^- CI: ' > notes.md || true
if [ ! -s notes.md ]; then
  echo "Nothing about the app itself has changed since $previous, so there's nothing to update to."
  exit 0
fi

if gh release view "$tag" > /dev/null 2>&1; then
  gh release upload "$tag" release/*.apk --clobber
else
  gh release create "$tag" release/*.apk --target "$(git rev-parse HEAD)" --latest \
    --title "Foldchiyomi $version, build $build" --notes-file notes.md
fi

# The last ten stay, to go back to
gh release list --limit 100 --json tagName --jq '.[].tagName' | { grep '^build-' || true; } | sort -t- -k2 -rn |
  tail -n +11 | while read -r old; do gh release delete "$old" --cleanup-tag --yes; done
