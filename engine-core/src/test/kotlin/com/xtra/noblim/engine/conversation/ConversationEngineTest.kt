package com.xtra.noblim.engine.conversation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ConversationEngineTest {
    private class EchoRuntime : InferenceRuntime {
        override val runtimeId = "test-runtime"
        lateinit var lastRequest: InferenceRequest
        override fun generate(request: InferenceRequest): InferenceResponse {
            lastRequest = request
            return InferenceResponse("Resposta real do runtime de teste.")
        }
    }

    @Test
    fun sendsTurnAndPersistsBothMessages() {
        val store = InMemoryConversationStore()
        val runtime = EchoRuntime()
        val engine = ConversationEngine(store, ContextWindowManager(2_000), runtime)
        val id = ConversationId("conversation-1")

        val result = engine.send(id, "Olá, Noblim")

        assertIs<TurnResult.Success>(result)
        assertEquals(2, engine.history(id).size)
        assertEquals(MessageRole.USER, runtime.lastRequest.messages.last().role)
        assertEquals("Olá, Noblim", runtime.lastRequest.messages.last().content)
    }

    @Test
    fun doesNotInventResponseWhenRuntimeIsMissing() {
        val store = InMemoryConversationStore()
        val engine = ConversationEngine(store, ContextWindowManager(2_000), null)
        val id = ConversationId("conversation-2")

        val result = engine.send(id, "Oi")

        assertIs<TurnResult.ModelNotConfigured>(result)
        assertTrue(engine.history(id).isEmpty())
    }

    @Test
    fun rejectsBlankMessage() {
        val engine = ConversationEngine(
            InMemoryConversationStore(),
            ContextWindowManager(2_000),
            null
        )

        assertIs<TurnResult.InvalidInput>(engine.send(ConversationId("conversation-3"), "   "))
    }

    @Test
    fun recordsUserMessageButNotFakeAssistantMessageWhenRuntimeFails() {
        val brokenRuntime = object : InferenceRuntime {
            override val runtimeId = "broken"
            override fun generate(request: InferenceRequest): InferenceResponse {
                error("runtime unavailable")
            }
        }
        val engine = ConversationEngine(
            InMemoryConversationStore(),
            ContextWindowManager(2_000),
            brokenRuntime
        )
        val id = ConversationId("conversation-4")

        val result = engine.send(id, "Teste")

        assertIs<TurnResult.Failed>(result)
        assertEquals(listOf(MessageRole.USER), engine.history(id).map { it.role })
    }
}
