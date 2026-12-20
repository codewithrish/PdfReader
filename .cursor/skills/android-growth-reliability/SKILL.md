---
name: android-growth-reliability
description: Adds and verifies PDF Reader analytics, Firebase Crashlytics, FCM, and regression tests. Apply on every Android app iteration, including UI, PDF, media, storage, navigation, and release work.
---

# Android growth and reliability

1. Trace the changed behavior through its normal UI entry point. Cover a successful action and a relevant failure, cancel, or retry. Check any touched private gallery behavior using synthetic media.
2. Track meaningful user milestones through `AnalyticsHelper` and `GrowthEvent`. Emit once for each user action or successful result. Use stable names and finite properties such as feature, file category, or playback speed. Keep search text, filenames, URIs, document IDs and contents, passwords, private gallery activity, and push tokens out of analytics.
3. Use `NonFatal.report` with a fixed operation name for unexpected recoverable failures. Keep the user-facing fallback and rethrow coroutine cancellation. Omit routine validation, canceled pickers, rejected passwords, and unsupported previews from Crashlytics reports. Avoid sending raw exception messages or causes. Report each failure at the boundary that handles it.
4. Keep debug analytics in Logcat. Verify the release adapters dispatch independently to Firebase Analytics, Mixpanel, Meta, CleverTap, and AppsFlyer. Use test project values when verifying delivery in a dashboard. Use an authorized test campaign or test token for FCM and confirm the notification opens the app and records AppsFlyer attribution.
5. Build and run `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest` on every app iteration. Add focused coverage for a defect or new behavior when the current tests miss it. Use the user's existing Android emulator for the affected UI flows and the instrumentation suite. Exercise portrait and landscape and test bright and dark themes when the change affects layout or contrast.
6. For telemetry, push, or other release changes, also run `./gradlew :app:assembleRelease` and inspect the merged manifests. Confirm debug SDKs and collection flags and check release dashboard delivery only when the relevant accounts are configured. Report local build and emulator results separately from vendor delivery.

See [release setup](release-setup.md) for client settings, verification, and FCM payload fields.
