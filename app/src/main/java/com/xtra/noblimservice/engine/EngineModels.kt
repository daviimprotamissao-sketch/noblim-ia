package com.xtra.noblimservice.engine

import java.time.Instant

@JvmInline
value class ConversationId(val value: String)

data class AgentRequest(
    val conversationId: ConversationId,
    val text: String,
    val createdAt: Instant = Instant.now(),
    /** Per-request behavior guidance, kept separate from the user message. */
    val systemInstruction: String? = null
)

data class AgentReply(
    val text: String,
    val actions: List<AgentAction> = emptyList()
)

sealed interface AgentAction {
    data class ToolRequested(val toolId: String, val reason: String) : AgentAction
    data class Notice(val message: String) : AgentAction
}

data class ToolContext(
    val conversationId: ConversationId,
    val userApproved: Boolean = false,
    /** Capabilities explicitly granted to this execution context by the app/user. */
    val grantedCapabilities: Set<ToolCapability> = emptySet()
)

data class ToolResult(
    val output: String,
    val isError: Boolean = false
)

data class ToolDescriptor(
    val id: String,
    val title: String,
    val description: String,
    val requiredCapabilities: Set<ToolCapability> = emptySet(),
    val requiresApproval: Boolean = true
)

enum class ToolCapability {
    WORKSPACE_READ,
    WORKSPACE_WRITE,
    NETWORK_ACCESS,
    DEVICE_ACCESS,
    PROCESS_EXECUTION,
    MEDIA_GENERATION
}

data class SkillManifest(
    val id: String,
    val name: String,
    val description: String,
    val version: String,
    val requiredCapabilities: Set<ToolCapability> = emptySet()
)
