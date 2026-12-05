package com.xtra.noblim.engine.cognitive

import java.time.Instant
import java.util.UUID

@JvmInline
value class TaskId(val value: String) {
    init { require(value.isNotBlank()) }
    companion object { fun newId() = TaskId(UUID.randomUUID().toString()) }
}
enum class TaskState { READY, RUNNING, WAITING_APPROVAL, COMPLETED, FAILED, CANCELLED }
enum class ToolRisk { SAFE, SENSITIVE, DANGEROUS }

data class TaskObservation(val stepId: String, val toolName: String, val success: Boolean, val output: String, val createdAt: Instant = Instant.now())
data class ToolCall(val toolName: String, val arguments: Map<String, String> = emptyMap()) { init { require(toolName.isNotBlank()) } }
data class PlanStep(val id: String, val description: String, val call: ToolCall) { init { require(id.isNotBlank()); require(description.isNotBlank()) } }
data class Plan(val steps: List<PlanStep>, val isComplete: Boolean = false, val completionMessage: String? = null) {
    init { require(steps.map { it.id }.distinct().size == steps.size); require(!isComplete || steps.isEmpty()) }
}
data class ToolDescriptor(val name: String, val description: String, val requiredCapabilities: Set<String> = emptySet(), val risk: ToolRisk = ToolRisk.DANGEROUS) {
    init { require(name.isNotBlank()); require(description.isNotBlank()) }
}
data class CognitiveTask(
    val id: TaskId = TaskId.newId(), val goal: String, val state: TaskState = TaskState.READY,
    val observations: List<TaskObservation> = emptyList(), val completedStepIds: Set<String> = emptySet(),
    val pendingApproval: PlanStep? = null, val result: String? = null, val updatedAt: Instant = Instant.now()
) { init { require(goal.isNotBlank()) } }

sealed interface AgentRunResult {
    data class Completed(val task: CognitiveTask) : AgentRunResult
    data class AwaitingApproval(val task: CognitiveTask, val step: PlanStep) : AgentRunResult
    data class Failed(val task: CognitiveTask, val reason: String) : AgentRunResult
    data class Cancelled(val task: CognitiveTask) : AgentRunResult
    data class LimitReached(val task: CognitiveTask) : AgentRunResult
}
