package com.codewithrish.pdfreader.multiplatform

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Monetization seam for Kaju Assistant.
 * Free and unlocked for all users now; gate with verified Play Billing / StoreKit entitlements later.
 */
object KajuAccessPolicy {
    const val isFreeForNow: Boolean = true
    fun canUseKaju(isProEntitled: Boolean): Boolean = isFreeForNow || isProEntitled
}

@Serializable
data class KajuLocalLlmConfig(
    val enabled: Boolean = false,
    val baseUrl: String = DEFAULT_LOCAL_LLM_URL,
    val model: String = DEFAULT_LOCAL_LLM_MODEL,
) {
    companion object {
        const val DEFAULT_LOCAL_LLM_URL = "http://127.0.0.1:11434/v1"
        const val DEFAULT_LOCAL_LLM_MODEL = "qwen2.5:1.5b"
    }
}

enum class KajuActionType {
    NAVIGATE_TAB,
    OPEN_FEATURE,
    OPEN_TOOL,
    SEARCH_ALL,
    CREATE_NOTE,
    CREATE_REMINDER,
    SET_THEME,
    SET_LANGUAGE,
    PIN_TOOL,
    UNPIN_TOOL,
    CLEAR_CACHE,
    HELP,
    UNKNOWN,
}

data class KajuAction(
    val type: KajuActionType,
    val target: String = "",
    val query: String = "",
    val text: String = "",
    val targetKb: Int? = null,
    val rotationDegrees: Int? = null,
    val dueAtMillis: Long? = null,
    val useRecentPdf: Boolean = false,
    val requiresConfirmation: Boolean = false,
    val secondaryAction: KajuAction? = null,
    val message: String = "",
)

data class KajuPlan(
    val sourceInput: String,
    val action: KajuAction,
    val engine: String = "offline",
)

object KajuPlanner {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private data class ToolAlias(val id: String, val label: String, val aliases: List<String>)

