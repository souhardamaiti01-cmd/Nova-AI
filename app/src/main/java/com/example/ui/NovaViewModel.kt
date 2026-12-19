package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiRepository
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.Conversation
import com.example.data.MessageRole
import com.example.data.ModelMode
import com.example.data.PreferencesRepository
import com.example.data.ReplyLanguage
import com.example.data.StreamState
import com.example.data.ThemeMode
import com.example.data.UiState
import com.example.data.UserPreferences
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "NovaViewModel"
private const val MAX_IMAGE_DIM = 1024

data class PendingAttachment(
    val uri: Uri,
    val bitmap: Bitmap
)

@OptIn(ExperimentalCoroutinesApi::class)
class NovaViewModel(
    private val chatRepository: ChatRepository,
    private val aiRepository: AiRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserPreferences()
        )

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    private val _activeModelMode = MutableStateFlow(ModelMode.SMART)
    val activeModelMode: StateFlow<ModelMode> = _activeModelMode.asStateFlow()

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingAttachment?>(null)
    val pendingAttachment: StateFlow<PendingAttachment?> = _pendingAttachment.asStateFlow()

    private val _streamState = MutableStateFlow<StreamState>(StreamState.Idle)
    val streamState: StateFlow<StreamState> = _streamState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var lastFailedPrompt: Pair<String, Bitmap?>? = null

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                if (_selectedConversationId.value == null) {
                    _activeModelMode.value = prefs.defaultModelMode
                }
            }
        }
    }

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        chatRepository.observeConversations()
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.message ?: "Failed to load conversations."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _selectedConversationId
            .flatMapLatest { convId ->
                if (convId == null) {
                    flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
                } else {
                    chatRepository.observeMessages(convId)
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            emit(UiState.Error(rootError.message ?: "Failed to load messages."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Success(emptyList())
            )

    fun onInputTextChange(value: String) {
        _inputText.value = value
    }

    fun onSearchQueryChange(value: String) {
        _searchQuery.value = value
    }

    fun setModelMode(mode: ModelMode) {
        _activeModelMode.value = mode
        val convId = _selectedConversationId.value
        if (convId != null) {
            viewModelScope.launch {
                chatRepository.updateConversationMetadata(convId, modelMode = mode)
            }
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun updateDefaultModelMode(mode: ModelMode) {
        _activeModelMode.value = mode
        viewModelScope.launch {
            preferencesRepository.setDefaultModelMode(mode)
        }
    }

    fun updateReplyLanguage(language: ReplyLanguage) {
        viewModelScope.launch {
            preferencesRepository.setReplyLanguage(language)
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissError() {
        if (_streamState.value is StreamState.Error) {
            _streamState.value = StreamState.Idle
        }
    }

    fun selectConversation(conversation: Conversation) {
        stopGeneration()
        _selectedConversationId.value = conversation.id
        _activeModelMode.value = conversation.resolvedMode
        _streamState.value = StreamState.Idle
        lastFailedPrompt = null
    }

    fun startNewChat() {
        stopGeneration()
        _selectedConversationId.value = null
        _activeModelMode.value = preferences.value.defaultModelMode
        _inputText.value = ""
        _pendingAttachment.value = null
        _streamState.value = StreamState.Idle
        lastFailedPrompt = null
    }

    fun attachImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) { decodeAndScaleBitmap(context, uri) }
            if (bitmap != null) {
                _pendingAttachment.value = PendingAttachment(uri = uri, bitmap = bitmap)
            } else {
                _snackbarMessage.value = "Could not load selected image. Try another photo."
            }
        }
    }

    fun removeAttachment() {
        _pendingAttachment.value = null
    }

    fun sendMessage(overridePrompt: String? = null) {
        val textToSend = (overridePrompt ?: _inputText.value).trim()
        val attachment = _pendingAttachment.value
        if (textToSend.isEmpty() && attachment == null) return
        if (activeGenerationJob?.isActive == true) return

        val prompt = textToSend.ifEmpty { "Please describe and analyze this image." }
        val bitmap = attachment?.bitmap
        val mode = _activeModelMode.value
        val language = preferences.value.replyLanguage

        if (overridePrompt == null) {
            _inputText.value = ""
            _pendingAttachment.value = null
        }

        val currentMessages = (messagesState.value as? UiState.Success)?.data ?: emptyList()

        activeGenerationJob = viewModelScope.launch {
            try {
                var convId = _selectedConversationId.value
                if (convId == null) {
                    val autoTitle = generateConversationTitle(prompt)
                    val createResult = chatRepository.createConversation(
                        title = autoTitle,
                        preview = prompt.take(140),
                        modelMode = mode
                    )
                    val newId = createResult.getOrNull()
                    if (newId == null) {
                        val err = createResult.exceptionOrNull()?.localizedMessage
                            ?: "Could not start conversation."
                        _streamState.value = StreamState.Error(err)
                        lastFailedPrompt = prompt to bitmap
                        return@launch
                    }
                    convId = newId
                    _selectedConversationId.value = newId
                }

                _streamState.value = StreamState.Thinking(convId)

                val userWrite = chatRepository.addMessage(
                    conversationId = convId,
                    role = MessageRole.USER,
                    text = prompt,
                    attachedImage = bitmap != null
                )
                if (userWrite.isFailure) {
                    val err = userWrite.exceptionOrNull()?.localizedMessage
                        ?: "Failed to save your message."
                    _streamState.value = StreamState.Error(err)
                    lastFailedPrompt = prompt to bitmap
                    return@launch
                }

                chatRepository.updateConversationMetadata(
                    conversationId = convId,
                    preview = prompt.take(140),
                    modelMode = mode
                )

                val result = aiRepository.streamChatReply(
                    history = currentMessages,
                    userPrompt = prompt,
                    attachedImage = bitmap,
                    mode = mode,
                    language = language,
                    onChunk = { accumulated, modelName ->
                        _streamState.value = StreamState.Streaming(
                            conversationId = convId,
                            text = accumulated,
                            modelName = modelName
                        )
                    }
                )

                val saveReply = chatRepository.addMessage(
                    conversationId = convId,
                    role = MessageRole.MODEL,
                    text = result.text,
                    modelName = result.modelName
                )
                if (saveReply.isFailure) {
                    _snackbarMessage.value = "Reply received, but failed to sync to cloud."
                }
                chatRepository.updateConversationMetadata(
                    conversationId = convId,
                    preview = result.text.replace('\n', ' ').take(160)
                )
                lastFailedPrompt = null
                _streamState.value = StreamState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                lastFailedPrompt = prompt to bitmap
                _streamState.value = StreamState.Error(
                    "Response timed out. Check your connection and try again."
                )
            } catch (e: CancellationException) {
                if (_streamState.value is StreamState.Thinking ||
                    _streamState.value is StreamState.Streaming
                ) {
                    _streamState.value = StreamState.Idle
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                lastFailedPrompt = prompt to bitmap
                _streamState.value = StreamState.Error(
                    e.localizedMessage ?: "Unable to reach Nova AI right now."
                )
            }
        }
    }

    fun retryLastPrompt() {
        val last = lastFailedPrompt ?: return
        _streamState.value = StreamState.Idle
        sendMessage(overridePrompt = last.first)
    }

    fun regenerateLastReply() {
        val convId = _selectedConversationId.value ?: return
        if (activeGenerationJob?.isActive == true) return
        val messages = (messagesState.value as? UiState.Success)?.data ?: return
        if (messages.isEmpty()) return

        val lastMsg = messages.last()
        val lastUserIdx = messages.indexOfLast { it.resolvedRole == MessageRole.USER }
        if (lastUserIdx < 0) return

        val userMsg = messages[lastUserIdx]
        val historyBefore = messages.take(lastUserIdx)
        val existingModelId = if (lastMsg.resolvedRole == MessageRole.MODEL) lastMsg.id else null
        val mode = _activeModelMode.value
        val language = preferences.value.replyLanguage

        activeGenerationJob = viewModelScope.launch {
            try {
                _streamState.value = StreamState.Thinking(convId)
                val result = aiRepository.streamChatReply(
                    history = historyBefore,
                    userPrompt = userMsg.text,
                    attachedImage = null,
                    mode = mode,
                    language = language,
                    onChunk = { accumulated, modelName ->
                        _streamState.value = StreamState.Streaming(
                            conversationId = convId,
                            text = accumulated,
                            modelName = modelName
                        )
                    }
                )
                if (existingModelId != null) {
                    chatRepository.updateMessageText(
                        conversationId = convId,
                        messageId = existingModelId,
                        newText = result.text,
                        modelName = result.modelName
                    )
                } else {
                    chatRepository.addMessage(
                        conversationId = convId,
                        role = MessageRole.MODEL,
                        text = result.text,
                        modelName = result.modelName
                    )
                }
                chatRepository.updateConversationMetadata(
                    conversationId = convId,
                    preview = result.text.replace('\n', ' ').take(160)
                )
                _streamState.value = StreamState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Regenerate timed out", e)
                _streamState.value = StreamState.Error("Regeneration timed out. Please try again.")
            } catch (e: CancellationException) {
                _streamState.value = StreamState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Regenerate failed", e)
                _streamState.value = StreamState.Error(
                    e.localizedMessage ?: "Failed to regenerate reply."
                )
            }
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        if (_streamState.value is StreamState.Thinking ||
            _streamState.value is StreamState.Streaming
        ) {
            _streamState.value = StreamState.Idle
        }
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val result = chatRepository.updateConversationMetadata(conversationId, title = trimmed)
            if (result.isFailure) {
                _snackbarMessage.value = "Failed to rename conversation."
            }
        }
    }

    fun togglePinConversation(conversation: Conversation) {
        viewModelScope.launch {
            val result = chatRepository.updateConversationMetadata(
                conversationId = conversation.id,
                pinned = !conversation.pinned
            )
            if (result.isFailure) {
                _snackbarMessage.value = "Failed to update pin status."
            }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_selectedConversationId.value == conversationId) {
                startNewChat()
            }
            val result = chatRepository.deleteConversation(conversationId)
            if (result.isFailure) {
                _snackbarMessage.value = "Failed to delete conversation."
            }
        }
    }

    private fun generateConversationTitle(prompt: String): String {
        val cleaned = prompt.replace(Regex("\\s+"), " ").trim()
        return if (cleaned.length <= 42) cleaned else cleaned.take(40).trimEnd() + "…"
    }

    private fun decodeAndScaleBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val maxSide = maxOf(info.size.width, info.size.height)
                    if (maxSide > MAX_IMAGE_DIM) {
                        val scale = MAX_IMAGE_DIM.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } ?: return null

            val maxSide = maxOf(raw.width, raw.height)
            if (maxSide > MAX_IMAGE_DIM) {
                val scale = MAX_IMAGE_DIM.toFloat() / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                raw
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode attached image", e)
            null
        }
    }
}
