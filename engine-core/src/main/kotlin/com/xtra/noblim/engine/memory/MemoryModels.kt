package com.xtra.noblim.engine.memory

import java.time.Instant
import java.util.UUID

@JvmInline
value class MemoryId(val value: String) {
    init { require(value.isNotBlank()) }
    companion object { fun newId() = MemoryId(UUID.randomUUID().toString()) }
}

enum class MemoryKind { FACT, PREFERENCE, GOAL, PROJECT, EPISODE }

data class MemoryRecord(
    val id: MemoryId = MemoryId.newId(),
    val userId: String,
    val kind: MemoryKind,
    val content: String,
    val importance: Int = 3,
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = createdAt
) {
    init {
        require(userId.isNotBlank()) { "Memory owner cannot be blank." }
        require(content.isNotBlank()) { "Memory content cannot be blank." }
        require(importance in 1..5) { "Importance must be between 1 and 5." }
    }
}

data class MemoryQuery(
    val userId: String,
    val text: String,
    val kinds: Set<MemoryKind> = emptySet(),
    val limit: Int = 8
) {
    init {
        require(userId.isNotBlank())
        require(text.isNotBlank())
        require(limit in 1..50)
    }
}

data class MemoryMatch(val record: MemoryRecord, val score: Int)
