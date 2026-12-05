package com.xtra.noblim.engine.memory

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.AtomicMoveNotSupportedException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface MemoryStore {
    fun list(userId: String): List<MemoryRecord>
    fun upsert(record: MemoryRecord)
    fun delete(userId: String, memoryId: MemoryId): Boolean
}

class InMemoryMemoryStore : MemoryStore {
    private val lock = Any()
    private val records = linkedMapOf<MemoryId, MemoryRecord>()

    override fun list(userId: String): List<MemoryRecord> = synchronized(lock) {
        records.values.filter { it.userId == userId }.sortedByDescending { it.updatedAt }
    }

    override fun upsert(record: MemoryRecord) = synchronized(lock) {
        records[record.id] = record
    }

    override fun delete(userId: String, memoryId: MemoryId): Boolean = synchronized(lock) {
        if (records[memoryId]?.userId != userId) false else records.remove(memoryId) != null
    }
}

/**
 * Encrypted, process-durable store for JVM/Android hosts.
 * The host must supply an AES key from secure key storage (Android Keystore in the
 * Android adapter). The key is never written by this class.
 */
class EncryptedFileMemoryStore(
    private val file: Path,
    private val key: SecretKey
) : MemoryStore {
    private val lock = Any()
    private val random = SecureRandom()
    private val records = linkedMapOf<MemoryId, MemoryRecord>()

    init {
        require(key.algorithm.equals("AES", ignoreCase = true)) { "An AES key is required." }
        synchronized(lock) { load() }
    }

    override fun list(userId: String): List<MemoryRecord> = synchronized(lock) {
        require(userId.isNotBlank())
        records.values.filter { it.userId == userId }.sortedByDescending { it.updatedAt }
    }

    override fun upsert(record: MemoryRecord) = synchronized(lock) {
        records[record.id] = record
        persist()
    }

    override fun delete(userId: String, memoryId: MemoryId): Boolean = synchronized(lock) {
        if (records[memoryId]?.userId != userId) return@synchronized false
        records.remove(memoryId)
        persist()
        true
    }

    private fun load() {
        if (!Files.exists(file)) return
        val encrypted = Files.readAllBytes(file)
        require(encrypted.size in (NONCE_BYTES + TAG_BYTES + 1)..MAX_FILE_BYTES) {
            "Encrypted memory file has an invalid size."
        }
        val nonce = encrypted.copyOfRange(0, NONCE_BYTES)
        val payload = encrypted.copyOfRange(NONCE_BYTES, encrypted.size)
        val plain = cipher(Cipher.DECRYPT_MODE, nonce).doFinal(payload)
        DataInputStream(ByteArrayInputStream(plain)).use { input ->
            require(input.readInt() == FORMAT_VERSION) { "Unsupported memory file version." }
            val count = input.readInt()
            require(count in 0..MAX_RECORDS) { "Memory record count is invalid." }
            repeat(count) {
                val id = MemoryId(input.readString())
                val userId = input.readString()
                val kind = MemoryKind.valueOf(input.readString())
                val content = input.readString()
                val importance = input.readInt()
                val createdAt = java.time.Instant.ofEpochMilli(input.readLong())
                val updatedAt = java.time.Instant.ofEpochMilli(input.readLong())
                val record = MemoryRecord(id, userId, kind, content, importance, createdAt, updatedAt)
                require(records.put(id, record) == null) { "Duplicate memory ID." }
            }
            require(input.available() == 0) { "Unexpected trailing memory data." }
        }
    }

    private fun persist() {
        require(records.size <= MAX_RECORDS) { "Memory record limit reached." }
        val plainBuffer = ByteArrayOutputStream()
        DataOutputStream(plainBuffer).use { output ->
            output.writeInt(FORMAT_VERSION)
            output.writeInt(records.size)
            records.values.forEach { record ->
                output.writeString(record.id.value)
                output.writeString(record.userId)
                output.writeString(record.kind.name)
                output.writeString(record.content)
                output.writeInt(record.importance)
                output.writeLong(record.createdAt.toEpochMilli())
                output.writeLong(record.updatedAt.toEpochMilli())
            }
        }
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val encrypted = cipher(Cipher.ENCRYPT_MODE, nonce).doFinal(plainBuffer.toByteArray())
        val bytes = nonce + encrypted
        require(bytes.size <= MAX_FILE_BYTES) { "Encrypted memory file limit reached." }
        file.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        val temp = file.resolveSibling(file.fileName.toString() + ".tmp")
        try {
            Files.write(temp, bytes)
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private fun cipher(mode: Int, nonce: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(AAD)
        }

    private fun DataOutputStream.writeString(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_STRING_BYTES) { "Memory field is too large." }
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readString(): String {
        val size = readInt()
        require(size in 0..MAX_STRING_BYTES && size <= available()) { "Invalid memory field size." }
        val bytes = ByteArray(size)
        readFully(bytes)
        return bytes.toString(Charsets.UTF_8)
    }

    private companion object {
        const val FORMAT_VERSION = 1
        const val NONCE_BYTES = 12
        const val TAG_BITS = 128
        const val TAG_BYTES = 16
        const val MAX_RECORDS = 10_000
        const val MAX_STRING_BYTES = 60_000
        const val MAX_FILE_BYTES = 20 * 1024 * 1024
        val AAD = "NOBLIM_MEMORY_V1".toByteArray(Charsets.UTF_8)
    }
}
