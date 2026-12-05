package com.xtra.noblim.engine.conversation

import java.util.concurrent.CancellationException

data class ConversationEngineConfig(
    val systemInstruction: String = "Você é Noblim, um assistente útil, claro e honesto.",
    val maxContextCharacters: Int = 24_000,
    val maxOutputTokens: Int = 1_024
) {
    init {
        require(maxContextCharacters > 0)
        require(maxOutputTokens > 0)
    }
}

/**
 * Orchestrates a single conversational turn without depending on Android,
 * Firebase, UI code, or a hosted AI provider.
 */
class ConversationEngine(
    private val store: ConversationStore,
    private val contextWindow: ContextWindowManager,
    private val runtime: InferenceRuntime?,
    private val config: ConversationEngineConfig = ConversationEngineConfig()
) {
    fun send(conversationId: ConversationId, userText: String): TurnResult {
        val text = userText.trim()
        if (text.isEmpty()) return TurnResult.InvalidInput("A mensagem está vazia.")

        val activeRuntime = runtime
            ?: return TurnResult.ModelNotConfigured(conversationId)

        val history = store.messages(conversationId)
        val context = try {
            contextWindow.build(config.systemInstruction, history, text)
        } catch (error: IllegalArgumentException) {
            return TurnResult.InvalidInput(error.message ?: "Contexto inválido.")
        }

        val userMessage = ConversationMessage(
            conversationId = conversationId,
            role = MessageRole.USER,
            content = text
        )
        store.append(userMessage)

        return try {
            val response = activeRuntime.generate(
                InferenceRequest(
                    conversationId = conversationId,
                    messages = context,
                    maxOutputTokens = config.maxOutputTokens
                )
            )
            val assistantMessage = ConversationMessage(
                conversationId = conversationId,
                role = MessageRole.ASSISTANT,
                content = response.text.trim()
            )
            store.append(assistantMessage)
            TurnResult.Success(conversationId, userMessage, assistantMessage)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            TurnResult.Failed(
                conversationId,
                error.message?.takeIf(String::isNotBlank) ?: "Falha desconhecida na inferência."
            )
        }
    }

    fun history(conversationId: ConversationId): List<ConversationMessage> =
        store.messages(conversationId)
}
