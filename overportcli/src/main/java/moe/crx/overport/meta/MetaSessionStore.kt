package moe.crx.overport.meta

import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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
        val target = sessionFile
        val temp = File(storageDirectory, "$SESSION_FILE_NAME.tmp")
        try {
            if (temp.exists()) {
                temp.delete()
            }
            temp.createNewFile()
            restrictToOwner(temp)
            temp.writeText(json.encodeToString(session))
            runCatching {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            }.getOrElse {
                Files.move(
                    temp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            restrictToOwner(target)
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    fun clear() {
        val file = sessionFile
        if (file.exists()) {
            file.delete()
        }
        val temp = File(storageDirectory, "$SESSION_FILE_NAME.tmp")
        if (temp.exists()) {
            temp.delete()
        }
    }

    private fun restrictToOwner(file: File) {
        file.setReadable(false, false)
        file.setWritable(false, false)
        file.setReadable(true, true)
        file.setWritable(true, true)
    }
}
