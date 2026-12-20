# System Architecture

## System Overview

CWR PDF Reader is a single-module Android application following Clean Architecture principles with an MVVM presentation pattern. The codebase is organized into distinct layers (Presentation, Domain, Data) with clear dependency rules. The app uses a dual-NavController navigation model — an outer root controller for full-screen destinations and an inner controller for the bottom-navigation tab graph.

The application is entirely offline-first with local-only data storage (Room DB + Proto DataStore). No backend server or REST API is involved. All document data is sourced from Android device storage via the MediaStore Content Provider.

## Architecture Diagram

```
+========================================================+
|              PRESENTATION LAYER (ui/)                  |
|                                                        |
| +------------+  +----------+  +--------------------+  |
| | HomeScreen |  |BookmarkSc|  | ToolsScreen        |  |
| | ViewModel  |  | ViewModel|  | SplitPdf/MergePdf  |  |
| +------------+  +----------+  | ViewModels         |  |
|                               +--------------------+  |
| +---------------+  +------------------------------+   |
| | SettingsScreen |  | DocumentViewer Screen        |   |
| | ViewModel      |  | SelectDocument Screen        |   |
| +---------------+  +------------------------------+   |
|                                                        |
|  CwrApp (Scaffold + NavigationSuiteScaffold)           |
|  CwrNavHost (Compose Navigation)                       |
|  TopLevelDestination: HOME | BOOKMARK | TOOLS          |
+========================|===============================+
                         | (Use Cases)
+========================v===============================+
|              DOMAIN LAYER (core/domain/)               |
|                                                        |
|  LoadFilesToDbUseCase     GetAllDocumentsUseCase       |
|  GetDocumentByIdUseCase   GetDocumentsByIdsUseCase     |
|  DeleteDocumentUseCase    DeleteDocumentByUriUseCase   |
|  UpdateBookmarkStatusUseCase  CheckFileExistsUseCase   |
|  GetBookmarkedDocumentsUseCase                         |
|  MergePdfUseCase          SplitPdfUseCase              |
|  GetAllDocumentsWithoutFlowUseCase                     |
+========================|===============================+
                         | (Repositories)
+========================v===============================+
|              DATA LAYER (core/data/)                   |
|                                                        |
|  +------------------+   +---------------------------+  |
|  | DocumentsRepo    |   | FileRepository            |  |
|  | (Room DB CRUD)   |   | (MediaStore scanning)     |  |
|  +------------------+   +---------------------------+  |
|  +------------------+   +---------------------------+  |
|  | PdfOperationsRepo|   | UserDataRepository        |  |
|  | (Split/Merge PDF)|   | (Proto DataStore prefs)   |  |
|  +------------------+   +---------------------------+  |
|                                                        |
|  +------------------+   +---------------------------+  |
|  | Room Database    |   | Proto DataStore           |  |
|  | AppDatabase      |   | UserPreferences.proto     |  |
|  | DocumentDao      |   | CwrPreferencesDataSource  |  |
|  | DocumentEntity   |   +---------------------------+  |
|  +------------------+                                  |
+========================|===============================+
                         |
+========================v===============================+
|           EXTERNAL / DEVICE RESOURCES                  |
|                                                        |
|  Android MediaStore (device file system)               |
|  Firebase Analytics + Crashlytics + FCM + RemoteConfig |
|  MixPanel Analytics                                    |
|  PdfBox Android (PDF processing)                       |
|  android-pdf-viewer (PDF rendering)                    |
|  Firebase App Distribution (CI/CD delivery)            |
+========================================================+
```

## Component Descriptions

### Presentation Layer

#### CwrApp
- **Purpose**: Root composable — sets up the adaptive navigation scaffold and wires the NavHost
- **Responsibilities**: Hosts `CwrNavigationSuiteScaffold` (adaptive bottom nav / side rail), wraps `CwrNavHost`, manages window insets
- **Dependencies**: CwrAppState, CwrNavHost, CwrNavigationSuiteScaffold
- **Type**: Application UI Root

#### CwrNavHost
- **Purpose**: Compose Navigation host defining all navigation routes
- **Responsibilities**: Registers home, bookmarks, and tools navigation sections; connects tool callbacks to root nav controller (viewer, settings, document selection)
- **Dependencies**: NavHostController, CwrAppState, all screen navigation extensions
- **Type**: Navigation

