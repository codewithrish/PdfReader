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

UDID="$(xcrun simctl list devices booted | awk -F '[()]' '/iPhone|iPad/ {print $2; exit}')"
if [ -z "$UDID" ]; then
  UDID="$(xcrun simctl list devices available | awk -F '[()]' '/iPhone/ {print $2; exit}')"
  if [ -z "$UDID" ]; then
    echo "No available iOS Simulator found. Create one in Xcode." >&2
    exit 1
  fi
  xcrun simctl boot "$UDID"
fi
open -b com.apple.dt.Devices >/dev/null 2>&1 || open -b com.apple.iphonesimulator >/dev/null 2>&1 || true

DERIVED="$repo/apple/.build-ios-sim"
xcodebuild \
  -project "$repo/apple/OneApp.xcodeproj" \
  -scheme OneApp \
  -destination "id=$UDID" \
  -derivedDataPath "$DERIVED" \
  ONLY_ACTIVE_ARCH=YES \
  CODE_SIGNING_ALLOWED=NO \
  build

APP_PATH="$DERIVED/Build/Products/Debug-iphonesimulator/One App.app"
xcrun simctl install "$UDID" "$APP_PATH"
xcrun simctl launch "$UDID" com.codewithrish.oneapp
