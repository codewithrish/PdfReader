# Requirements Document

## Intent Analysis Summary

| Field | Value |
|-------|-------|
| **User Request** | "start aidlc in current project" + Q3: "First upgrade all the dependencies follow incremental approach then write all test cases unit tests, integration tests, UI tests after that we please do the audit of my code and suggest me improvements color coded like critical medium could be ignored. Then we will start with adding new features" |
| **Request Type** | Multiple: Dependency Upgrade + Test Suite Build-Out + Code Audit + New Features (future) |
| **Scope** | Large — cross-cutting, affects all layers (data, domain, UI) |
| **Complexity** | Complex — significant breadth of work across 146 source files |
| **Priority** | Balanced: correctness + speed + maintainability (D) |
| **UI Requirements** | None for current phases; future feature additions will follow existing design system |

---

## Phased Work Plan

The user has defined a clear 4-phase execution order. Each phase must complete before the next begins.

```
Phase 1          Phase 2          Phase 3            Phase 4
-----------      -----------      ---------------    -----------
Dependency  -->  Test Suite  -->  Code Audit     --> New Features
Upgrades         Build-Out        (color-coded)      (TBD)
(incremental)    (unit/int/ui)    suggestions
```

---

## Phase 1: Dependency Upgrades

### FR-1.1 Incremental Dependency Upgrade
- All dependencies in `gradle/libs.versions.toml` must be upgraded to their latest stable versions
- The upgrade must follow an **incremental approach**: upgrade one library (or one logical group) at a time, verify the build compiles and the app runs, then proceed to the next
- Each upgrade must not break existing functionality

### FR-1.2 Kotlin and AGP Upgrade
- Kotlin version (currently `2.2.10`) must be checked against the latest stable release
- Android Gradle Plugin (currently `9.2.1`) must be checked and upgraded if a stable newer version is available
- KSP version must remain aligned with Kotlin version after any Kotlin upgrade

### FR-1.3 Compose BOM Upgrade
- Jetpack Compose BOM (currently `2025.04.01`) must be upgraded to the latest stable BOM
- All Compose-derived libraries must be re-validated after BOM upgrade

### FR-1.4 Firebase and Third-Party Upgrades
- Firebase BOM (currently `33.13.0`) must be upgraded to the latest stable release
- MixPanel (currently `8.0.3`), Coil (`2.7.0`), Lottie (`6.0.1`), Timber (`5.0.1`), Accompanist (`0.37.0`) must each be individually checked and upgraded
- PdfBox Android (currently `2.0.27.0`) must be upgraded carefully (PDF operation regression risk is HIGH)

### FR-1.5 Deprecated / Redundant Dependency Cleanup
- Remove or justify `Gson` (redundant alongside `kotlinx-serialization`)
- Remove or justify `joda-time` (redundant alongside `kotlinx-datetime`)
- Remove or justify `firebase-messaging` and `firebase-remote-config` if confirmed unused
- Remove `fontbox` desktop artifact if PdfBox Android already bundles font support

### NFR-1.1 Build Compatibility
- The app must compile cleanly with zero errors and zero critical warnings after all upgrades
- Release build (with ProGuard/R8 minification) must also compile and run correctly after upgrades
- All existing functionality must remain intact (no regressions)

---

## Phase 2: Test Suite Build-Out

### FR-2.1 Unit Test Coverage
Write JUnit 4 unit tests for all Domain and Data layer components:
- All 13 Use Cases in `core/domain/usecase/` — test happy path, error path, and edge cases
- All 4 Repository implementations — mock their dependencies (DAOs, DataStore, MediaStore, PdfBox)
- `CwrPreferencesDataSource` — test each preference read/write path
- `BaseViewModel` — test `updateState()` and `onEvent()` dispatch
- `DataUnitConverter` — test all file size formatting cases
- `DocumentEntity.toDocument()` and `Document.toDocumentEntity()` — test round-trip mapping
- `DocumentType` MIME type mappings — test each type (including the existing CSV bug)
- `DbResultState` sealed class transitions

### FR-2.2 Integration Tests
Write AndroidX instrumented integration tests for:
- `AppDatabase` (Room) — test all `DocumentDao` queries against a real in-memory Room database
- `CwrPreferencesDataSource` — test against a real DataStore instance in a test context
- `FileRepositoryImpl.checkFileExists()` — test with real content URIs where feasible

### FR-2.3 UI Tests (Compose UI Tests)
Write Compose UI tests for all major screens:
- Home Screen — verify document list renders, empty state shows, document options appear on interaction
- Bookmark Screen — verify bookmarked documents display, unbookmark action works
- Tools Screen — verify tool cards are present and navigable
- Settings Screen — verify theme/language options render and respond to selection
- Split PDF Screen — verify page selection UI behavior
- Select Document Screen — verify multi-select behavior

### FR-2.4 Property-Based Tests (PBT — per PBT-09 framework selection required)
- Select and configure **Kotest Property Testing** as the PBT framework (Kotlin project)
- Write PBT for: `Document`/`DocumentEntity` serialization round-trips, MIME type mapping invariants, file size converter range constraints, bookmark toggle idempotency
- All PBT tests must use domain-specific generators (not raw primitives) per PBT-07
- PBT tests must support shrinking and seed-based reproducibility per PBT-08

