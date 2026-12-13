package moe.crx.overport.versions

import kotlinx.serialization.json.Json
import moe.crx.overport.update.SemanticVersionComparator
import moe.crx.overport.utils.HttpUtil
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

class VersionManager(
    val workingDirectory: File,
    private val downloader: (url: String, timeoutMs: Int) -> ByteArray = HttpUtil::download,
) {

    companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val VERSION = "1.3.0"
        private const val INDEX_TIMEOUT_MS = 10_000
        private const val ARCHIVE_TIMEOUT_MS = 30_000

        internal val RELEASE_DESCENDING_COMPARATOR: Comparator<OverportRelease> =
            Comparator { left, right ->
                SemanticVersionComparator.compare(right.version, left.version)
            }

        private fun isVersionLower(left: String, right: String): Boolean {
            return SemanticVersionComparator.compare(left, right) < 0
        }

        fun isIncompatible(release: OverportRelease): Boolean {
            return release.appRequired?.let { isVersionLower(VERSION, it) } ?: false
        }

        internal fun extractZipSafely(archiveBytes: ByteArray, destinationDir: File) {
            destinationDir.mkdirs()
            val rootCanonical = destinationDir.canonicalFile
            val rootPrefix = if (rootCanonical.path.endsWith(File.separator)) {
                rootCanonical.path
            } else {
                rootCanonical.path + File.separator
            }

            ZipInputStream(archiveBytes.inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    try {
                        val target = destinationDir.resolve(entry.name).canonicalFile
                        if (target.path != rootCanonical.path && !target.path.startsWith(rootPrefix)) {
                            throw SecurityException("Zip entry escapes target directory: ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else {
                            target.parentFile?.mkdirs()
                            FileOutputStream(target).use { out ->
                                zip.copyTo(out)
                            }
                        }
                    } finally {
                        zip.closeEntry()
                    }
                }
            }
        }
    }

    private fun appendInstalled(version: OverportRelease) {
        workingDirectory.mkdirs()
        val file = File(workingDirectory, "installed.json")

        val installed = (installed() + version).distinctBy { it.version }
        val text = json.encodeToString(ReleasesIndex(installed))

        file.writeText(text)
    }

    fun uninstall(version: String) {
        val file = File(workingDirectory, "installed.json")

        val installed = installed()
        val selected = versionSelector(version, installed, true) ?: return
        val processed = installed.filter { it.version != selected.version }
        val text = json.encodeToString(ReleasesIndex(processed))

        val librariesDir = workingDirectory.resolve("libraries/${selected.version}")
        if (librariesDir.isDirectory) {
            librariesDir.deleteRecursively()
        }

        file.writeText(text)
    }

    private fun versionSelector(
        version: String,
        releases: List<OverportRelease>,
        ignoreCompatibility: Boolean
    ): OverportRelease? {
        val check: (OverportRelease) -> Boolean = {
            !isIncompatible(it) || ignoreCompatibility
        }

        return when (version) {
            "experimental" -> {
                releases.firstOrNull { it.isExperimental && check(it) }
            }

            "latest" -> {
                releases.firstOrNull { check(it) }
            }

            else -> {
                releases.firstOrNull { it.version == version && check(it) }
            }
        }
    }

    fun checkout(version: String): String? {
        val availableEntry = versionSelector(version, available(), false)
        val installedEntry = availableEntry ?: versionSelector(version, installed(), false)

        if (installedEntry != null) {
            val librariesDir = workingDirectory.resolve("libraries/${installedEntry.version}")
            if (librariesDir.isDirectory) {
                appendInstalled(installedEntry)
                return installedEntry.version
            }
        }

        val entry = availableEntry ?: return null
        val downloadUrl = entry.downloadUrl ?: return null
        val librariesDir = workingDirectory.resolve("libraries/${entry.version}")

        val downloadedArchive = runCatching {
            downloader(downloadUrl, ARCHIVE_TIMEOUT_MS)
        }.getOrElse {
            librariesDir.deleteRecursively()
            return null
        }

        val extracted = runCatching {
            extractZipSafely(downloadedArchive, librariesDir)
        }
        if (extracted.isFailure) {
            librariesDir.deleteRecursively()
            return null
        }

        appendInstalled(entry)

        return entry.version
    }

    fun getLibraries(version: String): File {
        val entry = installed().firstOrNull { it.version == version }
        checkNotNull(entry)
        check(!isIncompatible(entry))

        return workingDirectory.resolve("libraries/${entry.version}")
    }

    fun installed(): List<OverportRelease> {
        val file = File(workingDirectory, "installed.json")

        runCatching {
            val resultBytes = file.readBytes()
            val index = json.decodeFromString<ReleasesIndex>(String(resultBytes))
            return index.releases
                .sortedWith(RELEASE_DESCENDING_COMPARATOR)
                .filter { workingDirectory.resolve("libraries/${it.version}").isDirectory }
        }

        return listOf()
    }

    fun available(): List<OverportRelease> {
        val url = "https://ovrp.crx.moe/api/v1/releases/index"

        runCatching {
            val resultBytes = downloader(url, INDEX_TIMEOUT_MS)
            val index = json.decodeFromString<ReleasesIndex>(String(resultBytes))
            return index.releases.sortedWith(RELEASE_DESCENDING_COMPARATOR)
        }

        return listOf()
    }
}