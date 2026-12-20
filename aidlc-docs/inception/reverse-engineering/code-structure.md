# Code Structure

## Build System
- **Type**: Gradle with Kotlin DSL
- **Configuration**:
  - Root: `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`
  - App module: `app/build.gradle.kts`
  - Version catalog: `gradle/libs.versions.toml` (single source of truth for all library versions)
  - Proto: Protobuf Gradle plugin for DataStore schema generation
  - KSP: Annotation processing for Hilt DI and Room DB
  - Wrapper: `gradle/wrapper/gradle-wrapper.properties`

## Package Structure

```
com.codewithrish.pdfreader/
|
+-- MainActivity.kt                        # App entry point, theme application
+-- MyApplication.kt                       # Hilt app, Timber init
+-- MainViewModel.kt                       # App-level ViewModel for theme/language
|
+-- ui/
|   +-- CwrApp.kt                          # Root composable with NavigationSuite
|   +-- CwrAppState.kt                     # Encapsulates nav controller + top-level state
|   +-- util/
|   |   +-- PdfDocumentAdapter.kt          # Android PrintDocumentAdapter for PDF printing
|   |   +-- Utils.kt                       # Misc UI utility functions
|   |   +-- UiExtensions.kt                # Compose extension functions
|   +-- components/
|   |   +-- CwrCustomRadioButton.kt        # Custom radio button component
|   |   +-- HeartExplosionAnimation.kt     # Lottie bookmark animation
|   |   +-- EmptyScreenWithText.kt         # Empty state placeholder
|   |   +-- LoadingAnimations.kt           # Lottie loading indicator
|   |   +-- CwrHorizontalDivider.kt        # Styled divider component
|   |   +-- LoadingScreen.kt               # Full-screen loading overlay
|   +-- theme/
|   |   +-- Color.kt                       # Color palette definitions
|   |   +-- Theme.kt                       # Material3 theme setup (dynamic + Android + Default)
|   |   +-- Type.kt                        # Typography definitions
|   |   +-- Shape.kt                       # Shape tokens
|   +-- screen/
|       +-- home/
|       |   +-- HomeScreen.kt              # Main document browser screen
|       |   +-- HomeViewModel.kt           # Home screen ViewModel
|       |   +-- HomeUiState.kt             # Home UI state data class
|       |   +-- HomeUiEvent.kt             # Home user interaction events
|       |   +-- HomeNavigation.kt          # Home graph nav extensions
|       |   +-- DocumentList.kt            # Document list composable
|       |   +-- DocumentDetails.kt         # Document details bottom sheet
|       |   +-- DocumentOptions.kt         # Document context menu options
|       |   +-- DocumentType.kt            # Supported file type enum (PDF/WORD/PPT/EXCEL/...)
|       +-- bookmark/
|       |   +-- BookmarksScreen.kt         # Bookmarked documents list
|       |   +-- BookmarksViewModel.kt      # Bookmarks ViewModel
|       |   +-- BookmarksUiState.kt        # Bookmarks UI state
|       |   +-- BookmarksUiEvent.kt        # Bookmarks events
|       |   +-- BookmarkNavigation.kt      # Bookmarks nav extensions
|       +-- tools/
|       |   +-- ToolsScreen.kt             # Tools hub screen
|       |   +-- ToolsViewModel.kt          # Tools ViewModel
|       |   +-- ToolsUiState.kt            # Tools UI state
|       |   +-- ToolsUiEvent.kt            # Tools events
|       |   +-- ToolsNavigation.kt         # Tools graph nav extensions
|       |   +-- ToolsList.kt               # Tools card list composable
|       |   +-- split_pdf/
|       |   |   +-- SplitPdfScreen.kt      # Split PDF feature screen
|       |   |   +-- SplitPdfContent.kt     # Split PDF composable content
|       |   |   +-- SplitPdfViewModel.kt   # Split PDF ViewModel
|       |   |   +-- SplitPdfUiState.kt     # Split PDF UI state
|       |   |   +-- SplitPdfUiEvent.kt     # Split PDF events
|       |   |   +-- SplitPdfNavigation.kt  # Split PDF nav extensions
|       |   +-- merge_pdf/
|       |       +-- MergePdfScreen.kt      # Merge PDF feature screen
|       |       +-- MergePdfViewModel.kt   # Merge PDF ViewModel
|       |       +-- MergePdfUiState.kt     # Merge PDF UI state
|       |       +-- MergePdfUiEvent.kt     # Merge PDF events
|       |       +-- MergePdfNavigation.kt  # Merge PDF nav extensions
|       +-- settings/
|       |   +-- SettingsScreen.kt          # Settings main screen
|       |   +-- SettingsContent.kt         # Settings composable content
|       |   +-- SettingsViewModel.kt       # Settings ViewModel
|       |   +-- SettingsUiState.kt         # Settings UI state
|       |   +-- SettingsUiEvent.kt         # Settings events
|       |   +-- SettingsNavigation.kt      # Settings nav extensions
|       |   +-- theme_settings/
|       |   |   +-- ThemeSettingsScreen.kt   # Theme selection screen
|       |   |   +-- ThemeSettingsContent.kt  # Theme settings composable
|       |   +-- language_settings/
|       |       +-- LanguageSettingsScreen.kt   # Language selection screen
|       |       +-- LanguageSettingsContent.kt  # Language settings composable
|       +-- selection/
|       |   +-- SelectDocumentScreen.kt    # Multi-document selection screen
|       |   +-- SelectDocumentViewModel.kt # Selection ViewModel
|       |   +-- SelectDocumentUiState.kt   # Selection UI state
|       |   +-- SelectDocumentUiEvent.kt   # Selection events
|       |   +-- SelectDocumentNavigation.kt# Selection nav extensions
|       |   +-- components/
|       |       +-- SelectDocumentContent.kt  # Main selection content
|       |       +-- SelectDocumentList.kt     # Document list in selection
|       |       +-- PdfGrid.kt               # PDF thumbnail grid
|       |       +-- ImageGrid.kt             # Image thumbnail grid
|       +-- document_viewer/
|           +-- (Document viewer screen and navigation)
|
+-- navigation/
|   +-- CwrNavHost.kt                      # Compose NavHost root
|   +-- TopLevelDestination.kt             # Bottom-nav tab enum (HOME, BOOKMARK, TOOLS)
|   +-- AnimatedNavHostWrapper.kt          # Animated navigation transitions
|   +-- serializer/
|   |   +-- CustomNavType.kt               # Type-safe nav argument serializer
|   +-- wrapper/
|       +-- Transition.kt                  # Transition definitions
|       +-- AnimatedComposable.kt          # Animated composable wrapper
|
+-- core/
    +-- model/
    |   +-- home/
    |   |   +-- Document.kt                # Domain model for a document (Parcelable + Serializable)
    |   +-- room/
    |   |   +-- DocumentEntity.kt          # Room entity for documents table
    |   +-- UserData.kt                    # User preferences domain model
    |   +-- DarkThemeConfig.kt             # Enum: FOLLOW_SYSTEM / LIGHT / DARK
    |   +-- ThemeBrand.kt                  # Enum: DEFAULT / ANDROID
    |   +-- AppLanguage.kt                 # Enum: ENGLISH / HINDI
    |
    +-- data/
    |   +-- repository/
    |   |   +-- DocumentsRepository.kt     # Repository interface + impl for documents DB
    |   |   +-- FileRepository.kt          # Repository interface + impl for MediaStore scanning
    |   |   +-- PdfOperationsRepository.kt # Repository interface + impl for PDF split/merge
    |   |   +-- UserDataRepository.kt      # Repository interface + impl for user preferences
    |   +-- room/
    |   |   +-- db/
    |   |   |   +-- AppDatabase.kt         # Room database definition (v1, documents entity)
    |   |   +-- dao/
    |   |   |   +-- DocumentDao.kt         # Data Access Object for documents table
    |   |   +-- di/
    |   |       +-- DatabaseModule.kt      # Hilt module providing Room DB + DAO
    |   +-- di/
    |   |   +-- DataModule.kt              # Hilt module binding repository interfaces to impls
    |   +-- util/
    |       +-- TimeZoneMonitor.kt         # Monitors system timezone changes
    |
    +-- domain/
    |   +-- usecase/
    |       +-- LoadFilesToDbUseCase.kt
    |       +-- GetAllDocumentsUseCase.kt
    |       +-- GetAllDocumentsWithoutFlowUseCase.kt
    |       +-- GetDocumentByIdUseCase.kt
    |       +-- GetDocumentByIdAsFlowUseCase.kt
    |       +-- GetDocumentsByIdsUseCase.kt
    |       +-- GetBookmarkedDocumentsUseCase.kt
    |       +-- DeleteDocumentUseCase.kt
    |       +-- DeleteDocumentByUriUseCase.kt
    |       +-- UpdateBookmarkStatusUseCase.kt
    |       +-- CheckFileExistsUseCase.kt
    |       +-- MergePdfUseCase.kt
    |       +-- SplitPdfUseCase.kt
    |
    +-- datastore/
    |   +-- CwrPreferencesDataSource.kt    # Proto DataStore read/write
    |   +-- UserPreferencesSerializer.kt   # Proto serializer for DataStore
    |   +-- di/
    |       +-- DataStoreModule.kt         # Hilt module providing DataStore instance
    |
    +-- analytics/
    |   +-- AnalyticsHelper.kt             # Interface + dual-provider impl (Firebase + MixPanel)
    |   +-- AnalyticsEvent.kt              # Event data class
    |   +-- NoOpAnalyticsHelper.kt         # No-op impl for debug builds
    |   +-- UiHelpers.kt                   # Extension for logging screen views
    |   +-- di/
    |       +-- AnalyticsModule.kt         # Hilt binding for AnalyticsHelper
    |       +-- AnalyticsProvidersModule.kt# Provides FirebaseAnalytics + MixpanelAPI instances
    |
    +-- common/
    |   +-- BaseViewModel.kt               # Abstract ViewModel with updateState() + onEvent()
    |   +-- network/
    |   |   +-- DbResultState.kt           # Sealed class: Idle | Loading | Success<T> | Error
    |   |   +-- CwrDispatchers.kt          # Custom coroutine dispatcher enum
    |   |   +-- di/
    |   |       +-- DispatchersModule.kt   # Hilt module providing coroutine dispatchers
    |   |       +-- CoroutineScopesModule.kt  # Hilt module providing application coroutine scope
    |   +-- util/
    |       +-- DataUnitConverter.kt       # File size formatting (bytes -> KB/MB/GB)
    |       +-- Util.kt                    # General utilities
    |
    +-- ui/
    |   +-- LocalTimeZone.kt               # CompositionLocal for current timezone
    |   +-- LocalAppLocale.kt              # CompositionLocal for current locale
    |   +-- AnalyticsExtensions.kt         # Analytics event helpers for UI
    |
    +-- designsystem/
        +-- component/
        |   +-- CwrText.kt                 # Styled Text composable
        |   +-- CwrButton.kt               # Styled Button composable
        |   +-- CwrIcon.kt                 # Icon wrapper composable
        |   +-- CwrCardView.kt             # Card composable
        |   +-- CwrAlertDialog.kt          # Alert dialog composable
        |   +-- CwrModalBottomSheet.kt     # Bottom sheet composable
        |   +-- CwrContentBox.kt           # Content container composable
        |   +-- CwrPreviewDialog.kt        # Preview dialog composable
        |   +-- CwrZoomableImage.kt        # Zoomable image composable
        |   +-- CwrHorizontalSpacer.kt     # Horizontal spacing composable
        |   +-- Background.kt              # App background composable
        |   +-- Navigation.kt              # CwrNavigationSuiteScaffold (adaptive nav)
        +-- icon/
            +-- CwrIcons.kt                # Icon constants (Home, Bookmark, Tools, etc.)
```

