# Technology Stack

## Programming Languages

| Language | Version | Usage |
|----------|---------|-------|
| Kotlin | 2.2.10 | Primary application language (100% Kotlin) |

## Core Android Platform

| Component | Version | Purpose |
|-----------|---------|---------|
| Android Gradle Plugin (AGP) | 9.2.1 | Build toolchain |
| compileSdk | 35 (Android 15) | Compilation target |
| minSdk | 26 (Android 8.0 Oreo) | Minimum device support |
| targetSdk | 35 | Target runtime behavior |
| Java compatibility | Java 11 | JVM target for Kotlin compilation |

## UI Framework

| Framework | Version | Purpose |
|-----------|---------|---------|
| Jetpack Compose | BOM 2025.04.01 | Declarative UI toolkit |
| Material3 | (via BOM) | Design system and components |
| Material3 Adaptive Navigation Suite | (via BOM) | Bottom nav / navigation rail (phone/tablet) |
| Material3 Adaptive | (via BOM) | Window-size-class adaptive layouts |
| Material Icons Extended | (via BOM) | Extended icon set |
| Activity Compose | 1.10.1 | Compose-ready Activity integration |
| Compose ViewModel | 2.8.7 | `viewModel()` in composables |

## Navigation

| Library | Version | Purpose |
|---------|---------|---------|
| Navigation Compose | 2.8.9 | Type-safe Compose navigation with nested graphs |
| kotlinx-serialization-json | 1.7.3 | Type-safe nav argument serialization |

## Dependency Injection

| Library | Version | Purpose |
|---------|---------|---------|
| Hilt Android | 2.56.2 | Compile-time DI framework |
| Hilt Navigation Compose | 1.2.0 | `hiltViewModel()` support in Compose |
| KSP | 2.2.10-2.0.2 | Annotation processing (replaces KAPT) |

## Data Persistence

| Library | Version | Purpose |
|---------|---------|---------|
| Room Runtime | 2.7.1 | Local SQLite ORM |
| Room KTX | 2.7.1 | Coroutines + Flow support for Room |
| Room Compiler | 2.7.1 | KSP-based code generation |
| Proto DataStore | 1.1.5 | Typed binary user preferences storage |
| Protocol Buffers (Kotlin Lite) | 4.29.2 | Schema for DataStore preferences |
| Protobuf Gradle Plugin | 0.9.4 | Proto code generation in build |

## PDF Operations

| Library | Version | Purpose |
|---------|---------|---------|
| PdfBox Android (tom-roush) | 2.0.27.0 | PDF split and merge operations |
| fontbox (Apache) | 2.0.29 | Font handling dependency of PdfBox |
| android-pdf-viewer (mhiew) | 3.2.0-beta.3 | PDF rendering in viewer screen |

## Image & Animation

| Library | Version | Purpose |
|---------|---------|---------|
| Coil Compose | 2.7.0 | Async image loading and caching |
| Lottie Compose | 6.0.1 | JSON-based vector animations |

## Analytics & Monitoring

| Library | Version | Purpose |
|---------|---------|---------|
| Firebase BOM | 33.13.0 | Firebase dependency version management |
| Firebase Analytics | (via BOM) | User behavior event tracking |
| Firebase Crashlytics | (via BOM) | Crash reporting |
| Firebase Remote Config | (via BOM) | Feature flags / remote config |
| Firebase FCM | (via BOM) | Push notifications |
| Firebase App Distribution | 5.1.1 | Internal APK distribution to testers |
| MixPanel Android | 8.0.3 | Supplemental product analytics |
| Timber | 5.0.1 | Structured logging (wraps android.util.Log) |

## Permissions

| Library | Version | Purpose |
|---------|---------|---------|
| Accompanist Permissions | 0.37.0 | Compose-friendly runtime permission handling |

## Serialization & Data

| Library | Version | Purpose |
|---------|---------|---------|
| kotlinx-serialization-json | 1.7.3 | JSON serialization (nav args, data transfer) |
| kotlinx-serialization-core | 1.7.3 | Core serialization runtime |
| Gson | 2.11.0 | Alternative JSON library (limited usage) |
| Joda Time | 2.12.7 | Date/time utilities |
| kotlinx-datetime | 0.6.1 | Kotlin multiplatform datetime (timezone) |

## Concurrency

| Feature | Usage |
|---------|-------|
| Kotlin Coroutines | All async operations in repositories and use cases |
| Kotlin Flow | Reactive data streams from Room and DataStore |
| Custom Dispatchers (`CwrDispatchers`) | IO, Default, Main dispatcher abstraction |
| Application CoroutineScope | Long-running background operations |

## UI Utilities

| Library | Version | Purpose |
|---------|---------|---------|
| Custom Chrome Tab | 1.8.0 | Open URLs in Chrome Custom Tabs |
| Google Fonts (Compose) | 1.8.0 | Downloadable Google Fonts for typography |
| Compose Runtime Tracing | 1.8.0 | Performance tracing for Compose recompositions |
| AndroidX Tracing | 1.3.0 | Systrace/Perfetto integration |
| Core Splash Screen | 1.0.1 | Android 12+ splash screen API |
| Lifecycle Runtime KTX | 2.8.7 | Lifecycle-aware coroutine integration |
| Core KTX | 1.16.0 | Android API Kotlin extensions |

## Build Tools

| Tool | Version | Purpose |
|------|---------|---------|
| Gradle | (wrapper) | Build automation |
| Gradle Kotlin DSL | — | Type-safe build scripts |
| Version Catalog (`libs.versions.toml`) | — | Centralized dependency version management |
| ProGuard / R8 | (built-in) | Code minification and obfuscation (release) |
| Google Services Plugin | 4.4.2 | Firebase configuration integration |
| Firebase Crashlytics Plugin | 3.0.3 | Crashlytics build integration |
| Firebase App Distribution Plugin | 5.1.1 | APK upload to Firebase App Distribution |
| Kotlin Parcelize Plugin | 2.2.10 | `@Parcelize` annotation for Parcelable |

## Testing Tools

| Library | Version | Purpose |
|---------|---------|---------|
| JUnit 4 | 4.13.2 | Unit test framework |
| AndroidX JUnit | 1.2.1 | Android JUnit runner |
| Espresso Core | 3.6.1 | UI instrumented testing |
| Compose UI Test JUnit4 | (via BOM) | Compose UI testing |
| Compose UI Test Manifest | (via BOM) | Test activity manifest for Compose |
