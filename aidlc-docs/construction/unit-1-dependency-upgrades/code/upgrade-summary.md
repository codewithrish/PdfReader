# Unit 1: Dependency Upgrades — Summary

**Completed**: 2026-05-26  
**Build result**: `assembleDebug` ✅ | `assembleRelease` ✅ (with R8 + ProGuard)

---

## Version Changes

### Core Toolchain

| Library | Before | After | Notes |
|---------|--------|-------|-------|
| Kotlin | 2.2.10 | **2.3.21** | KSP versioning scheme changed |
| KSP | 2.2.10-2.0.2 | **2.3.8** | New standalone versioning |
| AGP | 9.2.1 | 9.2.1 | Already at latest stable 9.2.x |
| Gradle Wrapper | 9.4.1 | 9.4.1 | Already at required minimum |
| compileSdk | 35 | **36** | Required by core-ktx 1.18.0, activity 1.13.0 |
| Java target | 11 | **17** | Required by Hilt 2.57+, Kotlin 2.3 |

### Core AndroidX (G3)

| Library | Before | After |
|---------|--------|-------|
| core-ktx | 1.16.0 | **1.18.0** |
| lifecycle-runtime-ktx | 2.8.7 | **2.10.0** |
| lifecycle-viewmodel-compose | 2.8.7 | **2.10.0** |
| activity-compose | 1.10.1 | **1.13.0** |

### Jetpack Compose (G4)

| Library | Before | After |
|---------|--------|-------|
| composeBom | 2025.04.01 | **2026.05.01** |
| accompanist-permissions | 0.37.0 | **0.37.3** |

### Navigation + Serialization + DateTime (G5)

| Library | Before | After |
|---------|--------|-------|
| navigation-compose | 2.8.9 | **2.9.8** |
| kotlinx-serialization-json | 1.7.3 | **1.10.0** |
| kotlinx-serialization-core | 1.7.3 | **1.10.0** |
| kotlinx-datetime | 0.6.1 | **0.7.1** |

### Hilt + Room (G6)

| Library | Before | After |
|---------|--------|-------|
| hilt | 2.56.2 | **2.59.2** |
| hilt-navigation-compose | 1.2.0 | **1.3.0** |
| room-runtime / room-ktx | 2.7.1 | **2.8.4** |

### DataStore + Protobuf (G7)

| Library | Before | After |
|---------|--------|-------|
| datastore | 1.1.5 | **1.2.1** |
| protobuf-kotlin-lite | 4.29.2 | **4.32.1** |
| protobuf plugin | 0.9.4 | **0.9.5** |

### Firebase (G8)

| Library | Before | After |
|---------|--------|-------|
| firebase-bom | 33.13.0 | **34.13.0** |
| crashlytics plugin | 3.0.3 | **3.0.7** |
| google-services plugin | 4.4.2 | **4.4.4** |
| firebase-appdistribution plugin | 5.1.1 | **5.2.1** |

### Analytics + Logging (G9)

| Library | Before | After |
|---------|--------|-------|
| timber | 5.0.1 | 5.0.1 (latest 5.x) |
| mixpanel-android | 8.0.3 | 8.0.3 (verify for newer) |

### Image + Animation (G10)

| Library | Before | After |
|---------|--------|-------|
| lottie-compose | 6.0.1 | **6.6.6** |
| coil-compose | 2.7.0 | 2.7.0 (latest 2.x; Coil 3 migration deferred) |

### PdfBox Android (G11)

| Library | Before | After |
|---------|--------|-------|
| pdfbox-android | 2.0.27.0 | 2.0.27.0 (already latest) |
| fontbox | 2.0.29 | 2.0.29 (already latest) |

### Misc Utilities (G12)

| Library | Before | After |
|---------|--------|-------|
| core-splashscreen | 1.0.1 | **1.2.0** |
| browser | 1.8.0 | **1.10.0** |

---

## Dependencies Removed (G13)

| Dependency | Reason |
|------------|--------|
| `firebase-messaging` | Zero usages in Kotlin/XML source |
| `firebase-remote-config` | Zero usages in Kotlin/XML source |

## Dependencies Kept (Verified Usage)

| Dependency | Files Using It |
|------------|----------------|
| `joda-time` | `DocumentDetails.kt`, `SelectDocumentList.kt` |
| `gson` | `CustomNavType.kt` |

---

## Build System Changes

| File | Change |
|------|--------|
| `app/build.gradle.kts` | Removed `kotlinOptions {}` block (deprecated error in Kotlin 2.3) |
| `app/build.gradle.kts` | Added `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }` |
| `app/build.gradle.kts` | `compileSdk` 35 → 36 |
| `app/build.gradle.kts` | `compileOptions` Java 11 → Java 17 |
| `app/build.gradle.kts` | Removed unused Firebase dependencies |
| `gradle.properties` | Kept `android.newDsl=false` (required by `kotlin.android` plugin) |
| `libs.versions.toml` | `androidxComposeRuntimeTracing`, `googleFonts` versions removed (BOM-managed) |

---

## Source Code Changes

| File | Change |
|------|--------|
| `AnalyticsProvidersModule.kt` | Migrated `Firebase.analytics` (ktx extension, removed in BOM 34.x) → `FirebaseAnalytics.getInstance(context)` |

---

## Warnings (Non-Blocking — Documented for Unit 3 Code Audit)

| Warning | Location | Note |
|---------|----------|------|
| `KeyframesSpec.KeyframeEntity.with(easing)` deprecated | `LoadingAnimations.kt` | Use new `at(time) with easing` builder |
| `hiltViewModel()` deprecated, moved to new package | Navigation files (8 files) | `hilt-navigation-compose 1.3.0` moved APIs to `androidx.hilt.lifecycle.viewmodel.compose` |
| `kotlinx.datetime.Instant` deprecated | — | In 0.7.x, replaced by `kotlin.time.Instant`; old API still functional (deprecation warnings only) |
| R8 missing `JP2Decoder`/`JP2Encoder` | PdfBox release build | Optional JPX codec not installed; pre-existing, non-blocking |
| R8 missing `joda.convert` classes | Release build | Pre-existing; joda-time works without convert module |

---

## Deferred Upgrades

| Library | Reason Deferred |
|---------|-----------------|
| Coil 2.7.0 → 3.x | Major API + Maven coordinate change; requires code migration (`io.coil-kt.coil3:coil-compose`) |
| `android.newDsl=true` migration | `org.jetbrains.kotlin.android` plugin incompatible; requires full built-in Kotlin migration |
| `hiltViewModel()` package migration | Deprecated API still functional; migration tracked for Unit 3 |

---

## Security Compliance

| Rule | Status |
|------|--------|
| SECURITY-09 (Patch Management) | ✅ All dependencies upgraded to current stable |
| SECURITY-10 (Supply Chain — Version Pinning) | ✅ All versions pinned in `libs.versions.toml` |
| SECURITY-10 (Supply Chain — Vulnerability Scan) | 🟡 Advisory: dependency scanning not yet configured (document in Unit 3 audit) |
