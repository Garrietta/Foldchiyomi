#!/usr/bin/env bash
# Every build has to be signed with the same key, or Android won't install it over the one before.
#
# The key is made here the first time and kept next to this script, locked with the repository secret SIGNING_PASSWORD
# (Settings -> Secrets and variables -> Actions). Without the password it's of no use to anyone, so keep that somewhere
# safe as well: if it's lost, a new key means uninstalling the app once more.
#
# Usage: signing.sh <where to put the unlocked key>. Says in GITHUB_OUTPUT whether there is one.
set -euo pipefail
cd "$(dirname "$0")"
unlocked=$1
locked=foldchiyomi.jks.enc
lock=(openssl enc -aes-256-cbc -pbkdf2 -iter 1000000 -md sha512 -salt -pass env:SIGNING_PASSWORD)

if [ -z "${SIGNING_PASSWORD:-}" ]; then
  echo "::notice::There is no secret SIGNING_PASSWORD, so this build gets a throwaway key and isn't released."
  exit 0
fi

if [ ! -f "$locked" ]; then
  if [ "$GITHUB_REF" != "refs/heads/main" ]; then
    echo "::notice::The signing key is made by the first build of main. Until then this one gets a throwaway key."
    exit 0
  fi
  if [ "${#SIGNING_PASSWORD}" -lt 16 ]; then
    echo "::error::SIGNING_PASSWORD is too short. The locked key can be downloaded by anyone, so use 20 characters or more."
    exit 1
  fi
  keytool -genkeypair -keystore "$unlocked" -storetype PKCS12 -alias foldchiyomi -keyalg RSA -keysize 4096 \
    -validity 20000 -dname "CN=Foldchiyomi" -storepass:env SIGNING_PASSWORD -keypass:env SIGNING_PASSWORD
  "${lock[@]}" -in "$unlocked" -out "$locked"
  git config user.name "github-actions[bot]"
  git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
  git add "$locked"
  git commit -m "Signing key, locked [skip ci]"
  git push origin HEAD:main
elif ! "${lock[@]}" -d -in "$locked" -out "$unlocked" 2>/dev/null; then
  echo "::error::SIGNING_PASSWORD isn't the password that $locked was locked with."
  exit 1
fi

keytool -list -v -keystore "$unlocked" -storepass:env SIGNING_PASSWORD | grep "SHA256:"
echo "signed=true" >> "$GITHUB_OUTPUT"