    private val toolAliases: List<ToolAlias> = listOf(
        ToolAlias("COMPRESS", "Compress PDF", listOf("compress", "shrink", "reduce size", "size kam", "chhota", "chota", "kam kb", "kb se neeche", "under kb", "below kb", "optimize", "छोटा", "कम", "कंप्रेस")),
        ToolAlias("MERGE", "Merge PDFs", listOf("merge", "combine", "join", "jodo", "jod", "ek sath", "ek PDF", "मर्ज", "जोड़ो", "जोड़")),
        ToolAlias("SPLIT", "Split PDF", listOf("split", "separate", "alag", "todo", "tod", "batwara", "विभाजित", "अलग", "तोड़ो")),
        ToolAlias("EXTRACT", "Extract pages", listOf("extract", "nikalo", "nikal", "pull pages", "pick pages", "निकालो")),
        ToolAlias("DELETE", "Delete pages", listOf("delete page", "remove page", "page hata", "hatao", "हटाओ")),
        ToolAlias("ORGANIZE", "Reorder pages", listOf("reorder", "rearrange", "organize", "page order", "kram")),
        ToolAlias("ROTATE", "Rotate PDF", listOf("rotate", "turn", "ghuma", "seedha", "sidha", "घुमाओ")),
        ToolAlias("IMAGE", "Photo to PDF", listOf("photo to pdf", "image to pdf", "pic to pdf", "tasveer", "jpg to pdf", "png to pdf", "create pdf from photo", "फ़ोटो से pdf")),
        ToolAlias("SCAN", "Scan", listOf("scan", "camera scan", "scanner", "स्कैन")),
        ToolAlias("WORD", "Word to PDF", listOf("word to pdf", "doc to pdf", "docx to pdf")),
        ToolAlias("EXCEL", "Excel to PDF", listOf("excel to pdf", "xls to pdf", "xlsx to pdf", "sheet to pdf")),
        ToolAlias("SLIDES", "Slides to PDF", listOf("slides to pdf", "ppt to pdf", "pptx to pdf", "powerpoint to pdf")),
        ToolAlias("TEXT", "Text to PDF", listOf("text to pdf", "txt to pdf")),
        ToolAlias("HTML", "HTML to PDF", listOf("html to pdf", "web to pdf")),
        ToolAlias("JPG", "PDF to JPG", listOf("pdf to jpg", "pdf to image", "pdf to photo", "pdf se photo", "export image")),
        ToolAlias("DOCX", "PDF to Word", listOf("pdf to word", "pdf to doc", "pdf to docx")),
        ToolAlias("XLSX", "PDF to Excel", listOf("pdf to excel", "pdf to sheet", "pdf to xlsx")),
        ToolAlias("PPTX", "PDF to Slides", listOf("pdf to ppt", "pdf to slides", "pdf to powerpoint")),
        ToolAlias("TEXT_EXPORT", "PDF to Text", listOf("pdf to text", "pdf to txt", "extract text")),
        ToolAlias("MARKDOWN", "PDF to Markdown", listOf("pdf to markdown", "pdf to md")),
        ToolAlias("ARCHIVE", "Archive PDF", listOf("archive", "pdf/a")),
        ToolAlias("NUMBER", "Page numbers", listOf("page number", "number pages", "numbering")),
        ToolAlias("WATERMARK", "Watermark", listOf("watermark", "stamp", "mohar")),
        ToolAlias("ADD_TEXT", "Add text", listOf("add text", "write on pdf", "likho")),
        ToolAlias("CROP", "Crop PDF", listOf("crop", "trim", "kaat", "काट")),
        ToolAlias("FORM", "Fill form", listOf("fill form", "form bhar", "form fill")),
        ToolAlias("ADD_FIELD", "Add field", listOf("add field", "text field")),
        ToolAlias("PROTECT", "Protect PDF", listOf("protect", "lock pdf", "password laga", "encrypt", "पासवर्ड", "लॉक")),
        ToolAlias("UNLOCK", "Unlock PDF", listOf("unlock", "remove password", "password hata", "kholo pdf", "अनलॉक")),
        ToolAlias("SIGN", "Sign PDF", listOf("sign pdf", "signature laga", "hastakshar", "sign", "हस्ताक्षर")),
        ToolAlias("REDACT", "Redact PDF", listOf("redact", "blackout", "hide text", "chhupa")),
        ToolAlias("COMPARE", "Compare PDFs", listOf("compare text", "compare", "diff", "antar", "tulna")),
        ToolAlias("VISUAL_COMPARE", "Visual compare", listOf("visual compare", "side by side")),
        ToolAlias("WORKFLOW", "Workflow", listOf("workflow", "batch", "pipeline")),
        ToolAlias("REPAIR", "Repair PDF", listOf("repair", "fix pdf", "theek karo", "corrupt")),
        ToolAlias("OCR", "OCR", listOf("ocr", "searchable", "read scan", "text pehchan")),
        ToolAlias("SUMMARY", "Summarize PDF", listOf("summary", "summarize", "saar", "short mein", "सारांश")),
        ToolAlias("TRANSLATE", "Translate PDF", listOf("translate", "anuvad", "hindi mein", "english mein", "अनुवाद")),
    )

    fun examplePrompts(hindi: Boolean): List<String> = if (hindi) listOf(
        "ये PDF 100 KB से नीचे कर दो",
        "फ़ोटो रिसाइज़ करके भेज दो",
        "कल सुबह 9 बजे याद दिलाना",
    ) else listOf(
        "Compress this PDF under 100 KB",
        "Resize photo and send via OneSend",
        "Remind me tomorrow at 9 AM",
    )

    fun systemPromptForLocalLlm(): String = """
        You are Kaju, the offline assistant inside One App (PDF, Gallery, Notes, Reminders, OneSend).
        Respond ONLY with a single JSON object matching:
        {"type":"NAVIGATE_TAB|OPEN_FEATURE|OPEN_TOOL|SEARCH_ALL|CREATE_NOTE|CREATE_REMINDER|SET_THEME|SET_LANGUAGE|PIN_TOOL|UNPIN_TOOL|CLEAR_CACHE|HELP","target":"","query":"","text":"","targetKb":null,"rotationDegrees":null,"dueMinutesFromNow":null,"message":""}
        Valid tabs: home, library, gallery, tools, settings.
        Valid features: notes, reminders, bookmarks, private_vault, form_resize, form_pack, onesend_send, onesend_receive.
        Valid themes: DARK, LIGHT, FOLLOW_SYSTEM. Valid languages: ENGLISH, HINDI.
        Valid tool IDs: ${toolAliases.joinToString(",") { it.id }}.
        Never invent passwords, filenames, or external URLs.
    """.trimIndent()