## Design Patterns

### MVVM (Model-View-ViewModel)
- **Location**: All feature screens (home/, bookmark/, tools/, settings/, selection/)
- **Purpose**: Separate UI state from business logic; enable testability
- **Implementation**: `BaseViewModel<UiState, UiEvent>` provides `updateState()` and abstract `onEvent()`; each screen's ViewModel extends it

### Clean Architecture (Layered)
- **Location**: Entire codebase (core/domain/, core/data/, ui/)
- **Purpose**: Enforce dependency inversion — UI depends on domain, domain depends on data interfaces
- **Implementation**: Use cases in `core/domain/usecase/` mediate between ViewModels and repositories

### Repository Pattern
- **Location**: `core/data/repository/`
- **Purpose**: Abstract data sources (Room, MediaStore, DataStore, PdfBox)
- **Implementation**: Interfaces defined publicly, `internal` implementations injected via Hilt `DataModule`

### Sealed Interface for State
- **Location**: `core/common/network/DbResultState.kt`, `MainUiState`
- **Purpose**: Exhaustive state handling (Idle/Loading/Success/Error) without null checks
- **Implementation**: Use cases emit `Flow<DbResultState<T>>`; ViewModels `collectLatest` and `updateState()`

### Dual Navigation (Root + Inner)
- **Location**: `navigation/CwrNavHost.kt`, `ui/CwrApp.kt`
- **Purpose**: Bottom-nav tabs use an inner NavController; full-screen destinations (viewer, settings) use the root NavController to break out of the nav suite
- **Implementation**: `rootNavController` passed from MainActivity handles viewer/settings; `appState.navController` handles tabs

