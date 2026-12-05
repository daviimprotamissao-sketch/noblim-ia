package com.xtra.noblimservice.engine

/**
 * A provider adapter is responsible for translating the canonical request to a
 * concrete API or local runtime and returning verified artifact references.
 * Implementations must not claim completion until the remote/local job is done.
 */
interface MultimodalProvider {
    val id: String
    val displayName: String
    val supportedModalities: Set<MediaModality>
    val priority: Int
        get() = 100

    suspend fun execute(request: MediaGenerationRequest): MediaTaskResult
}

class MultimodalProviderRegistry {
    private val providers = linkedMapOf<String, MultimodalProvider>()

    @Synchronized
    fun register(provider: MultimodalProvider) {
        require(provider.id.matches(Regex("[a-z0-9][a-z0-9._-]{1,63}"))) {
            "Invalid multimodal provider identifier."
        }
        require(provider.supportedModalities.isNotEmpty()) {
            "A multimodal provider must declare at least one capability."
        }
        check(providers.putIfAbsent(provider.id, provider) == null) {
            "Multimodal provider already registered: ${provider.id}"
        }
    }

    @Synchronized
    fun find(id: String): MultimodalProvider? = providers[id]

    @Synchronized
    fun candidates(modality: MediaModality): List<MultimodalProvider> =
        providers.values
            .filter { modality in it.supportedModalities }
            .sortedWith(compareBy<MultimodalProvider> { it.priority }.thenBy { it.id })

    @Synchronized
    fun list(): List<MultimodalProvider> = providers.values.toList()
}

/**
 * Routes media tasks to the highest-priority configured provider that explicitly
 * supports the requested modality. Failures are recorded and a secondary provider
 * may be attempted; unsupported providers are never called.
 */
class MultimodalEngine(
    private val providers: MultimodalProviderRegistry
) {
    suspend fun execute(request: MediaGenerationRequest): MediaTaskResult {
        val candidates = providers.candidates(request.modality)
        if (candidates.isEmpty()) {
            return MediaTaskResult(
                status = MediaTaskStatus.UNSUPPORTED,
                message = "Nenhum provedor configurado oferece ${request.modality}."
            )
        }

        val failures = mutableListOf<String>()
        for (provider in candidates) {
            val result = try {
                provider.execute(request)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                failures += "${provider.id}: ${error.message ?: "falha desconhecida"}"
                continue
            }

            if (result.status == MediaTaskStatus.COMPLETED) {
                return result.copy(providerId = result.providerId ?: provider.id)
            }
            if (result.status == MediaTaskStatus.UNSUPPORTED) {
                failures += "${provider.id}: capacidade não disponível para esta solicitação"
                continue
            }
            return result.copy(providerId = result.providerId ?: provider.id)
        }

        return MediaTaskResult(
            status = MediaTaskStatus.FAILED,
            message = if (failures.isEmpty()) {
                "Nenhum provedor conseguiu executar a tarefa."
            } else {
                "Todos os provedores compatíveis falharam: ${failures.joinToString("; ")}"
            }
        )
    }
}
