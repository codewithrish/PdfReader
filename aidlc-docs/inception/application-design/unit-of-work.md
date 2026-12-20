# Units of Work

## Overview

The CWR PDF Reader improvement initiative is decomposed into **3 sequentially ordered units of work**. Each unit must be completed and verified before the next begins. All units operate within the existing single-module Android Clean Architecture — no new architectural layers or components are introduced.

---

## Unit 1: Dependency Upgrades

### Definition
Upgrade all libraries declared in `gradle/libs.versions.toml` and `app/build.gradle.kts` to their latest stable versions using a logical-group incremental approach. Remove unused/redundant dependencies.

### Scope
- `gradle/libs.versions.toml` — version string updates
- `app/build.gradle.kts` — build plugin and dependency block updates
- No production Kotlin source files modified

### Upgrade Groups (Code Generation Steps)

| Group | Libraries | Risk |
|-------|-----------|------|
| G1: Kotlin + KSP | `kotlin`, `ksp` | Low — must upgrade together (KSP aligned to Kotlin) |
| G2: Android Gradle Plugin | `agp` | Low — check Gradle wrapper min version |
| G3: Core AndroidX | `coreKtx`, `lifecycleRuntimeKtx`, `activityCompose`, `androidxCoreSplashscreen` | Low |
| G4: Compose BOM + UI | `composeBom`, `composeViewModel`, `accompanist`, `googleFonts`, `androidxComposeRuntimeTracing`, `androidxTracing` | Low–Medium |
| G5: Navigation + Serialization | `navigationCompose`, `kotlinxSerializationJson`, `kotlinxSerializationCore`, `kotlinxDatetime` | Low |
| G6: Hilt + Room | `hilt`, `androidxHiltNavigationCompose`, `roomRuntime` | Low |
| G7: DataStore + Protobuf | `androidxDataStore`, `protobuf`, `protobuf-plugin` | Low |
| G8: Firebase BOM + Plugins | `firebaseBom`, `crashlytics`, `google-services`, `fadVersion` | Low |
| G9: Analytics + Logging | `mixpanelAndroid`, `timber` | Low |
| G10: Image + Animation | `coilCompose`, `lottieCompose` | Low |
| G11: PdfBox Android | `pdfboxAndroid`, `pdfbox` (fontbox) | **High** — run split/merge regression after |
| G12: Misc utilities | `browser`, `jodaTime`, `gson` | Low |
| G13: Cleanup | Remove `gson`, `jodaTime` if unused; evaluate `firebase-messaging`, `firebase-remote-config` | Low |

### Verification Gate (after each group)
- `./gradlew assembleDebug` must succeed with 0 errors
- After G11 (PdfBox): manually verify split PDF and merge PDF functionality
- After G13 (final cleanup): `./gradlew assembleRelease` must succeed (minify + R8)

### Entry Criteria
- Approved execution plan

### Exit Criteria
- All 13 upgrade groups completed
- Debug and release builds succeed with 0 errors, 0 critical warnings
- No functional regressions in document browsing, PDF viewing, split, merge

### Files Modified
```
gradle/libs.versions.toml          (primary — version strings)
app/build.gradle.kts               (plugin versions, dependency declarations)
gradle/wrapper/gradle-wrapper.properties  (Gradle wrapper version if AGP requires)
```

---

## Unit 2: Test Suite Build-Out

### Definition
Write a comprehensive test suite covering all production code layers. Tests are written **top-down** (UI → ViewModels → Use Cases → Repositories). Tests for known bugs are included as **red tests** (intentionally failing until bugs are fixed in a future session).

### Scope
- New files only — zero modifications to production source files
- All test files in `app/src/test/` (unit) and `app/src/androidTest/` (integration + UI)
- Kotest Property Testing added as `testImplementation` dependency

### Test Writing Order (Top-Down per Q2)

#### Layer 1 — UI Tests (Compose UI Tests, `androidTest/`)
All 10 screens tested in this order:
1. `HomeScreenTest` — document list, empty state, document options sheet
2. `BookmarksScreenTest` — bookmarked list, unbookmark action
3. `ToolsScreenTest` — tool cards present and clickable
4. `SettingsScreenTest` — theme/language options render and respond
5. `SplitPdfScreenTest` — page selection UI, confirm button
6. `MergePdfScreenTest` — multi-select behavior, merge action
7. `SelectDocumentScreenTest` — multi-select, confirm selection
8. `ThemeSettingsScreenTest` — theme option selection
9. `LanguageSettingsScreenTest` — language option selection
10. `DocumentViewerTest` — viewer renders, close navigation

#### Layer 2 — ViewModel Unit Tests (`test/`)
8 ViewModels tested:
1. `MainViewModelTest` — theme state derivation (shouldUseDarkTheme, shouldUseAndroidTheme, etc.)
2. `HomeViewModelTest` — all HomeUiEvent paths, state transitions
3. `BookmarksViewModelTest` — load bookmarks, toggle bookmark
4. `ToolsViewModelTest` — tools list state
5. `SplitPdfViewModelTest` — page selection, split trigger
6. `MergePdfViewModelTest` — document selection, merge trigger
7. `SettingsViewModelTest` — all preference write paths
8. `SelectDocumentViewModelTest` — selection state management

