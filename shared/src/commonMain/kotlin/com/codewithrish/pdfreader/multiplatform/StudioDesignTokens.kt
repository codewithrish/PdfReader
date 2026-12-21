package com.codewithrish.pdfreader.multiplatform

import kotlinx.serialization.Serializable

/** Shared Studio palette hex values (ARGB 0xFFRRGGBB) matching Android StudioDesign.kt. */
data class StudioColors(
    val canvas: Long,
    val card: Long,
    val ink: Long,
    val muted: Long,
    val line: Long,
    val indigo: Long,
    val violet: Long,
    val mint: Long,
    val violetInk: Long,
    val mintInk: Long,
    val amber: Long,
    val amberInk: Long,
    val rose: Long,
    val roseInk: Long,
    val heroStart: Long = 0xFF172B59,
    val heroEnd: Long = 0xFF42378E,
    val primary: Long = 0xFFFFB866,
    val onPrimary: Long = 0xFF3B240E,
)

object StudioPaletteTokens {
    val light = StudioColors(
        canvas = 0xFFF4F6FC,
        card = 0xFFFFFFFF,
        ink = 0xFF13213A,
        muted = 0xFF51617B,
        line = 0xFFDDE5F3,
        indigo = 0xFF3C388F,
        violet = 0xFFEDEAFE,
        mint = 0xFFDDF5EA,
        violetInk = 0xFF43328D,
        mintInk = 0xFF175545,
        amber = 0xFFFFEACF,
        amberInk = 0xFF793B00,
        rose = 0xFFFFE7EF,
        roseInk = 0xFF892244,
    )

    val dark = StudioColors(
        canvas = 0xFF101623,
        card = 0xFF1B2435,
        ink = 0xFFF0F4FE,
        muted = 0xFFB4C0D6,
        line = 0xFF34435B,
        indigo = 0xFFB9B8FF,
        violet = 0xFF363063,
        mint = 0xFF173C36,
        violetInk = 0xFFDAD5FF,
        mintInk = 0xFF98E7CD,
        amber = 0xFF49301A,
        amberInk = 0xFFFFC48D,
        rose = 0xFF482937,
        roseInk = 0xFFFFB8CE,
    )

    fun colors(dark: Boolean): StudioColors = if (dark) this.dark else light
    fun cssHex(argb: Long): String = "#" + (argb and 0xFFFFFFL).toString(16).padStart(6, '0')
}

@Serializable
enum class WorkspaceThemeConfig(val label: String) {
    FOLLOW_SYSTEM("System Default"),
    LIGHT("Light"),
    DARK("Dark"),
}

@Serializable
enum class WorkspaceLanguage(val code: String, val displayName: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी"),
}

@Serializable
data class WorkspaceSettings(
    val theme: WorkspaceThemeConfig = WorkspaceThemeConfig.FOLLOW_SYSTEM,
    val language: WorkspaceLanguage = WorkspaceLanguage.ENGLISH,
    val notesListView: Boolean = false,
    val notesSort: NotesSort = NotesSort.RECENT,
    val pinnedTools: List<String> = emptyList(),
)

/** Localized UI strings matching Android values/strings.xml and values-hi/strings.xml. */
class OneAppStrings(val language: WorkspaceLanguage) {
    private val hindi = language == WorkspaceLanguage.HINDI