### NFR-2.1 Test Coverage Targets
- Domain use cases: minimum 80% line coverage
- Repository implementations: minimum 70% line coverage
- UI screens: all critical user interactions covered by at least one UI test

### NFR-2.2 Test Organization
- Unit tests: `app/src/test/` (JVM, no Android runtime)
- Integration tests: `app/src/androidTest/` (require device/emulator)
- PBT tests: clearly separated from example-based tests (separate files or test classes per PBT-10)

---

## Phase 3: Code Audit

### FR-3.1 Color-Coded Audit Report
Produce a comprehensive audit report at `aidlc-docs/inception/code-audit.md` with findings categorized by severity:

| Color | Severity | Definition |
|-------|----------|------------|
| 🔴 CRITICAL | Must fix before shipping | Bugs, security vulnerabilities, data loss risks, correctness failures |
| 🟡 MEDIUM | Should fix in near term | Technical debt, performance issues, code smells, maintainability concerns |
| 🟢 LOW / ADVISORY | Can be addressed later | Minor improvements, stylistic suggestions, optional enhancements |

### FR-3.2 Audit Scope
The audit must cover all of:
- **Bug identification**: Known bugs found during RE (mergePdf returns null, isLocked always false, CSV MIME type bug, numberOfPages always 0, error state not shown in UI)
- **Security review**: Assessment against SECURITY rules (SECURITY-03, SECURITY-09, SECURITY-10, SECURITY-13, SECURITY-15) applicable to Android mobile apps
- **Code duplication**: MediaStore cursor parsing duplicated in 3 places
- **Dead code**: Commented-out blocks in CwrApp.kt, HomeViewModel.kt; unused Firebase FCM/Remote Config/Gson
- **Architecture gaps**: Direct UserDataRepository injection in ViewModels bypassing use cases
- **Error handling**: DbResultState.Error silently swallowed in most screens
- **Null safety**: All-nullable DocumentEntity fields
- **Test gaps**: Zero real test coverage (documented as critical)

### FR-3.3 Actionable Suggestions
Each finding must include:
- Location (file + line reference where applicable)
- Description of the issue
- Recommended fix or approach

---

## Phase 4: New Features (Future — TBD)

### FR-4.1 Feature Backlog (placeholder)
- Specific features to be defined in a future Requirements Analysis session
- All new features must integrate with the existing Clean Architecture and design system
- UI/UX must follow the existing CwrText/CwrButton/CwrIcon design system components

---

## Non-Functional Requirements (Cross-Cutting)

### NFR-G1 Balanced Quality
All work must balance correctness, speed, and maintainability equally (no trade-offs that sacrifice one for another).

### NFR-G2 Incremental Delivery
Each phase produces a working, buildable state before the next phase begins. No phase should leave the project in a broken state.

### NFR-G3 Existing Design System Adherence
Any code changes or new code must use the existing design system components (`CwrText`, `CwrButton`, `CwrCardView`, `CwrIcon`, etc.) rather than raw Compose primitives.

### NFR-G4 Clean Architecture Compliance
All new or modified code must respect the Clean Architecture layer boundaries:
- ViewModels must not access repositories directly (use use cases)
- Use cases must not depend on Android framework classes
- Data layer implementations must remain `internal`

### NFR-G5 Kotlin Coding Standards
All code must follow standard Kotlin coding conventions and the existing naming patterns (`Cwr*` prefix for design system, `*ViewModel`/`*UiState`/`*UiEvent` for MVVM).

---

## Extension Configuration

| Extension | Enabled | Decided At |
|-----------|---------|------------|
| Security Baseline (SECURITY-01 to SECURITY-15) | Yes — blocking constraints | Requirements Analysis |
| Property-Based Testing (PBT-01 to PBT-10) | Yes — full enforcement, blocking constraints | Requirements Analysis |

### Security Applicability to This Android Project

Many SECURITY rules target web/cloud systems. Applicability mapping for this offline Android app:

| Rule | Applicable? | Notes |
|------|-------------|-------|
| SECURITY-01 | Partial | Room DB uses Android SQLCipher if encryption needed; file storage uses Android scoped storage |
| SECURITY-02 | N/A | No load balancers or API gateways |
| SECURITY-03 | Yes | Timber configured; ensure no PII/sensitive data in logs |
| SECURITY-04 | N/A | Not a web application |
| SECURITY-05 | N/A | No REST API endpoints |
| SECURITY-06 | N/A | No IAM policies |
| SECURITY-07 | N/A | No network configuration |
| SECURITY-08 | N/A | No server-side authentication |
| SECURITY-09 | Yes | Error handling, no hardcoded credentials, dependency updates |
| SECURITY-10 | Yes | Version catalog (good); add vulnerability scanning to build |
| SECURITY-11 | N/A | No public-facing endpoints |
| SECURITY-12 | N/A | No user authentication system |
| SECURITY-13 | Partial | Deserialization of PDF data, Proto DataStore, nav arg serialization |
| SECURITY-14 | Partial | Firebase Crashlytics for crash alerting; no server log retention |
| SECURITY-15 | Yes | Exception handling in repositories must be audited (try/catch coverage) |

### PBT Framework Selection
- **Selected Framework**: Kotest Property Testing (Kotlin — `io.kotest:kotest-property`)
- Must be added to `app/build.gradle.kts` as `testImplementation`
- PBT-09 requires this to be documented and integrated before Phase 2 test writing begins
