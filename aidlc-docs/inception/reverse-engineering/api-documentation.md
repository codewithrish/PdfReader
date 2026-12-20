# API Documentation

> **Note**: This application has no REST API — it is a fully offline, device-local Android app.
> "APIs" in this context are the internal Kotlin interfaces and contracts between layers.

---

## Internal APIs — Repository Interfaces

### DocumentsRepository

**Location**: `core/data/repository/DocumentsRepository.kt`

| Method | Return Type | Description |
|--------|-------------|-------------|
| `getAllDocuments()` | `Flow<List<DocumentEntity?>?>` | Reactive stream of all documents in DB |
| `getAllDocumentsWithoutFlow()` | `suspend List<DocumentEntity?>` | One-shot fetch of all documents |
| `getDocumentsByMimeType(mimeType: String)` | `Flow<List<DocumentEntity?>?>` | Filter documents by MIME type |
| `getDocumentById(documentId: Long)` | `suspend DocumentEntity?` | Fetch single document by primary key |
| `getDocumentByIdAsFlow(documentId: Long)` | `Flow<DocumentEntity?>` | Reactive single document by primary key |
| `getDocumentsByIds(documentIds: List<Long>)` | `Flow<List<DocumentEntity?>?>` | Fetch multiple documents by ID list |
| `searchDocuments(searchQuery: String, mimeType: String)` | `Flow<List<DocumentEntity?>?>` | Full-text name search within a MIME type |
| `searchByName(searchQuery: String)` | `Flow<List<DocumentEntity?>?>` | Full-text name search across all types |
| `insertDocument(document: DocumentEntity)` | `suspend Unit` | Insert (IGNORE on conflict) a document record |
| `updateBookmark(id: Long, bookmarked: Boolean)` | `suspend Unit` | Toggle bookmark flag |
| `updateBookmarkStatus(id: Long, isBookmarked: Boolean)` | `suspend Unit` | Set bookmark status explicitly |
| `delete(id: Long)` | `suspend Unit` | Delete document by primary key |
| `deleteByUri(uri: String)` | `suspend Unit` | Delete document by URI (stale file cleanup) |
| `getBookmarkedDocuments()` | `suspend List<DocumentEntity?>` | Fetch all bookmarked documents |

---

### FileRepository

**Location**: `core/data/repository/FileRepository.kt`

| Method | Return Type | Description |
|--------|-------------|-------------|
| `loadAllFilesToDatabase()` | `suspend Unit` | Query MediaStore for all supported file types and upsert into Room DB |
| `checkFileExists(uri: String)` | `suspend Boolean` | Check if a content:// or file:// URI resolves to an existing file |

---

### PdfOperationsRepository

**Location**: `core/data/repository/PdfOperationsRepository.kt`

| Method | Parameters | Return Type | Description |
|--------|------------|-------------|-------------|
| `splitPdf(document: Document, selectedPages: List<Int>)` | Document domain object, 0-based page indices | `suspend List<DocumentEntity>` | Extracts selected pages as individual PDFs, saves to Downloads/SplitPdfs/{docName}/, registers in DB |
| `mergePdf(selectedDocumentUris: List<String>, outputFileName: String)` | List of content URI strings, output filename | `suspend DocumentEntity?` | Merges PDFs in order, saves to Downloads/MergedPdfs/, registers in DB |

---

### UserDataRepository

**Location**: `core/data/repository/UserDataRepository.kt`

| Member | Type | Description |
|--------|------|-------------|
| `userData` | `Flow<UserData>` | Reactive stream of current user preferences |
| `setThemeBrand(ThemeBrand)` | `suspend Unit` | Set theme brand (DEFAULT / ANDROID) |
| `setDarkThemeConfig(DarkThemeConfig)` | `suspend Unit` | Set dark mode config (FOLLOW_SYSTEM / LIGHT / DARK) |
| `setDynamicColorPreference(Boolean)` | `suspend Unit` | Enable/disable Material3 dynamic color |
| `setShouldHideOnboarding(Boolean)` | `suspend Unit` | Mark onboarding as completed |
| `setAppLanguage(AppLanguage)` | `suspend Unit` | Set app language (ENGLISH / HINDI) |

---

## Internal APIs — Use Case Signatures

All use cases are injected with `@Inject` and return `Flow<DbResultState<T>>` for uniform state management.

