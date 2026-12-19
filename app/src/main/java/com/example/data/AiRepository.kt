package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "NovaAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiReplyResult(
    val text: String,
    val modelName: String
)

class AiRepository {

    private fun buildSystemInstruction(language: ReplyLanguage): Content = content {
        text(
            "You are Nova AI, a thoughtful, concise, and deeply helpful mobile AI assistant. " +
                "Format answers cleanly with clear headings, bullet points, and fenced code blocks with language tags when showing code. " +
                "Never mention underlying platform or internal API names. " +
                language.instruction
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        language: ReplyLanguage
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = buildSystemInstruction(language)
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        mode: ModelMode,
        language: ReplyLanguage,
        block: suspend (model: GenerativeModel, modelName: String) -> T
    ): T {
        if (mode == ModelMode.FAST) {
            val fastModel = createModel(
                modelName = "gemini-3.5-flash-lite",
                level = ThinkingLevel.MINIMAL,
                language = language
            )
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                block(fastModel, "gemini-3.5-flash-lite")
            }
        }

        val primary = createModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            language = language
        )
        val fallback = createModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            language = language
        )

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primary, "gemini-4-hydrogen")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallback, "gemini-3.5-flash-lite")
        }
    }

    suspend fun streamChatReply(
        history: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap?,
        mode: ModelMode,
        language: ReplyLanguage,
        onChunk: (accumulatedText: String, modelName: String) -> Unit
    ): AiReplyResult {
        val recentHistory = history
            .filter { it.text.isNotBlank() }
            .takeLast(16)
            .map { msg ->
                val roleKey = if (msg.resolvedRole == MessageRole.MODEL) "model" else "user"
                content(role = roleKey) { text(msg.text) }
            }

        val outgoingContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(userPrompt.ifBlank { "Please describe and analyze this image." })
        }

        return runWithFallback(mode = mode, language = language) { model, modelName ->
            val chat = model.startChat(history = recentHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(outgoingContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString(), modelName)
                }
            }
            val finalReply = buffer.toString().trim()
            if (finalReply.isEmpty()) {
                throw IllegalStateException("Nova AI returned an empty response. Please try again.")
            }
            AiReplyResult(text = finalReply, modelName = modelName)
        }
    }
}
