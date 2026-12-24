#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-or-later

# Run from iDroid source root: sh /path/to/build-tv-audio.sh
# Derived from tiann/iDroid scripts/build-audio.sh, 648bf35.
set -eu
test -f guest/audio/idroid_audio.c
mkdir -p build
D=$(mktemp -d build/tv-audio.XXXXXX)
O="$D/iDroidAudio.driver"
mkdir "$O"
TV_HEADERS=$(xcrun --sdk appletvos --show-sdk-path)/System/Library/Frameworks/CoreAudio.framework/Headers
set --
if [ ! -f "$TV_HEADERS/AudioServerPlugIn.h" ]; then
  MAC_HEADERS=$(xcrun --sdk macosx --show-sdk-path)/System/Library/Frameworks/CoreAudio.framework/Headers
  EXTRA="$D/headers"
  mkdir -p "$EXTRA/CoreAudio"
  for h in AudioServerPlugIn.h AudioHardwareBase.h; do
    ln -sf "$MAC_HEADERS/$h" "$EXTRA/CoreAudio/$h"
  done
  set -- -idirafter "$EXTRA"
fi
xcrun -sdk appletvos clang "$@" -target arm64e-apple-tvos27.0 -O1 -Wall -Wno-unused-parameter -bundle \
  -framework CoreFoundation -framework CoreAudio -lobjc guest/audio/idroid_audio.c -o "$O/iDroidAudio"
cp guest/audio/Info.plist "$O/Info.plist"
plutil -replace CFBundleSupportedPlatforms.0 -string AppleTVOS "$O/Info.plist"
plutil -lint "$O/Info.plist"
codesign -s - "$O"
codesign --verify --strict "$O"
xcrun vtool -show-build "$O/iDroidAudio" | tee "$D/platform.txt"
grep -iq 'platform.*TVOS' "$D/platform.txt"
xcrun nm -gU "$O/iDroidAudio" | grep '_IDroidAudio_Create$'
echo "$O"
