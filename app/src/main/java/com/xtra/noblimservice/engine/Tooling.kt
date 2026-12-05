package com.xtra.noblimservice.engine

interface NoblimTool {
    val descriptor: ToolDescriptor
    suspend fun execute(context: ToolContext, input: String): ToolResult
}

class ToolRegistry {
    private val tools = linkedMapOf<String, NoblimTool>()

    @Synchronized
    fun register(tool: NoblimTool) {
        require(tool.descriptor.id.matches(Regex("[a-z0-9][a-z0-9._-]{1,63}"))) {
            "Invalid tool identifier"
        }
        check(tools.putIfAbsent(tool.descriptor.id, tool) == null) {
            "Tool already registered: ${tool.descriptor.id}"
        }
    }

    @Synchronized
    fun find(id: String): NoblimTool? = tools[id]

    @Synchronized
    fun available(): List<ToolDescriptor> = tools.values.map { it.descriptor }
}

class ExecutionPolicy {
    fun authorize(tool: NoblimTool, context: ToolContext): PolicyDecision {
        val descriptor = tool.descriptor
        if (descriptor.requiresApproval && !context.userApproved) {
            return PolicyDecision.Denied("Esta ação exige aprovação explícita.")
        }
        return PolicyDecision.Allowed
    }
}

sealed interface PolicyDecision {
    data object Allowed : PolicyDecision
    data class Denied(val reason: String) : PolicyDecision
}
