package com.xtra.noblim.engine.conversation

import java.time.Instant
import java.util.UUID

@JvmInline
value class ConversationId(val value: String) {
    init {
        require(value.isNotBlank()) { "Conversation ID cannot be blank." }
    }

    companion object {
        fun newId(): ConversationId = ConversationId(UUID.randomUUID().toString())
    }
}

enum class MessageRole { SYSTEM, USER, ASSISTANT }

data class ConversationMessage(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: ConversationId,
    val role: MessageRole,
    val content: String,
    val createdAt: Instant = Instant.now()
) {
    init {
        require(id.isNotBlank()) { "Message ID cannot be blank." }
        require(content.isNotBlank()) { "Message content cannot be blank." }
    }
}

data class InferenceMessage(
    val role: MessageRole,
    val content: String
)

data class InferenceRequest(
    val conversationId: ConversationId,
    val messages: List<InferenceMessage>,
    val maxOutputTokens: Int
) {
    init {
        require(messages.isNotEmpty()) { "Inference context cannot be empty." }
        require(maxOutputTokens > 0) { "maxOutputTokens must be positive." }
    }
}

data class InferenceResponse(val text: String) {
    init {
        require(text.isNotBlank()) { "Model response cannot be blank." }
    }
}

sealed interface TurnResult {
    data class Success(
        val conversationId: ConversationId,
        val userMessage: ConversationMessage,
        val assistantMessage: ConversationMessage
    ) : TurnResult

    data class ModelNotConfigured(val conversationId: ConversationId) : TurnResult
    data class InvalidInput(val reason: String) : TurnResult
    data class Failed(val conversationId: ConversationId, val reason: String) : TurnResult
}