    val appName: String = "One App"
    val home: String = if (hindi) "होम" else "Home"
    val library: String = if (hindi) "लाइब्रेरी" else "Library"
    val bookmarks: String = if (hindi) "बुकमार्क" else "Bookmarks"
    val gallery: String = if (hindi) "गैलरी" else "Gallery"
    val privateGallery: String = if (hindi) "प्राइवेट गैलरी" else "Private gallery"
    val tools: String = if (hindi) "टूल्स" else "Tools"
    val notes: String = if (hindi) "नोट्स" else "Notes"
    val reminders: String = if (hindi) "रिमाइंडर" else "Reminders"
    val settings: String = if (hindi) "सेटिंग्स" else "Settings"
    val theme: String = if (hindi) "थीम" else "Theme"
    val selectTheme: String = if (hindi) "थीम चुनें" else "Select Theme"
    val light: String = if (hindi) "लाइट" else "Light"
    val dark: String = if (hindi) "डार्क" else "Dark"
    val systemDefault: String = if (hindi) "सिस्टम डिफ़ॉल्ट" else "System Default"
    val languageLabel: String = if (hindi) "भाषा" else "Language"
    val toolsSummary: String = if (hindi) "फ़ाइलें व्यवस्थित करें, बदलें और संपादित करें" else "Organize, convert, and edit your files"
    val settingsSummary: String = if (hindi) "दिखावट, भाषा और ऐप की जानकारी" else "Appearance, language, and app details"
    val pinnedTools: String = if (hindi) "पिन किए गए टूल" else "Pinned tools"
    val searchDocuments: String = if (hindi) "दस्तावेज़ खोजें" else "Search documents"
    val searchBookmarks: String = if (hindi) "बुकमार्क खोजें" else "Search bookmarks"
    val searchTools: String = if (hindi) "टूल खोजें" else "Search tools"
    val allDocuments: String = if (hindi) "सभी" else "All"
    val welcomeTitle: String = if (hindi) "One App में आपका स्वागत है" else "Welcome to One App"
    val workspaceTitle: String = if (hindi) "आपका वर्कस्पेस" else "Your workspace"
    val workspaceWelcomeDetail: String = if (hindi) {
        "दस्तावेज़ ब्राउज़ करें, फ़ोटो और वीडियो देखें, या किसी PDF टूल का उपयोग करें।"
    } else {
        "Browse documents, explore photos and videos, or try a PDF tool. Your recent files and favorite shortcuts will appear here as you use the app."
    }
    val browseFiles: String = if (hindi) "फ़ाइलें ब्राउज़ करें" else "Browse files"
    val guideTitle: String = if (hindi) "One App गाइड" else "One App guide"
    val appVersion: String = if (hindi) "ऐप संस्करण" else "App Version"
    val notifications: String = if (hindi) "सूचनाएँ" else "Notifications"
    val shareApp: String = if (hindi) "अपने दोस्तों के साथ साझा करें" else "Share With Your Friends"
    val rateUs: String = if (hindi) "हमें रेटिंग दें" else "Rate Us"
    val privacyPolicy: String = if (hindi) "प्राइवेसी पॉलिसी" else "Privacy Policy"
    val noDocuments: String = if (hindi) "कोई दस्तावेज़ नहीं मिला" else "No documents in your library yet."
    val noMatchingDocuments: String = if (hindi) "खोज से मेल खाने वाला कोई दस्तावेज़ नहीं" else "No documents match your search"
    val noBookmarks: String = if (hindi) "आपके सहेजे गए दस्तावेज़ यहाँ दिखेंगे" else "Your saved documents will appear here"

    // Phase 1-6 Mobile Redesign Strings (EN / Devanagari HI)
    val offlinePill: String = if (hindi) "100% ऑफ़लाइन • लॉगिन नहीं" else "100% Offline • No login"
    val searchEverything: String = if (hindi) "टूल, फ़ाइल या नोट खोजें..." else "Search tools, files, or notes..."
    val quickActions: String = if (hindi) "मुख्य कार्य" else "Quick actions"
    val scanToPdf: String = if (hindi) "स्कैन से PDF" else "Scan to PDF"
    val photoToPdf: String = if (hindi) "फ़ोटो से PDF" else "Photo to PDF"
    val mergePdf: String = if (hindi) "PDF जोड़ें" else "Merge PDF"
    val compressKb: String = if (hindi) "कम्प्रेस (KB)" else "Compress"
    val compressSubtitle: String = if (hindi) "सटीक 100 / 200 KB" else "Exact 100 / 200 KB"
    val scanSubtitle: String = if (hindi) "दस्तावेज़ स्कैन करें" else "Scan documents"
    val photoSubtitle: String = if (hindi) "गैलरी से बनाएँ" else "From gallery photos"
    val mergeSubtitle: String = if (hindi) "फ़ाइलें जोड़ें" else "Combine files"
    val recentFiles: String = if (hindi) "हाल की फ़ाइलें" else "Recent files"
    val personal: String = if (hindi) "पर्सनल" else "Personal"
    val privateShort: String = if (hindi) "प्राइवेट" else "Private"
    val noResults: String = if (hindi) "कोई परिणाम नहीं मिला" else "No matching results"
    val clearSearch: String = if (hindi) "खोज साफ़ करें" else "Clear search"

    val chipAll: String = if (hindi) "सभी" else "All"
    val chipRecent: String = if (hindi) "हाल के" else "Recent"
    val chipFavorites: String = if (hindi) "पसंदीदा" else "Favourites"
    val chipFormPacks: String = if (hindi) "फ़ॉर्म पैक" else "Form Packs"
    val chipScans: String = if (hindi) "स्कैन" else "Scans"
    val chipVideos: String = if (hindi) "वीडियो" else "Videos"
    val chipAlbums: String = if (hindi) "एल्बम" else "Albums"
    val chipPrivate: String = if (hindi) "प्राइवेट" else "Private"