    fun parseLlmResponse(
        rawJson: String,
        sourceInput: String,
        nowEpochMs: Long,
        hindiUi: Boolean = false,
    ): KajuPlan? {
        val start = rawJson.indexOf('{')
        val end = rawJson.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { json.parseToJsonElement(rawJson.substring(start, end + 1)).jsonObject }.getOrNull()
            ?: return null
        val typeName = obj["type"]?.jsonPrimitive?.content?.uppercase() ?: return null
        val type = KajuActionType.entries.firstOrNull { it.name == typeName } ?: return null
        val target = obj["target"]?.jsonPrimitive?.content.orEmpty()
        val query = obj["query"]?.jsonPrimitive?.content.orEmpty()
        val text = obj["text"]?.jsonPrimitive?.content.orEmpty()
        val targetKb = obj["targetKb"]?.jsonPrimitive?.intOrNull?.takeIf { it in 10..50_000 }
        val rotation = obj["rotationDegrees"]?.jsonPrimitive?.intOrNull?.takeIf { it in listOf(90, 180, 270) }
        val dueMinutes = obj["dueMinutesFromNow"]?.jsonPrimitive?.longOrNull?.takeIf { it in 1..525_600 }
        val message = obj["message"]?.jsonPrimitive?.content.orEmpty()
        val requiresConfirm = type == KajuActionType.CLEAR_CACHE ||
            (type == KajuActionType.OPEN_FEATURE && target == "private_vault")
        val action = KajuAction(
            type = type,
            target = target,
            query = query,
            text = text,
            targetKb = targetKb,
            rotationDegrees = rotation,
            dueAtMillis = dueMinutes?.let { nowEpochMs + it * 60_000L },
            useRecentPdf = type == KajuActionType.OPEN_TOOL && target == "COMPRESS",
            requiresConfirmation = requiresConfirm,
            message = message.ifBlank { defaultReply(type, target, hindiUi) },
        )
        return KajuPlan(sourceInput = sourceInput, action = action, engine = "local_llm")
    }

    fun plan(
        input: String,
        nowEpochMs: Long,
        timezoneOffsetMinutes: Int = 330,
        hindiUi: Boolean = false,
    ): KajuPlan {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return KajuPlan(
                sourceInput = trimmed,
                action = KajuAction(
                    type = KajuActionType.HELP,
                    message = if (hindiUi) "बोलिए या लिखिए — मैं PDF टूल, फ़ाइलें, गैलरी, OneSend, नोट्स, रिमाइंडर और सेटिंग्स संभाल सकती हूँ।"
                    else "Speak or type anything — I can run PDF tools, browse files and gallery, send via OneSend, search, create notes or reminders, and change settings.",
                ),
            )
        }
        val lower = trimmed.lowercase()

