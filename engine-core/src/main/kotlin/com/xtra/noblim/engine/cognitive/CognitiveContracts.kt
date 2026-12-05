package com.xtra.noblim.engine.cognitive

import java.time.Instant
import java.util.concurrent.CancellationException

fun interface Planner { fun createPlan(task: CognitiveTask, availableTools: List<ToolDescriptor>): Plan }
interface ToolRegistry { fun all(): List<ToolDescriptor>; fun find(name: String): ToolDescriptor? }
fun interface ToolExecutor { fun execute(call: ToolCall): ToolExecution }
data class ToolExecution(val success: Boolean, val output: String)
fun interface PermissionPolicy { fun isAllowed(task: CognitiveTask, tool: ToolDescriptor): Boolean }
object DenyAllPermissionPolicy : PermissionPolicy { override fun isAllowed(task: CognitiveTask, tool: ToolDescriptor) = false }
fun interface ApprovalGate { fun isApproved(task: CognitiveTask, step: PlanStep, tool: ToolDescriptor): Boolean }
interface AuditLog { fun record(taskId: TaskId, event: String, detail: String) }
interface TaskStore { fun save(task: CognitiveTask); fun get(taskId: TaskId): CognitiveTask? }

class InMemoryTaskStore : TaskStore {
    private val tasks = LinkedHashMap<TaskId, CognitiveTask>()
    @Synchronized override fun save(task: CognitiveTask) { tasks[task.id] = task }
    @Synchronized override fun get(taskId: TaskId): CognitiveTask? = tasks[taskId]
}
class InMemoryToolRegistry(tools: List<ToolDescriptor>) : ToolRegistry {
    private val entries = tools.associateBy { it.name }
    init { require(entries.size == tools.size) { "Tool names must be unique." } }
    override fun all() = entries.values.toList()
    override fun find(name: String) = entries[name]
}
class NoOpAuditLog : AuditLog { override fun record(taskId: TaskId, event: String, detail: String) = Unit }

