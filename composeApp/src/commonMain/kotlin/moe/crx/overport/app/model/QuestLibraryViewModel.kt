package moe.crx.overport.app.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.crx.overport.app.ApkInstallResult
import moe.crx.overport.app.PlatformAppBridge
import moe.crx.overport.app.decodeBitmap
import moe.crx.overport.foveation.FoveationPreferencesStore
import moe.crx.overport.meta.MetaAccountSession
import moe.crx.overport.meta.MetaAuthClient
import moe.crx.overport.meta.MetaLoginSessionStart
import moe.crx.overport.meta.MetaSessionStore
import moe.crx.overport.meta.MetaStoreClient
import moe.crx.overport.meta.QuestLibraryApp
import moe.crx.overport.patches.PATCH_FOVEATED_RENDERING
import moe.crx.overport.patching.PatchStore
import moe.crx.overport.patching.PatcherContext
import moe.crx.overport.utils.HttpUtil
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class LibraryFilterMode {
    ALL,
    INSTALLED,
    AVAILABLE,
}

enum class InstallStage {
    PREPARING_RUNTIME,
    DOWNLOADING,
    PATCHING,
    INSTALLING,
}

sealed class AppInstallState {
    data object Idle : AppInstallState()
    data class Working(
        val stage: InstallStage,
        val progress: Float,
        val detail: String,
    ) : AppInstallState()
    data class ReadyToInstall(
        val patchedApk: File,
        val obbFiles: List<File>,
        val packageName: String,
        val needsPermission: Boolean = false,
    ) : AppInstallState()
    data class Exported(val apkFile: File) : AppInstallState()
    data object Installed : AppInstallState()
    data class Failed(val message: String) : AppInstallState()
}