#### MainViewModel
- **Purpose**: App-level ViewModel providing theme/language state to MainActivity
- **Responsibilities**: Expose `MainUiState` (Loading/Success) derived from UserDataRepository; compute theme flags (shouldUseAndroidTheme, shouldUseDarkTheme, shouldDisableDynamicTheming)
- **Dependencies**: UserDataRepository
- **Type**: Application ViewModel

#### HomeViewModel
- **Purpose**: ViewModel for the Home document browser screen
- **Responsibilities**: Load all documents from DB, handle document events (load, delete, bookmark, select, check file existence)
- **Dependencies**: 7 use cases (GetDocumentById, GetAllDocumentsWithoutFlow, DeleteDocument, UpdateBookmarkStatus, LoadFilesToDb, CheckFileExists, DeleteDocumentByUri)
- **Type**: Feature ViewModel

#### SettingsViewModel
- **Purpose**: ViewModel for the Settings screen
- **Responsibilities**: Read/write user preferences (theme brand, dark mode, dynamic color, language)
- **Dependencies**: UserDataRepository
- **Type**: Feature ViewModel

#### BookmarksViewModel
- **Purpose**: ViewModel for the Bookmarks screen
- **Responsibilities**: Load bookmarked documents, handle bookmark events
- **Dependencies**: GetBookmarkedDocumentsUseCase, UpdateBookmarkStatusUseCase
- **Type**: Feature ViewModel

#### SplitPdfViewModel / MergePdfViewModel
- **Purpose**: ViewModels for PDF split/merge tool flows
- **Responsibilities**: Orchestrate user page selection and invoke PDF operation use cases
- **Dependencies**: SplitPdfUseCase / MergePdfUseCase, GetDocumentByIdUseCase
- **Type**: Feature ViewModel

#### SelectDocumentViewModel
- **Purpose**: ViewModel for the document multi-selection screen used by PDF tools
- **Responsibilities**: Allow multi-document selection (filtered by type) before PDF operations
- **Dependencies**: GetAllDocumentsWithoutFlowUseCase
- **Type**: Feature ViewModel

### Domain Layer

All use cases extend `BaseViewModel`-adjacent patterns and return `Flow<DbResultState<T>>` to give ViewModels a uniform loading/success/error lifecycle.

| Use Case | Domain Operation |
|----------|-----------------|
| `LoadFilesToDbUseCase` | Trigger MediaStore scan and populate Room DB |
| `GetAllDocumentsUseCase` | Get reactive Flow of all documents |
| `GetAllDocumentsWithoutFlowUseCase` | One-shot fetch of all documents |
| `GetDocumentByIdUseCase` | Fetch single document by ID |
| `GetDocumentByIdAsFlowUseCase` | Reactive single document by ID |
| `GetDocumentsByIdsUseCase` | Fetch multiple documents by ID list |
| `GetBookmarkedDocumentsUseCase` | Fetch all bookmarked documents |
| `DeleteDocumentUseCase` | Delete document record from DB |
| `DeleteDocumentByUriUseCase` | Delete document by URI (for stale file cleanup) |
| `UpdateBookmarkStatusUseCase` | Toggle bookmark state |
| `CheckFileExistsUseCase` | Verify a file URI still exists on device |
| `MergePdfUseCase` | Merge multiple PDFs into one |
| `SplitPdfUseCase` | Split PDF into individual page files |

### Data Layer

#### DocumentsRepository / DocumentsRepositoryImpl
- **Purpose**: CRUD operations on the local Room `documents` table
- **Responsibilities**: getAllDocuments (Flow + one-shot), getByMimeType, search, insert, updateBookmark, delete, getBookmarked
- **Dependencies**: DocumentDao
- **Type**: Repository (Internal implementation, interface exposed)

#### FileRepository / FileRepositoryImpl
- **Purpose**: Device storage integration via Android MediaStore
- **Responsibilities**: Query all supported mime types from MediaStore, insert results into DocumentsRepository; check if a file URI still resolves
- **Dependencies**: Android Context (ContentResolver), DocumentsRepository
- **Type**: Repository (Internal)

