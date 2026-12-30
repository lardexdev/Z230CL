#!/bin/sh
# Fetch the pinned JAR->DEX toolchain from Google (dl.google.com) into this
# directory and verify checksums. Idempotent: existing verified files are kept.
#
#   r8-9.6.3.jar    D8 dexer (com.android.tools:r8) — 21 MB
#     https://dl.google.com/android/maven2/com/android/tools/r8/9.6.3/r8-9.6.3.jar
#     SHA-1 published by Google Maven: 09090b588cf8f8d2c7dcf3a785db3a9c40d62d5c
#     SHA-256 (recorded 2026-12-30):   1b6a1ae2e088c7821256c71e1e5df7b0d0b1e4ed397bede779bfe116754895ac
#   android-34.jar  Android 14 platform android.jar (D8 --lib java.lang.*) — 26 MB
#     extracted from https://dl.google.com/android/repository/platform-34-ext7_r03.zip
#     zip SHA-1 in repository2-1.xml:  1f2e9478d6a7601425ceaa553311dc43191f103d
#     android.jar SHA-256 (recorded):  6cea1df3efb77103ac3e2beb9bf4718964b0e0869ab16d39d29d5cbae1c147ad
#
# These are large binaries: they may be deleted from the tree and re-fetched
# with this script. D8 needs a host JDK 17+ (tested: Temurin 21).
set -eu
cd "$(dirname "$0")"

sha256() { sha256sum "$1" | cut -d' ' -f1; }
sha1()   { sha1sum   "$1" | cut -d' ' -f1; }

R8=r8-9.6.3.jar
R8_SHA1=09090b588cf8f8d2c7dcf3a785db3a9c40d62d5c
R8_SHA256=1b6a1ae2e088c7821256c71e1e5df7b0d0b1e4ed397bede779bfe116754895ac
if [ -f "$R8" ] && [ "$(sha256 "$R8")" = "$R8_SHA256" ]; then
  echo "$R8 already present, sha256 OK"
else
  curl -fsSL -o "$R8.tmp" "https://dl.google.com/android/maven2/com/android/tools/r8/9.6.3/$R8"
  [ "$(sha1 "$R8.tmp")" = "$R8_SHA1" ] || { echo "SHA-1 mismatch for $R8" >&2; rm -f "$R8.tmp"; exit 1; }
  [ "$(sha256 "$R8.tmp")" = "$R8_SHA256" ] || { echo "SHA-256 mismatch for $R8" >&2; rm -f "$R8.tmp"; exit 1; }
  mv "$R8.tmp" "$R8"
  echo "$R8 downloaded, sha1+sha256 OK"
fi

AJ=android-34.jar
AJ_SHA256=6cea1df3efb77103ac3e2beb9bf4718964b0e0869ab16d39d29d5cbae1c147ad
ZIP_SHA1=1f2e9478d6a7601425ceaa553311dc43191f103d
if [ -f "$AJ" ] && [ "$(sha256 "$AJ")" = "$AJ_SHA256" ]; then
  echo "$AJ already present, sha256 OK"
else
  curl -fsSL -o platform-34.zip.tmp \
    "https://dl.google.com/android/repository/platform-34-ext7_r03.zip"
  [ "$(sha1 platform-34.zip.tmp)" = "$ZIP_SHA1" ] || {
    echo "SHA-1 mismatch for platform-34 zip" >&2; rm -f platform-34.zip.tmp; exit 1; }
  unzip -o -q platform-34.zip.tmp android-34/android.jar
  mv android-34/android.jar "$AJ.tmp"
  rmdir android-34 2>/dev/null || true
  rm -f platform-34.zip.tmp
  [ "$(sha256 "$AJ.tmp")" = "$AJ_SHA256" ] || { echo "SHA-256 mismatch for $AJ" >&2; rm -f "$AJ.tmp"; exit 1; }
  mv "$AJ.tmp" "$AJ"
  echo "$AJ extracted, zip sha1 + jar sha256 OK"
fi

ls -lh "$R8" "$AJ"