class QuestLibraryViewModel(
    private val dataDirectory: File,
    val platformBridge: PlatformAppBridge,
    private val authClient: MetaAuthClient = MetaAuthClient(),
    private val storeClient: MetaStoreClient = MetaStoreClient(),
) : ViewModel() {
    private val sessionStore = MetaSessionStore(dataDirectory)

    var accountSession by mutableStateOf<MetaAccountSession?>(null)
        private set

    var activeSsoLogin by mutableStateOf<MetaLoginSessionStart?>(null)
        private set

    var isAuthenticating by mutableStateOf(false)
        private set

    var authError by mutableStateOf<String?>(null)
        private set

    var libraryApps by mutableStateOf<List<QuestLibraryApp>>(emptyList())
        private set

    var isLoadingLibrary by mutableStateOf(false)
        private set

    var libraryError by mutableStateOf<String?>(null)
        private set

    var searchQuery by mutableStateOf("")

    var filterMode by mutableStateOf(LibraryFilterMode.ALL)

    var statusBanner by mutableStateOf<String?>(null)
        private set

    val appStates = mutableStateMapOf<String, AppInstallState>()
    val coverBitmaps = mutableStateMapOf<String, ImageBitmap?>()

    init {
        val restored = sessionStore.load()
        if (restored != null) {
            accountSession = restored
            refreshLibrary()
        }
    }

    fun clearAuthError() {
        authError = null
    }

    fun clearStatusBanner() {
        statusBanner = null
    }

    fun startNativeSsoLogin() {
        if (isAuthenticating) {
            return
        }
        viewModelScope.launch {
            isAuthenticating = true
            authError = null
            runCatching {
                withContext(Dispatchers.IO) {
                    authClient.startNativeSsoLogin()
                }
            }.onSuccess { sessionStart ->
                activeSsoLogin = sessionStart
            }.onFailure { error ->
                authError = error.message ?: "Unable to start Meta login."
            }
            isAuthenticating = false
        }
    }

    fun cancelSsoLogin() {
        activeSsoLogin = null
    }

    fun completeSsoCallback(callbackUri: String) {
        val pending = activeSsoLogin ?: return
        activeSsoLogin = null
        viewModelScope.launch {
            isAuthenticating = true
            authError = null
            runCatching {
                withContext(Dispatchers.IO) {
                    authClient.completeNativeSsoCallback(callbackUri, pending.nativeSsoToken)
                }
            }.onSuccess { session ->
                sessionStore.save(session)
                accountSession = session
                refreshLibrary()
            }.onFailure { error ->
                authError = error.message ?: "Meta login callback failed."
            }
            isAuthenticating = false
        }
    }

    fun handleExternalCallbackUri(uri: String) {
        if (activeSsoLogin != null) {
            completeSsoCallback(uri)
        }
    }

    fun loginWithAccessToken(rawToken: String) {
        if (isAuthenticating) {
            return
        }
        viewModelScope.launch {
            isAuthenticating = true
            authError = null
            runCatching {
                withContext(Dispatchers.IO) {
                    authClient.loginWithToken(rawToken)
                }
            }.onSuccess { session ->
                sessionStore.save(session)
                accountSession = session
                refreshLibrary()
            }.onFailure { error ->
                authError = error.message ?: "Meta token sign-in failed."
            }
            isAuthenticating = false
        }
    }

    fun signOut() {
        sessionStore.clear()
        accountSession = null
        activeSsoLogin = null
        libraryApps = emptyList()
        libraryError = null
        appStates.clear()
    }

    fun refreshLibrary() {
        val session = accountSession ?: return
        if (isLoadingLibrary) {
            return
        }
        viewModelScope.launch {
            isLoadingLibrary = true
            libraryError = null
            runCatching {
                withContext(Dispatchers.IO) {
                    storeClient.fetchOwnedQuestApps(session.accessToken)
                }
            }.onSuccess { apps ->
                libraryApps = apps
                refreshInstalledStates()
            }.onFailure { error ->
                libraryError = error.message ?: "Failed to load Meta Quest library."
            }
            isLoadingLibrary = false
        }
    }

    fun refreshInstalledStates() {
        libraryApps.forEach { app ->
            val current = appStates[app.appId]
            if (current !is AppInstallState.Working) {
                val installed = app.packageName.isNotBlank() && platformBridge.isPackageInstalled(app.packageName)
                if (installed) {
                    appStates[app.appId] = AppInstallState.Installed
                } else if (current is AppInstallState.Installed) {
                    appStates[app.appId] = AppInstallState.Idle
                }
            }
        }
    }

    fun loadCoverIfNeeded(app: QuestLibraryApp) {
        if (coverBitmaps.containsKey(app.appId)) {
            return
        }
        val url = app.coverSquareUrl.ifBlank { app.coverLandscapeUrl }
        if (url.isBlank()) {
            coverBitmaps[app.appId] = null
            return
        }
        coverBitmaps[app.appId] = null
        viewModelScope.launch(Dispatchers.IO) {
            val bitmap = runCatching {
                HttpUtil.download(url, timeout = 15000).decodeBitmap()
            }.getOrNull()
            if (bitmap != null) {
                withContext(Dispatchers.Main) {
                    coverBitmaps[app.appId] = bitmap
                }
            }
        }
    }

    fun filteredApps(): List<QuestLibraryApp> {
        val query = searchQuery.trim().lowercase()
        return libraryApps.filter { app ->
            val matchesQuery = query.isEmpty() ||
                app.displayName.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query)
            val isInstalled = appStates[app.appId] is AppInstallState.Installed ||
                (app.packageName.isNotBlank() && platformBridge.isPackageInstalled(app.packageName))
            val matchesFilter = when (filterMode) {
                LibraryFilterMode.ALL -> true
                LibraryFilterMode.INSTALLED -> isInstalled
                LibraryFilterMode.AVAILABLE -> !isInstalled
            }
            matchesQuery && matchesFilter
        }
    }

    fun downloadPatchAndInstall(app: QuestLibraryApp) {
        val session = accountSession ?: return
        if (appStates[app.appId] is AppInstallState.Working) {
            return
        }

        viewModelScope.launch {
            var patcherContext: PatcherContext? = null
            try {
                appStates[app.appId] = AppInstallState.Working(
                    stage = InstallStage.PREPARING_RUNTIME,
                    progress = 0.05f,
                    detail = "Checking Overport runtime...",
                )

                val downloadsRoot = File(dataDirectory, "quest_downloads/${app.appId}")
                val patchedRoot = File(dataDirectory, "quest_patched")
                patchedRoot.mkdirs()

                val downloadedPackage = withContext(Dispatchers.IO) {
                    patcherContext = PatcherContext(
                        overportVersion = "latest",
                        patcherDirectory = dataDirectory,
                        inputFileName = "${app.packageName.ifBlank { app.appId }}.apk",
                        nameFormat = "",
                    )
                    patcherContext!!.checkout()

                    storeClient.downloadQuestPackage(
                        accessToken = session.accessToken,
                        app = app,
                        targetDirectory = downloadsRoot,
                    ) { progress ->
                        val mappedProgress = 0.1f + (progress.fraction * 0.55f)
                        val percent = (progress.fraction * 100f).toInt()
                        appStates[app.appId] = AppInstallState.Working(
                            stage = InstallStage.DOWNLOADING,
                            progress = mappedProgress,
                            detail = "${progress.currentFileName} ($percent%)",
                        )
                    }
                }

                appStates[app.appId] = AppInstallState.Working(
                    stage = InstallStage.PATCHING,
                    progress = 0.70f,
                    detail = "Decompiling & applying Pico Space Pro patches...",
                )

                val patchedApk = withContext(Dispatchers.IO) {
                    val context = patcherContext!!
                    FileInputStream(downloadedPackage.apkFile).use { input ->
                        context.prepare(input)
                    }

                    val foveationPrefs = FoveationPreferencesStore(dataDirectory).load()
                    val recommended = PatchStore.recommended().associate { patch ->
                        if (patch == PATCH_FOVEATED_RENDERING) {
                            patch.name to foveationPrefs.toPatchArgs()
                        } else {
                            patch.name to emptyList()
                        }
                    }
                    val totalPatches = recommended.size.coerceAtLeast(1)
                    context.patch(recommended) { index, patch ->
                        val patchProgress = 0.75f + (index.toFloat() / totalPatches.toFloat()) * 0.15f
                        appStates[app.appId] = AppInstallState.Working(
                            stage = InstallStage.PATCHING,
                            progress = patchProgress,
                            detail = patch.name,
                        )
                    }

                    val outputName = "${downloadedPackage.packageName}-${downloadedPackage.versionCode}-pico-space-pro.apk"
                    val outputFile = File(patchedRoot, outputName)
                    appStates[app.appId] = AppInstallState.Working(
                        stage = InstallStage.PATCHING,
                        progress = 0.92f,
                        detail = "Signing patched APK...",
                    )
                    FileOutputStream(outputFile).use { output ->
                        context.export(output)
                    }
                    outputFile
                }

                val extraObbFiles = buildList {
                    downloadedPackage.obbFile?.let { add(it) }
                    addAll(downloadedPackage.assetFiles)
                }

                appStates[app.appId] = AppInstallState.Working(
                    stage = InstallStage.INSTALLING,
                    progress = 0.98f,
                    detail = "Launching installer...",
                )

                val effectivePackage = downloadedPackage.packageName.ifBlank { app.packageName }
                triggerInstall(app.appId, patchedApk, extraObbFiles, effectivePackage)
            } catch (error: Throwable) {
                appStates[app.appId] = AppInstallState.Failed(
                    error.message ?: "Failed to download or adapt application."
                )
            } finally {
                withContext(Dispatchers.IO) {
                    runCatching { patcherContext?.cleanup() }
                }
            }
        }
    }

    fun installReadyApp(app: QuestLibraryApp) {
        val ready = appStates[app.appId] as? AppInstallState.ReadyToInstall ?: return
        triggerInstall(app.appId, ready.patchedApk, ready.obbFiles, ready.packageName)
    }

    fun launchApp(app: QuestLibraryApp): Boolean {
        val launched = platformBridge.launchInstalledPackage(app.packageName)
        if (!launched) {
            statusBanner = "Unable to launch ${app.displayName}."
        }
        return launched
    }

    private fun triggerInstall(
        appId: String,
        patchedApk: File,
        obbFiles: List<File>,
        packageName: String,
    ) {
        when (val result = platformBridge.installPatchedApk(patchedApk, obbFiles, packageName)) {
            ApkInstallResult.LaunchedInstaller -> {
                appStates[appId] = AppInstallState.ReadyToInstall(
                    patchedApk = patchedApk,
                    obbFiles = obbFiles,
                    packageName = packageName,
                    needsPermission = false,
                )
                statusBanner = "Installer opened. Confirm installation to launch on Pico Space Pro."
            }
            ApkInstallResult.NeedsInstallPermission -> {
                appStates[appId] = AppInstallState.ReadyToInstall(
                    patchedApk = patchedApk,
                    obbFiles = obbFiles,
                    packageName = packageName,
                    needsPermission = true,
                )
                statusBanner = "Allow installing unknown apps in Settings, then tap Install APK."
            }
            is ApkInstallResult.ExportedLocally -> {
                appStates[appId] = AppInstallState.Exported(result.apkFile)
                statusBanner = "Patched APK saved to ${result.apkFile.absolutePath}"
            }
            is ApkInstallResult.Failed -> {
                appStates[appId] = AppInstallState.Failed(result.message)
            }
        }
    }
}
