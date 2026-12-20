# Component Inventory

## Application Module
- `app/` — Single Android application module (`com.codewithrish.pdfreader`)

## Feature Components (Screens)

| Component | Package | Purpose |
|-----------|---------|---------|
| Home Screen | `ui/screen/home/` | Primary document browser with type filters, search, document options |
| Bookmark Screen | `ui/screen/bookmark/` | Bookmarked documents list |
| Tools Screen | `ui/screen/tools/` | PDF productivity tools hub |
| Split PDF Screen | `ui/screen/tools/split_pdf/` | Page selection and split execution |
| Merge PDF Screen | `ui/screen/tools/merge_pdf/` | Multi-document selection and merge execution |
| Settings Screen | `ui/screen/settings/` | App preferences root |
| Theme Settings Screen | `ui/screen/settings/theme_settings/` | Theme brand and dark mode selection |
| Language Settings Screen | `ui/screen/settings/language_settings/` | Language selection (English/Hindi) |
| Select Document Screen | `ui/screen/selection/` | Multi-select document picker for tools |
| Document Viewer Screen | `ui/screen/document_viewer/` | Full-screen PDF viewer |

## Core Infrastructure Components

| Component | Package | Purpose |
|-----------|---------|---------|
| Room Database | `core/data/room/` | Local SQLite storage for document metadata |
| Proto DataStore | `core/datastore/` | Typed binary storage for user preferences |
| DocumentsRepository | `core/data/repository/` | CRUD operations for document records |
| FileRepository | `core/data/repository/` | MediaStore device file scanning |
| PdfOperationsRepository | `core/data/repository/` | PDF split and merge operations |
| UserDataRepository | `core/data/repository/` | User preference read/write |
| Analytics Layer | `core/analytics/` | Dual-provider event tracking (Firebase + MixPanel) |
| Design System | `core/designsystem/` | Shared UI primitives (CwrText, CwrButton, CwrIcon, etc.) |
| Navigation | `navigation/` | Compose Navigation host + route definitions |

## Domain Use Cases (13 total)

| Use Case | Category |
|----------|----------|
| `LoadFilesToDbUseCase` | File Management |
| `GetAllDocumentsUseCase` | Document Query |
| `GetAllDocumentsWithoutFlowUseCase` | Document Query |
| `GetDocumentByIdUseCase` | Document Query |
| `GetDocumentByIdAsFlowUseCase` | Document Query |
| `GetDocumentsByIdsUseCase` | Document Query |
| `GetBookmarkedDocumentsUseCase` | Document Query |
| `DeleteDocumentUseCase` | Document Management |
| `DeleteDocumentByUriUseCase` | Document Management |
| `UpdateBookmarkStatusUseCase` | Document Management |
| `CheckFileExistsUseCase` | File Management |
| `SplitPdfUseCase` | PDF Operations |
| `MergePdfUseCase` | PDF Operations |

## ViewModels (8 total)

| ViewModel | Screen |
|-----------|--------|
| `MainViewModel` | App-level (theme/language) |
| `HomeViewModel` | Home Screen |
| `BookmarksViewModel` | Bookmark Screen |
| `ToolsViewModel` | Tools Screen |
| `SplitPdfViewModel` | Split PDF Screen |
| `MergePdfViewModel` | Merge PDF Screen |
| `SettingsViewModel` | Settings Screen |
| `SelectDocumentViewModel` | Select Document Screen |

## Design System Components (14 shared UI components)

| Component | Purpose |
|-----------|---------|
| `CwrText` | Styled text with Material3 typography |
| `CwrButton` | Styled button variants |
| `CwrIcon` | Icon display wrapper |
| `CwrCardView` | Card container |
| `CwrAlertDialog` | Confirmation/info dialog |
| `CwrModalBottomSheet` | Bottom sheet wrapper |
| `CwrContentBox` | Padded content container |
| `CwrPreviewDialog` | Image/PDF preview dialog |
| `CwrZoomableImage` | Pinch-to-zoom image composable |
| `CwrHorizontalSpacer` | Horizontal spacer composable |
| `CwrHorizontalDivider` | Styled divider |
| `Background` | App background surface |
| `Navigation` | `CwrNavigationSuiteScaffold` — adaptive nav |
| `CwrCustomRadioButton` | Custom radio button |

## Dependency Injection Modules (7 Hilt modules)

| Module | Provides |
|--------|---------|
| `DataModule` | Repository interface bindings |
| `DatabaseModule` | Room AppDatabase, DocumentDao |
| `DataStoreModule` | DataStore<UserPreferences> |
| `DispatchersModule` | CwrDispatchers (IO, Default, Main) |
| `CoroutineScopesModule` | Application-scoped CoroutineScope |
| `AnalyticsModule` | AnalyticsHelper binding |
| `AnalyticsProvidersModule` | FirebaseAnalytics + MixpanelAPI instances |

## Total Count
- **Total Kotlin Source Files**: 146
- **Feature Screens**: 10
- **ViewModels**: 8
- **Use Cases**: 13
- **Repositories**: 4 (interfaces) / 4 (implementations)
- **Hilt DI Modules**: 7
- **Design System Components**: 14
- **Data Models**: 5 (`Document`, `DocumentEntity`, `UserData`, `DarkThemeConfig`, `ThemeBrand`, `AppLanguage`)
- **Navigation Destinations**: 3 top-level + multiple nested
