package moe.crx.overport.app.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import moe.crx.overport.app.decodeBitmap
import moe.crx.overport.patches.IconResizer
import moe.crx.overport.patches.PLATFORM_ICON_RESIZER
import moe.crx.overport.patching.PatcherContext
import moe.crx.overport.utils.HttpUtil.download
import moe.crx.overport.versions.VersionManager
import org.jetbrains.compose.resources.getString
import overportapp.composeapp.generated.resources.*
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream

class MainViewModel(val dataDirectory: File, platformIconResizer: IconResizer) : ViewModel() {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        const val RELEASES_URL = "https://api.github.com/repos/Dounx/pico-quest/releases"
    }

    init {
        PLATFORM_ICON_RESIZER = platformIconResizer
    }

    private var patcherState by mutableStateOf<PatcherContext?>(null)
    private var cachedAppIcon by mutableStateOf<ImageBitmap?>(null)
    var versionManager by mutableStateOf(VersionManager(dataDirectory))
        private set
    var working by mutableStateOf(false)
        private set
    var currentProgress by mutableStateOf<String?>(null)
        private set
    var currentProgressFloat by mutableStateOf<Float?>(null)
        private set

    private suspend fun <T> usePatcher(
        progressText: String,
        progressFloat: Float,
        block: PatcherContext.() -> T,
    ): T? {
        working = true
        currentProgress = progressText
        currentProgressFloat = progressFloat
        return try {
            val state = patcherState ?: return null
            withContext(Dispatchers.IO) {
                state.block()
            }
        } finally {
            working = false
            currentProgress = null
        }
    }

    suspend fun checkout(overportVersion: String, fileName: String) {
        cachedAppIcon = null
        patcherState = PatcherContext(
            overportVersion,
            dataDirectory,
            fileName,
            ""
        )
        val label = getString(Res.string.progress_preparing)
        usePatcher(label, 0.0f) {
            checkout()
        }
    }

    suspend fun prepare(inputStream: InputStream) {
        val label = getString(Res.string.progress_decompiling)
        val decodedIcon = usePatcher(label, 0.25f) {
            prepare(inputStream)
            appIcon()?.let { file ->
                runCatching {
                    FileInputStream(file).use { stream ->
                        stream.readBytes().decodeBitmap()
                    }
                }.getOrNull()
            }
        }
        cachedAppIcon = decodedIcon
    }

    fun patchedName(): String {
        return patcherState?.outputFileName() ?: "output.apk"
    }

    suspend fun process(patches: Map<String, List<String>>) {
        val label = getString(Res.string.progress_patching)
        usePatcher(label, 0.50f) {
            patch(patches)
        }
    }

    suspend fun export(outputStream: OutputStream) {
        val label = getString(Res.string.progress_compiling)
        usePatcher(label, 0.75f) {
            export(outputStream)
        }
    }

    suspend fun cancel() {
        val label = getString(Res.string.progress_cleaning)
        try {
            usePatcher(label, 1.0f) {
                cleanup()
            }
        } finally {
            currentProgressFloat = null
            cachedAppIcon = null
            patcherState = null
        }
    }

    fun currentAppName(): String? {
        return patcherState?.appName()
    }

    fun currentAppPackage(): String? {
        return patcherState?.appPackage()
    }

    fun currentAppVersion(): String? {
        return patcherState?.appVersionName()
    }

    fun currentAppIcon(): ImageBitmap? {
        return cachedAppIcon
    }

    fun isApkLoaded(): Boolean {
        return patcherState?.isApkLoaded() ?: false
    }

    override fun onCleared() {
        val state = patcherState
        patcherState = null
        cachedAppIcon = null
        if (state != null) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { state.cleanup() }
            }
        }
        super.onCleared()
    }

    fun versionToUpdate(): GithubRelease? {
        return runCatching {
            json
                .decodeFromString<List<GithubRelease>>(String(download(RELEASES_URL)))
                .reduceOrNull { left, right -> if (left.publishedAt > right.publishedAt) left else right }
        }.getOrNull()
    }
}