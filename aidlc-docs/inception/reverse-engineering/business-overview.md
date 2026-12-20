# Business Overview

## Business Context Diagram

```
+-----------------------------------------------------------+
|                   DEVICE STORAGE                          |
|   (PDF, DOCX, PPT, XLS, CSV, TXT, IMAGES, EBOOKS)        |
+---------------------------+-------------------------------+
                            |
                  MediaStore API (Android)
                            |
                            v
+-----------------------------------------------------------+
|              CWR PDF READER APPLICATION                   |
|                                                           |
|  +----------+  +----------+  +----------+  +---------+   |
|  |   HOME   |  | BOOKMARK |  |  TOOLS   |  |SETTINGS |   |
|  | (Browse) |  | (Saved)  |  |(PDF Ops) |  |(Prefs)  |   |
|  +----------+  +----------+  +----------+  +---------+   |
|                                                           |
|         +-----------------------------------+             |
|         |    DOCUMENT VIEWER                |             |
|         |  (PDF, Image rendering)           |             |
|         +-----------------------------------+             |
+----------------------------+------------------------------+
                             |
              +-----------------------------+
              |   ANALYTICS LAYER           |
              |  Firebase + MixPanel        |
              +-----------------------------+
```

## Business Description

- **Business Description**: CWR PDF Reader is a document management and productivity Android application. It allows users to browse, view, bookmark, and perform PDF operations (split, merge) on documents stored locally on their Android device. The app supports multiple document formats including PDF, Word, PowerPoint, Excel, CSV, TXT, images, and eBooks. It features theme customization, dark mode, multi-language support (English/Hindi), and dual analytics tracking via Firebase Analytics and MixPanel.

- **Business Transactions**:

| # | Transaction | Description |
|---|-------------|-------------|
| 1 | Document Discovery | Scan device storage via Android MediaStore API and load all supported file types into a local Room database |
| 2 | Document Browsing | Display all discovered documents on the Home screen with filtering by file type (PDF, Word, etc.) |
| 3 | Document Viewing | Open and render PDF documents using the android-pdf-viewer library |
| 4 | Document Bookmarking | Mark/unmark documents as bookmarks and view all bookmarked documents on the Bookmark screen |
| 5 | Document Deletion | Remove a document record from the local database; also auto-clean stale entries when files no longer exist on device |
| 6 | PDF Split | Extract selected pages from a PDF and save each as an individual PDF file to the Downloads/SplitPdfs folder |
| 7 | PDF Merge | Combine multiple selected PDF files into a single merged PDF and save to Downloads/MergedPdfs folder |
| 8 | Settings Management | Configure theme (Default/Android), dark mode (Follow System/Light/Dark), dynamic color, app language (English/Hindi) |
| 9 | Onboarding | First-run experience gating; persisted via Proto DataStore |
| 10 | Analytics Tracking | Log user interaction events (non-debug builds only) to Firebase Analytics and MixPanel simultaneously |
| 11 | Document Selection | Multi-select flow for choosing documents before PDF operations (split/merge tools) |
| 12 | Document Details | View metadata (size, date, type, bookmark status) for any document via a detail panel |

- **Business Dictionary**:

| Term | Meaning |
|------|---------|
| Document | Any supported file (PDF, DOCX, PPT, XLS, CSV, TXT, Image, eBook) indexed from device storage |
| DocumentEntity | Room database representation of a Document |
| Bookmark | A user-marked document saved for quick access in the Bookmark tab |
| Split | PDF operation that extracts selected pages into separate PDF files |
| Merge | PDF operation that combines multiple PDF files into one |
| UserData | User preferences including theme, dark mode, dynamic color, language, and onboarding state |
| TopLevelDestination | One of the three main tabs: Home, Bookmark, or Tools |
| DashboardGraph | Root navigation graph containing the bottom-nav tabs |
| Root NavController | The outer nav controller managing full-screen destinations (viewer, settings) |
| Inner NavController | The nav controller managing the bottom-tab destinations |

## Component Level Business Descriptions

### Home Screen
- **Purpose**: The primary document browser — shows all indexed files filtered by type with search capability
- **Responsibilities**: Trigger file scanning, display document list, handle document selection for viewing/deletion/bookmarking, show document details sheet

### Bookmark Screen
- **Purpose**: Curated list of user-bookmarked documents for quick access
- **Responsibilities**: Display only bookmarked documents, allow un-bookmarking, open documents for viewing

### Tools Screen
- **Purpose**: PDF productivity tools hub
- **Responsibilities**: List available PDF tools (Split PDF, Merge PDF, and future tools), route to tool-specific flows

### Split PDF Tool
- **Purpose**: Allow users to extract individual pages from any PDF
- **Responsibilities**: Load a PDF, display page thumbnails, allow multi-page selection, perform split and save output files

### Merge PDF Tool
- **Purpose**: Allow users to combine multiple PDFs into one
- **Responsibilities**: Allow multi-document selection, perform merge, save output, register merged file in database

### Document Viewer
- **Purpose**: Render and display PDF documents full-screen
- **Responsibilities**: Open document by URI, render pages, support zoom and scroll

### Settings Screen
- **Purpose**: User preference management
- **Responsibilities**: Theme brand selection, dark mode selection, dynamic color toggle, language selection

### Analytics Layer
- **Purpose**: Dual-provider event tracking for product analytics
- **Responsibilities**: Log events to Firebase Analytics and MixPanel simultaneously (production builds only, silent in debug)