class AgentLoop(
    private val planner: Planner, private val registry: ToolRegistry, private val executor: ToolExecutor,
    private val permissionPolicy: PermissionPolicy = DenyAllPermissionPolicy,
    private val approvalGate: ApprovalGate = ApprovalGate { _, _, _ -> false },
    private val audit: AuditLog = NoOpAuditLog(), private val store: TaskStore,
    private val maxSteps: Int = 12, private val maxReplans: Int = 3
) {
    init { require(maxSteps > 0); require(maxReplans >= 0) }

    fun start(goal: String): AgentRunResult {
        val normalized = goal.trim()
        require(normalized.isNotBlank()) { "Task goal cannot be blank." }
        val task = CognitiveTask(goal = normalized)
        store.save(task)
        return run(task.id)
    }

    fun resume(taskId: TaskId): AgentRunResult {
        val task = store.get(taskId) ?: throw IllegalArgumentException("Task not found.")
        require(task.state != TaskState.CANCELLED && task.state != TaskState.COMPLETED) { "Task is not resumable." }
        return run(taskId)
    }

    fun run(taskId: TaskId): AgentRunResult {
        var task = store.get(taskId) ?: throw IllegalArgumentException("Task not found.")
        var executedSteps = 0
        var replans = 0
        task = task.copy(state = TaskState.RUNNING, updatedAt = Instant.now())
        persist(task, "task_started", "Execution started.")

        while (executedSteps < maxSteps) {
            if (Thread.currentThread().isInterrupted) {
                task = task.copy(state = TaskState.CANCELLED, updatedAt = Instant.now())
                persist(task, "task_cancelled", "Thread interruption observed.")
                return AgentRunResult.Cancelled(task)
            }
            val plan = try { planner.createPlan(task, registry.all()) }
            catch (cancelled: CancellationException) {
                task = task.copy(state = TaskState.CANCELLED, updatedAt = Instant.now())
                persist(task, "task_cancelled", "Planner cancelled.")
                return AgentRunResult.Cancelled(task)
            } catch (error: Exception) {
                task = task.copy(state = TaskState.FAILED, updatedAt = Instant.now())
                persist(task, "planning_failed", error.message ?: "Planner failed.")
                return AgentRunResult.Failed(task, error.message ?: "Planner failed.")
            }

            if (plan.isComplete) {
                task = task.copy(state = TaskState.COMPLETED, result = plan.completionMessage, updatedAt = Instant.now())
                persist(task, "task_completed", plan.completionMessage.orEmpty())
                return AgentRunResult.Completed(task)
            }
            val step = plan.steps.firstOrNull { it.id !in task.completedStepIds }
            if (step == null) return fail(task, "Planner returned no new executable step.")
            val tool = registry.find(step.call.toolName)
            if (tool == null) {
                task = observe(task, step, false, "Unknown tool: ${step.call.toolName}")
                audit.record(task.id, "tool_denied", "Unknown tool.")
                if (++replans > maxReplans) return fail(task, "Replanning limit reached after unknown tool.")
                continue
            }
            if (!policyAllows(task, tool)) {
                task = observe(task, step, false, "Permission denied.")
                audit.record(task.id, "tool_denied", "Permission denied for ${tool.name}.")
                if (++replans > maxReplans) return fail(task, "Permission denied; replanning limit reached.")
                continue
            }
            if (tool.risk != ToolRisk.SAFE && !approvalAllows(task, step, tool)) {
                task = task.copy(state = TaskState.WAITING_APPROVAL, pendingApproval = step, updatedAt = Instant.now())
                persist(task, "approval_required", "Explicit approval required for ${tool.name}.")
                return AgentRunResult.AwaitingApproval(task, step)
            }
            val outcome = try { executor.execute(step.call) }
            catch (cancelled: CancellationException) {
                task = task.copy(state = TaskState.CANCELLED, updatedAt = Instant.now())
                persist(task, "task_cancelled", "Tool execution cancelled.")
                return AgentRunResult.Cancelled(task)
            } catch (error: Exception) { ToolExecution(false, error.message ?: "Tool execution failed.") }
            task = observe(task, step, outcome.success, outcome.output)
            audit.record(task.id, if (outcome.success) "tool_succeeded" else "tool_failed", "${tool.name}: ${outcome.output.take(500)}")
            executedSteps++
            if (!outcome.success && ++replans > maxReplans) return fail(task, "Tool failed; replanning limit reached.")
        }
        task = task.copy(state = TaskState.READY, updatedAt = Instant.now())
        persist(task, "step_limit_reached", "Maximum steps reached; task can be resumed.")
        return AgentRunResult.LimitReached(task)
    }

    private fun policyAllows(task: CognitiveTask, tool: ToolDescriptor) = try { permissionPolicy.isAllowed(task, tool) } catch (_: Exception) { false }
    private fun approvalAllows(task: CognitiveTask, step: PlanStep, tool: ToolDescriptor) = try { approvalGate.isApproved(task, step, tool) } catch (_: Exception) { false }
    private fun observe(task: CognitiveTask, step: PlanStep, success: Boolean, output: String): CognitiveTask {
        val updated = task.copy(
            observations = (task.observations + TaskObservation(step.id, step.call.toolName, success, output.take(4_000))).takeLast(100),
            completedStepIds = if (success) task.completedStepIds + step.id else task.completedStepIds,
            pendingApproval = null, state = TaskState.RUNNING, updatedAt = Instant.now()
        )
        persist(updated, "step_observed", "${step.id}: success=$success")
        return updated
    }
    private fun fail(task: CognitiveTask, reason: String): AgentRunResult.Failed {
        val failed = task.copy(state = TaskState.FAILED, updatedAt = Instant.now())
        persist(failed, "task_failed", reason)
        return AgentRunResult.Failed(failed, reason)
    }
    private fun persist(task: CognitiveTask, event: String, detail: String) {
        store.save(task)
        audit.record(task.id, event, detail.take(1_000))
    }
}
