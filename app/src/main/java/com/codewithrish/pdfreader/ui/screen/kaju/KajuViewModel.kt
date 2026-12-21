package com.codewithrish.pdfreader.ui.screen.kaju

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.core.data.repository.UserDataRepository
import com.codewithrish.pdfreader.core.model.AppLanguage
import com.codewithrish.pdfreader.core.model.DarkThemeConfig
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.model.room.toDocument
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.ui.screen.workflows.WorkflowCommand
import com.codewithrish.pdfreader.ui.screen.workflows.parseWorkflowCommand
import com.codewithrish.pdfreader.multiplatform.KajuAction
import com.codewithrish.pdfreader.multiplatform.KajuActionType
import com.codewithrish.pdfreader.multiplatform.KajuLocalLlmConfig
import com.codewithrish.pdfreader.multiplatform.KajuPlan
import com.codewithrish.pdfreader.multiplatform.KajuPlanner
import com.codewithrish.pdfreader.ui.screen.notes.Note
import com.codewithrish.pdfreader.ui.screen.notes.NoteLocation
import com.codewithrish.pdfreader.ui.screen.notes.NotesStore
import com.codewithrish.pdfreader.ui.screen.reminders.Reminder
import com.codewithrish.pdfreader.ui.screen.reminders.ReminderRepository
import com.codewithrish.pdfreader.ui.screen.tools.readToolPins
import com.codewithrish.pdfreader.ui.screen.tools.toggleToolPin
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal sealed interface KajuSearchHit {
    val label: String
    val subtitle: String

    data class FileHit(val document: Document) : KajuSearchHit {
        override val label: String get() = document.name
        override val subtitle: String get() = document.mimeType
    }

    data class NoteHit(val note: Note) : KajuSearchHit {
        override val label: String get() = note.displayTitle
        override val subtitle: String get() = note.body.lineSequence().firstOrNull().orEmpty().take(72)
    }

    data class ReminderHit(val reminder: Reminder) : KajuSearchHit {
        override val label: String get() = reminder.title
        override val subtitle: String get() = reminder.details.take(72)
    }

    data class ToolHit(val tool: PdfTool) : KajuSearchHit {
        override val label: String get() = tool.label
        override val subtitle: String get() = tool.group.name.lowercase().replaceFirstChar(Char::uppercase)
    }
}

internal sealed interface KajuNavEffect {
    data class Tab(val tab: String) : KajuNavEffect
    data class Feature(val feature: String, val uris: List<Uri> = emptyList()) : KajuNavEffect
    data class OpenTool(val tool: PdfTool, val sourceUri: Uri? = null) : KajuNavEffect
    data class OpenDocument(val document: Document) : KajuNavEffect
    data class OpenNote(val noteId: String) : KajuNavEffect
    data class OpenReminder(val reminderId: String) : KajuNavEffect
    data class Workflows(val command: WorkflowCommand) : KajuNavEffect
}

internal data class KajuUiState(
    val input: String = "",
    val busy: Boolean = false,
    val statusMessage: String = "",
    val activePlan: KajuPlan? = null,
    val pendingConfirmation: KajuAction? = null,
    val nextStep: KajuAction? = null,
    val searchHits: List<KajuSearchHit> = emptyList(),
    val searchExecuted: Boolean = false,
    val llmConfig: KajuLocalLlmConfig = KajuLocalLlmConfig(),
    val showEngineSettings: Boolean = false,
    val lastEngine: String = "offline",
    val navEffect: KajuNavEffect? = null,
)

