package com.xtra.noblimservice.engine

/**
 * Orchestrates provider-backed conversation. It intentionally does not invent an
 * offline model: without a configured provider, it reports that no model is available.
 */
class AgentEngine(
    private val providers: ProviderRegistry,
    private val tools: ToolRegistry,
    private val policy: ExecutionPolicy = ExecutionPolicy()
) {
    suspend fun respond(
        request: AgentRequest,
        providerId: String?,
        history: List<ChatMessage> = emptyList()
    ): AgentReply {
        val provider = providerId?.let(providers::get)
            ?: return AgentReply(
                "Nenhum provedor de modelo está configurado. Adicione um provedor ou conecte um modelo local."
            )

        return try {
            val answer = provider.generate(request.text, history + ChatMessage(ChatMessage.Role.USER, request.text))
            AgentReply(answer)
        } catch (error: Exception) {
            AgentReply("Não foi possível concluir a solicitação: ${error.message ?: "erro do provedor"}.")
        }
    }

    suspend fun respondWithFallback(
        request: AgentRequest,
        preferredProviderIds: List<String>,
        history: List<ChatMessage> = emptyList()
    ): AgentReply {
        return when (
            val result = ModelRouter(providers).generate(
                prompt = request.text,
                history = history + ChatMessage(ChatMessage.Role.USER, request.text),
                preferredProviderIds = preferredProviderIds
            )
        ) {
            is RoutedResponse.Success -> AgentReply(result.text)
            is RoutedResponse.Failure -> AgentReply(
                "Não consegui obter uma resposta dos provedores configurados. ${result.reason}"
            )
        }
    }

    suspend fun runTool(
        toolId: String,
        context: ToolContext,
        input: String
    ): ToolResult {
        val tool = tools.find(toolId) ?: return ToolResult("Ferramenta desconhecida.", true)
        return when (val decision = policy.authorize(tool, context)) {
            PolicyDecision.Allowed -> runCatching { tool.execute(context, input) }
                .getOrElse { ToolResult("Falha na ferramenta: ${it.message ?: "erro desconhecido"}.", true) }
            is PolicyDecision.Denied -> ToolResult(decision.reason, true)
        }
    }
}
