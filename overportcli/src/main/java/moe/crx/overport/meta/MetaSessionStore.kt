package moe.crx.overport.meta

import kotlinx.serialization.json.Json
import java.io.File

class MetaSessionStore(private val storageDirectory: File) {
    companion object {
        private const val SESSION_FILE_NAME = "meta_session.json"
        private val json = Json { ignoreUnknownKeys = true }
    }

    private val sessionFile: File
        get() = File(storageDirectory, SESSION_FILE_NAME)

    fun load(): MetaAccountSession? {
        val file = sessionFile
        if (!file.isFile) {
            return null
        }
        return runCatching {
            val session = json.decodeFromString<MetaAccountSession>(file.readText())
            session.takeIf { MetaTokenValidator.isValidUserToken(it.accessToken) }
        }.getOrNull()
    }

    fun save(session: MetaAccountSession) {
        storageDirectory.mkdirs()
        val file = sessionFile
        file.writeText(json.encodeToString(session))
        file.setReadable(false, false)
        file.setWritable(false, false)
        file.setReadable(true, true)
        file.setWritable(true, true)
    }

    fun clear() {
        val file = sessionFile
        if (file.exists()) {
            file.delete()
        }
    }
}
