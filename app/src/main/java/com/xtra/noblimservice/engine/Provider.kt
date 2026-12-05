package com.xtra.noblimservice.engine

interface ModelProvider {
    val id: String
    val displayName: String
    suspend fun generate(prompt: String, conversation: List<ChatMessage>): String
}

data class ChatMessage(val role: Role, val content: String) {
    enum class Role { SYSTEM, USER, ASSISTANT }
}

class ProviderRegistry {
    private val providers = linkedMapOf<String, ModelProvider>()

    @Synchronized
    fun register(provider: ModelProvider) {
        require(provider.id.matches(Regex("[a-z0-9][a-z0-9._-]{1,63}")))
        check(providers.putIfAbsent(provider.id, provider) == null) {
            "Provider already registered: ${provider.id}"
        }
    }

    @Synchronized
    fun get(id: String): ModelProvider? = providers[id]

    @Synchronized
    fun list(): List<Pair<String, String>> =
        providers.values.map { it.id to it.displayName }
}
