# Dependencies

## Internal Layer Dependencies

```
PRESENTATION LAYER (ui/)
        |
        | depends on (Use Cases via constructor injection)
        v
DOMAIN LAYER (core/domain/usecase/)
        |
        | depends on (Repository Interfaces — NOT implementations)
        v
DATA LAYER (core/data/repository/ interfaces)
        |
        | implementations depend on
        v
INFRASTRUCTURE (Room, DataStore, MediaStore, PdfBox)
```

### Presentation -> Domain
- `HomeViewModel` depends on: `GetDocumentByIdUseCase`, `GetAllDocumentsWithoutFlowUseCase`, `DeleteDocumentUseCase`, `UpdateBookmarkStatusUseCase`, `LoadFilesToDbUseCase`, `CheckFileExistsUseCase`, `DeleteDocumentByUriUseCase`
- `BookmarksViewModel` depends on: `GetBookmarkedDocumentsUseCase`, `UpdateBookmarkStatusUseCase`
- `SplitPdfViewModel` depends on: `GetDocumentByIdUseCase`, `SplitPdfUseCase`
- `MergePdfViewModel` depends on: `MergePdfUseCase`
- `SelectDocumentViewModel` depends on: `GetAllDocumentsWithoutFlowUseCase`
- `SettingsViewModel` / `MainViewModel` depend on: `UserDataRepository` (direct — no use case indirection)

### Domain -> Data (via interfaces)
- All use cases depend on repository interfaces, never concrete implementations
- `LoadFilesToDbUseCase` -> `FileRepository`
- `GetAll*/GetById*/Delete*/UpdateBookmark*/Check*` -> `DocumentsRepository`
- `SplitPdfUseCase` / `MergePdfUseCase` -> `PdfOperationsRepository`
- `GetBookmarkedDocumentsUseCase` -> `DocumentsRepository`

### Data Implementations -> Infrastructure
- `DocumentsRepositoryImpl` -> `DocumentDao` (Room)
- `FileRepositoryImpl` -> `DocumentsRepository` + Android `ContentResolver` (MediaStore)
- `PdfOperationsRepositoryImpl` -> `DocumentsRepository` + `PDDocument` (PdfBox) + Android `ContentResolver`
- `UserDataRepositoryImpl` -> `CwrPreferencesDataSource` (Proto DataStore)
- `CwrPreferencesDataSource` -> `DataStore<UserPreferences>` (Proto)

---

## External Dependencies (from `gradle/libs.versions.toml`)

### Core Android
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `androidx.core:core-ktx` | 1.16.0 | implementation | Kotlin extensions for Android API |
| `androidx.lifecycle:lifecycle-runtime-ktx` | 2.8.7 | implementation | Lifecycle-aware coroutines |
| `androidx.activity:activity-compose` | 1.10.1 | implementation | Compose Activity integration |
| `androidx.core:core-splashscreen` | 1.0.1 | implementation | Splash Screen API |

### Jetpack Compose (via BOM 2025.04.01)
| Dependency | Scope | Purpose |
|------------|-------|---------|
| `androidx.compose:compose-bom` | platform | Version alignment for all Compose libs |
| `androidx.compose.ui:ui` | implementation | Compose UI runtime |
| `androidx.compose.ui:ui-graphics` | implementation | Graphics rendering |
| `androidx.compose.ui:ui-tooling-preview` | implementation | Preview in Android Studio |
| `androidx.compose.ui:ui-tooling` | debugImplementation | Compose Inspector |
| `androidx.compose.material3:material3` | implementation | Material 3 components |
| `androidx.compose.material3.adaptive:adaptive` | implementation | Adaptive layout support |
| `androidx.compose.material3.adaptive:adaptive-layout` | implementation | Adaptive layout panes |
| `androidx.compose.material3.adaptive:adaptive-navigation` | implementation | Adaptive navigation |
| `material3-adaptive-navigation-suite` | implementation | NavigationSuiteScaffold |
| `material-icons-extended` | implementation | Extended icon set |
| `lifecycle-viewmodel-compose` | 2.8.7 | hiltViewModel() |
| `runtime-tracing` | 1.8.0 | Compose performance tracing |

### Navigation
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `androidx.navigation:navigation-compose` | 2.8.9 | implementation | NavHost + type-safe routes |

### Dependency Injection
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `com.google.dagger:hilt-android` | 2.56.2 | implementation | DI runtime |
| `com.google.dagger:hilt-compiler` | 2.56.2 | ksp | DI code generation |
| `androidx.hilt:hilt-navigation-compose` | 1.2.0 | implementation | hiltViewModel() composable |

