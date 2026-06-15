package com.example.llmchat.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.llmchat.data.ChatMessage
import com.example.llmchat.data.ChatRepository
import com.example.llmchat.data.OllamaMessage
import com.example.llmchat.data.OllamaRepository
import com.example.llmchat.data.Role
import com.example.llmchat.data.local.ChatMessageEntity
import com.example.llmchat.data.local.LLMchatDatabase
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Connection settings the user can edit at runtime. */
data class ChatConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val model: String = DEFAULT_MODEL,
) {
    companion object {
        // Default Tailscale address of the user's self-hosted Ollama server.
        const val DEFAULT_BASE_URL = "http://100.96.36.88:11434"
        const val DEFAULT_MODEL = ""
    }
}

/** A single conversation. Each has its own id and independent message list. */
data class ChatSession(
    val id: Long,
    val title: String,
    val messages: List<ChatMessage> = emptyList(),
)

/** Lifecycle of the "test connection & save URL" action in the settings sheet. */
sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Syncing : SyncStatus
    data class Success(val modelCount: Int) : SyncStatus
    data class Error(val message: String) : SyncStatus
}

data class ChatUiState(
    val sessions: List<ChatSession>,
    val activeSessionId: Long,
    val config: ChatConfig = ChatConfig(),
    val availableModels: List<String> = emptyList(),
    /** Which session, if any, currently has a generation in flight. */
    val streamingSessionId: Long? = null,
    val syncStatus: SyncStatus = SyncStatus.Idle,
    val darkTheme: Boolean = true,
    val error: String? = null,
) {
    /** Null only during the brief async load on launch. */
    val activeSession: ChatSession?
        get() = sessions.firstOrNull { it.id == activeSessionId }

    /** True when the *currently viewed* session is streaming (drives Send/Stop). */
    val isActiveStreaming: Boolean
        get() = streamingSessionId != null && streamingSessionId == activeSessionId
}

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OllamaRepository()
    private val chatRepo = ChatRepository(LLMchatDatabase.get(application).chatDao())
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        ChatUiState(
            sessions = emptyList(),
            activeSessionId = 0L,
            darkTheme = prefs.getBoolean(KEY_DARK, true),
        ),
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null

    init {
        // Bootstrap: pull the model list from the server, and restore saved chats.
        refreshModels()
        loadSessions()
    }

    // ---- Persistence bootstrap -------------------------------------------

    /** Loads saved sessions from Room into the sidebar; creates one if none exist. */
    private fun loadSessions() {
        viewModelScope.launch {
            val saved = chatRepo.getSessions()
            if (saved.isEmpty()) {
                val id = chatRepo.createSession(NEW_CHAT_TITLE)
                _uiState.update {
                    it.copy(sessions = listOf(ChatSession(id, NEW_CHAT_TITLE)), activeSessionId = id)
                }
            } else {
                val sessions = saved.map { ChatSession(it.id, it.title) }
                val activeId = sessions.first().id
                val messages = chatRepo.getMessages(activeId).map { it.toUi() }
                _uiState.update { st ->
                    st.copy(
                        sessions = sessions.map { s -> if (s.id == activeId) s.copy(messages = messages) else s },
                        activeSessionId = activeId,
                    )
                }
            }
        }
    }

    // ---- Theme preference (persisted) ------------------------------------

    /** Flips between light and dark; choice is persisted and applied app-wide. */
    fun toggleTheme() {
        val dark = !_uiState.value.darkTheme
        prefs.edit().putBoolean(KEY_DARK, dark).apply()
        _uiState.update { it.copy(darkTheme = dark) }
    }

    // ---- Model discovery --------------------------------------------------

    fun refreshModels() {
        viewModelScope.launch {
            runCatching { repository.fetchModels(_uiState.value.config.baseUrl) }
                .onSuccess { models ->
                    _uiState.update { st ->
                        // Keep the current model if still present, else pick the first.
                        val model = st.config.model.takeIf { it in models }
                            ?: models.firstOrNull()
                            ?: st.config.model
                        st.copy(
                            availableModels = models,
                            config = st.config.copy(model = model),
                            error = null,
                        )
                    }
                }
                .onFailure { e ->
                    // No reachable server: clear models AND the active selection so
                    // the toolbar can't keep showing a stale model name.
                    _uiState.update {
                        it.copy(
                            availableModels = emptyList(),
                            config = it.config.copy(model = ""),
                            error = "Couldn't load models: ${e.message}",
                        )
                    }
                }
        }
    }

    fun selectModel(model: String) {
        _uiState.update { it.copy(config = it.config.copy(model = model)) }
    }

    /**
     * Tests [rawUrl] by fetching its model list. On success, saves it as the new
     * base URL and refreshes the available models; on failure, surfaces an error
     * and leaves the saved URL untouched. Drives [SyncStatus] for UI feedback.
     */
    fun syncBaseUrl(rawUrl: String) {
        val url = rawUrl.trim().trimEnd('/')
        if (url.isEmpty()) {
            _uiState.update { it.copy(syncStatus = SyncStatus.Error("Enter a server URL")) }
            return
        }
        // Clear the old server's models immediately so the dropdown can never
        // show stale entries from a server we're no longer talking to.
        _uiState.update {
            it.copy(syncStatus = SyncStatus.Syncing, availableModels = emptyList())
        }
        viewModelScope.launch {
            runCatching { repository.fetchModels(url) }
                .onSuccess { models ->
                    _uiState.update { st ->
                        val model = st.config.model.takeIf { it in models }
                            ?: models.firstOrNull()
                            ?: st.config.model
                        st.copy(
                            config = st.config.copy(baseUrl = url, model = model),
                            availableModels = models,
                            syncStatus = SyncStatus.Success(models.size),
                            error = null,
                        )
                    }
                }
                .onFailure {
                    // Keep the list cleared and drop the active model so the toolbar
                    // shows the disconnected placeholder instead of a stale name.
                    _uiState.update {
                        it.copy(
                            availableModels = emptyList(),
                            config = it.config.copy(model = ""),
                            syncStatus = SyncStatus.Error("Could not fetch models from the new server"),
                        )
                    }
                }
        }
    }

    /** Resets sync feedback (e.g. when the field is edited or the sheet reopens). */
    fun resetSyncStatus() {
        if (_uiState.value.syncStatus != SyncStatus.Idle) {
            _uiState.update { it.copy(syncStatus = SyncStatus.Idle) }
        }
    }

    // ---- Session management ----------------------------------------------

    fun newChat() {
        viewModelScope.launch {
            val id = chatRepo.createSession(NEW_CHAT_TITLE)
            _uiState.update {
                it.copy(
                    sessions = listOf(ChatSession(id, NEW_CHAT_TITLE)) + it.sessions,
                    activeSessionId = id,
                )
            }
        }
    }

    fun selectChat(id: Long) {
        if (id == _uiState.value.activeSessionId) return
        viewModelScope.launch {
            // Lazily load this session's history from Room on selection.
            val messages = chatRepo.getMessages(id).map { it.toUi() }
            _uiState.update { st ->
                st.copy(
                    activeSessionId = id,
                    sessions = st.sessions.map { s -> if (s.id == id) s.copy(messages = messages) else s },
                )
            }
        }
    }

    fun deleteChat(id: Long) {
        if (_uiState.value.streamingSessionId == id) streamJob?.cancel()
        viewModelScope.launch {
            chatRepo.deleteSession(id) // cascades to its messages
            val remaining = _uiState.value.sessions.filterNot { it.id == id }
            if (remaining.isEmpty()) {
                val newId = chatRepo.createSession(NEW_CHAT_TITLE)
                _uiState.update {
                    it.copy(
                        sessions = listOf(ChatSession(newId, NEW_CHAT_TITLE)),
                        activeSessionId = newId,
                        streamingSessionId = it.streamingSessionId?.takeIf { sid -> sid != id },
                    )
                }
            } else {
                val wasActive = _uiState.value.activeSessionId == id
                val newActiveId = if (wasActive) remaining.first().id else _uiState.value.activeSessionId
                val sessions = if (wasActive) {
                    val messages = chatRepo.getMessages(newActiveId).map { it.toUi() }
                    remaining.map { s -> if (s.id == newActiveId) s.copy(messages = messages) else s }
                } else {
                    remaining
                }
                _uiState.update {
                    it.copy(
                        sessions = sessions,
                        activeSessionId = newActiveId,
                        streamingSessionId = it.streamingSessionId?.takeIf { sid -> sid != id },
                    )
                }
            }
        }
    }

    fun clearActiveChat() {
        val id = _uiState.value.activeSessionId
        if (_uiState.value.streamingSessionId == id) streamJob?.cancel()
        viewModelScope.launch {
            chatRepo.clearMessages(id)
            chatRepo.renameSession(id, NEW_CHAT_TITLE)
            _uiState.update { st ->
                st.copy(sessions = st.sessions.map { s ->
                    if (s.id == id) s.copy(messages = emptyList(), title = NEW_CHAT_TITLE) else s
                })
            }
        }
    }

    // ---- Sending / streaming ---------------------------------------------

    fun sendMessage(text: String) {
        val prompt = text.trim()
        val state = _uiState.value
        val sessionId = state.activeSessionId
        val active = state.activeSession ?: return
        if (prompt.isEmpty() || state.streamingSessionId != null) return

        streamJob = viewModelScope.launch {
            val newTitle = if (active.messages.isEmpty()) prompt.take(TITLE_MAX_LEN) else null

            // Persist the user message and an empty assistant placeholder; their ids
            // come from Room and key the in-memory rows so streaming can update them.
            val userId = chatRepo.addMessage(sessionId, Role.USER, prompt)
            val assistantId = chatRepo.addMessage(sessionId, Role.ASSISTANT, "")
            if (newTitle != null) chatRepo.renameSession(sessionId, newTitle) else chatRepo.touchSession(sessionId)

            val userMessage = ChatMessage(userId, Role.USER, prompt)
            val assistantMessage = ChatMessage(assistantId, Role.ASSISTANT, "", isStreaming = true)

            _uiState.update { st ->
                st.copy(
                    sessions = st.sessions.map { s ->
                        if (s.id != sessionId) s
                        else s.copy(
                            title = newTitle ?: s.title,
                            messages = s.messages + userMessage + assistantMessage,
                        )
                    },
                    streamingSessionId = sessionId,
                    error = null,
                )
            }

            val history = messagesOf(sessionId)
                .filterNot { it.id == assistantId }
                .map { OllamaMessage(role = it.role, content = it.content) }

            val config = _uiState.value.config
            repository.streamChat(config.baseUrl, config.model, history)
                .catch { e ->
                    appendToMessage(sessionId, assistantId, "\n\n⚠️ ${e.message ?: "Request failed"}")
                    _uiState.update { it.copy(error = e.message) }
                }
                .onCompletion {
                    finishStreaming(sessionId, assistantId)
                    // Persist the final assistant text — even if the user hit Stop
                    // (NonCancellable lets the write finish after cancellation).
                    withContext(NonCancellable) {
                        chatRepo.updateMessage(assistantId, contentOf(sessionId, assistantId))
                        chatRepo.touchSession(sessionId)
                    }
                }
                .collect { delta -> appendToMessage(sessionId, assistantId, delta) }
        }
    }

    /** Cancels an in-flight generation, keeping whatever streamed so far. */
    fun stopStreaming() {
        streamJob?.cancel()
    }

    // ---- Internal helpers -------------------------------------------------

    private fun ChatMessageEntity.toUi(): ChatMessage =
        ChatMessage(id = id, role = role, content = content)

    private fun messagesOf(sessionId: Long): List<ChatMessage> =
        _uiState.value.sessions.firstOrNull { it.id == sessionId }?.messages.orEmpty()

    private fun contentOf(sessionId: Long, messageId: Long): String =
        _uiState.value.sessions.firstOrNull { it.id == sessionId }
            ?.messages?.firstOrNull { it.id == messageId }?.content.orEmpty()

    private fun appendToMessage(sessionId: Long, messageId: Long, delta: String) {
        _uiState.update { st ->
            st.copy(sessions = st.sessions.map { s ->
                if (s.id != sessionId) s
                else s.copy(messages = s.messages.map { m ->
                    if (m.id == messageId) m.copy(content = m.content + delta) else m
                })
            })
        }
    }

    private fun finishStreaming(sessionId: Long, messageId: Long) {
        _uiState.update { st ->
            st.copy(
                streamingSessionId = st.streamingSessionId?.takeIf { it != sessionId },
                sessions = st.sessions.map { s ->
                    if (s.id != sessionId) s
                    else s.copy(messages = s.messages.map { m ->
                        if (m.id == messageId) m.copy(isStreaming = false) else m
                    })
                },
            )
        }
    }

    private companion object {
        const val NEW_CHAT_TITLE = "New chat"
        const val TITLE_MAX_LEN = 40
        const val PREFS_NAME = "llmchat_prefs"
        const val KEY_DARK = "dark_mode"
    }
}
