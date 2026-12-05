package com.xtra.noblim.engine.memory

import java.time.Instant
import java.util.Locale

/** User-scoped memory operations. Search is deterministic lexical ranking; embeddings can be added later. */
class MemoryEngine(private val store: MemoryStore) {
    fun remember(
        userId: String,
        content: String,
        kind: MemoryKind = MemoryKind.FACT,
        importance: Int = 3
    ): MemoryRecord {
        val normalizedUser = userId.trim()
        val normalizedContent = content.trim()
        require(normalizedUser.isNotBlank()) { "Memory owner cannot be blank." }
        require(normalizedContent.isNotBlank()) { "Memory content cannot be blank." }
        val record = MemoryRecord(
            userId = normalizedUser,
            kind = kind,
            content = normalizedContent,
            importance = importance
        )
        store.upsert(record)
        return record
    }

    fun recall(query: MemoryQuery): List<MemoryMatch> {
        val terms = tokens(query.text)
        if (terms.isEmpty()) return emptyList()
        return store.list(query.userId)
            .asSequence()
            .filter { query.kinds.isEmpty() || it.kind in query.kinds }
            .mapNotNull { record ->
                val content = record.content.lowercase(Locale.ROOT)
                val matching = terms.count { it in tokens(content) }
                if (matching == 0) null else {
                    val phraseBonus = if (content.contains(query.text.trim(), ignoreCase = true)) 3 else 0
                    MemoryMatch(record, matching * 10 + phraseBonus + record.importance)
                }
            }
            .sortedWith(compareByDescending<MemoryMatch> { it.score }.thenByDescending { it.record.updatedAt })
            .take(query.limit)
            .toList()
    }

    fun forget(userId: String, memoryId: MemoryId): Boolean =
        store.delete(userId.trim(), memoryId)

    fun all(userId: String): List<MemoryRecord> {
        require(userId.isNotBlank())
        return store.list(userId)
    }

    private fun tokens(value: String): Set<String> =
        value.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 }
            .toSet()
}
