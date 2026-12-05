package com.xtra.noblimservice.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridInferenceEngineTest {
    private class FakeRuntime(
        override val descriptor: RuntimeDescriptor,
        private val response: String = "ok",
        private val failure: Boolean = false
    ) : InferenceRuntime {
        var calls = 0
        override suspend fun generate(request: InferenceRequest): String {
            calls++
            if (failure) error("runtime unavailable")
            return response
        }
    }

    @Test
    fun simpleTaskPrefersLocalRuntime() = runBlocking {
        val local = FakeRuntime(RuntimeDescriptor("local.model", "Local", RuntimeLocation.LOCAL))
        val cloud = FakeRuntime(RuntimeDescriptor("cloud.model", "Cloud", RuntimeLocation.CLOUD))
        val result = HybridInferenceEngine(local, cloud, NetworkAvailability { true }).respond("Oi, tudo bem?")
        assertEquals(ExecutionRoute.LOCAL, result.route)
        assertEquals("local.model", result.runtimeId)
        assertEquals(1, local.calls)
        assertEquals(0, cloud.calls)
    }

    @Test
    fun complexTaskPrefersCloudRuntime() = runBlocking {
        val local = FakeRuntime(RuntimeDescriptor("local.model", "Local", RuntimeLocation.LOCAL))
        val cloud = FakeRuntime(RuntimeDescriptor("cloud.model", "Cloud", RuntimeLocation.CLOUD))
        val result = HybridInferenceEngine(local, cloud, NetworkAvailability { true })
            .respond("Pesquise e compare a arquitetura de três sistemas.")
        assertEquals(ExecutionRoute.CLOUD, result.route)
        assertEquals("cloud.model", result.runtimeId)
    }

    @Test
    fun offlineModeUsesLocalRuntime() = runBlocking {
        val local = FakeRuntime(RuntimeDescriptor("local.model", "Local", RuntimeLocation.LOCAL))
        val cloud = FakeRuntime(RuntimeDescriptor("cloud.model", "Cloud", RuntimeLocation.CLOUD))
        val result = HybridInferenceEngine(local, cloud, NetworkAvailability { false })
            .respond("Pesquise e compare três sistemas.")
        assertEquals(ExecutionRoute.LOCAL, result.route)
        assertFalse(result.usedFallback)
        assertEquals(0, cloud.calls)
    }

    @Test
    fun failedPreferredRuntimeFallsBackToLocal() = runBlocking {
        val local = FakeRuntime(RuntimeDescriptor("local.model", "Local", RuntimeLocation.LOCAL))
        val cloud = FakeRuntime(RuntimeDescriptor("cloud.model", "Cloud", RuntimeLocation.CLOUD), failure = true)
        val result = HybridInferenceEngine(local, cloud, NetworkAvailability { true })
            .respond("Pesquise e compare a arquitetura de três sistemas.")
        assertEquals(ExecutionRoute.LOCAL, result.route)
        assertTrue(result.usedFallback)
        assertEquals(1, local.calls)
    }

    @Test
    fun noRuntimeProducesUnavailableDecision() {
        val engine = HybridInferenceEngine(null, null, NetworkAvailability { false })
        assertEquals(ExecutionRoute.UNAVAILABLE, engine.route("Oi").route)
    }
}
