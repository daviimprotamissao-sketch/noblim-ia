package com.xtra.noblim.engine.conversation

/**
 * Boundary between conversation orchestration and an actual language model.
 * Implementations must execute a model; they must not fabricate a response.
 */
interface InferenceRuntime {
    val runtimeId: String
    fun generate(request: InferenceRequest): InferenceResponse
}
