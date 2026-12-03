package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.IaioAiRepository
import com.example.data.local.ApiKeyConfig
import com.example.data.local.AppSettings
import com.example.data.local.ChatDatabase
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatRepository
import com.example.data.local.ChatSessionEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SecureApiKeyStore
import com.example.data.search.WebSearchRepository
import com.example.domain.StudyProfile
import com.example.domain.ThemePreference
import com.example.domain.WebSearchMode
import com.example.domain.WebSearchOutcome
import com.example.domain.WebSource
import com.example.voice.VoiceAssistantManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "ChatViewModel"

data class ChatMessageUi(
    val id: String,
    val sessionId: String,
    val isUser: Boolean,
    val content: String,
    val imagePath: String? = null,
    val sources: List<WebSource> = emptyList(),
    val searchUnavailable: Boolean = false,
    val isError: Boolean = false,
    val timestamp: Long
)

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data object SearchingWeb : GenerationUiState
    data object Thinking : GenerationUiState
    data class Streaming(
        val messageId: String,
        val text: String,
        val sources: List<WebSource>,
        val searchUnavailable: Boolean
    ) : GenerationUiState
    data class Error(val message: String) : GenerationUiState
}

sealed interface ApiKeyTestStatus {
    data object Idle : ApiKeyTestStatus
    data object Testing : ApiKeyTestStatus
    data class Success(val message: String) : ApiKeyTestStatus
    data class Failure(val message: String) : ApiKeyTestStatus
}

class ChatViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val database = ChatDatabase.getInstance(application)
    private val chatRepository = ChatRepository(application, database.chatDao())
    private val preferencesRepository = PreferencesRepository(application)
    private val secureApiKeyStore = SecureApiKeyStore(application)
    private val webSearchRepository = WebSearchRepository(application)
    private val aiRepository = IaioAiRepository()
    private val voiceManager = VoiceAssistantManager(application)

    val settings: StateFlow<AppSettings> = preferencesRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = AppSettings()
        )

    val sessions: StateFlow<List<ChatSessionEntity>> = chatRepository.observeSessions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _activeSessionId = MutableStateFlow(UUID.randomUUID().toString())
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<ChatMessageUi>> = _activeSessionId
        .flatMapLatest { sessionId ->
            chatRepository.observeMessages(sessionId).map { entities ->
                entities.map { entity ->
                    ChatMessageUi(
                        id = entity.id,
                        sessionId = entity.sessionId,
                        isUser = entity.role == "user",
                        content = entity.content,
                        imagePath = entity.imagePath,
                        sources = chatRepository.decodeSources(entity.sourcesJson),
                        searchUnavailable = entity.searchStatus == "UNAVAILABLE",
                        isError = entity.isError,
                        timestamp = entity.timestamp
                    )
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _generationState = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    val generationState: StateFlow<GenerationUiState> = _generationState.asStateFlow()

    private val _pendingImagePath = MutableStateFlow<String?>(null)
    val pendingImagePath: StateFlow<String?> = _pendingImagePath.asStateFlow()

    private val _isAttachingImage = MutableStateFlow(false)
    val isAttachingImage: StateFlow<Boolean> = _isAttachingImage.asStateFlow()

    private val _copiedMessageId = MutableStateFlow<String?>(null)
    val copiedMessageId: StateFlow<String?> = _copiedMessageId.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _apiKeyConfig = MutableStateFlow(secureApiKeyStore.loadConfig())
    val apiKeyConfig: StateFlow<ApiKeyConfig> = _apiKeyConfig.asStateFlow()

    private val _apiKeyTestStatus = MutableStateFlow<ApiKeyTestStatus>(ApiKeyTestStatus.Idle)
    val apiKeyTestStatus: StateFlow<ApiKeyTestStatus> = _apiKeyTestStatus.asStateFlow()

    val isListening: StateFlow<Boolean> = voiceManager.isListening
    val partialTranscript: StateFlow<String> = voiceManager.partialTranscript
    val speakingMessageId: StateFlow<String?> = voiceManager.speakingMessageId
    val voiceError: StateFlow<String?> = voiceManager.voiceError

    private var generationJob: Job? = null

    fun saveApiKeyConfig(useCustomKey: Boolean, apiKey: String, customModel: String) {
        _apiKeyConfig.value = secureApiKeyStore.saveConfig(useCustomKey, apiKey, customModel)
        _apiKeyTestStatus.value = ApiKeyTestStatus.Idle
    }

    fun clearCustomApiKey() {
        _apiKeyConfig.value = secureApiKeyStore.clearKey()
        _apiKeyTestStatus.value = ApiKeyTestStatus.Idle
    }

    fun testCustomApiKey(apiKey: String, model: String) {
        viewModelScope.launch {
            _apiKeyTestStatus.value = ApiKeyTestStatus.Testing
            val result = aiRepository.validateCustomApiKey(apiKey, model)
            _apiKeyTestStatus.value = result.fold(
                onSuccess = { ApiKeyTestStatus.Success(it) },
                onFailure = { ApiKeyTestStatus.Failure(it.localizedMessage ?: "Invalid API key.") }
            )
        }
    }

    fun resetApiKeyTestStatus() {
        _apiKeyTestStatus.value = ApiKeyTestStatus.Idle
    }

    fun onComposerTextChanged(text: String) {
        _composerText.value = text
    }

    fun startNewChat() {
        stopGenerating()
        voiceManager.stopSpeaking()
        _activeSessionId.value = UUID.randomUUID().toString()
        _pendingImagePath.value = null
        _composerText.value = ""
        _generationState.value = GenerationUiState.Idle
    }

    fun selectSession(sessionId: String) {
        if (_activeSessionId.value == sessionId) return
        stopGenerating()
        voiceManager.stopSpeaking()
        _activeSessionId.value = sessionId
        _pendingImagePath.value = null
        _generationState.value = GenerationUiState.Idle
        viewModelScope.launch {
            chatRepository.getSession(sessionId)?.let { session ->
                preferencesRepository.updateStudyProfile(chatRepository.profileFromSession(session))
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            if (_activeSessionId.value == sessionId) {
                startNewChat()
            }
            chatRepository.deleteSession(sessionId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            startNewChat()
            chatRepository.clearAllHistory()
        }
    }

    fun updateStudyProfile(profile: StudyProfile) {
        viewModelScope.launch {
            preferencesRepository.updateStudyProfile(profile)
            val currentId = _activeSessionId.value
            if (chatRepository.getSession(currentId) != null) {
                chatRepository.updateSessionProfile(currentId, profile)
            }
        }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.setThemePreference(theme)
        }
    }

    fun setWebSearchMode(mode: WebSearchMode) {
        viewModelScope.launch {
            preferencesRepository.setWebSearchMode(mode)
        }
    }

    fun setVoiceAutoSpeak(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVoiceAutoSpeak(enabled)
            if (!enabled) {
                voiceManager.stopSpeaking()
            }
        }
    }

    fun createCameraUri(): Uri = chatRepository.createCameraTempUri()

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            _isAttachingImage.value = true
            try {
                val path = chatRepository.persistCompressedImage(uri)
                if (path != null) {
                    _pendingImagePath.value = path
                } else {
                    _generationState.value = GenerationUiState.Error(
                        "Could not read the selected image. Please choose another photo."
                    )
                }
            } finally {
                _isAttachingImage.value = false
            }
        }
    }

    fun clearPendingImage() {
        _pendingImagePath.value = null
    }

    fun dismissErrorBanner() {
        if (_generationState.value is GenerationUiState.Error) {
            _generationState.value = GenerationUiState.Idle
        }
    }

    fun markMessageCopied(messageId: String) {
        viewModelScope.launch {
            _copiedMessageId.value = messageId
            delay(1800)
            if (_copiedMessageId.value == messageId) {
                _copiedMessageId.value = null
            }
        }
    }

    fun sendMessage(rawPrompt: String? = null, fromVoice: Boolean = false) {
        val textInput = (rawPrompt ?: _composerText.value).trim()
        val imagePath = _pendingImagePath.value
        if (textInput.isBlank() && imagePath == null) return

        val effectivePrompt = textInput.ifBlank {
            "Solve the question shown in this image step by step."
        }

        // Clear composer immediately for responsive ChatGPT feel
        if (rawPrompt == null) {
            _composerText.value = ""
        }
        _pendingImagePath.value = null
        voiceManager.stopSpeaking()

        val sessionId = _activeSessionId.value
        val currentSettings = settings.value
        val profile = currentSettings.studyProfile

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            val previousMessages = chatRepository.getMessages(sessionId)
            val isFirstMessage = previousMessages.isEmpty()

            chatRepository.createOrGetSession(
                sessionId = sessionId,
                profile = profile,
                initialTitle = effectivePrompt.take(48)
            )
            if (isFirstMessage) {
                chatRepository.updateSessionTitle(sessionId, effectivePrompt.take(48))
            }

            val userMsg = ChatMessageEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                role = "user",
                content = effectivePrompt,
                imagePath = imagePath,
                timestamp = System.currentTimeMillis()
            )
            chatRepository.saveMessage(userMsg)

            runAiInference(
                sessionId = sessionId,
                historyBeforeTurn = previousMessages,
                userPrompt = effectivePrompt,
                imagePath = imagePath,
                profile = profile,
                webSearchMode = currentSettings.webSearchMode,
                autoSpeak = currentSettings.voiceAutoSpeak || fromVoice
            )
        }
    }

    fun regenerateAnswer(aiMessageId: String) {
        val sessionId = _activeSessionId.value
        voiceManager.stopSpeaking()
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            val allMessages = chatRepository.getMessages(sessionId)
            val targetIdx = allMessages.indexOfFirst { it.id == aiMessageId }
            if (targetIdx == -1) return@launch

            val precedingUserIdx = (targetIdx - 1 downTo 0).firstOrNull {
                allMessages[it].role == "user"
            } ?: return@launch

            val userMsg = allMessages[precedingUserIdx]
            val historyBeforeUser = allMessages.take(precedingUserIdx)

            // Delete the old AI response before regenerating
            chatRepository.deleteMessage(aiMessageId)

            val currentSettings = settings.value
            runAiInference(
                sessionId = sessionId,
                historyBeforeTurn = historyBeforeUser,
                userPrompt = userMsg.content,
                imagePath = userMsg.imagePath,
                profile = currentSettings.studyProfile,
                webSearchMode = currentSettings.webSearchMode,
                autoSpeak = currentSettings.voiceAutoSpeak
            )
        }
    }

    private suspend fun runAiInference(
        sessionId: String,
        historyBeforeTurn: List<ChatMessageEntity>,
        userPrompt: String,
        imagePath: String?,
        profile: StudyProfile,
        webSearchMode: WebSearchMode,
        autoSpeak: Boolean
    ) {
        val aiMsgId = UUID.randomUUID().toString()
        var sources: List<WebSource> = emptyList()
        var searchUnavailable = false
        var latestStreamedText = ""

        try {
            val isCreatorQuestion = aiRepository.isCreatorIdentityQuestion(userPrompt) && imagePath == null
            val shouldSearch = !isCreatorQuestion && when (webSearchMode) {
                WebSearchMode.ALWAYS -> true
                WebSearchMode.AUTO -> webSearchRepository.shouldAutoSearch(userPrompt)
                WebSearchMode.OFF -> false
            }

            val searchOutcome: WebSearchOutcome = if (shouldSearch) {
                _generationState.value = GenerationUiState.SearchingWeb
                webSearchRepository.searchWeb(userPrompt)
            } else {
                WebSearchOutcome.Skipped
            }

            when (searchOutcome) {
                is WebSearchOutcome.Success -> sources = searchOutcome.sources
                is WebSearchOutcome.Unavailable -> searchUnavailable = true
                WebSearchOutcome.Skipped -> Unit
            }

            _generationState.value = GenerationUiState.Thinking
            val bitmap = chatRepository.loadBitmapForAi(imagePath)

            aiRepository.streamReply(
                historyMessages = historyBeforeTurn,
                userPrompt = userPrompt,
                attachedBitmap = bitmap,
                profile = profile,
                searchOutcome = searchOutcome,
                apiKeyConfig = _apiKeyConfig.value
            ).collect { accumulated ->
                latestStreamedText = accumulated
                _generationState.value = GenerationUiState.Streaming(
                    messageId = aiMsgId,
                    text = accumulated,
                    sources = sources,
                    searchUnavailable = searchUnavailable
                )
            }

            val finalText = latestStreamedText.trim()
            if (finalText.isNotEmpty()) {
                val modelMsg = ChatMessageEntity(
                    id = aiMsgId,
                    sessionId = sessionId,
                    role = "model",
                    content = finalText,
                    sourcesJson = chatRepository.encodeSources(sources),
                    searchStatus = when {
                        sources.isNotEmpty() -> "FOUND"
                        searchUnavailable -> "UNAVAILABLE"
                        else -> "SKIPPED"
                    },
                    isError = false,
                    timestamp = System.currentTimeMillis()
                )
                chatRepository.saveMessage(modelMsg)
                _generationState.value = GenerationUiState.Idle

                if (autoSpeak) {
                    voiceManager.speak(aiMsgId, finalText)
                }
            } else {
                _generationState.value = GenerationUiState.Idle
            }
        } catch (e: CancellationException) {
            if (latestStreamedText.isNotBlank()) {
                chatRepository.saveMessage(
                    ChatMessageEntity(
                        id = aiMsgId,
                        sessionId = sessionId,
                        role = "model",
                        content = latestStreamedText.trim(),
                        sourcesJson = chatRepository.encodeSources(sources),
                        searchStatus = if (sources.isNotEmpty()) "FOUND" else "SKIPPED",
                        isError = false,
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
            _generationState.value = GenerationUiState.Idle
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Inference failed", e)
            val errMsg = e.localizedMessage ?: "Unable to reach IAIO AI right now. Please try again."
            chatRepository.saveMessage(
                ChatMessageEntity(
                    id = aiMsgId,
                    sessionId = sessionId,
                    role = "model",
                    content = errMsg,
                    isError = true,
                    timestamp = System.currentTimeMillis()
                )
            )
            _generationState.value = GenerationUiState.Idle
        }
    }

    fun stopGenerating() {
        generationJob?.cancel()
        generationJob = null
        _generationState.value = GenerationUiState.Idle
    }

    fun toggleSpeakMessage(messageId: String, content: String) {
        voiceManager.speak(messageId, content)
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun startVoiceConversation(autoSend: Boolean = true) {
        val localeTag = settings.value.studyProfile.medium.speechLocale
        voiceManager.startListening(languageTag = localeTag) { spokenText ->
            if (autoSend) {
                sendMessage(rawPrompt = spokenText, fromVoice = true)
            } else {
                _composerText.value = if (_composerText.value.isBlank()) {
                    spokenText
                } else {
                    "${_composerText.value.trim()} $spokenText"
                }
            }
        }
    }

    fun stopVoiceInput() {
        voiceManager.stopListening()
    }

    fun clearVoiceError() {
        voiceManager.clearError()
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }
}