| Use Case | Input | Output |
|----------|-------|--------|
| `LoadFilesToDbUseCase` | — | `Flow<DbResultState<Unit>>` |
| `GetAllDocumentsUseCase` | — | `Flow<DbResultState<List<DocumentEntity?>>>` |
| `GetAllDocumentsWithoutFlowUseCase` | — | `Flow<DbResultState<List<DocumentEntity?>>>` |
| `GetDocumentByIdUseCase` | `id: Long` | `Flow<DbResultState<DocumentEntity?>>` |
| `GetDocumentByIdAsFlowUseCase` | `id: Long` | `Flow<DbResultState<DocumentEntity?>>` |
| `GetDocumentsByIdsUseCase` | `ids: List<Long>` | `Flow<DbResultState<List<DocumentEntity?>>>` |
| `GetBookmarkedDocumentsUseCase` | — | `Flow<DbResultState<List<DocumentEntity?>>>` |
| `DeleteDocumentUseCase` | `document: Document` | `Flow<DbResultState<Unit>>` |
| `DeleteDocumentByUriUseCase` | `uri: String` | `Flow<DbResultState<Unit>>` |
| `UpdateBookmarkStatusUseCase` | `id: Long, isBookmarked: Boolean` | `Flow<DbResultState<Unit>>` |
| `CheckFileExistsUseCase` | `uri: String` | `Flow<DbResultState<Boolean>>` |
| `SplitPdfUseCase` | `document: Document, pages: List<Int>` | `Flow<DbResultState<List<DocumentEntity>>>` |
| `MergePdfUseCase` | `uris: List<String>, outputName: String` | `Flow<DbResultState<DocumentEntity?>>` |

---

## Internal APIs — Analytics

### AnalyticsHelper

**Location**: `core/analytics/AnalyticsHelper.kt`

| Method | Parameters | Description |
|--------|------------|-------------|
| `logEvent(event: AnalyticsEvent)` | `AnalyticsEvent(type: String, extras: Map<String, String>)` | Routes event to Firebase Analytics + MixPanel in production; no-op in debug |

---

## Data Models

### Document (Domain Model)
**Location**: `core/model/home/Document.kt`

| Field | Type | Description |
|-------|------|-------------|
| `id` | `Long` | MediaStore file ID (primary key) |
| `path` | `String` | Absolute file system path |
| `uri` | `String` | Content URI (content://media/external/file/...) |
| `name` | `String` | Display file name |
| `dateTime` | `Long` | Last modified timestamp (epoch seconds) |
| `mimeType` | `String` | DocumentType enum name (e.g., "PDF", "WORD") |
| `size` | `Long` | File size in bytes |
| `bookmarked` | `Boolean` | User bookmark flag |
| `isLocked` | `Boolean` | PDF password protection indicator |
| `numberOfPages` | `Int` | Page count (default 0, computed on viewer load) |

### DocumentEntity (Room Entity)
**Location**: `core/model/room/DocumentEntity.kt` — Table: `documents`

| Column | Type | Constraints |
|--------|------|-------------|
| `id` | `Long?` | `@PrimaryKey` |
| `uri` | `String?` | — |
| `path` | `String?` | — |
| `name` | `String?` | — |
| `dateTime` | `Long?` | — |
| `mimeType` | `String?` | Stores `DocumentType.name` |
| `size` | `Long?` | — |
| `bookmarked` | `Boolean?` | — |
| `isLocked` | `Boolean?` | — |

**Converters**: `toDocument()` / `toDocumentEntity()` extension functions for bidirectional mapping.

### UserData (Domain Model)
**Location**: `core/model/UserData.kt`

| Field | Type | Values |
|-------|------|--------|
| `themeBrand` | `ThemeBrand` | DEFAULT, ANDROID |
| `darkThemeConfig` | `DarkThemeConfig` | FOLLOW_SYSTEM, LIGHT, DARK |
| `useDynamicColor` | `Boolean` | true/false |
| `shouldHideOnboarding` | `Boolean` | true/false |
| `appLanguage` | `AppLanguage` | ENGLISH, HINDI |

### DbResultState (State Wrapper)
**Location**: `core/common/network/DbResultState.kt`

| Variant | Data | Description |
|---------|------|-------------|
| `Idle` | — | Initial state before any operation |
| `Loading` | — | Operation in progress |
| `Success<T>` | `data: T` | Successful result with data |
| `Error` | `error: Throwable?` | Failure with optional exception |

---

## Navigation Routes (Type-Safe)

| Route Object | Type | Description |
|-------------|------|-------------|
| `HomeGraph` | Object | Root of the home nested nav graph |
| `HomeRoute` | Object | Home screen destination |
| `BookmarksRoute` | Object | Bookmarks screen destination |
| `ToolsGraph` | Object | Root of the tools nested nav graph |
| `ToolsRoute` | Object | Tools screen destination |
| `DashboardGraphRoute` | Serializable Object | Root dashboard graph wrapping tabs |

Navigation arguments are passed using `@Serializable` data classes and registered via `CustomNavType` for type-safe argument serialization.
