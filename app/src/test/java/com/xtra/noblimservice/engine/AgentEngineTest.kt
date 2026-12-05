package com.xtra.noblimservice.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentEngineTest {
    private class RecordingProvider : ModelProvider {
        override val id = "test-provider"
        override val displayName = "Test Provider"
        var receivedPrompt: String? = null
        var receivedConversation: List<ChatMessage> = emptyList()

        override suspend fun generate(prompt: String, conversation: List<ChatMessage>): String {
            receivedPrompt = prompt
            receivedConversation = conversation
            return "Resposta de teste"
        }
    }

    @Test
    fun keepsSystemInstructionSeparateAndAddsUserMessageOnce() = runBlocking {
        val provider = RecordingProvider()
        val registry = ProviderRegistry().apply { register(provider) }
        val engine = AgentEngine(registry, ToolRegistry())
        val history = listOf(
            ChatMessage(ChatMessage.Role.USER, "Mensagem anterior"),
            ChatMessage(ChatMessage.Role.ASSISTANT, "Resposta anterior")
        )

        val reply = engine.respond(
            AgentRequest(
                conversationId = ConversationId("conversation-1"),
                text = "Pergunta atual",
                systemInstruction = "Responda de forma didática."
            ),
            providerId = provider.id,
            history = history
        )

        assertEquals("Resposta de teste", reply.text)
        assertEquals("Pergunta atual", provider.receivedPrompt)
        assertEquals(
            listOf(
                ChatMessage(ChatMessage.Role.SYSTEM, "Responda de forma didática."),
                ChatMessage(ChatMessage.Role.USER, "Mensagem anterior"),
                ChatMessage(ChatMessage.Role.ASSISTANT, "Resposta anterior"),
                ChatMessage(ChatMessage.Role.USER, "Pergunta atual")
            ),
            provider.receivedConversation
        )
    }

    @Test
    fun doesNotAddBlankSystemInstruction() = runBlocking {
        val provider = RecordingProvider()
        val engine = AgentEngine(ProviderRegistry().apply { register(provider) }, ToolRegistry())

        engine.respond(
            AgentRequest(ConversationId("conversation-2"), "Oi", systemInstruction = "  "),
            provider.id
        )

        assertEquals(listOf(ChatMessage(ChatMessage.Role.USER, "Oi")), provider.receivedConversation)
    }

    @Test
    fun reportsMissingProviderHonestly() = runBlocking {
        val engine = AgentEngine(ProviderRegistry(), ToolRegistry())

        val reply = engine.respond(
            AgentRequest(ConversationId("conversation-3"), "Oi"),
            providerId = null
        )

        assertTrue(reply.text.contains("Nenhum provedor"))
    }
}
