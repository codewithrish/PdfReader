# Android release configuration

Release uses the app's Firebase project for Google Analytics, Crashlytics, and FCM and uses the existing Mixpanel project token. Set the client SDK values below via environment variables or user-level Gradle properties. Keep FCM HTTP v1 service credentials on the sending side.

| Provider | Build properties |
| --- | --- |
| Meta | `META_APP_ID`, `META_CLIENT_TOKEN` |
| CleverTap | `CLEVERTAP_ACCOUNT_ID`, `CLEVERTAP_ACCOUNT_TOKEN`, `CLEVERTAP_REGION` if required by the account |
| AppsFlyer | `APPSFLYER_DEV_KEY` |

Register the release app package with each vendor. Link the Firebase property to the relevant Google account or advertising property if conversion sharing is needed. Verify Crashlytics mapping uploads, consent settings, and the app's privacy policy and store disclosures before distribution.

If the local release shrinker runs out of heap, retry without changing the project's defaults.

```sh
./gradlew '-Dorg.gradle.jvmargs=-Xmx5g -Dfile.encoding=UTF-8' --max-workers=2 :app:assembleRelease
```

AppsFlyer measures attribution. FCM delivers notifications. Configure the sender in the authorized Firebase project and include the marketer's approved AppsFlyer OneLink at `data.af_push_link` for campaign opens. Data-only display messages use `data.title` and `data.body`. Users manage notification access in Settings. Check foreground, background, cold-start tap, and permission-denied cases on the owner's emulator with a synthetic notification before enabling a campaign.

- [Firebase Android notification setup](https://firebase.google.com/docs/cloud-messaging/android/get-started)
- [AppsFlyer notification attribution](https://dev.appsflyer.com/hc/docs/push-notifications-android)
- [Firebase non-fatal reporting](https://firebase.google.com/docs/crashlytics/android/customize-crash-reports)