@HiltViewModel
internal class KajuViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documents: DocumentsRepository,
    private val notesStore: NotesStore,
    private val reminders: ReminderRepository,
    private val userData: UserDataRepository,
) : ViewModel() {
    private val prefs = context.getSharedPreferences("kaju_settings", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(KajuUiState(llmConfig = loadLlmConfig()))
    val state: StateFlow<KajuUiState> = _state.asStateFlow()

    fun updateInput(value: String) {
        _state.value = _state.value.copy(input = value)
    }

    fun toggleEngineSettings() {
        _state.value = _state.value.copy(showEngineSettings = !_state.value.showEngineSettings)
    }

    fun saveLlmConfig(config: KajuLocalLlmConfig) {
        val normalized = config.copy(
            baseUrl = config.baseUrl.trim().trimEnd('/'),
            model = config.model.trim().ifBlank { KajuLocalLlmConfig.DEFAULT_LOCAL_LLM_MODEL },
        )
        prefs.edit().putString("llm_config", json.encodeToString(normalized)).apply()
        _state.value = _state.value.copy(llmConfig = normalized, showEngineSettings = false)
    }

    fun consumeNavEffect() {
        _state.value = _state.value.copy(navEffect = null)
    }

    fun dismissConfirmation() {
        _state.value = _state.value.copy(pendingConfirmation = null, statusMessage = "")
    }

    fun submit(rawInput: String, hindiUi: Boolean) {
        val text = rawInput.trim()
        if (text.isEmpty() || _state.value.busy) return
        val workflow = parseWorkflowCommand(text)
        if (workflow != null) {
            val invalid = workflow == WorkflowCommand.Invalid
            _state.value = _state.value.copy(
                input = text,
                activePlan = null,
                searchHits = emptyList(),
                searchExecuted = false,
                pendingConfirmation = null,
                nextStep = null,
                navEffect = if (invalid) null else KajuNavEffect.Workflows(workflow),
                statusMessage = if (invalid) context.getString(R.string.workflow_command_help) else "",
            )
            return
        }
        _state.value = _state.value.copy(
            input = text,
            busy = true,
            searchHits = emptyList(),
            searchExecuted = false,
            pendingConfirmation = null,
            nextStep = null,
        )
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val offsetMinutes = TimeZone.getDefault().getOffset(now) / 60_000
            val llmPlan = if (_state.value.llmConfig.enabled) {
                tryLocalLlm(_state.value.llmConfig, text, now, hindiUi)
            } else null
            val plan = llmPlan ?: KajuPlanner.plan(text, now, offsetMinutes, hindiUi)
            _state.value = _state.value.copy(
                busy = false,
                activePlan = plan,
                lastEngine = plan.engine,
                statusMessage = plan.action.message,
            )
            if (plan.action.requiresConfirmation) {
                _state.value = _state.value.copy(pendingConfirmation = plan.action)
            } else {
                executeAction(plan.action, hindiUi)
            }
        }
    }

    fun confirmPending(hindiUi: Boolean) {
        val action = _state.value.pendingConfirmation ?: return
        _state.value = _state.value.copy(pendingConfirmation = null)
        viewModelScope.launch { executeAction(action.copy(requiresConfirmation = false), hindiUi) }
    }

    fun runNextStep(hindiUi: Boolean) {
        val next = _state.value.nextStep ?: return
        _state.value = _state.value.copy(nextStep = null)
        viewModelScope.launch { executeAction(next, hindiUi) }
    }

    private suspend fun executeAction(action: KajuAction, hindiUi: Boolean) {
        when (action.type) {
            KajuActionType.NAVIGATE_TAB -> {
                _state.value = _state.value.copy(navEffect = KajuNavEffect.Tab(action.target))
            }
            KajuActionType.OPEN_FEATURE -> {
                val uris = if (action.target == "onesend_send" && action.useRecentPdf) {
                    latestPdfUri()?.let(::listOf).orEmpty()
                } else emptyList()
                _state.value = _state.value.copy(
                    navEffect = KajuNavEffect.Feature(action.target, uris),
                    nextStep = action.secondaryAction,
                )
            }
            KajuActionType.OPEN_TOOL -> {
                val tool = PdfTool.entries.firstOrNull { it.name == action.target } ?: return
                val source = if (action.useRecentPdf) latestPdfUri() else null
                val note = if (tool == PdfTool.COMPRESS && action.targetKb != null) {
                    if (hindiUi) "${action.message} (लक्ष्य: ${action.targetKb} KB)"
                    else "${action.message} (Target: ${action.targetKb} KB)"
                } else action.message
                _state.value = _state.value.copy(
                    statusMessage = note,
                    navEffect = KajuNavEffect.OpenTool(tool, source),
                )
            }
            KajuActionType.SEARCH_ALL -> {
                val hits = withContext(Dispatchers.IO) { searchEverything(action.query) }
                _state.value = _state.value.copy(
                    searchHits = hits,
                    searchExecuted = true,
                    statusMessage = if (hits.isEmpty()) {
                        if (hindiUi) "“${action.query}” से मिलती हुई कोई फ़ाइल नहीं मिली।"
                        else "No matching files, notes, reminders, or tools for “${action.query}”."
                    } else {
                        if (hindiUi) "${hits.size} परिणाम मिले — खोलने के लिए टैप करें।"
                        else "Found ${hits.size} matching items — tap to open."
                    },
                )
            }
            KajuActionType.CREATE_NOTE -> {
                val note = Note(
                    id = UUID.randomUUID().toString(),
                    title = action.text.lineSequence().firstOrNull()?.take(48).orEmpty(),
                    body = action.text,
                )
                withContext(Dispatchers.IO) {
                    runCatching { notesStore.save(note) }.onFailure { NonFatal.report("kaju_note_save", it) }
                }
                _state.value = _state.value.copy(
                    statusMessage = if (hindiUi) "नोट सहेज दिया: ${note.displayTitle}" else "Saved note: ${note.displayTitle}",
                    searchHits = listOf(KajuSearchHit.NoteHit(note)),
                )
            }
            KajuActionType.CREATE_REMINDER -> {
                val reminder = Reminder(
                    title = action.text.ifBlank { if (hindiUi) "याद रखें" else "Reminder" },
                    dueAt = action.dueAtMillis,
                )
                runCatching { reminders.save(reminder) }.onFailure { NonFatal.report("kaju_reminder_save", it) }
                _state.value = _state.value.copy(
                    statusMessage = action.message,
                    searchHits = listOf(KajuSearchHit.ReminderHit(reminder)),
                )
            }
            KajuActionType.SET_THEME -> {
                val cfg = when (action.target.uppercase()) {
                    "DARK" -> DarkThemeConfig.DARK
                    "LIGHT" -> DarkThemeConfig.LIGHT
                    else -> DarkThemeConfig.FOLLOW_SYSTEM
                }
                userData.setDarkThemeConfig(cfg)
            }
            KajuActionType.SET_LANGUAGE -> {
                val lang = if (action.target.equals("HINDI", ignoreCase = true)) AppLanguage.HINDI else AppLanguage.ENGLISH
                userData.setAppLanguage(lang)
            }
            KajuActionType.PIN_TOOL, KajuActionType.UNPIN_TOOL -> {
                val tool = PdfTool.entries.firstOrNull { it.name == action.target } ?: return
                val toolPrefs = context.getSharedPreferences("tool_shortcuts", Context.MODE_PRIVATE)
                val current = readToolPins(toolPrefs.getString("pinned", null))
                val updated = when {
                    action.type == KajuActionType.PIN_TOOL && tool !in current -> toggleToolPin(current, tool)
                    action.type == KajuActionType.UNPIN_TOOL && tool in current -> toggleToolPin(current, tool)
                    else -> current
                }
                toolPrefs.edit().putString("pinned", updated.joinToString(",") { it.name }).apply()
            }
            KajuActionType.CLEAR_CACHE -> {
                withContext(Dispatchers.IO) {
                    context.cacheDir?.listFiles()?.forEach { child: File ->
                        runCatching { child.deleteRecursively() }
                    }
                }
                _state.value = _state.value.copy(
                    statusMessage = if (hindiUi) "अस्थायी कैश साफ़ कर दिया।" else "Temporary cache cleared.",
                )
            }
            KajuActionType.HELP, KajuActionType.UNKNOWN -> Unit
        }
    }

    private suspend fun latestPdfUri(): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            documents.getAllDocumentsWithoutFlow()
                .filterNotNull()
                .filter { it.mimeType == "application/pdf" && !it.uri.isNullOrBlank() }
                .maxByOrNull { it.dateTime ?: 0L }
                ?.uri
                ?.let(Uri::parse)
        }.getOrNull()
    }

    private suspend fun searchEverything(term: String): List<KajuSearchHit> {
        val clean = term.trim()
        if (clean.isEmpty()) return emptyList()
        val toolHits = PdfTool.entries
            .filter { it.label.contains(clean, true) || it.description.contains(clean, true) }
            .take(4)
            .map { KajuSearchHit.ToolHit(it) }
        val fileHits = runCatching {
            documents.searchByName("%$clean%").first()
                .orEmpty()
                .filterNotNull()
                .filter { it.name?.contains(clean, true) == true }
                .take(6)
                .map { KajuSearchHit.FileHit(it.toDocument()) }
        }.getOrDefault(emptyList())
        val noteHits = runCatching {
            notesStore.load()
                .filter { it.location == NoteLocation.ACTIVE && it.matches(clean) }
                .take(4)
                .map { KajuSearchHit.NoteHit(it) }
        }.getOrDefault(emptyList())
        val reminderHits = runCatching {
            reminders.data.first().reminders
                .filter { it.active && it.matches(clean) }
                .take(4)
                .map { KajuSearchHit.ReminderHit(it) }
        }.getOrDefault(emptyList())
        return toolHits + fileHits + noteHits + reminderHits
    }

    private suspend fun tryLocalLlm(
        config: KajuLocalLlmConfig,
        userText: String,
        nowMs: Long,
        hindiUi: Boolean,
    ): KajuPlan? = withContext(Dispatchers.IO) {
        try {
            val endpoint = "${config.baseUrl.trimEnd('/')}/chat/completions"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = buildJsonObject {
                put("model", config.model)
                put("temperature", 0.0)
                put(
                    "messages",
                    buildJsonArray {
                        add(buildJsonObject {
                            put("role", "system")
                            put("content", KajuPlanner.systemPromptForLocalLlm())
                        })
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", userText)
                        })
                    },
                )
            }.toString()
            conn.outputStream.use { it.write(payload.encodeToByteArray()) }
            if (conn.responseCode !in 200..299) return@withContext null
            val responseText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = json.parseToJsonElement(responseText).jsonObject
            val content = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.content ?: return@withContext null
            KajuPlanner.parseLlmResponse(content, userText, nowMs, hindiUi)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            NonFatal.report("kaju_local_llm", error)
            null
        }
    }

    private fun loadLlmConfig(): KajuLocalLlmConfig {
        val raw = prefs.getString("llm_config", null) ?: return KajuLocalLlmConfig()
        return runCatching { json.decodeFromString<KajuLocalLlmConfig>(raw) }.getOrDefault(KajuLocalLlmConfig())
    }
}
