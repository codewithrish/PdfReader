# PdfReader Kotlin Compose App

## Multiplatform development

The Android application shares all 38 PDF tool definitions, page parsing, Office text helpers, Studio
design tokens, English/Hindi strings, document catalog, Home shortcuts, and the private vault
envelope protocol with the Kotlin Multiplatform `:shared` module. The Apple (SwiftPM, Liquid Glass
on iOS/macOS 26+), responsive browser (mobile and desktop layouts, `@cantoo/pdf-lib` AES-256 PDF
protect/unlock), and JVM desktop clients process files locally with persistent libraries, bookmarks,
real image/PDF/video thumbnails, Gallery/albums/video playback, rich Notes (colors, labels,
archive/trash, checklists, photos, sketches, voice memos, ZIP backup/restore, PDF export),
Reminders (smart views, custom lists, tags, flags, subtasks, recurring rules, snooze/done), and
isolated AES-256-GCM Private Gallery vaults that auto-lock on focus loss.

Android Studio includes shared run configurations under `.run/`:
- `One App (iOS)` (`apple/run-ios.sh`)
- `One App (macOS)` (`apple/run-macos.sh`)
- `One App (Web)` (`webApp/run-web.sh`)
- `One App (Desktop JVM)` (`:desktopApp:run`)
- `Rebuild OneAppShared XCFramework` (`apple/build-framework.sh`)

| Target | Entry point |
| --- | --- |
| Android | `./gradlew :app:assembleDebug` |
| iOS and macOS | Run `./apple/build-framework.sh`, then use the `One App (iOS)` / `One App (macOS)` run configs or open `apple/OneApp.xcodeproj` (shared scheme `OneApp`). The local Swift package supplies the shared XCFramework. |
| Mobile and desktop browsers | Run `One App (Web)` (`./webApp/run-web.sh`), `./gradlew :webApp:jsBrowserDevelopmentRun`, or `:webApp:jsBrowserDistribution` (`build.gradle.kts` falls back to downloading Node.js when `npm` is not on the Gradle daemon's `PATH`). |
| Windows, Linux, and macOS JVM | `./gradlew :desktopApp:run` or `:desktopApp:installDist`; requires Java 17 or newer |

Platform-specific engine gaps are surfaced explicitly in the UI: on-device OCR uses Android ML Kit
or Apple Vision (not browser/JVM), on-device translation uses Android ML Kit or Apple `Translation`
(`iOS 18+` / `macOS 15+`, not browser/JVM), and legacy binary `.doc`/`.xls`/`.ppt` files are handled
on Android and JVM desktop only. The native Apple apps use Liquid Glass on iOS and macOS 26 or later
and SwiftUI materials on older supported releases. The
[migration checklist](TODO.md#multiplatform-feature-parity) tracks remaining verification and
parity items.