#### Layer 3 — Domain Use Case Unit Tests (`test/`)
13 use cases tested (each with mock repositories):
1. `LoadFilesToDbUseCaseTest`
2. `GetAllDocumentsUseCaseTest`
3. `GetAllDocumentsWithoutFlowUseCaseTest`
4. `GetDocumentByIdUseCaseTest`
5. `GetDocumentByIdAsFlowUseCaseTest`
6. `GetDocumentsByIdsUseCaseTest`
7. `GetBookmarkedDocumentsUseCaseTest`
8. `DeleteDocumentUseCaseTest`
9. `DeleteDocumentByUriUseCaseTest`
10. `UpdateBookmarkStatusUseCaseTest`
11. `CheckFileExistsUseCaseTest`
12. `SplitPdfUseCaseTest`
13. `MergePdfUseCaseTest`

#### Layer 4 — Repository + Integration Tests

**Unit tests** (`test/`, mocked):
- `DocumentsRepositoryImplTest` — mock DocumentDao
- `FileRepositoryImplTest` — mock ContentResolver + DocumentsRepository
- `PdfOperationsRepositoryImplTest` — mock PdfBox + DocumentsRepository
- `UserDataRepositoryImplTest` — mock CwrPreferencesDataSource

**Integration tests** (`androidTest/`, real instances):
- `DocumentDaoTest` — in-memory Room database, all DAO queries
- `AppDatabaseTest` — database creation, schema version
- `CwrPreferencesDataSourceTest` — real DataStore instance in test context

#### Layer 5 — Supporting Unit Tests (`test/`)
- `DataUnitConverterTest` — all file size formatting cases (bytes → KB/MB/GB/TB)
- `DocumentEntityMapperTest` — `toDocument()` / `toDocumentEntity()` round-trip
- `DocumentTypeTest` — MIME type mappings including CSV bug verification
- `DbResultStateTest` — sealed class variant construction
- `AnalyticsHelperImplTest` — mock Firebase + MixPanel, verify debug suppression

### Known-Bug Red Tests (Q3: A — expose known bugs)
These tests are **intentionally failing** and labeled `@Ignore("KNOWN_BUG: #N")` with a comment explaining the bug:

| Test | Exposes Bug | Expected Behavior |
|------|-------------|-------------------|
| `MergePdfUseCaseTest.mergePdf_shouldReturnMergedDocument()` | mergePdf always returns null | Should return the merged DocumentEntity |
| `FileRepositoryImplTest.loadFiles_shouldSetIsLockedTrue_forPasswordProtectedPdf()` | isLocked always false | Should detect password protection |
| `DocumentTypeTest.csv_shouldHaveCorrectMimeType()` | CSV getMimeTypeFromExtension("text/csv") bug | Should map to "text/csv" correctly |
| `HomeViewModelTest.getAllDocuments_shouldShowErrorState_onFailure()` | Error states silently swallowed | Should update errorMessage in UiState |
| `DocumentEntityTest.numberOfPages_shouldBePopulated()` | numberOfPages always 0 | Should be non-zero for multi-page PDFs |

### Property-Based Tests (Kotest — PBT-09)
Framework: `io.kotest:kotest-property` (added to `testImplementation`)

| PBT Test Class | Properties Tested | Category |
|---------------|------------------|----------|
| `DocumentSerializationPBT` | `Document` JSON serialize→deserialize round-trip | Round-trip |
| `DocumentEntityMapperPBT` | `toDocument()` → `toDocumentEntity()` round-trip | Round-trip |
| `DocumentTypeMimePBT` | For all valid file extensions, DocumentType maps to a non-null MIME | Invariant |
| `DataUnitConverterPBT` | `formatSize(n)` always returns non-empty string for n >= 0; formatSize(n) is deterministic | Invariant |
| `BookmarkStatusPBT` | `updateBookmark(id, true); updateBookmark(id, true)` is idempotent | Idempotence |
| `DbResultStatePBT` | Success<T> always carries data; Error always allows null | Invariant |

All PBT tests use domain-specific generators (not raw primitives) per PBT-07.

### Entry Criteria
- Unit 1 complete (all dependencies upgraded, build passes)
- Kotest dependency added to `app/build.gradle.kts`

### Exit Criteria
- All example-based tests written and passing (except intentional red tests)
- All PBT tests pass with seed logging enabled
- Minimum 80% line coverage on use cases; all 10 screens have at least 1 UI test

