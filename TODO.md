# One App TODOs

## Deferred growth setup

- [ ] Add the active AppsFlyer Android Dev Key as `APPSFLYER_DEV_KEY` in `~/.gradle/gradle.properties`. Confirm the app is registered as `com.codewithrish.pdfreader`.
- [ ] Configure Meta and CleverTap release values using the [release setup guide](.cursor/skills/android-growth-reliability/release-setup.md).
- [ ] Confirm access to the configured Firebase project. Send a token-targeted FCM test to the owner's existing emulator only. Check foreground delivery, background delivery, notification tap and denied permission. Verify AppsFlyer OneLink attribution separately.
- [ ] Verify release event delivery in Firebase/Google Analytics, Mixpanel, Meta, CleverTap and AppsFlyer, and verify a sanitized non-fatal report in Crashlytics.
- [ ] Review the major upgrades for the credential-gated AppsFlyer, Meta, and CleverTap SDKs alongside live integration checks.

## Build verification

- [ ] Recheck Kotlin 2.5 after Hilt supports its metadata.
- [ ] Check Android 17 runtime behavior when the owner’s test emulator is running Android 17.
