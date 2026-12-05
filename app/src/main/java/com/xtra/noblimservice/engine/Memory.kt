package com.xtra.noblimservice.engine

import java.time.Instant

data class MemoryEntry(
    val id: String,
    val ownerId: String,
    val text: String,
    val createdAt: Instant = Instant.now()
)

/**
 * Implementations must enforce owner scoping on every read and write.
 * Production storage will use encrypted-at-rest data and explicit retention controls.
 */
interface MemoryRepository {
    suspend fun save(entry: MemoryEntry)
    suspend fun search(ownerId: String, query: String, limit: Int = 20): List<MemoryEntry>
    suspend fun delete(ownerId: String, entryId: String)
}
