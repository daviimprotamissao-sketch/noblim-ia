package com.xtra.noblim.engine.conversation

class ContextWindowManager(private val maxContextCharacters: Int) {
    init {
        require(maxContextCharacters > 0) { "Context limit must be positive." }
    }

    /**
     * Keeps the newest complete messages that fit. The current user message is
     * mandatory; older context is discarded before the current request is lost.
     */
    fun build(
        systemInstruction: String?,
        history: List<ConversationMessage>,
        currentUserText: String
    ): List<InferenceMessage> {
        require(currentUserText.isNotBlank()) { "User message cannot be blank." }
        val normalizedSystem = systemInstruction?.trim()?.takeIf(String::isNotEmpty)
        val mandatorySize = currentUserText.length + (normalizedSystem?.length ?: 0)
        require(mandatorySize <= maxContextCharacters) {
            "Current message and system instruction exceed the context limit."
        }

        val selected = ArrayDeque<ConversationMessage>()
        var used = mandatorySize
        for (message in history.asReversed()) {
            if (message.content.length + used > maxContextCharacters) break
            selected.addFirst(message)
            used += message.content.length
        }

        return buildList {
            if (normalizedSystem != null) add(InferenceMessage(MessageRole.ASSISTANT, normalizedSystem))
            selected.forEach { add(InferenceMessage(it.role, it.content)) }
            add(InferenceMessage(MessageRole.USER, currentUserText))
        }
    }
}
