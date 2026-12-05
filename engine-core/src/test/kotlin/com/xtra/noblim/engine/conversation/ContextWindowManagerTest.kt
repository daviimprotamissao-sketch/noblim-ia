package com.xtra.noblim.engine.conversation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ContextWindowManagerTest {
    @Test
    fun keepsNewestHistoryAndCurrentUserMessage() {
        val id = ConversationId("test")
        val history = listOf(
            ConversationMessage(conversationId = id, role = MessageRole.USER, content = "old"),
            ConversationMessage(conversationId = id, role = MessageRole.ASSISTANT, content = "middle")
        )

        val result = ContextWindowManager(15).build(null, history, "current")

        assertEquals(listOf("middle", "current"), result.map { it.content })
    }

    @Test
    fun rejectsCurrentMessageThatCannotFit() {
        assertFailsWith<IllegalArgumentException> {
            ContextWindowManager(4).build(null, emptyList(), "longer")
        }
    }
}
