# Unit 2: Test Suite Run Instructions

## Prerequisites

- Android SDK 36 installed
- A connected Android device or emulator (API 26+) for instrumented tests
- Project root: `PdfReader/`

---

## 1. JVM Unit Tests (fast, no device required)

Run all JVM unit tests:
```bash
./gradlew test
```

Run only the debug variant:
```bash
./gradlew testDebugUnitTest
```

Run a specific test class:
```bash
./gradlew testDebugUnitTest --tests "com.codewithrish.pdfreader.core.domain.usecase.GetAllDocumentsWithoutFlowUseCaseTest"
```

Run a specific test method:
```bash
./gradlew testDebugUnitTest --tests "com.codewithrish.pdfreader.core.domain.usecase.MergePdfUseCaseTest.invoke_emitsLoading_thenSuccess"
```

Run PBT tests only:
```bash
./gradlew testDebugUnitTest --tests "com.codewithrish.pdfreader.pbt.*"
```

---

## 2. Instrumented Tests (require device/emulator)

Run all instrumented tests:
```bash
./gradlew connectedAndroidTest
```

Run only the debug variant:
```bash
./gradlew connectedDebugAndroidTest
```

Run a specific instrumented test class:
```bash
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.codewithrish.pdfreader.core.data.room.dao.DocumentDaoTest
```

---

## 3. All Tests Combined

Run both JVM + instrumented (requires device):
```bash
./gradlew test connectedAndroidTest
```

---

## 4. Expected Red (Ignored) Tests

The following tests are decorated with `@Ignore("KNOWN_BUG: #N")` and will be **skipped** (not failed) during test runs. They document known bugs:

| Test | Known Bug |
|------|-----------|
| `MergePdfUseCaseTest.invoke_mergePdf_shouldReturnMergedDocument` | #1 — mergePdf always returns null DocumentEntity |
| `FileRepositoryImplTest.loadFiles_shouldSetIsLockedTrue_forPasswordProtectedPdf` | #2 — isLocked always false |
| `DocumentTypeTest.csv_shouldHaveCorrectMimeType` | #3 — CSV MIME type bug |
| `HomeViewModelTest.getAllDocuments_shouldShowErrorState_onFailure` | #4 — Error state not surfaced to UI |
| `SelectDocumentViewModelTest.onEvent_LoadDocuments_calledTwiceRapidly_shouldNotStackCollections` | #5 — No guard against multiple concurrent collections |

---

## 5. Test Coverage Summary

| Layer | Type | Files | Status |
|-------|------|-------|--------|
| Supporting (L5) | Unit | DataUnitConverterTest, DocumentEntityMapperTest, DbResultStateTest, AnalyticsHelperImplTest | ✅ |
| Supporting (L5) | Instrumented | DocumentTypeTest | ✅ |
| Repository (L4) | Unit | DocumentsRepositoryImplTest, UserDataRepositoryImplTest, PdfOperationsRepositoryImplTest, FileRepositoryImplTest | ✅ |
| Repository (L4) | Instrumented | DocumentDaoTest, AppDatabaseTest, CwrPreferencesDataSourceTest | ✅ |
| Use Cases (L3) | Unit | 13 use case test files | ✅ |
| ViewModels (L2) | Unit | 8 ViewModel test files | ✅ |
| UI Screens (L1) | Instrumented | HomeScreenTest, BookmarksScreenTest, SettingsScreenTest, SplitPdfScreenTest, MergePdfScreenTest | ✅ |
| PBT | Unit | DocumentEntityRoundTripPBT, DataUnitConverterPBT, DbResultStatePBT, UpdateBookmarkIdempotencePBT, DocumentModelInvariantsPBT | ✅ |
| Generators | Unit | DocumentGenerators (shared fixture) | ✅ |
