package com.xtra.noblim.engine.conversation

interface ConversationStore {
    fun messages(conversationId: ConversationId): List<ConversationMessage>
    fun append(message: ConversationMessage)
}

/**
 * Small deterministic store for engine development and tests.
 * Production persistence will be supplied by an adapter later.
 */
class InMemoryConversationStore : ConversationStore {
    private val lock = Any()
    private val conversations = linkedMapOf<ConversationId, MutableList<ConversationMessage>>()

    override fun messages(conversationId: ConversationId): List<ConversationMessage> =
        synchronized(lock) { conversations[conversationId]?.toList().orEmpty() }

    override fun append(message: ConversationMessage) {
        synchronized(lock) {
            conversations.getOrPut(message.conversationId) { mutableListOf() }.add(message)
        }
    }
}