    val importFiles: String = if (hindi) "फ़ाइलें जोड़ें" else "Import files"
    val importMedia: String = if (hindi) "फ़ोटो/वीडियो जोड़ें" else "Import media"
    val selectMode: String = if (hindi) "चुनें" else "Select"
    val done: String = if (hindi) "हो गया" else "Done"
    val cancel: String = if (hindi) "रद्द करें" else "Cancel"
    val share: String = if (hindi) "शेयर करें" else "Share"
    val save: String = if (hindi) "सहेजें" else "Save"
    val delete: String = if (hindi) "हटाएँ" else "Delete"
    val retry: String = if (hindi) "फिर कोशिश करें" else "Retry"
    val moveToPrivate: String = if (hindi) "प्राइवेट में रखें" else "Move to Private"
    val emptyLibraryTitle: String = if (hindi) "अभी कोई दस्तावेज़ नहीं" else "No documents yet"
    val emptyLibraryBody: String = if (hindi) "PDF या Office फ़ाइल जोड़कर ऑफ़लाइन देखें और संपादित करें।" else "Import PDFs or Office files to view and edit offline."
    val emptyGalleryTitle: String = if (hindi) "अभी कोई मीडिया नहीं" else "No media yet"
    val emptyGalleryBody: String = if (hindi) "फ़ोटो से PDF बनाने या रीसाइज़ करने के लिए मीडिया जोड़ें।" else "Import photos or videos to resize or turn into PDFs."
    val emptyNotesTitle: String = if (hindi) "अभी कोई नोट नहीं" else "No notes yet"
    val emptyNotesBody: String = if (hindi) "दस्तावेज़ों से जुड़े नोट या चेकलिस्ट यहाँ बनाएँ।" else "Create notes or checklists tied to your documents."
    val emptyRemindersTitle: String = if (hindi) "कोई रिमाइंडर नहीं" else "No reminders yet"
    val emptyRemindersBody: String = if (hindi) "फ़ॉर्म की अंतिम तिथि या दस्तावेज़ के लिए अलर्ट लगाएँ।" else "Set an alert for a form deadline or document."
    val newNote: String = if (hindi) "नया नोट" else "New note"
    val newReminder: String = if (hindi) "नया रिमाइंडर" else "New reminder"
    val savedLabel: String = if (hindi) "सहेजा गया" else "Saved"

    val createPdf: String = if (hindi) "PDF बनाएँ" else "Create PDF"
    val fromPdf: String = if (hindi) "PDF से बनाएँ" else "From PDF"
    val allTools: String = if (hindi) "सभी टूल" else "All tools"
    val photoSigResize: String = if (hindi) "फ़ोटो / हस्ताक्षर रीसाइज़" else "Photo / Signature Resize"
    val photoSigResizeDesc: String = if (hindi) "SSC, UPSC, Bank, Railway के लिए सटीक KB और आकार" else "Exact KB & pixel limits for SSC, UPSC, Bank, Railway"
    val formPack: String = if (hindi) "फ़ॉर्म पैक" else "Form Pack"
    val formPackDesc: String = if (hindi) "फ़ोटो, हस्ताक्षर और दस्तावेज़ एक पैक में" else "Photo, signature & documents in one resumable pack"
    val originalUntouched: String = if (hindi) "मूल फ़ाइल सुरक्षित है" else "Original file untouched"
    val working: String = if (hindi) "प्रक्रिया जारी है..." else "Working..."
    val targetSizeLabel: String = if (hindi) "लक्ष्य आकार (KB)" else "Target size (KB)"
    val keepBelowTarget: String = if (hindi) "इस आकार से कम रखें" else "Keep below this size"
    val customKb: String = if (hindi) "कस्टम KB" else "Custom KB"
    val targetMissWarning: String = if (hindi) "इस गुणवत्ता पर लक्ष्य आकार पूरा नहीं हो सका। मूल फ़ाइल सुरक्षित रखी गई है।" else "Could not reach the target size at readable quality. Original preserved."
    val grayscaleFallbackUsed: String = if (hindi) "आकार पूरा करने के लिए ग्रेस्केल उपयोग किया गया।" else "Grayscale fallback was used to meet the target size."

    val photoLabel: String = if (hindi) "फ़ोटो" else "Photo"
    val signatureLabel: String = if (hindi) "हस्ताक्षर" else "Signature"
    val cleanInkLabel: String = if (hindi) "पृष्ठभूमि सफ़ेद और स्याही गहरी करें" else "Whiten background & darken ink"
    val examPresets: String = if (hindi) "परीक्षा प्रीसेट" else "Exam presets"
    val widthPx: String = if (hindi) "चौड़ाई (px)" else "Width (px)"
    val heightPx: String = if (hindi) "ऊँचाई (px)" else "Height (px)"
    val resizeAction: String = if (hindi) "रीसाइज़ करें" else "Resize image"
    val addToPack: String = if (hindi) "फ़ॉर्म पैक में जोड़ें" else "Add to Form Pack"
    val packShareZip: String = if (hindi) "पूरा पैक शेयर करें (ZIP)" else "Share whole pack (ZIP)"
    val packReady: String = if (hindi) "पैक तैयार है" else "Pack ready"
    val lastDateReminder: String = if (hindi) "अंतिम तिथि का रिमाइंडर लगाएँ" else "Set last-date reminder"
    val packDocuments: String = if (hindi) "दस्तावेज़ (PDF)" else "Documents (PDF)"
    val packCompleted: String = if (hindi) "भरा हुआ / हस्ताक्षरित फ़ॉर्म" else "Filled & signed form"
    val pickFile: String = if (hindi) "चुनें" else "Choose"
    val ready: String = if (hindi) "तैयार" else "Ready"

