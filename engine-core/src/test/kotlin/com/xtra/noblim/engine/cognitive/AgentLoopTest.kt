package com.xtra.noblim.engine.cognitive

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AgentLoopTest {
    private val safeTool = ToolDescriptor("lookup", "Read-only lookup", risk = ToolRisk.SAFE)
    private fun step(id: String = "s1") = PlanStep(id, "Look something up", ToolCall("lookup"))

    @Test fun executesSafeToolAndCompletes() {
        val store = InMemoryTaskStore()
        var calls = 0
        val planner = Planner { task, _ ->
            if ("s1" in task.completedStepIds) Plan(emptyList(), true, "Done") else Plan(listOf(step()))
        }
        val loop = AgentLoop(planner, InMemoryToolRegistry(listOf(safeTool)), ToolExecutor {
            calls++; ToolExecution(true, "found")
        }, PermissionPolicy { _, _ -> true }, store = store)
        val result = assertIs<AgentRunResult.Completed>(loop.start("Find information"))
        assertEquals(1, calls)
        assertEquals("Done", result.task.result)
        assertEquals("found", result.task.observations.single().output)
    }

    @Test fun deniesByDefaultWithoutExecuting() {
        val store = InMemoryTaskStore()
        var calls = 0
        val loop = AgentLoop(Planner { _, _ -> Plan(listOf(step())) }, InMemoryToolRegistry(listOf(safeTool)),
            ToolExecutor { calls++; ToolExecution(true, "unexpected") }, store = store, maxReplans = 0)
        val result = assertIs<AgentRunResult.Failed>(loop.start("Do work"))
        assertEquals(0, calls)
        assertTrue(result.task.observations.single().output.contains("Permission denied"))
    }

    @Test fun dangerousToolWaitsForApproval() {
        val store = InMemoryTaskStore()
        val dangerous = safeTool.copy(risk = ToolRisk.DANGEROUS)
        val loop = AgentLoop(Planner { _, _ -> Plan(listOf(step())) }, InMemoryToolRegistry(listOf(dangerous)),
            ToolExecutor { ToolExecution(true, "executed") }, PermissionPolicy { _, _ -> true }, store = store)
        val result = assertIs<AgentRunResult.AwaitingApproval>(loop.start("Do risky work"))
        assertEquals(TaskState.WAITING_APPROVAL, result.task.state)
        assertEquals(0, result.task.observations.size)
    }

    @Test fun boundsFailedToolReplanning() {
        val store = InMemoryTaskStore()
        var plans = 0
        val loop = AgentLoop(Planner { _, _ -> plans++; Plan(listOf(step("s$plans"))) },
            InMemoryToolRegistry(listOf(safeTool)), ToolExecutor { ToolExecution(false, "unavailable") },
            PermissionPolicy { _, _ -> true }, store = store, maxReplans = 1)
        val result = assertIs<AgentRunResult.Failed>(loop.start("Try lookup"))
        assertEquals(2, plans)
        assertEquals(2, result.task.observations.size)
    }
}
