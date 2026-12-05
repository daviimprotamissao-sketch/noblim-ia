package com.xtra.noblimservice.engine

import java.time.Instant

/**
 * Canonical capabilities understood by the Noblim multimodal orchestration layer.
 * Providers may implement one or more modalities; the engine never assumes that
 * a provider supports a capability until it declares it.
 */
enum class MediaModality {
    IMAGE_GENERATION,
    VIDEO_GENERATION,
    AUDIO_GENERATION,
    SPEECH_TO_TEXT,
    TEXT_TO_SPEECH,
    AUDIO_UNDERSTANDING,
    IMAGE_UNDERSTANDING,
    VIDEO_UNDERSTANDING
}

enum class MediaTaskStatus {
    COMPLETED,
    REJECTED,
    UNSUPPORTED,
    FAILED
}

data class MediaGenerationRequest(
    val prompt: String,
    val modality: MediaModality,
    val parameters: Map<String, String> = emptyMap(),
    val input: MediaInput? = null,
    val requestId: String
) {
    init {
        require(prompt.isNotBlank()) { "Prompt must not be blank." }
        require(requestId.matches(Regex("[A-Za-z0-9._-]{8,128}"))) {
            "Invalid request identifier."
        }
        require(parameters.size <= 64) { "Too many parameters." }
        require(parameters.all { (key, value) ->
            key.matches(Regex("[A-Za-z0-9._-]{1,64}")) && value.length <= 4096
        }) { "Invalid task parameters." }
    }
}

data class MediaInput(
    val uri: String,
    val mimeType: String,
    val displayName: String? = null
) {
    init {
        require(uri.isNotBlank() && uri.length <= 4096)
        require(mimeType.matches(Regex("[A-Za-z0-9!#$&^_.+-]+/[A-Za-z0-9!#$&^_.+-]+")))
        require(displayName == null || displayName.length <= 255)
    }
}

data class MediaArtifact(
    val uri: String,
    val mimeType: String,
    val modality: MediaModality,
    val displayName: String? = null,
    val durationMillis: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val metadata: Map<String, String> = emptyMap()
) {
    init {
        require(uri.isNotBlank() && uri.length <= 4096)
        require(mimeType.isNotBlank() && mimeType.length <= 128)
        require(durationMillis == null || durationMillis >= 0)
        require(width == null || width > 0)
        require(height == null || height > 0)
    }
}

data class MediaTaskResult(
    val status: MediaTaskStatus,
    val artifacts: List<MediaArtifact> = emptyList(),
    val message: String,
    val providerId: String? = null,
    val completedAt: Instant = Instant.now()
) {
    init {
        require(message.length <= 8192)
        require(artifacts.size <= 32)
        require(status == MediaTaskStatus.COMPLETED || artifacts.isEmpty()) {
            "Only completed tasks may return artifacts."
        }
    }
}
