package moe.crx.overport.meta

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class MetaSessionStoreTest {

    @Test
    fun savesLoadsOverwritesAndClearsSessionAtomically(@TempDir tempDir: File) {
        val store = MetaSessionStore(tempDir)
        assertNull(store.load())

        val first = MetaAccountSession(
            accessToken = "FRL1234567890abcdef1234567890",
            displayName = "Alice",
            userId = "user-1",
            savedAtEpochMs = 1000L,
        )
        store.save(first)
        assertEquals(first, store.load())
        assertFalse(File(tempDir, "meta_session.json.tmp").exists())

        val second = first.copy(displayName = "Bob")
        store.save(second)
        assertEquals(second, store.load())

        store.clear()
        assertNull(store.load())
        assertFalse(File(tempDir, "meta_session.json").exists())
    }
}
