package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ModelMode(val label: String, val subtitle: String, val primaryModel: String) {
    SMART(
        label = "Smart",
        subtitle = "Deeper reasoning & coding",
        primaryModel = "gemini-4-hydrogen"
    ),
    FAST(
        label = "Fast",
        subtitle = "Instant everyday answers",
        primaryModel = "gemini-3.5-flash-lite"
    );

    companion object {
        fun fromRaw(raw: String?): ModelMode =
            entries.firstOrNull { it.name == raw } ?: SMART
    }
}

enum class MessageRole {
    USER,
    MODEL;

    companion object {
        fun fromRaw(raw: String?): MessageRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

enum class ReplyLanguage(val label: String, val instruction: String) {
    AUTO(
        label = "Auto",
        instruction = "Always reply in the same language and script the user writes in (including Bengali script, Banglish, or English)."
    ),
    ENGLISH(
        label = "English",
        instruction = "Reply primarily in clear, natural English."
    ),
    BENGALI(
        label = "বাংলা (Bengali)",
        instruction = "Reply primarily in natural, friendly Bengali (বাংলা script)."
    );

    companion object {
        fun fromRaw(raw: String?): ReplyLanguage =
            entries.firstOrNull { it.name == raw } ?: AUTO
    }
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultModelMode: ModelMode = ModelMode.SMART,
    val replyLanguage: ReplyLanguage = ReplyLanguage.AUTO
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New chat",
    val lastMessagePreview: String = "",
    val pinned: Boolean = false,
    val modelMode: String = ModelMode.SMART.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedMode: ModelMode
        get() = ModelMode.fromRaw(modelMode)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = MessageRole.USER.name,
    val text: String = "",
    val attachedImage: Boolean = false,
    val modelName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val resolvedRole: MessageRole
        get() = MessageRole.fromRaw(role)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface StreamState {
    data object Idle : StreamState
    data class Thinking(val conversationId: String) : StreamState
    data class Streaming(val conversationId: String, val text: String, val modelName: String) : StreamState
    data class Error(val message: String) : StreamState
}
