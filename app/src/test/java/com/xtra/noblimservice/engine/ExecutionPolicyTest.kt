package com.xtra.noblimservice.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExecutionPolicyTest {
    private val tool = object : NoblimTool {
        override val descriptor = ToolDescriptor(
            id = "workspace.write",
            title = "Write workspace file",
            description = "Writes a file in the user workspace",
            requiredCapabilities = setOf(ToolCapability.WORKSPACE_WRITE),
            requiresApproval = true
        )

        override suspend fun execute(context: ToolContext, input: String) =
            ToolResult("written")
    }

    @Test
    fun sensitiveToolIsDeniedWithoutApproval() {
        val result = ExecutionPolicy().authorize(
            tool,
            ToolContext(ConversationId("test-conversation"))
        )

        assertTrue(result is PolicyDecision.Denied)
        assertEquals(
            "Esta ação exige aprovação explícita.",
            (result as PolicyDecision.Denied).reason
        )
    }

    @Test
    fun sensitiveToolIsDeniedWhenCapabilityWasNotGranted() {
        val result = ExecutionPolicy().authorize(
            tool,
            ToolContext(ConversationId("test-conversation"), userApproved = true)
        )

        assertTrue(result is PolicyDecision.Denied)
        assertTrue((result as PolicyDecision.Denied).reason.contains("WORKSPACE_WRITE"))
    }

    @Test
    fun sensitiveToolIsAllowedOnlyAfterApprovalAndCapabilityGrant() {
        val result = ExecutionPolicy().authorize(
            tool,
            ToolContext(
                ConversationId("test-conversation"),
                userApproved = true,
                grantedCapabilities = setOf(ToolCapability.WORKSPACE_WRITE)
            )
        )

        assertEquals(PolicyDecision.Allowed, result)
    }
}
