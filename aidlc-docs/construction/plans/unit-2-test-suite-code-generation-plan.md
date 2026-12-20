# Unit 2: Test Suite Build-Out — Code Generation Plan

## Unit Context
- **Unit**: 2 — Test Suite Build-Out
- **Type**: New test files only — zero modifications to production source
- **Test directories**:
  - `app/src/test/java/com/codewithrish/pdfreader/` (JVM unit tests)
  - `app/src/androidTest/java/com/codewithrish/pdfreader/` (instrumented tests)
- **Total new files**: ~50 (47 test files + shared test utilities + PBT generators)
- **Entry**: Unit 1 complete ✅

## Test Strategy
- **Order**: Bottom-up generation (supporting → repos → use cases → viewmodels → UI → PBT)
- **Framework**: JUnit 4 (existing), MockK (mocking), Turbine (Flow), Kotest-property (PBT)
- **Red tests**: 5 intentionally failing tests labeled `@Ignore("KNOWN_BUG: #N")`
- **PBT**: 6 Kotest Property classes in `pbt/` package (fulfills PBT-09, PBT-10)
- **Coverage target**: ≥80% line coverage on use cases; all 10 screens have ≥1 UI test

## PBT Compliance (PBT-01 — Properties Identified)

| Domain Component | Category | Property |
|-----------------|----------|---------|
| Document JSON serialization | Round-trip (PBT-02) | `deserialize(serialize(doc)) == doc` |
| DocumentEntity ↔ Document mapper | Round-trip (PBT-02) | `toDocument().toDocumentEntity()` round-trip |
| DocumentType MIME mapping | Invariant (PBT-03) | All valid extensions → non-null MIME type |
| DataUnitConverter.formatDataSize | Invariant (PBT-03) | `formatDataSize(n)` non-empty for `n ≥ 0`; deterministic |
| UpdateBookmarkStatus | Idempotence (PBT-04) | Calling twice with same value ≡ calling once |
| DbResultState | Invariant (PBT-03) | `Success<T>` always has data; `Error` always has message |

---

## PART 0 — Setup

