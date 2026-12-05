package com.xtra.noblimservice.engine

/** Provider-neutral contract for on-device and remote model runtimes. */
enum class RuntimeLocation { LOCAL, CLOUD }
enum class RuntimeCapability { CHAT, REASONING, LONG_CONTEXT, TOOL_USE, MULTIMODAL }
enum class TaskComplexity { SIMPLE, STANDARD, COMPLEX }
enum class ExecutionRoute { LOCAL, CLOUD, UNAVAILABLE }

data class RuntimeDescriptor(
    val id: String,
    val displayName: String,
    val location: RuntimeLocation,
    val capabilities: Set<RuntimeCapability> = setOf(RuntimeCapability.CHAT)
) {
    init {
        require(id.matches(Regex("[a-z0-9][a-z0-9._-]{1,63}"))) { "Invalid runtime identifier" }
    }
}

data class InferenceRequest(
    val prompt: String,
    val history: List<ChatMessage> = emptyList(),
    val complexity: TaskComplexity = TaskComplexity.STANDARD
)

data class InferenceResult(
    val text: String,
    val runtimeId: String,
    val route: ExecutionRoute,
    val usedFallback: Boolean = false
)

interface InferenceRuntime {
    val descriptor: RuntimeDescriptor
    suspend fun generate(request: InferenceRequest): String
}

fun interface NetworkAvailability {
    fun isOnline(): Boolean
}

data class RoutingDecision(
    val route: ExecutionRoute,
    val runtime: InferenceRuntime?,
    val reason: String
)

/** Deterministic placement heuristic; this is not an AI model. */
class TaskComplexityClassifier {
    fun classify(prompt: String): TaskComplexity {
        val normalized = prompt.lowercase()
        val complexSignals = listOf(
            "pesquise", "pesquisa", "compare", "analise", "análise",
            "explique detalhadamente", "program", "código", "codigo", "debug",
            "arquitetura", "projeto", "planeje", "passo a passo", "documento",
            "pdf", "relatório", "relatorio", "investigue"
        )
        return when {
            prompt.length >= 900 || complexSignals.any(normalized::contains) -> TaskComplexity.COMPLEX
            prompt.length <= 220 -> TaskComplexity.SIMPLE
            else -> TaskComplexity.STANDARD
        }
    }
}

/**
 * Simple requests prefer local; complex requests prefer cloud. The alternate
 * eligible runtime is attempted after a failure. Cloud is never used offline.
 */
class HybridInferenceEngine(
    private val localRuntime: InferenceRuntime?,
    private val cloudRuntime: InferenceRuntime?,
    private val network: NetworkAvailability,
    private val classifier: TaskComplexityClassifier = TaskComplexityClassifier()
) {
    fun route(prompt: String): RoutingDecision {
        val complexity = classifier.classify(prompt)
        val online = network.isOnline()
        val local = localRuntime?.takeIf { RuntimeCapability.CHAT in it.descriptor.capabilities }
        val cloud = cloudRuntime?.takeIf {
            online && RuntimeCapability.CHAT in it.descriptor.capabilities
        }
        val preferred = if (complexity == TaskComplexity.COMPLEX) cloud ?: local else local ?: cloud

        return when {
            preferred == null -> RoutingDecision(
                ExecutionRoute.UNAVAILABLE, null,
                if (!online) "Sem internet e sem modelo local disponível."
                else "Nenhum runtime compatível está configurado."
            )
            preferred.descriptor.location == RuntimeLocation.LOCAL -> RoutingDecision(
                ExecutionRoute.LOCAL, preferred,
                if (complexity == TaskComplexity.COMPLEX && cloud == null)
                    "Modelo local selecionado como alternativa; a nuvem está indisponível."
                else "Tarefa direcionada ao processamento local."
            )
            else -> RoutingDecision(
                ExecutionRoute.CLOUD, preferred,
                if (complexity == TaskComplexity.COMPLEX)
                    "Tarefa complexa direcionada ao processamento na nuvem."
                else "Processamento local indisponível; usando a nuvem."
            )
        }
    }

    suspend fun respond(prompt: String, history: List<ChatMessage> = emptyList()): InferenceResult {
        val complexity = classifier.classify(prompt)
        val online = network.isOnline()
        val local = localRuntime?.takeIf { RuntimeCapability.CHAT in it.descriptor.capabilities }
        val cloud = cloudRuntime?.takeIf {
            online && RuntimeCapability.CHAT in it.descriptor.capabilities
        }
        val candidates = if (complexity == TaskComplexity.COMPLEX) {
            listOfNotNull(cloud, local)
        } else {
            listOfNotNull(local, cloud)
        }.distinctBy { it.descriptor.id }

        if (candidates.isEmpty()) {
            throw IllegalStateException(
                if (!online) "Sem internet e sem modelo local disponível."
                else "Nenhum runtime compatível está configurado."
            )
        }

        var lastError: Exception? = null
        candidates.forEachIndexed { index, runtime ->
            try {
                val output = runtime.generate(InferenceRequest(prompt, history, complexity))
                if (output.isBlank()) throw IllegalStateException("O runtime retornou uma resposta vazia.")
                return InferenceResult(
                    output,
                    runtime.descriptor.id,
                    if (runtime.descriptor.location == RuntimeLocation.LOCAL) ExecutionRoute.LOCAL else ExecutionRoute.CLOUD,
                    usedFallback = index > 0
                )
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw IllegalStateException("Todos os runtimes disponíveis falharam.", lastError)
    }
}
