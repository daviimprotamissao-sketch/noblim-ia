package com.xtra.noblimservice.engine

import kotlinx.coroutines.CancellationException

/**
 * Coordinates a conversational turn without mixing user text with system guidance.
 * Tool execution remains explicit: a tool must be registered and pass ExecutionPolicy.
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

        val conversation = buildConversation(request, history)
        return try {
            AgentReply(provider.generate(request.text, conversation))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AgentReply("Não foi possível concluir a solicitação: ${error.message ?: "erro do provedor"}.")
        }
    }

    suspend fun respondWithFallback(
        request: AgentRequest,
        preferredProviderIds: List<String>,
        history: List<ChatMessage> = emptyList()
    ): AgentReply {
        val conversation = buildConversation(request, history)
        return when (
            val result = ModelRouter(providers).generate(
                prompt = request.text,
                history = conversation,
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
            PolicyDecision.Allowed -> try {
                tool.execute(context, input)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ToolResult("Falha na ferramenta: ${error.message ?: "erro desconhecido"}.", true)
            }
            is PolicyDecision.Denied -> ToolResult(decision.reason, true)
        }
    }

    private fun buildConversation(
        request: AgentRequest,
        history: List<ChatMessage>
    ): List<ChatMessage> = buildList {
        request.systemInstruction
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { add(ChatMessage(ChatMessage.Role.SYSTEM, it)) }
        addAll(history.filter { it.role != ChatMessage.Role.SYSTEM })
        add(ChatMessage(ChatMessage.Role.USER, request.text))
    }
}