### CompositionLocal Providers
- **Location**: `core/ui/LocalTimeZone.kt`, `core/ui/LocalAppLocale.kt`
- **Purpose**: Propagate timezone and locale context through the Compose tree without parameter drilling
- **Implementation**: `ProvidableCompositionLocal` values set at the app root

## Critical Dependencies

### Hilt (DI Framework)
- **Version**: 2.56.2
- **Usage**: All ViewModels (@HiltViewModel), all repositories (@Inject), all modules (@Module/@InstallIn)
- **Purpose**: Compile-time safe dependency injection — eliminates manual wiring

### Room
- **Version**: 2.7.1
- **Usage**: `AppDatabase`, `DocumentDao`, `DocumentEntity`
- **Purpose**: Structured local storage with type-safe queries via Kotlin Flows

### Proto DataStore
- **Version**: 1.1.5
- **Usage**: `CwrPreferencesDataSource`, `UserPreferencesSerializer`
- **Purpose**: Typed, binary-encoded user preference storage (superior to SharedPreferences)

### Jetpack Compose + Material3
- **Version**: BOM 2025.04.01
- **Usage**: Entire UI layer
- **Purpose**: Declarative UI toolkit; Material3 adaptive navigation for phone/tablet

### Navigation Compose
- **Version**: 2.8.9
- **Usage**: `CwrNavHost`, all `*Navigation.kt` files
- **Purpose**: Type-safe, composable navigation with support for complex nested graphs

### PdfBox Android
- **Version**: 2.0.27.0
- **Usage**: `PdfOperationsRepositoryImpl` (split/merge)
- **Purpose**: Low-level PDF manipulation without a native library requirement

### KSP
- **Version**: 2.2.10-2.0.2
- **Usage**: Annotation processing for Hilt and Room
- **Purpose**: Faster than KAPT; required for Kotlin 2.x compatibility
