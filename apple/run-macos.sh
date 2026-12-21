#!/bin/sh
set -eu
repo="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
if [ -z "${JAVA_HOME:-}" ] && [ -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]; then
  export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi
cd "$repo"

if [ ! -d "apple/Frameworks/OneAppShared.xcframework" ]; then
  ./apple/build-framework.sh
fi

DERIVED="$repo/apple/.build-macos"
xcodebuild \
  -project "$repo/apple/OneApp.xcodeproj" \
  -scheme OneApp \
  -destination "platform=macOS" \
  -derivedDataPath "$DERIVED" \
  ONLY_ACTIVE_ARCH=YES \
  CODE_SIGNING_ALLOWED=NO \
  build

open "$DERIVED/Build/Products/Debug/One App.app"
