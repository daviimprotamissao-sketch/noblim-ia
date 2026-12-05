package com.xtra.noblim.engine.memory

import java.nio.file.Files
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class MemoryEngineTest {
    @TempDir
    lateinit var temp: Path

    private fun key() = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")

    @Test
    fun remembersAndRecallsOnlyWithinUserScope() {
        val engine = MemoryEngine(InMemoryMemoryStore())
        val saved = engine.remember("user-a", "Prefere respostas em português", MemoryKind.PREFERENCE, 5)
        engine.remember("user-b", "Prefere respostas em inglês", MemoryKind.PREFERENCE, 5)

        val matches = engine.recall(MemoryQuery("user-a", "português", limit = 5))

        assertEquals(1, matches.size)
        assertEquals(saved.id, matches.single().record.id)
    }

    @Test
    fun encryptedFileStoreSurvivesRecreationAndDoesNotWritePlaintext() {
        val path = temp.resolve("memories.bin")
        val firstEngine = MemoryEngine(EncryptedFileMemoryStore(path, key()))
        val saved = firstEngine.remember("user-a", "Projeto secreto Noblim", MemoryKind.PROJECT)

        val raw = Files.readAllBytes(path).toString(Charsets.ISO_8859_1)
        assertFalse(raw.contains("Projeto secreto Noblim"))

        val secondEngine = MemoryEngine(EncryptedFileMemoryStore(path, key()))
        val restored = secondEngine.all("user-a").single()

        assertEquals(saved.id, restored.id)
        assertEquals("Projeto secreto Noblim", restored.content)
    }

    @Test
    fun userCannotDeleteAnotherUsersMemory() {
        val store = InMemoryMemoryStore()
        val engine = MemoryEngine(store)
        val saved = engine.remember("owner", "My preference", MemoryKind.PREFERENCE)

        assertFalse(engine.forget("intruder", saved.id))
        assertTrue(engine.forget("owner", saved.id))
        assertTrue(engine.all("owner").isEmpty())
    }

    @Test
    fun filtersByKindAndRanksExactPhraseHigher() {
        val engine = MemoryEngine(InMemoryMemoryStore())
        val preference = engine.remember("user", "Gosta de desenvolver projetos Android", MemoryKind.PREFERENCE, 3)
        engine.remember("user", "Projetos Android usam Kotlin", MemoryKind.FACT, 3)

        val matches = engine.recall(MemoryQuery("user", "desenvolver projetos Android", setOf(MemoryKind.PREFERENCE)))

        assertEquals(1, matches.size)
        assertEquals(preference.id, matches.single().record.id)
    }
}
