#!/bin/sh
set -eu
repo="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$repo"
./gradlew :shared:assembleOneAppSharedReleaseXCFramework
mkdir -p apple/Frameworks
ditto shared/build/XCFrameworks/release/OneAppShared.xcframework apple/Frameworks/OneAppShared.xcframework
