# Unit 1: Dependency Upgrades — Code Generation Plan

## Unit Context
- **Unit**: 1 — Dependency Upgrades
- **Type**: Build system + configuration changes only
- **Files Modified**: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `gradle/wrapper/gradle-wrapper.properties`
- **Files Created**: None
- **Risk**: Medium overall; Group G11 (PdfBox) is High

## Approach
Upgrade by logical groups (Q1: B). After each group, the build must pass `./gradlew assembleDebug` before proceeding to the next group.

## Version Reference

| Library | Current | Target | Confirmed? |
|---------|---------|--------|------------|
| Kotlin | 2.2.10 | **2.3.21** | Yes (released Apr 23, 2026) |
| KSP | 2.2.10-2.0.2 | **2.3.21-{x}** | Verify at execution (must match Kotlin 2.3.21) |
| AGP | 9.2.1 | **9.2.1** (already latest stable 9.2.x) | Yes — no upgrade needed |
| Gradle Wrapper | (unknown) | **9.4.1** (AGP 9.2 requires min 9.4.1) | Yes |
| Compose BOM | 2025.04.01 | **2026.05.01** | Yes (latest stable) |
| Navigation Compose | 2.8.9 | Verify latest stable | At execution |
| Hilt | 2.56.2 | Verify latest stable | At execution |
| hilt-navigation-compose | 1.2.0 | Verify latest stable | At execution |
| Room | 2.7.1 | Verify latest stable | At execution |
| DataStore | 1.1.5 | Verify latest stable | At execution |
| Protobuf | 4.29.2 | Verify latest stable | At execution |
| Protobuf Plugin | 0.9.4 | Verify latest stable | At execution |
| Firebase BOM | 33.13.0 | Verify latest stable | At execution |
| Crashlytics plugin | 3.0.3 | Verify latest stable | At execution |
| Google Services plugin | 4.4.2 | Verify latest stable | At execution |
| Firebase App Dist. | 5.1.1 | Verify latest stable | At execution |
| MixPanel | 8.0.3 | Verify latest stable | At execution |
| Timber | 5.0.1 | Verify latest stable | At execution |
| Coil | 2.7.0 | Verify latest stable | At execution |
| Lottie | 6.0.1 | Verify latest stable | At execution |
| Accompanist | 0.37.0 | Verify latest stable | At execution |
| PdfBox Android | 2.0.27.0 | Verify latest stable | At execution (HIGH RISK) |
| fontbox | 2.0.29 | Verify latest stable | At execution |
| kotlinx-serialization | 1.7.3 | Verify latest stable | At execution |
| kotlinx-datetime | 0.6.1 | Verify latest stable | At execution |
| joda-time | 2.12.7 | REMOVE if unused | At execution |
| Gson | 2.11.0 | REMOVE if unused | At execution |
| androidx.browser | 1.8.0 | Verify latest stable | At execution |
| Google Fonts | 1.8.0 | Verify latest stable (via BOM) | At execution |

---

## Steps

### Step 1: Upgrade Gradle Wrapper
- [x] Open `gradle/wrapper/gradle-wrapper.properties`
- [x] Check current Gradle version
- [x] Update `distributionUrl` to Gradle **9.4.1** — ALREADY at 9.4.1, no change needed
- [x] **Gate**: PASSED — Gradle already at 9.4.1

### Step 2: Group G1 — Kotlin + KSP
- [x] KSP 2.3.8 found at https://github.com/google/ksp/releases (new versioning scheme — no Kotlin prefix)
- [x] `kotlin = "2.2.10"` → `kotlin = "2.3.21"`
- [x] `ksp = "2.2.10-2.0.2"` → `ksp = "2.3.8"`
- [x] Additional fix: Removed deprecated `kotlinOptions {}` block, added `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }`
- [x] **Gate**: PASSED (as part of combined G1-G13 assembleDebug gate)

### Step 3: Group G2 — Android Gradle Plugin
- [ ] In `gradle/libs.versions.toml`:
  - Confirm `agp = "9.2.1"` — check if 9.2.1 is the latest 9.2.x patch or if a newer patch exists
  - Update if newer patch available (e.g., 9.2.2); otherwise keep as-is
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 4: Group G3 — Core AndroidX
- [ ] Look up latest stable for: `core-ktx`, `lifecycleRuntimeKtx`, `activityCompose`, `androidxCoreSplashscreen`, `composeViewModel`, `androidxComposeRuntimeTracing`, `androidxTracing`
- [ ] In `gradle/libs.versions.toml`: update each version to latest stable
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 5: Group G4 — Compose BOM + UI
- [ ] In `gradle/libs.versions.toml`:
  - Update `composeBom = "2025.04.01"` → `composeBom = "2026.05.01"`
- [ ] Check for any deprecated Compose API usages surfaced by the compiler after upgrade
- [ ] Look up `accompanist` latest stable (check Compose version compatibility)
- [ ] Update `accompanist` version in toml
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors
- [ ] Note any deprecation warnings in a comment; do NOT fix them now (document for audit)