        // 1. Help / greeting
        if (containsAny(lower, "what can you do", "help", "kya kar sakti", "kya kar sakte", "madad", "मदद", "क्या कर सकती")) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.HELP,
                    message = if (hindiUi) "मैं यह सब कर सकती हूँ: PDF कंप्रेस/मर्ज/स्कैन/कन्वर्ट, फ़ोटो रिसाइज़ और फ़ॉर्म पैक, OneSend से भेजना/पाना, फ़ाइलें व नोट्स खोजना, रिमाइंडर बनाना, और थीम/भाषा बदलना।"
                    else "I can compress, merge, scan, or convert PDFs, resize photos, build Form Packs, send or receive via OneSend, search files and notes, set reminders, and change theme or language.",
                ),
            )
        }

        // 2. Settings: Clear cache (confirmation required!)
        if (containsAny(lower, "clear cache", "cache clear", "cache saaf", "clean cache", "storage clean", "कैश साफ़", "कैश साफ")) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    type = KajuActionType.CLEAR_CACHE,
                    requiresConfirmation = true,
                    message = if (hindiUi) "क्या अस्थायी कैश फ़ाइलें हटा दूँ? आपके दस्तावेज़ सुरक्षित रहेंगे।"
                    else "Clear temporary cache files? Your saved documents will not be affected.",
                ),
            )
        }

        // 3. Settings: Theme change
        if (containsAny(lower, "dark mode", "dark theme", "night mode", "डार्क मोड", "डार्क थीम", "andhera")) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.SET_THEME,
                    target = "DARK",
                    message = if (hindiUi) "डार्क थीम चालू कर दी गई।" else "Switched to Dark mode.",
                ),
            )
        }
        if (containsAny(lower, "light mode", "light theme", "bright mode", "लाइट मोड", "लाइट थीम", "safed theme")) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.SET_THEME,
                    target = "LIGHT",
                    message = if (hindiUi) "लाइट थीम चालू कर दी गई।" else "Switched to Light mode.",
                ),
            )
        }
        if (containsAny(lower, "system theme", "auto theme", "default theme", "सिस्टम थीम")) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.SET_THEME,
                    target = "FOLLOW_SYSTEM",
                    message = if (hindiUi) "सिस्टम थीम चालू कर दी गई।" else "Theme set to follow system.",
                ),
            )
        }

        // 4. Settings: Language change
        val wantsHindi = containsAny(lower, "hindi", "हिंदी", "हिन्दी") &&
            containsAny(lower, "language", "bhasha", "set", "switch", "lagao", "karo", "change", "करो", "लगाओ", "भाषा")
        if (wantsHindi) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.SET_LANGUAGE,
                    target = "HINDI",
                    message = "भाषा हिंदी कर दी गई।",
                ),
            )
        }
        val wantsEnglish = containsAny(lower, "english", "angrezi", "अंग्रेज़ी", "अंग्रेजी") &&
            containsAny(lower, "language", "bhasha", "set", "switch", "lagao", "karo", "change", "करो", "लगाओ", "भाषा")
        if (wantsEnglish) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.SET_LANGUAGE,
                    target = "ENGLISH",
                    message = "Language switched to English.",
                ),
            )
        }

        // 5. Reminders (EN / HI / Hinglish with relative date/time)
        if (containsAny(lower, "remind", "yaad dila", "yaad dilana", "alarm", "रिमाइंडर", "याद दिला", "याद दिलाना")) {
            val due = parseReminderTime(lower, nowEpochMs, timezoneOffsetMinutes)
                ?: (nowEpochMs + 3_600_000L)
            val cleanedTitle = cleanReminderTitle(trimmed)
                .ifBlank { if (hindiUi) "याद रखें" else "Follow up" }
            return KajuPlan(
                trimmed,
                KajuAction(
                    type = KajuActionType.CREATE_REMINDER,
                    text = cleanedTitle,
                    dueAtMillis = due,
                    message = if (hindiUi) "रिमाइंडर सेट कर दिया: $cleanedTitle"
                    else "Reminder set: $cleanedTitle",
                ),
            )
        }

        // 6. Create Note
        if (containsAny(lower, "create note", "new note", "write note", "save note", "make a note", "note banao", "note likho", "note save", "नोट बनाओ", "नोट लिखो")) {
            val noteBody = cleanNoteBody(trimmed)
            return KajuPlan(
                trimmed,
                KajuAction(
                    type = if (noteBody.isBlank()) KajuActionType.OPEN_FEATURE else KajuActionType.CREATE_NOTE,
                    target = "notes",
                    text = noteBody,
                    message = if (noteBody.isBlank()) {
                        if (hindiUi) "नोट्स खोल रही हूँ।" else "Opening Notes."
                    } else {
                        if (hindiUi) "नोट सहेज दिया।" else "Saved your note."
                    },
                ),
            )
        }

        // 7. Pin / Unpin any tool
        if (lower.startsWith("unpin ") || containsAny(lower, "unpin ", "pin hata", "अनपिन")) {
            val matched = findTool(lower)
            if (matched != null) {
                return KajuPlan(
                    trimmed,
                    KajuAction(
                        KajuActionType.UNPIN_TOOL,
                        target = matched.id,
                        message = if (hindiUi) "${matched.label} को अनपिन कर दिया।" else "Unpinned ${matched.label}.",
                    ),
                )
            }
        }
        if (lower.startsWith("pin ") || containsAny(lower, "pin karo", "pin kar", "पिन करो")) {
            val matched = findTool(lower)
            if (matched != null) {
                return KajuPlan(
                    trimmed,
                    KajuAction(
                        KajuActionType.PIN_TOOL,
                        target = matched.id,
                        message = if (hindiUi) "${matched.label} को पिन कर दिया।" else "Pinned ${matched.label}.",
                    ),
                )
            }
        }

        // 8. Compound: Resize photo + send via OneSend
        val wantsResize = containsAny(lower, "resize", "photo resize", "signature resize", "रिसाइज़", "आकार बदल")
        val wantsSend = containsAny(lower, "send", "bhej", "onesend", "transfer", "wifi", "wi-fi", "भेज", "ट्रांसफर")
        val wantsReceive = containsAny(lower, "receive", "prapt", "lelo", "lene", "accept", "qr", "code", "रिसीव", "प्राप्त", "मंगा")
        if (wantsResize && wantsSend) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    type = KajuActionType.OPEN_FEATURE,
                    target = "form_resize",
                    targetKb = extractTargetKb(lower),
                    secondaryAction = KajuAction(
                        type = KajuActionType.OPEN_FEATURE,
                        target = "onesend_send",
                        message = if (hindiUi) "तैयार होने पर OneSend से भेजें।" else "Then send via OneSend.",
                    ),
                    message = if (hindiUi) "पहले फ़ोटो/हस्ताक्षर रिसाइज़ खोल रही हूँ — उसके बाद OneSend से भेज सकते हैं।"
                    else "Opening Photo & Signature Resize first — then send it straight via OneSend.",
                ),
            )
        }

        // 9. Form tools
        if (containsAny(lower, "form pack", "फ़ॉर्म पैक", "form zip", "bundle form")) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.OPEN_FEATURE,
                    target = "form_pack",
                    message = if (hindiUi) "फ़ॉर्म पैक खोल रही हूँ।" else "Opening Form Pack.",
                ),
            )
        }
        if (wantsResize) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.OPEN_FEATURE,
                    target = "form_resize",
                    targetKb = extractTargetKb(lower),
                    message = if (hindiUi) "फ़ोटो और हस्ताक्षर रिसाइज़ खोल रही हूँ।" else "Opening Photo & Signature Resize.",
                ),
            )
        }

        // 10. OneSend file transfer
        if (wantsReceive) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.OPEN_FEATURE,
                    target = "onesend_receive",
                    message = if (hindiUi) "OneSend रिसीव मोड खोल रही हूँ।" else "Opening OneSend Receive mode.",
                ),
            )
        }
        if (wantsSend) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.OPEN_FEATURE,
                    target = "onesend_send",
                    useRecentPdf = containsAny(lower, "recent", "latest", "last", "ye pdf", "this pdf", "फाइल", "फ़ाइल"),
                    message = if (hindiUi) "OneSend खोल रही हूँ — Wi-Fi से तेज़ी से भेजें।" else "Opening OneSend to transfer over Wi-Fi.",
                ),
            )
        }

        // 11. Private Vault (explicit safety confirmation!)
        if (containsAny(lower, "private gallery", "private vault", "vault", "locked photo", "hidden photo", "प्राइवेट", "वॉल्ट", "तिजोरी")) {
            return KajuPlan(
                trimmed,
                KajuAction(
                    KajuActionType.OPEN_FEATURE,
                    target = "private_vault",
                    requiresConfirmation = true,
                    message = if (hindiUi) "प्राइवेट गैलरी खोलने पर डिवाइस लॉक (बायोमेट्रिक/PIN) माँगा जाएगा।"
                    else "Opening Private Gallery will require device authentication.",
                ),
            )
        }

        // 12. Tool matching (Compress with target KB, Merge, Split, OCR, etc.)
        val matchedTool = findTool(lower)
        if (matchedTool != null) {
            val kb = if (matchedTool.id == "COMPRESS") extractTargetKb(lower) else null
            val deg = if (matchedTool.id == "ROTATE") extractRotation(lower) else null
            val recent = containsAny(lower, "this pdf", "ye pdf", "ये pdf", "latest", "recent", "last") || kb != null
            val msg = when {
                matchedTool.id == "COMPRESS" && kb != null ->
                    if (hindiUi) "कंप्रेस खोल रही हूँ — लक्ष्य $kb KB।" else "Opening Compress with target $kb KB."
                else ->
                    if (hindiUi) "${matchedTool.label} खोल रही हूँ।" else "Opening ${matchedTool.label}."
            }
            return KajuPlan(
                trimmed,
                KajuAction(
                    type = KajuActionType.OPEN_TOOL,
                    target = matchedTool.id,
                    targetKb = kb,
                    rotationDegrees = deg,
                    useRecentPdf = recent,
                    message = msg,
                ),
            )
        }

        // 13. Navigation / browsing
        when {
            containsAny(lower, "bookmark", "saved file", "बुकमार्क") ->
                return KajuPlan(trimmed, KajuAction(KajuActionType.OPEN_FEATURE, target = "bookmarks", message = if (hindiUi) "बुकमार्क खोल रही हूँ।" else "Opening Bookmarks."))
            containsAny(lower, "notes", "note dikhao", "show note", "नोट्स") ->
                return KajuPlan(trimmed, KajuAction(KajuActionType.OPEN_FEATURE, target = "notes", message = if (hindiUi) "नोट्स खोल रही हूँ।" else "Opening Notes."))
            containsAny(lower, "reminder", "reminders", "tasks", "रिमाइंडर") ->
                return KajuPlan(trimmed, KajuAction(KajuActionType.OPEN_FEATURE, target = "reminders", message = if (hindiUi) "रिमाइंडर खोल रही हूँ।" else "Opening Reminders."))
            containsAny(lower, "gallery", "photos", "videos", "album", "गैलरी", "तस्वीरें", "फ़ोटो") ->
                return KajuPlan(trimmed, KajuAction(KajuActionType.NAVIGATE_TAB, target = "gallery", message = if (hindiUi) "गैलरी खोल रही हूँ।" else "Opening Gallery."))
            containsAny(lower, "library", "files", "documents", "browse", "फ़ाइलें", "लाइब्रेरी", "दस्तावेज़") && !isSearchIntent(lower) ->
                return KajuPlan(trimmed, KajuAction(KajuActionType.NAVIGATE_TAB, target = "library", message = if (hindiUi) "लाइब्रेरी खोल रही हूँ।" else "Opening Library."))
            containsAny(lower, "all tools", "tools", "टूल") && !isSearchIntent(lower) ->
                return KajuPlan(trimmed, KajuAction(KajuActionType.NAVIGATE_TAB, target = "tools", message = if (hindiUi) "टूल खोल रही हूँ।" else "Opening Tools."))
            containsAny(lower, "settings", "setting", "सेटिंग्स", "सेटिंग") ->
                return KajuPlan(trimmed, KajuAction(KajuActionType.NAVIGATE_TAB, target = "settings", message = if (hindiUi) "सेटिंग्स खोल रही हूँ।" else "Opening Settings."))
            containsAny(lower, "home", "होम", "ghar") ->
                return KajuPlan(trimmed, KajuAction(KajuActionType.NAVIGATE_TAB, target = "home", message = if (hindiUi) "होम पर जा रही हूँ।" else "Going to Home."))
        }

        // 14. Search everything (default intelligent fallback for queries!)
        val cleanedQuery = cleanSearchQuery(trimmed)
        return KajuPlan(
            trimmed,
            KajuAction(
                type = KajuActionType.SEARCH_ALL,
                query = cleanedQuery.ifBlank { trimmed },
                message = if (hindiUi) "“${cleanedQuery.ifBlank { trimmed }}” के लिए फ़ाइलें, नोट्स, रिमाइंडर और टूल खोज रही हूँ…"
                else "Searching files, notes, reminders, and tools for “${cleanedQuery.ifBlank { trimmed }}”…",
            ),
        )
    }

    private fun defaultReply(type: KajuActionType, target: String, hindi: Boolean): String = when (type) {
        KajuActionType.NAVIGATE_TAB -> if (hindi) "$target खोल रही हूँ।" else "Opening $target."
        KajuActionType.OPEN_FEATURE -> if (hindi) "$target खोल रही हूँ।" else "Opening $target."
        KajuActionType.OPEN_TOOL -> if (hindi) "$target टूल खोल रही हूँ।" else "Opening $target."
        KajuActionType.SEARCH_ALL -> if (hindi) "खोज रही हूँ…" else "Searching…"
        KajuActionType.CREATE_NOTE -> if (hindi) "नोट सहेज दिया।" else "Saved your note."
        KajuActionType.CREATE_REMINDER -> if (hindi) "रिमाइंडर सेट कर दिया।" else "Reminder set."
        KajuActionType.SET_THEME -> if (hindi) "थीम बदल दी।" else "Updated theme."
        KajuActionType.SET_LANGUAGE -> if (hindi) "भाषा बदल दी।" else "Updated language."
        KajuActionType.PIN_TOOL -> if (hindi) "टूल पिन कर दिया।" else "Pinned tool."
        KajuActionType.UNPIN_TOOL -> if (hindi) "टूल अनपिन कर दिया।" else "Unpinned tool."
        KajuActionType.CLEAR_CACHE -> if (hindi) "क्या कैश साफ़ कर दूँ?" else "Clear temporary cache?"
        KajuActionType.HELP, KajuActionType.UNKNOWN -> if (hindi) "बताइए मैं क्या करूँ।" else "Tell me what you'd like to do."
    }

    private fun findTool(lower: String): ToolAlias? {
        var best: ToolAlias? = null
        var bestLen = 0
        for (tool in toolAliases) {
            for (alias in tool.aliases) {
                if (lower.contains(alias) && alias.length > bestLen) {
                    best = tool
                    bestLen = alias.length
                }
            }
        }
        return best
    }

    private fun containsAny(lower: String, vararg phrases: String): Boolean =
        phrases.any { lower.contains(it) }

    private fun isSearchIntent(lower: String): Boolean =
        containsAny(lower, "search", "find", "dhoond", "dhund", "khoj", "look for", "where is", "खोज", "ढूंढ", "ढूँढ")

    internal fun extractTargetKb(lower: String): Int? {
        val mb = Regex("""(\d+(?:\.\d+)?)\s*mb""").find(lower)
        if (mb != null) {
            val valMb = mb.groupValues[1].toDoubleOrNull()
            if (valMb != null && valMb in 0.05..50.0) return (valMb * 1000).toInt()
        }
        val kb = Regex("""(\d{2,5})\s*(?:kb|k\b|केबी)""").find(lower)
        if (kb != null) {
            return kb.groupValues[1].toIntOrNull()?.takeIf { it in 10..50_000 }
        }
        val under = Regex("""(?:under|below|neeche|se kam|कम|नीचे)\s*(\d{2,5})""").find(lower)
        if (under != null) return under.groupValues[1].toIntOrNull()?.takeIf { it in 10..50_000 }
        return null
    }

    private fun extractRotation(lower: String): Int? = when {
        lower.contains("270") || lower.contains("left") || lower.contains("ulta") -> 270
        lower.contains("180") -> 180
        lower.contains("90") || lower.contains("right") -> 90
        else -> null
    }

    internal fun parseReminderTime(lower: String, nowEpochMs: Long, offsetMinutes: Int): Long? {
        val minAfter = Regex("""(?:in\s+)?(\d{1,3})\s*(?:min|mins|minute|minutes|मिनट)\s*(?:baad|later|में)?""").find(lower)
        if (minAfter != null) {
            val mins = minAfter.groupValues[1].toLongOrNull()
            if (mins != null && mins in 1..1440) return nowEpochMs + mins * 60_000L
        }
        val hrAfter = Regex("""(?:in\s+)?(\d{1,2})\s*(?:hr|hrs|hour|hours|ghante|घंटे)\s*(?:baad|later|में)?""").find(lower)
        if (hrAfter != null) {
            val hrs = hrAfter.groupValues[1].toLongOrNull()
            if (hrs != null && hrs in 1..168) return nowEpochMs + hrs * 3_600_000L
        }
        val zone = offsetZone(offsetMinutes)
        val nowLocal = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(zone)
        val isTomorrow = containsAny(lower, "tomorrow", "kal", "कल")
        val targetDate = if (isTomorrow) nowLocal.date.plus(1, DateTimeUnit.DAY) else nowLocal.date

        val clock = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje|बजे)?""").findAll(lower)
            .firstOrNull { match ->
                val hour = match.groupValues[1].toIntOrNull() ?: return@firstOrNull false
                hour in 1..23 && (match.groupValues[3].isNotEmpty() || match.groupValues[2].isNotEmpty())
            } ?: return null
        var hour = clock.groupValues[1].toInt()
        val minute = clock.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val suffix = clock.groupValues[3]
        when {
            suffix == "pm" && hour < 12 -> hour += 12
            suffix == "am" && hour == 12 -> hour = 0
            containsAny(lower, "shaam", "sham", "evening", "raat", "night", "शाम", "रात") && hour in 1..11 -> hour += 12
            containsAny(lower, "dopahar", "afternoon", "दोपहर") && hour in 1..6 -> hour += 12
        }
        val candidate = LocalDateTime(targetDate, LocalTime(hour.coerceIn(0, 23), minute)).toInstant(zone).toEpochMilliseconds()
        return if (!isTomorrow && candidate <= nowEpochMs) {
            LocalDateTime(targetDate.plus(1, DateTimeUnit.DAY), LocalTime(hour.coerceIn(0, 23), minute)).toInstant(zone).toEpochMilliseconds()
        } else candidate
    }

    private fun offsetZone(offsetMinutes: Int): TimeZone {
        if (offsetMinutes == 0) return TimeZone.UTC
        val sign = if (offsetMinutes > 0) "+" else "-"
        val abs = kotlin.math.abs(offsetMinutes)
        val hh = (abs / 60).toString().padStart(2, '0')
        val mm = (abs % 60).toString().padStart(2, '0')
        return TimeZone.of("UTC$sign$hh:$mm")
    }

    private fun cleanReminderTitle(raw: String): String {
        var text = raw
        val prefixes = listOf(
            "remind me to", "remind me", "set reminder for", "set a reminder to", "reminder for",
            "yaad dilana", "yaad dila do", "yaad dila", "याद दिलाना", "याद दिला दो",
        )
        for (p in prefixes) {
            val isAscii = p.all { it.code < 128 }
            val pattern = if (isAscii) "\\b${Regex.escape(p)}\\b" else Regex.escape(p)
            text = text.replace(Regex(pattern, RegexOption.IGNORE_CASE), " ")
        }
        text = text.replace(Regex("""\b(tomorrow|kal|aaj|today|subah|shaam|raat|morning|evening|night|at|in|baad|am|pm|baje|to|for)\b""", RegexOption.IGNORE_CASE), " ")
        text = text.replace(Regex("""(कल|आज|सुबह|शाम|रात|बजे)"""), " ")
        text = text.replace(Regex("""\d{1,2}(:\d{2})?"""), " ")
        return text.replace(Regex("""\s+"""), " ").trim(' ', ':', '-', ',', '.')
    }

    private fun cleanNoteBody(raw: String): String {
        val markers = listOf("create note", "new note", "write note", "save note", "make a note", "note banao", "note likho", "note save", "नोट बनाओ", "नोट लिखो")
        var text = raw
        for (m in markers) {
            val idx = text.lowercase().indexOf(m)
            if (idx >= 0) {
                text = text.removeRange(idx, idx + m.length)
                break
            }
        }
        return text.trim(' ', ':', '-', ',', '.')
    }

    private fun cleanSearchQuery(raw: String): String {
        val markers = listOf(
            "search for", "search files for", "search", "find file", "find", "look for", "where is",
            "dhoondo", "dhundo", "dhoond", "khojo", "khoj", "dikhao", "show me",
            "खोजो", "खोज", "ढूंढो", "ढूँढो",
        )
        var text = raw
        for (m in markers) {
            val isAscii = m.all { it.code < 128 }
            val pattern = if (isAscii) "\\b${Regex.escape(m)}\\b" else Regex.escape(m)
            text = text.replace(Regex(pattern, RegexOption.IGNORE_CASE), " ")
        }
        return text.replace(Regex("""\s+"""), " ").trim(' ', ':', '-', ',', '.')
    }
}