### Step 1: Add Test Dependencies to libs.versions.toml
- [ ] Look up latest stable MockK version (https://mvnrepository.com/artifact/io.mockk/mockk)
- [ ] Confirm Kotest-property version compatible with Kotlin 2.3.21
- [ ] Confirm `kotlinx-coroutines-test` version (from Compose BOM or explicit)
- [ ] Add to `[versions]` in `gradle/libs.versions.toml`:
  ```
  mockk = "<latest>"
  kotestProperty = "<latest kotest 6.x>"
  turbine = "1.2.1"
  coroutinesTest = "<match kotlinx-coroutines version>"
  truthVersion = "1.4.4"
  ```
- [ ] Add to `[libraries]`:
  ```
  mockk = { module = "io.mockk:mockk", version.ref = "mockk" }
  mockk-android = { module = "io.mockk:mockk-android", version.ref = "mockk" }
  mockk-agent = { module = "io.mockk:mockk-agent", version.ref = "mockk" }
  kotest-property = { module = "io.kotest:kotest-property", version.ref = "kotestProperty" }
  turbine = { module = "app.cash.turbine:turbine", version.ref = "turbine" }
  kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutinesTest" }
  truth = { module = "com.google.truth:truth", version.ref = "truthVersion" }
  ```
- [ ] **Gate**: `./gradlew assembleDebug` — verify toml parses correctly

### Step 2: Add Test Dependencies to app/build.gradle.kts
- [ ] Add test dependency block after existing `testImplementation(libs.junit)`:
  ```kotlin
  // Unit test mocking + Flow testing
  testImplementation(libs.mockk)
  testImplementation(libs.turbine)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.truth)
  // Property-Based Testing (PBT-09)
  testImplementation(libs.kotest.property)
  // Hilt testing
  testImplementation(libs.hilt.android.testing)
  kspTest(libs.hilt.compiler)
  // Room in-memory testing
  testImplementation(libs.androidx.room.testing)
  // Android test mocking
  androidTestImplementation(libs.mockk.android)
  androidTestImplementation(libs.mockk.agent)
  androidTestImplementation(libs.hilt.android.testing)
  kspAndroidTest(libs.hilt.compiler)
  ```
- [ ] Also add to `[libraries]`:
  ```
  hilt-android-testing = { module = "com.google.dagger:hilt-android-testing", version.ref = "hilt" }
  androidx-room-testing = { module = "androidx.room:room-testing", version.ref = "roomRuntime" }
  ```
- [ ] **Gate**: `./gradlew assembleDebug` — 0 errors

---

## PART 1 — Test Infrastructure

### Step 3: Create MainDispatcherRule (coroutine test utility)
- [ ] Create `app/src/test/.../util/MainDispatcherRule.kt`
  - `TestCoroutineRule` with `StandardTestDispatcher`
  - Sets `Dispatchers.Main` before test, resets after
  - Used by all ViewModel tests

### Step 4: Create DocumentTestFixtures (shared test data)
- [ ] Create `app/src/test/.../util/DocumentTestFixtures.kt`
  - `testDocument(id, name, …)` factory function returning `Document`
  - `testDocumentEntity(id, name, …)` factory function returning `DocumentEntity`
  - `testUserData()` factory for `UserData` with defaults
  - Used by all test layers (single source of truth for test data)

---

## PART 2 — Layer 5: Supporting Unit Tests

### Step 5: DataUnitConverterTest
- [ ] Create `app/src/test/.../core/common/util/DataUnitConverterTest.kt`
  - `bytesToKilobytes_isCorrect()` — 1024 bytes → 1.0 KB
  - `bytesToMegabytes_isCorrect()` — 1_048_576 bytes → 1.0 MB
  - `bytesToGigabytes_isCorrect()` — 1_073_741_824 bytes → 1.0 GB
  - `formatDataSize_returnsBytes_forSmallValues()` — 512 bytes → "512 Bytes"
  - `formatDataSize_returnsKB_forKilobyteRange()` — 1024 bytes → "1.00 KB"
  - `formatDataSize_returnsMB_forMegabyteRange()`
  - `formatDataSize_returnsGB_forGigabyteRange()`
  - `formatDataSize_returnsTB_forTerabyteRange()`
  - `formatDataSize_isNotEmpty_forZeroBytes()` — 0 → "0 Bytes"

### Step 6: DocumentEntityMapperTest
- [ ] Create `app/src/test/.../core/model/DocumentEntityMapperTest.kt`
  - `toDocument_mapsAllFields_correctly()`
  - `toDocument_handlesNullFields_withDefaults()` — null fields → default values
  - `toDocumentEntity_mapsAllFields_correctly()`
  - `toDocumentEntity_hasNoNumberOfPages()` — DocumentEntity doesn't store numberOfPages
  - `roundTrip_toDocument_toDocumentEntity_preservesFields()` — round-trip (covers PBT-10 concrete example)

### Step 7: DbResultStateTest
- [ ] Create `app/src/test/.../core/common/DbResultStateTest.kt`
  - `successState_holdsData()`
  - `errorState_holdsMessage_andOptionalCode()`
  - `loadingState_isNotSuccess()`
  - `idleState_isNotError()`
  - `successState_canBeCastToDbResultState()`

### Step 8: DocumentTypeTest  *(contains Red Test #3)*
- [ ] Create `app/src/test/.../core/model/DocumentTypeTest.kt`
  - `pdf_hasPdfMimeType()`
  - `docx_hasDocxMimeType()`
  - `xlsx_hasXlsxMimeType()`
  - `pptx_hasPptxMimeType()`
  - `txt_hasTextMimeType()`
  - ⚠️ `csv_shouldHaveCorrectMimeType()` — **RED TEST #3** `@Ignore("KNOWN_BUG: #3 — getMimeTypeFromExtension returns null for CSV extension; expected text/csv")`

### Step 9: AnalyticsHelperImplTest
- [ ] Create `app/src/test/.../core/analytics/AnalyticsHelperImplTest.kt`
  - Mock `FirebaseAnalytics` and `MixpanelAPI`
  - `logEvent_inReleaseBuild_callsFirebaseAndMixpanel()` — set `BuildConfig.DEBUG = false`
  - `logEvent_inDebugBuild_doesNotCallFirebaseOrMixpanel()`
  - `logEvent_mapsEventExtras_toFirebaseBundle()`
  - `logEvent_mapsEventExtras_toMixpanelMap()`

---

## PART 3 — Layer 4: Repository + Integration Tests

### Step 10: DocumentsRepositoryImplTest
- [ ] Create `app/src/test/.../core/data/repository/DocumentsRepositoryImplTest.kt`
  - Mock `DocumentDao` with MockK
  - `getAllDocuments_returnsMappedDocuments()`
  - `getDocumentById_returnsDocument_whenFound()`
  - `getDocumentById_returnsNull_whenNotFound()`
  - `getBookmarkedDocuments_returnsOnlyBookmarked()`
  - `deleteDocument_callsDao()`
  - `updateBookmarkStatus_callsDao_withCorrectParams()`
  - `insertAll_callsDao()`

### Step 11: UserDataRepositoryImplTest
- [ ] Create `app/src/test/.../core/data/repository/UserDataRepositoryImplTest.kt`
  - Mock `CwrPreferencesDataSource` with MockK
  - `getUserData_emitsFromDataSource()`
  - `setThemeBrand_delegatesToDataSource()`
  - `setDarkThemeConfig_delegatesToDataSource()`
  - `setAppLanguage_delegatesToDataSource()`

### Step 12: PdfOperationsRepositoryImplTest  *(contains Red Test #1)*
- [ ] Create `app/src/test/.../core/data/repository/PdfOperationsRepositoryImplTest.kt`
  - Mock `PdfBox` dependencies + `DocumentsRepositoryImpl`
  - `splitPdf_returnsCreatedDocuments_onSuccess()`
  - ⚠️ `mergePdf_shouldReturnMergedDocument()` — **RED TEST #1** `@Ignore("KNOWN_BUG: #1 — mergePdf always returns null DocumentEntity; PdfBox result not written back to DB")`
  - `mergePdf_returnsError_whenPdfBoxThrows()`

### Step 13: FileRepositoryImplTest  *(contains Red Test #2)*
- [ ] Create `app/src/test/.../core/data/repository/FileRepositoryImplTest.kt`
  - Mock `ContentResolver`, `DocumentsRepository`
  - `loadFiles_returnsDocuments_fromContentResolver()`
  - `loadFiles_filtersNonPdfFiles()`
  - ⚠️ `loadFiles_shouldSetIsLockedTrue_forPasswordProtectedPdf()` — **RED TEST #2** `@Ignore("KNOWN_BUG: #2 — isLocked is always set to false; password detection not implemented")`
  - `checkFileExists_returnsTrue_whenUriIsAccessible()`
  - `checkFileExists_returnsFalse_whenUriIsNotAccessible()`
  - `deleteFileByUri_delegatesToContentResolver()`

### Step 14: DocumentDaoTest (androidTest — in-memory Room)
- [ ] Create `app/src/androidTest/.../core/data/room/dao/DocumentDaoTest.kt`
  - Use `Room.inMemoryDatabaseBuilder()`
  - `insert_andGetAll_returnsInsertedDocuments()`
  - `insert_andGetById_returnsCorrectDocument()`
  - `insert_andGetByUri_returnsCorrectDocument()`
  - `delete_removesDocumentFromDb()`
  - `deleteByUri_removesDocumentByUri()`
  - `updateBookmark_togglesBookmarkStatus()`
  - `getBookmarkedDocuments_returnsOnlyBookmarked()`
  - `getDocumentsByIds_returnsCorrectSubset()`
  - `insert_duplicateId_replaces()`

### Step 15: AppDatabaseTest (androidTest)
- [ ] Create `app/src/androidTest/.../core/data/room/db/AppDatabaseTest.kt`
  - `database_canBeCreated()`
  - `database_version_isCorrect()`
  - `documentDao_isNotNull()`

### Step 16: CwrPreferencesDataSourceTest (androidTest)
- [ ] Create `app/src/androidTest/.../core/datastore/CwrPreferencesDataSourceTest.kt`
  - Use `DataStore` with in-memory test context
  - `getPreferences_returnsDefaultValues_initially()`
  - `setThemeBrand_persistsAndEmits()`
  - `setDarkThemeConfig_persistsAndEmits()`
  - `setAppLanguage_persistsAndEmits()`

---

## PART 4 — Layer 3: Use Case Unit Tests

### Step 17: GetAllDocumentsUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/GetAllDocumentsUseCaseTest.kt`
  - Mock `DocumentsRepository`
  - `invoke_emitsLoading_thenSuccess()`
  - `invoke_emitsLoading_thenError_onException()`

### Step 18: GetAllDocumentsWithoutFlowUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/GetAllDocumentsWithoutFlowUseCaseTest.kt`
  - `invoke_returnsList_onSuccess()`
  - `invoke_returnsEmptyList_whenNoDocuments()`

### Step 19: GetDocumentByIdUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/GetDocumentByIdUseCaseTest.kt`
  - `invoke_returnsDocument_whenFound()`
  - `invoke_returnsNull_whenNotFound()`

### Step 20: GetDocumentByIdAsFlowUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/GetDocumentByIdAsFlowUseCaseTest.kt`
  - `invoke_emitsDocument_asFlow()`

### Step 21: GetDocumentsByIdsUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/GetDocumentsByIdsUseCaseTest.kt`
  - `invoke_returnsCorrectSubset_forGivenIds()`
  - `invoke_returnsEmpty_forEmptyIdList()`

### Step 22: GetBookmarkedDocumentsUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/GetBookmarkedDocumentsUseCaseTest.kt`
  - `invoke_emitsLoading_thenBookmarkedDocuments()`
  - `invoke_emitsEmptyList_whenNoBookmarks()`

### Step 23: DeleteDocumentUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/DeleteDocumentUseCaseTest.kt`
  - `invoke_callsRepository_delete()`
  - `invoke_emitsSuccess_afterDelete()`

### Step 24: DeleteDocumentByUriUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/DeleteDocumentByUriUseCaseTest.kt`
  - `invoke_callsRepository_deleteByUri()`

### Step 25: UpdateBookmarkStatusUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/UpdateBookmarkStatusUseCaseTest.kt`
  - `invoke_callsRepository_withCorrectParams()`
  - `invoke_emitsSuccess_afterUpdate()`

### Step 26: CheckFileExistsUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/CheckFileExistsUseCaseTest.kt`
  - `invoke_returnsTrue_whenFileExists()`
  - `invoke_returnsFalse_whenFileNotFound()`

### Step 27: SplitPdfUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/SplitPdfUseCaseTest.kt`
  - Mock `PdfOperationsRepository`
  - `invoke_emitsLoading_thenSuccess_onSplit()`
  - `invoke_emitsError_whenRepositoryThrows()`
  - `invoke_passesCorrectParams_toRepository()`

### Step 28: MergePdfUseCaseTest  *(contains Red Test #1 at use-case level)*
- [ ] Create `app/src/test/.../core/domain/usecase/MergePdfUseCaseTest.kt`
  - Mock `PdfOperationsRepository`
  - `invoke_emitsLoading_thenSuccess_onMerge()`
  - `invoke_emitsError_whenRepositoryThrows()`
  - ⚠️ `invoke_mergePdf_shouldReturnMergedDocument()` — **RED TEST #1 (use case level)** `@Ignore("KNOWN_BUG: #1 — repository.mergePdf returns null; use case propagates null as Success(null)")`

### Step 29: LoadFilesToDbUseCaseTest
- [ ] Create `app/src/test/.../core/domain/usecase/LoadFilesToDbUseCaseTest.kt`
  - Mock `FileRepository` + `DocumentsRepository`
  - `invoke_loadsFilesAndInsertsToDb()`
  - `invoke_emitsSuccess_withDocumentList()`

---

## PART 5 — Layer 2: ViewModel Unit Tests

### Step 30: MainViewModelTest
- [ ] Create `app/src/test/.../MainViewModelTest.kt`
  - Use `MainDispatcherRule`
  - Mock `UserDataRepository` returning `UserData` with various config combos
  - `shouldUseDarkTheme_returnsTrue_whenDarkModeConfigured()`
  - `shouldUseDarkTheme_returnsFalse_whenLightModeConfigured()`
  - `shouldUseAndroidTheme_returnsTrue_whenAndroidTheme()`
  - `shouldUseDynamicColor_followsUserData()`

### Step 31: HomeViewModelTest  *(contains Red Test #4)*
- [ ] Create `app/src/test/.../ui/screen/home/HomeViewModelTest.kt`
  - Use `MainDispatcherRule`
  - Mock all injected use cases
  - `getAllDocuments_emitsDocumentList_onSuccess()`
  - `getAllDocuments_updatesIsLoading_correctly()`
  - `onEvent_DeleteDocument_callsDeleteUseCase()`
  - `onEvent_ToggleBookmark_callsUpdateBookmarkUseCase()`
  - `onEvent_LoadFiles_callsLoadFilesUseCase()`
  - ⚠️ `getAllDocuments_shouldShowErrorState_onFailure()` — **RED TEST #4** `@Ignore("KNOWN_BUG: #4 — Error DbResultState is silently swallowed; errorMessage is never set in UiState")`

### Step 32: BookmarksViewModelTest
- [ ] Create `app/src/test/.../ui/screen/bookmark/BookmarksViewModelTest.kt`
  - `getBookmarkedDocuments_emitsBookmarkedList()`
  - `onEvent_ToggleBookmark_callsUpdateBookmarkUseCase()`
  - `onEvent_DeleteDocument_callsDeleteUseCase()`

### Step 33: ToolsViewModelTest
- [ ] Create `app/src/test/.../ui/screen/tools/ToolsViewModelTest.kt`
  - `initialState_hasToolsList()`
  - `toolsList_isNotEmpty()`

### Step 34: SplitPdfViewModelTest
- [ ] Create `app/src/test/.../ui/screen/tools/split_pdf/SplitPdfViewModelTest.kt`
  - `onEvent_SelectPage_updatesSelectedPages()`
  - `onEvent_ConfirmSplit_callsSplitUseCase()`
  - `splitPdf_emitsSuccess_updatesState()`

### Step 35: MergePdfViewModelTest
- [ ] Create `app/src/test/.../ui/screen/tools/merge_pdf/MergePdfViewModelTest.kt`
  - `onEvent_SelectDocument_updatesSelectedList()`
  - `onEvent_ConfirmMerge_callsMergeUseCase()`
  - `onEvent_DeselectDocument_removesFromSelectedList()`

### Step 36: SettingsViewModelTest
- [ ] Create `app/src/test/.../ui/screen/settings/SettingsViewModelTest.kt`
  - `onEvent_SetThemeBrand_callsRepository()`
  - `onEvent_SetDarkTheme_callsRepository()`
  - `onEvent_SetLanguage_callsRepository()`

### Step 37: SelectDocumentViewModelTest
- [ ] Create `app/src/test/.../ui/screen/selection/SelectDocumentViewModelTest.kt`
  - `onEvent_ToggleSelection_updatesSelectedList()`
  - `onEvent_ConfirmSelection_emitsSelectedDocuments()`
  - `onEvent_ClearSelection_emptiesSelectedList()`

---

## PART 6 — Layer 1: UI Tests (androidTest — Compose UI)

### Step 38: HomeScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/home/HomeScreenTest.kt`
  - `homeScreen_showsEmptyState_whenNoDocuments()`
  - `homeScreen_showsDocumentList_whenDocumentsPresent()`
  - `homeScreen_documentOptionsSheet_showsOnLongPress()`

### Step 39: BookmarksScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/bookmark/BookmarksScreenTest.kt`
  - `bookmarksScreen_showsBookmarkedDocuments()`
  - `bookmarksScreen_showsEmptyState_whenNoBookmarks()`

### Step 40: ToolsScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/tools/ToolsScreenTest.kt`
  - `toolsScreen_showsAllToolCards()`
  - `toolsScreen_splitPdfCard_isClickable()`
  - `toolsScreen_mergePdfCard_isClickable()`

### Step 41: SettingsScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/settings/SettingsScreenTest.kt`
  - `settingsScreen_showsThemeOptions()`
  - `settingsScreen_showsLanguageOption()`

### Step 42: SplitPdfScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/tools/split_pdf/SplitPdfScreenTest.kt`
  - `splitPdfScreen_showsPageSelectionUI()`
  - `splitPdfScreen_confirmButton_isEnabled_whenPagesSelected()`

### Step 43: MergePdfScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/tools/merge_pdf/MergePdfScreenTest.kt`
  - `mergePdfScreen_showsDocumentList()`
  - `mergePdfScreen_mergeButton_isEnabled_whenMultipleSelected()`

### Step 44: SelectDocumentScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/selection/SelectDocumentScreenTest.kt`
  - `selectDocumentScreen_showsDocumentList()`
  - `selectDocumentScreen_confirmButton_isEnabled_whenDocumentSelected()`
  - `selectDocumentScreen_multiSelect_tracksSelectionCorrectly()`

### Step 45: ThemeSettingsScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/settings/ThemeSettingsScreenTest.kt`
  - `themeSettingsScreen_showsThemeOptions()`
  - `themeSettingsScreen_selectingTheme_updatesUI()`

### Step 46: LanguageSettingsScreenTest
- [ ] Create `app/src/androidTest/.../ui/screen/settings/LanguageSettingsScreenTest.kt`
  - `languageSettingsScreen_showsLanguageOptions()`

### Step 47: DocumentViewerTest
- [ ] Create `app/src/androidTest/.../ui/screen/document_viewer/DocumentViewerTest.kt`
  - `documentViewer_rendersWithValidDocument()`
  - `documentViewer_backNavigation_navigatesUp()`

---

## PART 7 — PBT Tests

All PBT tests live in `app/src/test/.../pbt/` package.

### Step 48: Create PBT generators utility
- [ ] Create `app/src/test/.../pbt/generators/DocumentGenerators.kt`
  - `documentArb()` — Kotest `Arb` for `Document` with valid field ranges
  - `documentEntityArb()` — Kotest `Arb` for `DocumentEntity`
  - `fileSizeBytesArb()` — `Arb.long(0L..1_099_511_627_776L)` (0..1TB)
  - `validFileExtensionArb()` — picks from known extensions (pdf, doc, xls, etc.)
  - (Fulfills PBT-07 generator quality rule)

### Step 49: DocumentSerializationPBT
- [ ] Create `app/src/test/.../pbt/DocumentSerializationPBT.kt`
  - `forAll(documentArb()) { doc -> deserialize(serialize(doc)) == doc }` (PBT-02)
  - Uses `kotlinx.serialization.Json`
  - Seed logging enabled via `PropTestConfig` (fulfills PBT-08)

### Step 50: DocumentEntityMapperPBT
- [ ] Create `app/src/test/.../pbt/DocumentEntityMapperPBT.kt`
  - `forAll(documentEntityArb()) { entity -> entity.toDocument().toDocumentEntity() ≈ entity }` (PBT-02)
  - Note: `numberOfPages` not round-tripped (DocumentEntity doesn't store it) — document tolerance
  - (Fulfills PBT-10 — complements concrete round-trip example in Step 6)

### Step 51: DocumentTypeMimePBT
- [ ] Create `app/src/test/.../pbt/DocumentTypeMimePBT.kt`
  - `forAll(validFileExtensionArb()) { ext -> mimeTypeFor(ext) != null }` (PBT-03)
  - Excludes CSV (known bug — documented)

### Step 52: DataUnitConverterPBT
- [ ] Create `app/src/test/.../pbt/DataUnitConverterPBT.kt`
  - Invariant: `forAll(fileSizeBytesArb()) { n -> formatDataSize(n).isNotEmpty() }` (PBT-03)
  - Determinism: `forAll(fileSizeBytesArb()) { n -> formatDataSize(n) == formatDataSize(n) }` (PBT-03)

### Step 53: BookmarkStatusPBT
- [ ] Create `app/src/test/.../pbt/BookmarkStatusPBT.kt`
  - Idempotence: setting bookmark true twice ≡ setting once (PBT-04)
  - Uses real `UpdateBookmarkStatusUseCase` with mocked repository
  - Verifies `coVerify(exactly = 1) { repo.updateBookmarkStatus(id, true) }` on both calls

### Step 54: DbResultStatePBT
- [ ] Create `app/src/test/.../pbt/DbResultStatePBT.kt`
  - `Success<T>` invariant: data is always non-null when wrapped (PBT-03)
  - `Error` invariant: error message is always non-blank

---

## PART 8 — Verification

### Step 55: Run unit tests
- [ ] `./gradlew test` — all JVM tests pass except 5 red tests
- [ ] Verify 5 `@Ignore("KNOWN_BUG: #N")` are reported as skipped (not failed)
- [ ] Confirm PBT tests in `pbt/` package pass with seed printed in output

### Step 56: Generate test run command script
- [ ] Create `aidlc-docs/construction/unit-2-test-suite/code/run-tests.md` with:
  - Unit tests: `./gradlew test`
  - Instrumented tests: `./gradlew connectedAndroidTest`
  - PBT only: `./gradlew test --tests "*.pbt.*"`
  - All with seed output: `./gradlew test -Pkotest.tags=pbt`

---

## Requirements Coverage

| Requirement | Steps | PBT Rule |
|-------------|-------|---------|
| FR-2.1 Top-down test coverage | Steps 38–54 (UI), 30–37 (VM), 17–29 (UC), 10–16 (Repo), 5–9 (Support) | — |
| FR-2.2 Red tests for known bugs | Steps 8, 12, 13, 28, 31 | — |
| FR-2.3 PBT framework configured | Step 1 (kotest-property dep) | PBT-09 ✅ |
| FR-2.4 PBT tests written | Steps 48–54 | PBT-02, PBT-03, PBT-04 ✅ |
| FR-2.5 PBT complements example tests | Steps 48–54 (alongside Steps 5–37) | PBT-10 ✅ |
| NFR-2.1 80% use case coverage | Steps 17–29 (13 use case files) | — |
| NFR-2.2 All 10 screens have ≥1 UI test | Steps 38–47 | — |

## Security Compliance
- **SECURITY-05 (Test Coverage)**: Comprehensive test suite covers all layers — compliant after this unit
- **PBT-07 (Generator Quality)**: Domain-specific generators defined in Step 48 — compliant
- **PBT-08 (Shrinking/Reproducibility)**: `PropTestConfig` with seed logging — compliant
