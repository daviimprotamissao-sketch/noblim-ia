package com.xtra.noblimservice.engine

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultimodalEngineTest {
    private class FakeProvider(
        override val id: String,
        override val supportedModalities: Set<MediaModality>,
        override val priority: Int = 100,
        private val result: MediaTaskResult
    ) : MultimodalProvider {
        override val displayName: String = id
        override suspend fun execute(request: MediaGenerationRequest): MediaTaskResult = result
    }

    private fun request(modality: MediaModality) = MediaGenerationRequest(
        prompt = "Create a test asset",
        modality = modality,
        requestId = "test-request-0001"
    )

    @Test
    fun unsupportedModalityDoesNotCallAnyProvider() = runBlocking {
        val registry = MultimodalProviderRegistry()
        val result = MultimodalEngine(registry).execute(request(MediaModality.VIDEO_GENERATION))

        assertEquals(MediaTaskStatus.UNSUPPORTED, result.status)
        assertTrue(result.artifacts.isEmpty())
    }

    @Test
    fun routesToDeclaredCapabilityAndReturnsProviderId() = runBlocking {
        val registry = MultimodalProviderRegistry()
        registry.register(
            FakeProvider(
                id = "image-provider",
                supportedModalities = setOf(MediaModality.IMAGE_GENERATION),
                result = MediaTaskResult(
                    status = MediaTaskStatus.COMPLETED,
                    artifacts = listOf(
                        MediaArtifact(
                            uri = "content://noblim/generated/image-1",
                            mimeType = "image/png",
                            modality = MediaModality.IMAGE_GENERATION
                        )
                    ),
                    message = "Image generated"
                )
            )
        )

        val result = MultimodalEngine(registry).execute(request(MediaModality.IMAGE_GENERATION))

        assertEquals(MediaTaskStatus.COMPLETED, result.status)
        assertEquals("image-provider", result.providerId)
        assertEquals(1, result.artifacts.size)
    }

    @Test
    fun fallsBackWhenHigherPriorityProviderThrows() = runBlocking {
        val registry = MultimodalProviderRegistry()
        registry.register(
            FakeProvider(
                id = "primary",
                supportedModalities = setOf(MediaModality.SPEECH_TO_TEXT),
                priority = 1,
                result = MediaTaskResult(MediaTaskStatus.FAILED, message = "unused")
            ).let { failing ->
                object : MultimodalProvider by failing {
                    override suspend fun execute(request: MediaGenerationRequest): MediaTaskResult {
                        error("temporary outage")
                    }
                }
            }
        )
        registry.register(
            FakeProvider(
                id = "backup",
                supportedModalities = setOf(MediaModality.SPEECH_TO_TEXT),
                priority = 2,
                result = MediaTaskResult(
                    status = MediaTaskStatus.COMPLETED,
                    message = "Transcription complete"
                )
            )
        )

        val result = MultimodalEngine(registry).execute(request(MediaModality.SPEECH_TO_TEXT))

        assertEquals(MediaTaskStatus.COMPLETED, result.status)
        assertEquals("backup", result.providerId)
    }
}