#### PdfOperationsRepository / PdfOperationsRepositoryImpl
- **Purpose**: PDF file manipulation operations
- **Responsibilities**: Split PDF (per-page extraction → save to Downloads/SplitPdfs), Merge PDF (multi-file combine → save to Downloads/MergedPdfs); register output files in DocumentsRepository
- **Dependencies**: PdfBox Android, Android Context, DocumentsRepository
- **Type**: Repository (Internal)

#### UserDataRepository / UserDataRepositoryImpl
- **Purpose**: User preference persistence
- **Responsibilities**: Expose reactive `Flow<UserData>`, write theme/dark mode/dynamic color/onboarding/language preferences
- **Dependencies**: CwrPreferencesDataSource (Proto DataStore)
- **Type**: Repository (Internal)

#### AppDatabase (Room)
- **Purpose**: Local SQLite database
- **Entities**: `documents` (DocumentEntity)
- **Version**: 1

#### CwrPreferencesDataSource (Proto DataStore)
- **Purpose**: Typed key-value store for user preferences using Protocol Buffers
- **Proto Schema**: `UserPreferences.proto` — ThemeBrandProto, DarkThemeConfigProto, AppLanguageProto, useDynamicColor, shouldHideOnboarding
- **Dependencies**: DataStore<UserPreferences>

## Data Flow

### Document Discovery Flow

```
User opens App
     |
     v
MainActivity -> MainViewModel (loads UserData for theme)
     |
     v
HomeScreen -> HomeViewModel.init -> LoadFilesToDbUseCase
     |
     v
FileRepository.loadAllFilesToDatabase()
     |
     v
MediaStore ContentProvider (device files)
     |
     v
DocumentEntity[] -> DocumentsRepository.insertDocument (IGNORE conflict)
     |
     v
HomeViewModel.getAllDocuments -> GetAllDocumentsWithoutFlowUseCase
     |
     v
DocumentsRepository.getAllDocumentsWithoutFlow -> Room DB
     |
     v
HomeUiState.documents -> HomeScreen renders document list
```

### PDF Split Flow

```
User: Tools -> Select Document -> Select Pages
     |
     v
SplitPdfViewModel.splitPdf(document, selectedPages)
     |
     v
SplitPdfUseCase -> PdfOperationsRepository.splitPdf()
     |
     v
PdfBox: Load PDDocument, extract pages
     |
     v
Save to Downloads/SplitPdfs/{docName}/ via MediaStore ContentValues
     |
     v
DocumentsRepository.insertDocument (new split files)
     |
     v
SplitPdfUiState updated with result DocumentEntity list
```

## Integration Points

- **External Services**:
  - Firebase Analytics — event tracking (production only)
  - Firebase Crashlytics — crash reporting
  - Firebase Remote Config — feature flags (integrated but usage TBD)
  - Firebase FCM — push notifications (integrated but usage TBD)
  - Firebase App Distribution — internal test distribution (debug + release)
  - MixPanel Analytics — supplemental event tracking (production only)

- **Device APIs**:
  - Android MediaStore — file system document discovery
  - ContentResolver — file URI resolution, stream access for PDF ops
  - FileProvider — secure URI sharing for printing/sharing

- **Third-party Libraries**:
  - PdfBox Android (`com.tom-roush:pdfbox-android:2.0.27.0`) — PDF manipulation (split/merge)
  - `android-pdf-viewer` (mhiew, `3.2.0-beta.3`) — PDF rendering in viewer screen
  - Coil (`2.7.0`) — Image loading for image document thumbnails
  - Lottie (`6.0.1`) — Loading animations in UI

## Infrastructure Components

- **Build**: Gradle with Kotlin DSL; version catalog (`libs.versions.toml`)
- **Code Generation**: KSP 2.2.10-2.0.2 for Hilt and Room annotation processing
- **Proto Generation**: Protobuf Gradle plugin for DataStore schema
- **Distribution**: Firebase App Distribution (testers: 3 registered)
- **Min SDK**: 26 (Android 8.0); Target SDK: 35
- **Signing**: Release build with minify + shrink resources + ProGuard
