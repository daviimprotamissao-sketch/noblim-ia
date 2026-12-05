package com.xtra.noblimservice.engine

/**
 * Routes a prompt across explicitly configured providers in priority order.
 * Failover only occurs for configured providers; it never invents credentials.
 */
class ModelRouter(
    private val providers: ProviderRegistry
) {
    suspend fun generate(
        prompt: String,
        history: List<ChatMessage>,
        preferredProviderIds: List<String>
    ): RoutedResponse {
        if (preferredProviderIds.isEmpty()) {
            return RoutedResponse.Failure("Nenhum provedor foi configurado.")
        }

        val failures = mutableListOf<String>()
        for (providerId in preferredProviderIds.distinct()) {
            val provider = providers.get(providerId) ?: continue
            try {
                val response = provider.generate(prompt, history)
                return RoutedResponse.Success(provider.id, response)
            } catch (error: Exception) {
                failures += "${provider.displayName}: ${error.message ?: "falha de conexão"}"
            }
        }
        return RoutedResponse.Failure(
            failures.takeIf { it.isNotEmpty() }?.joinToString("\n")
                ?: "Nenhum dos provedores selecionados está disponível."
        )
    }
}

sealed interface RoutedResponse {
    data class Success(val providerId: String, val text: String) : RoutedResponse
    data class Failure(val reason: String) : RoutedResponse
}
