package com.antigravity.mobile.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.mobile.data.AppMode
import com.antigravity.mobile.data.AppSettings
import com.antigravity.mobile.data.AttachedFile
import com.antigravity.mobile.data.BridgeFileEntry
import com.antigravity.mobile.data.ChatMessage
import com.antigravity.mobile.data.ChatSession
import com.antigravity.mobile.data.ExpertMode
import com.antigravity.mobile.data.GeminiModelOption
import com.antigravity.mobile.data.GeminiModels
import com.antigravity.mobile.data.LlmProvider
import com.antigravity.mobile.data.LocalStorage
import com.antigravity.mobile.data.MacBridgeClient
import com.antigravity.mobile.data.MessageRole
import com.antigravity.mobile.data.MultiLlmClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

data class MainUiState(
    val sessions: List<ChatSession> = emptyList(),
    val activeSessionId: String? = null,
    val macSessions: List<ChatSession> = emptyList(),
    val activeMacSessionId: String? = null,
    val settings: AppSettings = AppSettings(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val pendingImageBase64: String? = null,
    val pendingFile: AttachedFile? = null,
    val sharedDraftText: String? = null,
    val connectionTestStatus: String? = null,
    val isTestingConnection: Boolean = false,
    val availableModels: List<GeminiModelOption> = GeminiModels.options,
    val explorerPath: String? = null,
    val explorerEntries: List<BridgeFileEntry> = emptyList(),
    val isExplorerLoading: Boolean = false
) {
    val isMacMode: Boolean
        get() = settings.appMode == AppMode.MAC_BRIDGE

    val displayedSessions: List<ChatSession>
        get() = if (isMacMode) macSessions else sessions

    val displayedActiveId: String?
        get() = if (isMacMode) activeMacSessionId else activeSessionId

    val activeSession: ChatSession?
        get() = if (isMacMode) {
            macSessions.firstOrNull { it.id == activeMacSessionId }
        } else {
            sessions.firstOrNull { it.id == activeSessionId }
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = LocalStorage(application)
    private val llmClient = MultiLlmClient()
    private val macBridge = MacBridgeClient()
    private var generationJob: Job? = null

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        val loadedSettings = storage.loadSettings()
        val loadedSessions = storage.loadSessions()
        if (loadedSessions.isEmpty()) {
            val initial = ChatSession(title = "Nueva revisión")
            storage.saveSessions(listOf(initial))
            _uiState.value = MainUiState(
                sessions = listOf(initial),
                activeSessionId = initial.id,
                settings = loadedSettings
            )
        } else {
            _uiState.value = MainUiState(
                sessions = loadedSessions,
                activeSessionId = loadedSessions.first().id,
                settings = loadedSettings
            )
        }
        if (loadedSettings.appMode == AppMode.MAC_BRIDGE &&
            loadedSettings.bridgeUrl.isNotBlank() &&
            loadedSettings.bridgeToken.isNotBlank()
        ) {
            refreshMacConversations()
        }
    }

    fun setSharedDraft(text: String) {
        if (text.isNotBlank()) {
            _uiState.update { it.copy(sharedDraftText = text) }
        }
    }

    fun consumeSharedDraft() {
        _uiState.update { it.copy(sharedDraftText = null) }
    }

    fun createNewSession() {
        stopGeneration()
        if (_uiState.value.isMacMode) {
            _uiState.update {
                it.copy(
                    activeMacSessionId = null,
                    errorMessage = null,
                    pendingImageBase64 = null
                )
            }
            return
        }
        val session = ChatSession(title = "Nueva revisión")
        val updated = listOf(session) + _uiState.value.sessions
        storage.saveSessions(updated)
        _uiState.update {
            it.copy(
                sessions = updated,
                activeSessionId = session.id,
                errorMessage = null,
                pendingImageBase64 = null
            )
        }
    }

    fun selectSession(sessionId: String) {
        if (_uiState.value.isMacMode) {
            stopGeneration()
            _uiState.update { it.copy(activeMacSessionId = sessionId, errorMessage = null) }
            loadMacConversationDetail(sessionId)
            return
        }
        if (_uiState.value.activeSessionId == sessionId) return
        stopGeneration()
        _uiState.update {
            it.copy(
                activeSessionId = sessionId,
                errorMessage = null
            )
        }
    }

    fun deleteSession(sessionId: String) {
        if (_uiState.value.activeSessionId == sessionId) {
            stopGeneration()
        }
        val remaining = _uiState.value.sessions.filterNot { it.id == sessionId }
        val finalSessions = if (remaining.isEmpty()) {
            listOf(ChatSession(title = "Nueva revisión"))
        } else {
            remaining
        }
        storage.saveSessions(finalSessions)
        val newActiveId = if (_uiState.value.activeSessionId == sessionId) {
            finalSessions.first().id
        } else {
            _uiState.value.activeSessionId
        }
        _uiState.update {
            it.copy(
                sessions = finalSessions,
                activeSessionId = newActiveId
            )
        }
    }

    fun updateSettings(settings: AppSettings) {
        val wasMac = _uiState.value.isMacMode
        storage.saveSettings(settings)
        _uiState.update {
            it.copy(
                settings = settings,
                errorMessage = null,
                connectionTestStatus = null
            )
        }
        if (settings.appMode == AppMode.MAC_BRIDGE &&
            (!wasMac || _uiState.value.macSessions.isEmpty()) &&
            settings.bridgeUrl.isNotBlank() &&
            settings.bridgeToken.isNotBlank()
        ) {
            refreshMacConversations()
        }
    }

    fun setAppMode(mode: AppMode) {
        stopGeneration()
        val updated = _uiState.value.settings.copy(appMode = mode)
        updateSettings(updated)
    }

    fun testBridgeConnection(url: String, token: String) {
        if (_uiState.value.isTestingConnection) return
        _uiState.update { it.copy(isTestingConnection = true, connectionTestStatus = null) }
        viewModelScope.launch {
            val result = macBridge.verifyBridge(url, token)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestStatus = result.fold(
                        onSuccess = { msg -> "OK: $msg" },
                        onFailure = { err -> "ERROR: ${err.message}" }
                    )
                )
            }
        }
    }

    fun refreshMacConversations() {
        val settings = _uiState.value.settings
        if (settings.bridgeUrl.isBlank() || settings.bridgeToken.isBlank()) return
        viewModelScope.launch {
            val res = macBridge.listConversations(settings.bridgeUrl, settings.bridgeToken)
            res.fold(
                onSuccess = { list ->
                    val currentActive = _uiState.value.activeMacSessionId
                    val nextActive = if (currentActive != null && list.any { it.id == currentActive }) {
                        currentActive
                    } else {
                        list.firstOrNull()?.id
                    }
                    _uiState.update {
                        it.copy(
                            macSessions = list,
                            activeMacSessionId = nextActive,
                            errorMessage = null
                        )
                    }
                    if (nextActive != null) {
                        loadMacConversationDetail(nextActive)
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
            )
        }
    }

    fun refreshActiveMacConversation() {
        val activeId = _uiState.value.activeMacSessionId ?: return
        loadMacConversationDetail(activeId)
    }

    private fun loadMacConversationDetail(conversationId: String) {
        val settings = _uiState.value.settings
        if (settings.bridgeUrl.isBlank() || settings.bridgeToken.isBlank()) return
        viewModelScope.launch {
            val res = macBridge.getConversation(
                settings.bridgeUrl,
                settings.bridgeToken,
                conversationId
            )
            res.onSuccess { detail ->
                _uiState.update { state ->
                    val updated = state.macSessions.map { s ->
                        if (s.id == detail.id) {
                            s.copy(title = detail.title, messages = detail.messages)
                        } else {
                            s
                        }
                    }
                    state.copy(macSessions = updated)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
            }
        }
    }

    fun testConnection(
        provider: LlmProvider,
        apiKey: String,
        modelId: String,
        customBaseUrl: String
    ) {
        if (_uiState.value.isTestingConnection) return
        _uiState.update { it.copy(isTestingConnection = true, connectionTestStatus = null) }
        viewModelScope.launch {
            if (provider == LlmProvider.GEMINI) {
                llmClient.fetchGeminiModels(apiKey).onSuccess { liveModels ->
                    _uiState.update { it.copy(availableModels = liveModels) }
                }
            } else {
                _uiState.update { it.copy(availableModels = provider.suggestedModels) }
            }
            val result = llmClient.verifyConnection(provider, apiKey, modelId, customBaseUrl)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestStatus = result.fold(
                        onSuccess = { msg -> "OK: $msg" },
                        onFailure = { err -> "ERROR: ${err.message}" }
                    )
                )
            }
        }
    }

    fun clearConnectionTest() {
        _uiState.update { it.copy(connectionTestStatus = null) }
    }

    fun setExpertMode(mode: ExpertMode) {
        val updated = _uiState.value.settings.copy(expertMode = mode)
        updateSettings(updated)
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearPendingImage() {
        _uiState.update { it.copy(pendingImageBase64 = null) }
    }

    fun clearPendingFile() {
        _uiState.update { it.copy(pendingFile = null) }
    }

    fun togglePinSession(sessionId: String) {
        if (_uiState.value.isMacMode) return
        val updated = _uiState.value.sessions.map { s ->
            if (s.id == sessionId) s.copy(isPinned = !s.isPinned) else s
        }.sortedWith(compareByDescending<ChatSession> { it.isPinned }.thenByDescending { it.updatedAt })
        storage.saveSessions(updated)
        _uiState.update { it.copy(sessions = updated) }
    }

    fun renameSession(sessionId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty() || _uiState.value.isMacMode) return
        val updated = _uiState.value.sessions.map { s ->
            if (s.id == sessionId) s.copy(title = clean) else s
        }
        storage.saveSessions(updated)
        _uiState.update { it.copy(sessions = updated) }
    }

    fun attachLocalFile(uri: Uri) {
        viewModelScope.launch {
            val file = readTextFileFromUri(uri)
            if (file != null) {
                _uiState.update { it.copy(pendingFile = file, errorMessage = null) }
            } else {
                _uiState.update { it.copy(errorMessage = "No se pudo leer el archivo seleccionado.") }
            }
        }
    }

    fun loadMacProjects() {
        val settings = _uiState.value.settings
        if (settings.bridgeUrl.isBlank() || settings.bridgeToken.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Configura el Puente Mac en Ajustes.") }
            return
        }
        _uiState.update { it.copy(isExplorerLoading = true, explorerPath = null) }
        viewModelScope.launch {
            macBridge.listProjects(settings.bridgeUrl, settings.bridgeToken).fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(isExplorerLoading = false, explorerEntries = list, explorerPath = null)
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isExplorerLoading = false, errorMessage = err.message) }
                }
            )
        }
    }

    fun openMacExplorerEntry(entry: BridgeFileEntry, onFileAttached: () -> Unit) {
        val settings = _uiState.value.settings
        if (settings.bridgeUrl.isBlank() || settings.bridgeToken.isBlank()) return
        _uiState.update { it.copy(isExplorerLoading = true) }
        viewModelScope.launch {
            if (entry.isDir) {
                macBridge.listDirectory(settings.bridgeUrl, settings.bridgeToken, entry.path).fold(
                    onSuccess = { list ->
                        _uiState.update {
                            it.copy(
                                isExplorerLoading = false,
                                explorerPath = entry.path,
                                explorerEntries = list
                            )
                        }
                    },
                    onFailure = { err ->
                        _uiState.update { it.copy(isExplorerLoading = false, errorMessage = err.message) }
                    }
                )
            } else {
                macBridge.readFileContent(settings.bridgeUrl, settings.bridgeToken, entry.path).fold(
                    onSuccess = { file ->
                        _uiState.update {
                            it.copy(isExplorerLoading = false, pendingFile = file, errorMessage = null)
                        }
                        onFileAttached()
                    },
                    onFailure = { err ->
                        _uiState.update { it.copy(isExplorerLoading = false, errorMessage = err.message) }
                    }
                )
            }
        }
    }

    fun navigateMacExplorerUp() {
        val current = _uiState.value.explorerPath ?: return
        val parent = current.substringBeforeLast('/', "")
        if (parent.isBlank() || parent == "/Users") {
            loadMacProjects()
            return
        }
        val settings = _uiState.value.settings
        _uiState.update { it.copy(isExplorerLoading = true) }
        viewModelScope.launch {
            macBridge.listDirectory(settings.bridgeUrl, settings.bridgeToken, parent).fold(
                onSuccess = { list ->
                    _uiState.update {
                        it.copy(isExplorerLoading = false, explorerPath = parent, explorerEntries = list)
                    }
                },
                onFailure = {
                    loadMacProjects()
                }
            )
        }
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val base64 = encodeImageToBase64(uri)
            if (base64 != null) {
                _uiState.update { it.copy(pendingImageBase64 = base64, errorMessage = null) }
            } else {
                _uiState.update { it.copy(errorMessage = "No se pudo leer la imagen seleccionada.") }
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        _uiState.update { it.copy(isLoading = false) }
        storage.saveSessions(_uiState.value.sessions)
    }

    fun sendPrompt(rawText: String) {
        val text = rawText.trim()
        val pendingImg = _uiState.value.pendingImageBase64
        val pendingFile = _uiState.value.pendingFile
        if ((text.isEmpty() && pendingImg == null && pendingFile == null) || _uiState.value.isLoading) {
            return
        }

        val combinedText = buildString {
            if (pendingFile != null) {
                append("[Archivo: ${pendingFile.name}]\n```\n")
                append(pendingFile.content.trimEnd())
                append("\n```")
                if (text.isNotEmpty()) append("\n\n")
            }
            if (text.isNotEmpty()) {
                append(text)
            } else if (pendingFile != null) {
                append("Revisa este archivo y dime si hay errores o mejoras.")
            }
        }

        if (_uiState.value.isMacMode) {
            sendPromptToMac(combinedText)
            return
        }

        val activeId = _uiState.value.activeSessionId ?: return
        val currentSessions = _uiState.value.sessions
        val target = currentSessions.firstOrNull { it.id == activeId } ?: return

        val userMessage = ChatMessage(
            role = MessageRole.USER,
            text = combinedText.ifEmpty { "Revisa esta imagen." },
            imageBase64 = pendingImg
        )

        val newTitle = if (target.messages.isEmpty()) {
            val clean = userMessage.text.replace("\n", " ").trim()
            if (clean.length > 34) clean.take(34) + "…" else clean
        } else {
            target.title
        }

        val historyForApi = target.messages + userMessage
        val streamingReply = ChatMessage(
            role = MessageRole.MODEL,
            text = ""
        )

        val updatedSession = target.copy(
            title = newTitle,
            updatedAt = System.currentTimeMillis(),
            messages = historyForApi + streamingReply
        )
        val sessionsWithPlaceholder = replaceAndSortSession(currentSessions, updatedSession)
        storage.saveSessions(sessionsWithPlaceholder)

        _uiState.update {
            it.copy(
                sessions = sessionsWithPlaceholder,
                isLoading = true,
                errorMessage = null,
                pendingImageBase64 = null,
                pendingFile = null
            )
        }

        launchStreamingReply(
            sessionId = activeId,
            replyMessageId = streamingReply.id,
            historyForApi = historyForApi
        )
    }

    fun regenerateLastResponse() {
        if (_uiState.value.isLoading) return
        val activeSession = _uiState.value.activeSession ?: return
        val msgs = activeSession.messages
        if (msgs.isEmpty()) return

        val trimmedHistory = if (msgs.last().role == MessageRole.MODEL) {
            msgs.dropLast(1)
        } else {
            msgs
        }
        if (trimmedHistory.isEmpty()) return

        val newReply = ChatMessage(role = MessageRole.MODEL, text = "")
        val updatedSession = activeSession.copy(
            updatedAt = System.currentTimeMillis(),
            messages = trimmedHistory + newReply
        )
        val saved = replaceAndSortSession(_uiState.value.sessions, updatedSession)
        storage.saveSessions(saved)

        _uiState.update {
            it.copy(
                sessions = saved,
                isLoading = true,
                errorMessage = null
            )
        }

        launchStreamingReply(
            sessionId = activeSession.id,
            replyMessageId = newReply.id,
            historyForApi = trimmedHistory
        )
    }

    fun buildShareTranscript(): String {
        val session = _uiState.value.activeSession ?: return ""
        return buildString {
            appendLine("# ${session.title}")
            appendLine()
            session.messages.forEach { msg ->
                val author = if (msg.role == MessageRole.USER) "Tú" else "Antigravity"
                appendLine("### $author")
                appendLine(msg.text)
                appendLine()
            }
        }.trim()
    }

    private fun sendPromptToMac(prompt: String) {
        val settings = _uiState.value.settings
        if (settings.bridgeUrl.isBlank() || settings.bridgeToken.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "Configura la URL y el Token de tu Mac en Ajustes.")
            }
            return
        }
        val title = prompt.replace("\n", " ").trim().let {
            if (it.length > 36) it.take(36) + "…" else it
        }
        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                pendingImageBase64 = null,
                pendingFile = null
            )
        }

        generationJob = viewModelScope.launch {
            val created = macBridge.createConversation(
                baseUrl = settings.bridgeUrl,
                token = settings.bridgeToken,
                title = title,
                prompt = prompt
            )
            created.fold(
                onSuccess = { newId ->
                    val newSession = ChatSession(
                        id = newId,
                        title = title,
                        messages = listOf(ChatMessage(role = MessageRole.USER, text = prompt))
                    )
                    _uiState.update { state ->
                        state.copy(
                            macSessions = listOf(newSession) + state.macSessions.filterNot { it.id == newId },
                            activeMacSessionId = newId
                        )
                    }
                    // Polling breve mientras Antigravity en la Mac procesa la solicitud
                    for (attempt in 0 until 40) {
                        delay(2500)
                        val detail = macBridge.getConversation(
                            settings.bridgeUrl,
                            settings.bridgeToken,
                            newId
                        ).getOrNull() ?: continue
                        _uiState.update { state ->
                            state.copy(
                                macSessions = state.macSessions.map { s ->
                                    if (s.id == newId) {
                                        s.copy(
                                            title = detail.title,
                                            messages = detail.messages.ifEmpty { s.messages }
                                        )
                                    } else {
                                        s
                                    }
                                }
                            )
                        }
                        if (detail.runState != "RUN_STATE_RUNNING") {
                            break
                        }
                    }
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = err.message)
                    }
                }
            )
        }
    }

    private fun launchStreamingReply(
        sessionId: String,
        replyMessageId: String,
        historyForApi: List<ChatMessage>
    ) {
        val settings = _uiState.value.settings
        val accumulated = StringBuilder()

        generationJob = viewModelScope.launch {
            llmClient.streamChat(
                provider = settings.provider,
                apiKey = settings.activeApiKey,
                modelId = settings.modelId,
                customBaseUrl = settings.customBaseUrl,
                expertMode = settings.expertMode,
                customSystemPrompt = settings.customSystemPrompt,
                history = historyForApi
            )
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    removeEmptyReplyIfNeeded(sessionId, replyMessageId)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = throwable.message ?: "Error al consultar Gemini."
                        )
                    }
                }
                .onCompletion { cause ->
                    if (cause == null || cause is CancellationException) {
                        removeEmptyReplyIfNeeded(sessionId, replyMessageId)
                        storage.saveSessions(_uiState.value.sessions)
                        _uiState.update { it.copy(isLoading = false) }
                    }
                }
                .collect { chunk ->
                    accumulated.append(chunk)
                    updateStreamingMessage(sessionId, replyMessageId, accumulated.toString())
                }
        }
    }

    private fun updateStreamingMessage(sessionId: String, messageId: String, fullText: String) {
        _uiState.update { state ->
            val updatedSessions = state.sessions.map { session ->
                if (session.id != sessionId) {
                    session
                } else {
                    session.copy(
                        updatedAt = System.currentTimeMillis(),
                        messages = session.messages.map { msg ->
                            if (msg.id == messageId) msg.copy(text = fullText) else msg
                        }
                    )
                }
            }
            state.copy(sessions = updatedSessions)
        }
    }

    private fun removeEmptyReplyIfNeeded(sessionId: String, messageId: String) {
        _uiState.update { state ->
            val updatedSessions = state.sessions.map { session ->
                if (session.id != sessionId) {
                    session
                } else {
                    session.copy(
                        messages = session.messages.filterNot {
                            it.id == messageId && it.text.isBlank()
                        }
                    )
                }
            }
            state.copy(sessions = updatedSessions)
        }
    }

    private fun replaceAndSortSession(
        list: List<ChatSession>,
        updated: ChatSession
    ): List<ChatSession> {
        return (listOf(updated) + list.filterNot { it.id == updated.id })
            .sortedWith(compareByDescending<ChatSession> { it.isPinned }.thenByDescending { it.updatedAt })
    }

    private suspend fun readTextFileFromUri(uri: Uri): AttachedFile? = withContext(Dispatchers.IO) {
        try {
            val resolver = getApplication<Application>().contentResolver
            var name = "archivo.txt"
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx != -1 && cursor.moveToFirst()) {
                    name = cursor.getString(idx) ?: name
                }
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            val limited = if (bytes.size > 100_000) bytes.copyOf(100_000) else bytes
            AttachedFile(name = name, content = String(limited, Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun encodeImageToBase64(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = getApplication<Application>().contentResolver
            val original = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val maxDim = 1280
            val largest = max(original.width, original.height)
            val scaled = if (largest > maxDim) {
                val ratio = maxDim.toFloat() / largest.toFloat()
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * ratio).toInt().coerceAtLeast(1),
                    (original.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                original
            }

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            if (scaled !== original) scaled.recycle()
            original.recycle()

            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }
}