### New Files Created
```
app/src/test/java/com/codewithrish/pdfreader/
  ui/screen/home/HomeViewModelTest.kt
  ui/screen/bookmark/BookmarksViewModelTest.kt
  ui/screen/tools/ToolsViewModelTest.kt
  ui/screen/tools/split_pdf/SplitPdfViewModelTest.kt
  ui/screen/tools/merge_pdf/MergePdfViewModelTest.kt
  ui/screen/settings/SettingsViewModelTest.kt
  ui/screen/selection/SelectDocumentViewModelTest.kt
  MainViewModelTest.kt
  core/domain/usecase/LoadFilesToDbUseCaseTest.kt
  core/domain/usecase/GetAllDocumentsWithoutFlowUseCaseTest.kt
  core/domain/usecase/GetDocumentByIdUseCaseTest.kt
  core/domain/usecase/DeleteDocumentUseCaseTest.kt
  core/domain/usecase/UpdateBookmarkStatusUseCaseTest.kt
  core/domain/usecase/CheckFileExistsUseCaseTest.kt
  core/domain/usecase/MergePdfUseCaseTest.kt
  core/domain/usecase/SplitPdfUseCaseTest.kt
  [... remaining use case tests ...]
  core/data/repository/DocumentsRepositoryImplTest.kt
  core/data/repository/FileRepositoryImplTest.kt
  core/data/repository/PdfOperationsRepositoryImplTest.kt
  core/data/repository/UserDataRepositoryImplTest.kt
  core/common/util/DataUnitConverterTest.kt
  core/model/DocumentEntityMapperTest.kt
  core/model/DocumentTypeTest.kt
  core/analytics/AnalyticsHelperImplTest.kt
  pbt/DocumentSerializationPBT.kt
  pbt/DocumentEntityMapperPBT.kt
  pbt/DocumentTypeMimePBT.kt
  pbt/DataUnitConverterPBT.kt
  pbt/BookmarkStatusPBT.kt

app/src/androidTest/java/com/codewithrish/pdfreader/
  ui/screen/home/HomeScreenTest.kt
  ui/screen/bookmark/BookmarksScreenTest.kt
  ui/screen/tools/ToolsScreenTest.kt
  ui/screen/settings/SettingsScreenTest.kt
  ui/screen/tools/split_pdf/SplitPdfScreenTest.kt
  ui/screen/tools/merge_pdf/MergePdfScreenTest.kt
  ui/screen/selection/SelectDocumentScreenTest.kt
  core/data/room/dao/DocumentDaoTest.kt
  core/data/room/db/AppDatabaseTest.kt
  core/datastore/CwrPreferencesDataSourceTest.kt
```

---

## Unit 3: Code Audit Report

### Definition
Produce a comprehensive, color-coded code audit report at `aidlc-docs/inception/code-audit.md`. For 🔴 Critical findings, the report includes the **actual corrected code snippet** (Q4: C). The audit also checks compliance against SECURITY and PBT extension rules (Q5: A).

### Audit Scope

| Category | What is Audited |
|----------|----------------|
| Known Bugs | All 5 bugs identified during Reverse Engineering |
| Dead Code | Commented-out blocks, unused imports, unused dependencies |
| Code Duplication | Repeated cursor-parsing pattern (3 occurrences) |
| Null Safety | All-nullable Room entity fields |
| Error Handling | Silent DbResultState.Error states |
| Architecture | ViewModel → Repository direct injection (bypassing use cases) |
| SECURITY Compliance | SECURITY-03, SECURITY-09, SECURITY-10, SECURITY-13, SECURITY-15 |
| PBT Compliance | PBT-09 (framework in place), PBT-10 (complementary strategy) |
| Test Coverage | Coverage gaps after Unit 2 completes |

### Color-Code Schema

| Severity | Criteria | Action |
|----------|----------|--------|
| 🔴 CRITICAL | Bugs, data loss risk, security vulnerability, test-proven failures | Must fix; corrected code snippet included |
| 🟡 MEDIUM | Technical debt, maintainability, performance, minor violations | Should fix in near term |
| 🟢 LOW/ADVISORY | Style, minor improvements, optional enhancements | Fix at discretion |

### Audit Format (per finding)
```
### [SEVERITY] [RULE-ID if extension] Finding Title
- **Location**: `path/to/File.kt` line N
- **Description**: What the problem is
- **Impact**: What can go wrong
- **Corrected Code** (Critical only):
  [actual Kotlin code snippet]
```

### Entry Criteria
- Unit 2 complete (full test suite written)
- All test results available (some red tests confirm bugs)

### Exit Criteria
- `aidlc-docs/inception/code-audit.md` generated with all findings categorized
- All SECURITY and PBT rule applicability assessments documented
- All 5 known bugs present as 🔴 CRITICAL with corrected code

---

## Summary Table

| Unit | Key Output | New Files | Risk |
|------|-----------|-----------|------|
| 1: Dependency Upgrades | Updated build files; zero-regression build | 0 (modified only) | Medium |
| 2: Test Suite | ~45 new test files; red tests for 5 known bugs; 6 PBT classes | ~45 | Low |
| 3: Code Audit | `aidlc-docs/inception/code-audit.md` color-coded report | 1 | Low |