    val viewerPages: String = if (hindi) "पृष्ठ" else "Pages"
    val viewerSearch: String = if (hindi) "खोजें" else "Search"
    val viewerNightMode: String = if (hindi) "नाइट मोड" else "Night mode"
    val workOnThisPdf: String = if (hindi) "इस PDF पर काम करें" else "Work on this PDF"
    val seeAllTools: String = if (hindi) "सभी टूल देखें" else "See all tools"

    val onboardSkip: String = if (hindi) "छोड़ें" else "Skip"
    val onboardNext: String = if (hindi) "आगे बढ़ें" else "Next"
    val onboardDone: String = if (hindi) "शुरू करें" else "Get started"
    val onboardPrivateTitle: String = if (hindi) "आपकी फ़ाइलें आपके फ़ोन पर रहती हैं" else "Your files stay on your phone"
    val onboardPrivateBody: String = if (hindi) "100% ऑफ़लाइन PDF टूल। कोई लॉगिन नहीं, कोई ऑटोमैटिक अपलोड नहीं।" else "100% offline PDF & document tools. No login, no automatic uploads."
    val onboardFormTitle: String = if (hindi) "एक फ़ॉर्म पैक में सब तैयार" else "Build your Form Pack in minutes"
    val onboardFormBody: String = if (hindi) "फ़ोटो, हस्ताक्षर और दस्तावेज़ को SSC, UPSC, Bank या Railway के सटीक KB आकार में बदलें।" else "Resize photos & signatures, compress PDFs to exact KB limits, and save resumable Form Packs."
    val onboardPinTitle: String = if (hindi) "अपने ज़रूरी टूल पिन करें" else "Pin the tools you use most"
    val onboardPinBody: String = if (hindi) "Compress हमेशा सबसे ऊपर रहता है। अपने पसंदीदा टूल पिन करके एक टैप में खोलें।" else "Compress stays first. Pin Split, Merge, Sign, or Scan for one-tap access on Home."

    val appearance: String = if (hindi) "दिखावट" else "Appearance"
    val privacy: String = if (hindi) "प्राइवेसी" else "Privacy"
    val offlineDetail: String = if (hindi) "सभी मुख्य PDF कार्य बिना इंटरनेट के इस डिवाइस पर होते हैं।" else "All core PDF operations run on-device with no login or uploads."
    val storage: String = if (hindi) "स्टोरेज" else "Storage"
    val clearCache: String = if (hindi) "कैश साफ़ करें" else "Clear cache"
    val cacheCleared: String = if (hindi) "कैश साफ़ कर दिया गया।" else "Cache cleared."
    val about: String = if (hindi) "ऐप के बारे में" else "About"
    val proTitle: String = if (hindi) "OneApp Pro" else "OneApp Pro"
    val proSubtitle: String = if (hindi) "एक बार भुगतान करें, जीवन भर उपयोग करें। विज्ञापन बिल्कुल नहीं।" else "One-time upgrade. Zero ads in either tier."
    val proLifetime: String = if (hindi) "लाइफ़टाइम Pro — ₹299" else "Lifetime Pro — ₹299"
    val proMonthly: String = if (hindi) "मासिक — ₹49 / माह" else "Monthly — ₹49 / month"
    val proFreeNote: String = if (hindi) "सभी 38 टूल, सटीक KB कम्प्रेस, फ़ोटो/हस्ताक्षर रीसाइज़ और 1 फ़ॉर्म पैक हमेशा मुफ़्त।" else "All 38 tools, exact-KB Compress, Photo/Signature Resize & 1 Form Pack stay free forever."
    val proRestore: String = if (hindi) "खरीद पुनर्स्थापित करें" else "Restore purchase"
    val proUnlocks: String = if (hindi) "बैच कार्य • असीमित फ़ॉर्म पैक • असीमित प्राइवेट गैलरी • हिंदी OCR" else "Batch workflows • Unlimited Form Packs • Unlimited Private Gallery • Hindi OCR"
    val proPreviewNotice: String = if (hindi) "ऑफ़लाइन/प्रीव्यू बिल्ड में स्टोर बिलिंग कॉन्फ़िगर होने पर खरीद सत्यापित होगी।" else "Store checkout activates once App Store / Play Billing products are configured."
}