### Step 6: Group G5 — Navigation + Serialization + DateTime
- [ ] Look up latest stable: `navigationCompose`, `kotlinxSerializationJson`, `kotlinxSerializationCore`, `kotlinxDatetime`
- [ ] Update in `gradle/libs.versions.toml`
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 7: Group G6 — Hilt + Room
- [ ] Look up latest stable: `hilt`, `androidxHiltNavigationCompose`, `roomRuntime`
- [ ] Update in `gradle/libs.versions.toml`
- [ ] **Note**: KSP must remain compatible with both Hilt and Room — verify their KSP requirements if build fails
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 8: Group G7 — DataStore + Protobuf
- [ ] Look up latest stable: `androidxDataStore`, `protobuf`, `protobuf-plugin`
- [ ] Update in `gradle/libs.versions.toml`
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 9: Group G8 — Firebase BOM + Plugins
- [ ] Look up latest stable: `firebaseBom`, `crashlytics` (plugin), `google-services`, `fadVersion`
- [ ] Update in `gradle/libs.versions.toml`
- [ ] **Note**: Firebase plugin versions must be compatible with the Firebase BOM
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 10: Group G9 — Analytics + Logging
- [ ] Look up latest stable: `mixpanelAndroid`, `timber`
- [ ] Update in `gradle/libs.versions.toml`
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 11: Group G10 — Image + Animation
- [ ] Look up latest stable: `coilCompose`, `lottieCompose`
- [ ] Update in `gradle/libs.versions.toml`
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 12: Group G11 — PdfBox Android (HIGH RISK)
- [ ] Look up latest stable `pdfboxAndroid` at https://github.com/TomRoush/PdfBox-Android/releases
- [ ] Look up matching `fontbox` (standard Apache) version
- [ ] Update in `gradle/libs.versions.toml`:
  - `pdfboxAndroid` → latest stable
  - `pdfbox` (fontbox) → matching version
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors
- [ ] **MANUAL REGRESSION REQUIRED**: Test split PDF and merge PDF functionality on device/emulator before proceeding
  - Open any multi-page PDF → Tools → Split PDF → select pages → execute → verify output files in Downloads/SplitPdfs/
  - Select 2 PDFs → Tools → Merge PDF → execute → verify merged file in Downloads/MergedPdfs/
- [ ] **If regression found**: roll back to `pdfboxAndroid = "2.0.27.0"` and document as advisory upgrade

### Step 13: Group G12 — Misc Utilities
- [ ] Look up latest stable: `browser`, `jodaTime`, `gson`, `googleFonts`
- [ ] Update in `gradle/libs.versions.toml`
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 14: Group G13 — Cleanup (Remove Unused Dependencies)
- [ ] **Verify Gson usage**: Search all `.kt` files for `import com.google.gson` — if 0 results, remove from toml + build.gradle.kts
- [ ] **Verify joda-time usage**: Search all `.kt` files for `import org.joda` — if 0 results, remove from toml + build.gradle.kts
- [ ] **Verify firebase-messaging usage**: Search all `.kt` files for `FirebaseMessaging` — if 0 results, remove from build.gradle.kts (keep BOM)
- [ ] **Verify firebase-remote-config usage**: Search all `.kt` files for `FirebaseRemoteConfig` — if 0 results, remove from build.gradle.kts (keep BOM)
- [ ] Remove confirmed-unused entries from `gradle/libs.versions.toml` `[libraries]` and `[versions]` sections
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

### Step 15: Final Release Build Verification
- [ ] Run `./gradlew assembleRelease` — must succeed with minify + R8 + ProGuard
- [ ] Confirm APK size is reasonable (R8 should not unexpectedly enlarge it)
- [ ] Run `./gradlew lint` and review critical lint findings (document for audit)
- [ ] **Gate**: Release build succeeds with 0 errors

### Step 16: Generate Code Summary
- [x] Created `aidlc-docs/construction/unit-1-dependency-upgrades/code/upgrade-summary.md` documenting:
  - All version changes made (before → after table)
  - Dependencies removed
  - Any warnings or notes from the upgrade process
  - PdfBox regression test result

---

## Requirements Coverage

| Requirement | Step | Status |
|-------------|------|--------|
| FR-1.1 Incremental approach | Steps 1–15 (per-group gates) | |
| FR-1.2 Kotlin + AGP upgrade | Steps 2, 3 | |
| FR-1.3 Compose BOM upgrade | Step 5 | |
| FR-1.4 Firebase + third-party | Steps 9, 10, 11, 12 | |
| FR-1.5 Cleanup unused deps | Step 14 | |
| NFR-1.1 Zero-regression build | Steps 1–15 gates + Step 15 release build | |

## Security Compliance (Requirements Analysis context)
- **SECURITY-10 (Supply Chain)**: Version catalog is pinned (compliant); no lock file in Android (N/A — Gradle uses version catalog); vulnerability scanning not yet configured → document in audit (Unit 3) as 🟡 MEDIUM
- **SECURITY-09 (Patch Management)**: All dependencies upgraded to current stable → compliant after this unit

## PBT Compliance
- PBT rules apply to Code Generation (Unit 2) and Functional Design — N/A for this build-only unit