### Data Persistence
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `androidx.room:room-runtime` | 2.7.1 | implementation | Room ORM runtime |
| `androidx.room:room-ktx` | 2.7.1 | implementation | Coroutines + Flow for Room |
| `androidx.room:room-compiler` | 2.7.1 | ksp | Room code generation |
| `androidx.datastore:datastore` | 1.1.5 | implementation | Proto DataStore |
| `com.google.protobuf:protobuf-kotlin-lite` | 4.29.2 | implementation | Proto runtime (Kotlin Lite) |
| `com.google.protobuf:protoc` | 4.29.2 | implementation | Proto compiler |

### PDF Libraries
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `com.tom-roush:pdfbox-android` | 2.0.27.0 | implementation | PDF split/merge |
| `org.apache.pdfbox:fontbox` | 2.0.29 | implementation | Font resolution for PdfBox |
| `com.github.mhiew:android-pdf-viewer` | 3.2.0-beta.3 | implementation | PDF rendering (viewer screen) |

### Firebase
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `com.google.firebase:firebase-bom` | 33.13.0 | platform | Firebase version alignment |
| `firebase-analytics` | (via BOM) | implementation | User behavior analytics |
| `firebase-crashlytics` | (via BOM) | implementation | Crash reporting |
| `firebase-config` | (via BOM) | implementation | Remote config / feature flags |
| `firebase-messaging` | (via BOM) | implementation | Push notifications |

### Analytics & Monitoring
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `com.mixpanel.android:mixpanel-android` | 8.0.3 | implementation | Product analytics |
| `com.jakewharton.timber:timber` | 5.0.1 | implementation | Structured logging |

### Image & Animation
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `io.coil-kt:coil-compose` | 2.7.0 | implementation | Async image loading |
| `com.airbnb.android:lottie-compose` | 6.0.1 | implementation | Vector animations |

### Serialization
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.7.3 | implementation | JSON serialization |
| `org.jetbrains.kotlinx:kotlinx-serialization-core` | 1.7.3 | implementation | Core serialization |
| `com.google.code.gson:gson` | 2.11.0 | implementation | Alternative JSON (limited use) |

### Date & Time
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `joda-time:joda-time` | 2.12.7 | implementation | Date/time utilities |
| `org.jetbrains.kotlinx:kotlinx-datetime` | 0.6.1 | implementation | KMP datetime + timezone |

### Utilities
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `com.google.accompanist:accompanist-permissions` | 0.37.0 | implementation | Runtime permissions in Compose |
| `androidx.browser:browser` | 1.8.0 | implementation | Custom Chrome Tabs |
| `androidx.compose.ui:ui-text-google-fonts` | 1.8.0 | implementation | Google Fonts integration |
| `androidx.tracing:tracing-ktx` | 1.3.0 | implementation | System tracing |

### Testing
| Dependency | Version | Scope | Purpose |
|------------|---------|-------|---------|
| `junit:junit` | 4.13.2 | testImplementation | Unit test runner |
| `androidx.test.ext:junit` | 1.2.1 | androidTestImplementation | Android JUnit runner |
| `androidx.test.espresso:espresso-core` | 3.6.1 | androidTestImplementation | UI instrumented tests |
| `ui-test-junit4` | (via BOM) | androidTestImplementation | Compose UI tests |
| `ui-test-manifest` | (via BOM) | debugImplementation | Test activity manifest |

## Build Plugins

| Plugin | Version | Purpose |
|--------|---------|---------|
| `com.android.application` | 9.2.1 | Android app module |
| `org.jetbrains.kotlin.android` | 2.2.10 | Kotlin Android support |
| `org.jetbrains.kotlin.plugin.compose` | 2.2.10 | Compose compiler plugin |
| `com.google.devtools.ksp` | 2.2.10-2.0.2 | Annotation processing |
| `com.google.dagger.hilt.android` | 2.56.2 | Hilt DI plugin |
| `com.google.protobuf` | 0.9.4 | Protobuf code generation |
| `com.google.firebase.crashlytics` | 3.0.3 | Crashlytics build integration |
| `com.google.gms.google-services` | 4.4.2 | Firebase google-services.json |
| `org.jetbrains.kotlin.plugin.parcelize` | 2.2.10 | @Parcelize support |
| `org.jetbrains.kotlin.plugin.serialization` | 2.2.10 | kotlinx.serialization |
| `com.google.firebase.appdistribution` | 5.1.1 | Firebase App Distribution |
