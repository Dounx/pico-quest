package moe.crx.overport.app.model

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.abs
import moe.crx.overport.app.ApkInstallResult
import moe.crx.overport.app.PlatformAppBridge
import moe.crx.overport.app.decodeBitmapSampled
import moe.crx.overport.config.getApplicationInfo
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
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.UUID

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

sealed interface WorkingDetail {
    data object CheckingRuntime : WorkingDetail
    data class DownloadingFile(val fileName: String, val percent: Int) : WorkingDetail
    data object DecompilingAndPatching : WorkingDetail
    data class ApplyingPatch(val patchKey: String) : WorkingDetail
    data object SigningApk : WorkingDetail
    data object StagingObb : WorkingDetail
    data object LaunchingInstaller : WorkingDetail
}

sealed interface LibraryBannerMessage {
    data object InstallerOpened : LibraryBannerMessage
    data object InstallPermissionRequired : LibraryBannerMessage
    data class ExportedLocally(val path: String) : LibraryBannerMessage
    data class LaunchFailed(val appName: String) : LibraryBannerMessage
}

enum class LibraryErrorKind {
    START_LOGIN,
    CALLBACK_FAILED,
    TOKEN_SIGN_IN,
    LOAD_LIBRARY,
    DOWNLOAD_ADAPT,
}

data class LibraryErrorMessage(
    val kind: LibraryErrorKind,
    val rawMessage: String? = null,
)

sealed class AppInstallState {
    data object Idle : AppInstallState()
    data class Working(
        val stage: InstallStage,
        val progress: Float,
        val detail: WorkingDetail,
    ) : AppInstallState()
    data class ReadyToInstall(
        val patchedApk: File,
        val obbFiles: List<File>,
        val packageName: String,
        val needsPermission: Boolean = false,
        val baselineUpdateTimeMillis: Long = 0L,
    ) : AppInstallState()
    data class Exported(val apkFile: File) : AppInstallState()
    data object Installed : AppInstallState()
    data class Failed(val error: LibraryErrorMessage) : AppInstallState()
}

class QuestLibraryViewModel(
    private val dataDirectory: File,
    val platformBridge: PlatformAppBridge,
    private val authClient: MetaAuthClient = MetaAuthClient(),
    private val storeClient: MetaStoreClient = MetaStoreClient(),
) : ViewModel() {
    private val sessionStore = MetaSessionStore(dataDirectory)
    private val activeJobs = mutableMapOf<String, Job>()
    private val appWorkMutexes = mutableMapOf<String, Mutex>()
    private val pendingReadyRestore = mutableMapOf<String, AppInstallState.ReadyToInstall>()
    private val runtimeCheckoutMutex = Mutex()
    private val coverLoadSemaphore = Semaphore(6)
    private val coverJobs = mutableMapOf<String, Job>()
    private val resolvedPackages = mutableMapOf<String, String>()
    private val coverCacheDir = File(dataDirectory, "cover_cache")
    private var installedPackages by mutableStateOf<Set<String>>(emptySet())
    private var refreshLibraryJob: Job? = null
    private var refreshInstalledJob: Job? = null

    var accountSession by mutableStateOf<MetaAccountSession?>(null)
        private set

    var activeSsoLogin by mutableStateOf<MetaLoginSessionStart?>(null)
        private set

    var isAuthenticating by mutableStateOf(false)
        private set

    var authError by mutableStateOf<LibraryErrorMessage?>(null)
        private set

    var libraryApps by mutableStateOf<List<QuestLibraryApp>>(emptyList())
        private set

    var isLoadingLibrary by mutableStateOf(false)
        private set

    var libraryError by mutableStateOf<LibraryErrorMessage?>(null)
        private set

    var searchQuery by mutableStateOf("")

    var filterMode by mutableStateOf(LibraryFilterMode.ALL)

    var statusBanner by mutableStateOf<LibraryBannerMessage?>(null)
        private set

    val appStates = mutableStateMapOf<String, AppInstallState>()
    val coverBitmaps = mutableStateMapOf<String, ImageBitmap?>()

    var coverLoadGeneration by mutableStateOf(0)
        private set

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

    fun clearLibraryError() {
        libraryError = null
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
                authError = LibraryErrorMessage(LibraryErrorKind.START_LOGIN, error.message)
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
                authError = LibraryErrorMessage(LibraryErrorKind.CALLBACK_FAILED, error.message)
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
                authError = LibraryErrorMessage(LibraryErrorKind.TOKEN_SIGN_IN, error.message)
            }
            isAuthenticating = false
        }
    }

    fun cancelDownload(appId: String) {
        activeJobs.remove(appId)?.cancel()
        val readyFallback = pendingReadyRestore.remove(appId)
        if (appStates[appId] is AppInstallState.Working) {
            if (readyFallback != null) {
                appStates[appId] = readyFallback
                return
            }
            val knownPackage = libraryApps.firstOrNull { it.appId == appId }?.packageName?.ifBlank { null }
                ?: resolvedPackages[appId]
            val isInstalled = !knownPackage.isNullOrBlank() && knownPackage in installedPackages
            if (isInstalled) {
                appStates[appId] = AppInstallState.Installed
            } else {
                appStates.remove(appId)
            }
        }
    }

    fun signOut() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        pendingReadyRestore.clear()
        refreshLibraryJob?.cancel()
        refreshLibraryJob = null
        refreshInstalledJob?.cancel()
        refreshInstalledJob = null
        isLoadingLibrary = false
        sessionStore.clear()
        platformBridge.clearAuthCookies()
        accountSession = null
        activeSsoLogin = null
        libraryApps = emptyList()
        installedPackages = emptySet()
        libraryError = null
        appStates.clear()
        coverJobs.values.forEach { it.cancel() }
        coverJobs.clear()
        coverBitmaps.clear()
        resolvedPackages.clear()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(dataDirectory, "quest_downloads").deleteRecursively() }
            runCatching { File(dataDirectory, "quest_patched").deleteRecursively() }
        }
    }

    override fun onCleared() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        coverJobs.values.forEach { it.cancel() }
        coverJobs.clear()
        pendingReadyRestore.clear()
        refreshLibraryJob?.cancel()
        refreshInstalledJob?.cancel()
        super.onCleared()
    }

    fun refreshLibrary() {
        val session = accountSession ?: return
        if (refreshLibraryJob?.isActive == true || isLoadingLibrary) {
            return
        }
        var jobRef: Job? = null
        val job = viewModelScope.launch {
            isLoadingLibrary = true
            libraryError = null
            try {
                val apps = withContext(Dispatchers.IO) {
                    storeClient.fetchOwnedQuestApps(session.accessToken)
                }
                if (accountSession !== session) {
                    return@launch
                }
                libraryApps = apps.map { app ->
                    if (app.packageName.isBlank()) {
                        val knownPkg = resolvedPackages[app.appId]
                        if (!knownPkg.isNullOrBlank()) app.copy(packageName = knownPkg) else app
                    } else {
                        app
                    }
                }
                coverLoadGeneration++
                refreshInstalledStates()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (accountSession === session) {
                    libraryError = LibraryErrorMessage(LibraryErrorKind.LOAD_LIBRARY, error.message)
                }
            } finally {
                if (refreshLibraryJob === jobRef) {
                    refreshLibraryJob = null
                    isLoadingLibrary = false
                }
            }
        }
        jobRef = job
        refreshLibraryJob = job
    }

    fun refreshInstalledStates() {
        val appsSnapshot = libraryApps
        if (appsSnapshot.isEmpty()) {
            installedPackages = emptySet()
            return
        }
        val session = accountSession
        refreshInstalledJob?.cancel()
        refreshInstalledJob = viewModelScope.launch {
            val uniquePackages = buildList {
                appsSnapshot.forEach { app ->
                    val readyPkg = (appStates[app.appId] as? AppInstallState.ReadyToInstall)?.packageName
                    val pkg = readyPkg?.ifBlank { null }
                        ?: app.packageName.ifBlank { resolvedPackages[app.appId].orEmpty() }
                    if (pkg.isNotBlank()) {
                        add(pkg)
                    }
                }
            }.distinct()
            val (detected, updateTimes, canInstallPackages) = withContext(Dispatchers.IO) {
                val installedSet = mutableSetOf<String>()
                val times = mutableMapOf<String, Long>()
                uniquePackages.forEach { pkg ->
                    val updateTime = platformBridge.packageLastUpdateTimeMillis(pkg)
                    val isInstalled = updateTime > 0L || platformBridge.isPackageInstalled(pkg)
                    if (isInstalled) {
                        installedSet.add(pkg)
                        if (updateTime > 0L) {
                            times[pkg] = updateTime
                        }
                    }
                }
                Triple(installedSet, times, platformBridge.canRequestPackageInstalls())
            }
            if (accountSession !== session) {
                return@launch
            }
            installedPackages = detected
            val installedToClean = mutableListOf<Pair<String, File?>>()
            libraryApps.forEach { app ->
                val current = appStates[app.appId]
                if (current !is AppInstallState.Working) {
                    val effectivePackage = (current as? AppInstallState.ReadyToInstall)?.packageName?.ifBlank { null }
                        ?: app.packageName.ifBlank { resolvedPackages[app.appId].orEmpty() }
                    val installed = effectivePackage.isNotBlank() && detected.contains(effectivePackage)
                    if (current is AppInstallState.ReadyToInstall) {
                        val currentUpdateTime = updateTimes[effectivePackage] ?: 0L
                        val installCompleted = !current.needsPermission && installed && (
                            current.baselineUpdateTimeMillis == 0L ||
                                currentUpdateTime > current.baselineUpdateTimeMillis
                            )
                        if (installCompleted) {
                            installedToClean.add(app.appId to current.patchedApk)
                            appStates[app.appId] = AppInstallState.Installed
                        } else if (current.needsPermission && canInstallPackages) {
                            appStates[app.appId] = current.copy(needsPermission = false)
                        }
                    } else if (installed) {
                        appStates[app.appId] = AppInstallState.Installed
                    } else if (current is AppInstallState.Installed) {
                        appStates[app.appId] = AppInstallState.Idle
                    }
                }
            }
            if (installedToClean.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    installedToClean.forEach { (appId, patchedApk) ->
                        runCatching { patchedApk?.delete() }
                        runCatching { File(dataDirectory, "quest_downloads/$appId").deleteRecursively() }
                    }
                }
            }
        }
    }

    fun loadCoverIfNeeded(app: QuestLibraryApp) {
        val session = accountSession ?: return
        if (coverBitmaps[app.appId] != null || coverJobs[app.appId]?.isActive == true) {
            return
        }
        val effectivePackage = app.packageName.ifBlank { resolvedPackages[app.appId].orEmpty() }
        var jobRef: Job? = null
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val bitmap = coverLoadSemaphore.withPermit {
                    withContext(Dispatchers.IO) {
                        loadCoverBitmap(session.accessToken, app, effectivePackage)
                    }
                }
                if (bitmap != null && accountSession === session) {
                    coverBitmaps[app.appId] = bitmap
                }
            } finally {
                if (coverJobs[app.appId] === jobRef) {
                    coverJobs.remove(app.appId)
                }
            }
        }
        jobRef = job
        coverJobs[app.appId] = job
        job.start()
    }

    private suspend fun loadCoverBitmap(
        accessToken: String,
        app: QuestLibraryApp,
        effectivePackage: String,
    ): ImageBitmap? {
        val safeId = app.appId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val cacheFile = File(coverCacheDir, "$safeId.img")
        if (cacheFile.isFile && cacheFile.length() > 0L) {
            val cachedBitmap = runCatching {
                cacheFile.readBytes().decodeBitmapSampled(maxDimensionPx = 320)
            }.getOrNull()
            if (cachedBitmap != null) {
                return cachedBitmap
            }
            runCatching { cacheFile.delete() }
        }

        val attemptedUrls = mutableSetOf<String>()
        val initialUrls = listOf(app.coverSquareUrl, app.coverLandscapeUrl)
            .filter { it.isNotBlank() }
            .distinct()
        downloadFirstDecodableCover(initialUrls, attemptedUrls, cacheFile)?.let { return it }

        kotlin.coroutines.coroutineContext.ensureActive()
        val metadataUrls = runCatching {
            storeClient.fetchAppCoverUrls(accessToken, app.appId)
        }.getOrDefault(emptyList())
        downloadFirstDecodableCover(metadataUrls, attemptedUrls, cacheFile)?.let { return it }

        kotlin.coroutines.coroutineContext.ensureActive()
        if (effectivePackage.isNotBlank()) {
            val fallbackBytes = runCatching {
                val info = getApplicationInfo(effectivePackage)
                val imagesByType = info?.images?.associateBy { it.imageType }.orEmpty()
                val encoded = (imagesByType["APP_IMG_COVER_SQUARE"] ?: imagesByType["APP_IMG_ICON"])?.uri
                encoded?.takeIf { it.isNotBlank() }?.let { Base64.getDecoder().decode(it) }
            }.getOrNull()
            if (fallbackBytes != null) {
                val decoded = runCatching {
                    fallbackBytes.decodeBitmapSampled(maxDimensionPx = 320)
                }.getOrNull()
                if (decoded != null) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    writeCoverCache(cacheFile, fallbackBytes)
                    return decoded
                }
            }
        }

        return null
    }

    private suspend fun downloadFirstDecodableCover(
        urls: List<String>,
        attemptedUrls: MutableSet<String>,
        cacheFile: File,
    ): ImageBitmap? {
        for (url in urls) {
            if (!attemptedUrls.add(url)) {
                continue
            }
            kotlin.coroutines.coroutineContext.ensureActive()
            val downloaded = runCatching {
                HttpUtil.download(url, timeout = 15_000)
            }.getOrNull() ?: continue
            val decoded = runCatching {
                downloaded.decodeBitmapSampled(maxDimensionPx = 320)
            }.getOrNull()
            if (decoded != null) {
                kotlin.coroutines.coroutineContext.ensureActive()
                writeCoverCache(cacheFile, downloaded)
                return decoded
            }
        }
        return null
    }

    private fun writeCoverCache(cacheFile: File, bytes: ByteArray) {
        runCatching {
            coverCacheDir.mkdirs()
            val tmp = File(coverCacheDir, "${cacheFile.name}.${UUID.randomUUID().toString().take(8)}.tmp")
            try {
                tmp.writeBytes(bytes)
                val moved = runCatching {
                    Files.move(tmp.toPath(), cacheFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    true
                }.getOrDefault(false)
                if (!moved && !tmp.renameTo(cacheFile)) {
                    cacheFile.writeBytes(bytes)
                }
            } finally {
                if (tmp.exists()) {
                    tmp.delete()
                }
            }
        }
    }

    private val filteredAppsState = derivedStateOf {
        val query = searchQuery.trim().lowercase()
        val installedSet = installedPackages
        libraryApps.filter { app ->
            val matchesQuery = query.isEmpty() ||
                app.displayName.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query)
            val isInstalled = appStates[app.appId] is AppInstallState.Installed ||
                (app.packageName.isNotBlank() && installedSet.contains(app.packageName))
            val matchesFilter = when (filterMode) {
                LibraryFilterMode.ALL -> true
                LibraryFilterMode.INSTALLED -> isInstalled
                LibraryFilterMode.AVAILABLE -> !isInstalled
            }
            matchesQuery && matchesFilter
        }
    }

    fun filteredApps(): List<QuestLibraryApp> = filteredAppsState.value

    fun downloadPatchAndInstall(app: QuestLibraryApp) {
        val session = accountSession ?: return
        if (activeJobs[app.appId]?.isActive == true || appStates[app.appId] is AppInstallState.Working) {
            return
        }

        val sanitizedNamespace = "quest_${app.appId.replace(Regex("[^A-Za-z0-9._-]"), "_")}_${UUID.randomUUID().toString().take(8)}"
        val appMutex = appWorkMutexes.getOrPut(app.appId) { Mutex() }
        var jobRef: Job? = null
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            var patcherContext: PatcherContext? = null
            var lastProgressEmitMs = 0L
            var lastProgressValue = -1f

            fun postWorkingState(
                stage: InstallStage,
                progress: Float,
                detail: WorkingDetail,
                force: Boolean = false,
            ) {
                val now = System.currentTimeMillis()
                if (!force && now - lastProgressEmitMs < 100L && abs(progress - lastProgressValue) < 0.01f) {
                    return
                }
                lastProgressEmitMs = now
                lastProgressValue = progress
                viewModelScope.launch(Dispatchers.Main.immediate) {
                    if (activeJobs[app.appId] === jobRef && jobRef?.isActive == true) {
                        appStates[app.appId] = AppInstallState.Working(
                            stage = stage,
                            progress = progress,
                            detail = detail,
                        )
                    }
                }
            }

            try {
                appStates[app.appId] = AppInstallState.Working(
                    stage = InstallStage.PREPARING_RUNTIME,
                    progress = 0.05f,
                    detail = WorkingDetail.CheckingRuntime,
                )

                appMutex.withLock {
                    try {
                        ensureActive()
                        val downloadsRoot = File(dataDirectory, "quest_downloads/${app.appId}")
                val patchedRoot = File(dataDirectory, "quest_patched")
                patchedRoot.mkdirs()

                val downloadedPackage = withContext(Dispatchers.IO) {
                    val context = PatcherContext(
                        overportVersion = "latest",
                        patcherDirectory = dataDirectory,
                        inputFileName = "${app.packageName.ifBlank { app.appId }}.apk",
                        nameFormat = "",
                        namespace = sanitizedNamespace,
                    )
                    patcherContext = context
                    runtimeCheckoutMutex.withLock {
                        ensureActive()
                        context.checkout()
                    }

                    runInterruptible {
                        storeClient.downloadQuestPackage(
                            accessToken = session.accessToken,
                            app = app,
                            targetDirectory = downloadsRoot,
                        ) { progress ->
                            ensureActive()
                            val mappedProgress = 0.1f + (progress.fraction * 0.55f)
                            val percent = (progress.fraction * 100f).toInt()
                            postWorkingState(
                                stage = InstallStage.DOWNLOADING,
                                progress = mappedProgress,
                                detail = WorkingDetail.DownloadingFile(progress.currentFileName, percent),
                                force = progress.fraction >= 1f,
                            )
                        }
                    }
                }

                appStates[app.appId] = AppInstallState.Working(
                    stage = InstallStage.PATCHING,
                    progress = 0.70f,
                    detail = WorkingDetail.DecompilingAndPatching,
                )

                val (patchedApk, manifestPackage) = withContext(Dispatchers.IO) {
                    val context = patcherContext!!
                    ensureActive()
                    FileInputStream(downloadedPackage.apkFile).use { input ->
                        context.prepare(input)
                    }
                    val manifestPkg = runCatching { context.appPackage() }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }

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
                        ensureActive()
                        val patchProgress = 0.75f + (index.toFloat() / totalPatches.toFloat()) * 0.15f
                        postWorkingState(
                            stage = InstallStage.PATCHING,
                            progress = patchProgress,
                            detail = WorkingDetail.ApplyingPatch(patch.name),
                            force = true,
                        )
                    }

                    val outputSlug = (manifestPkg ?: downloadedPackage.packageName.ifBlank { app.packageName })
                        .ifBlank { "quest_${app.appId}" }
                    val outputName = "$outputSlug-${downloadedPackage.versionCode}-pico-space-pro.apk"
                    val outputFile = File(patchedRoot, outputName)
                    postWorkingState(
                        stage = InstallStage.PATCHING,
                        progress = 0.92f,
                        detail = WorkingDetail.SigningApk,
                        force = true,
                    )
                    ensureActive()
                    FileOutputStream(outputFile).use { output ->
                        context.export(output)
                    }
                    runCatching { downloadedPackage.apkFile.delete() }
                    outputFile to manifestPkg
                }

                val effectivePackage = manifestPackage ?: downloadedPackage.packageName.ifBlank { app.packageName }
                val resolvedObbFile = downloadedPackage.obbFile?.let { obb ->
                    val syntheticName = "main.${downloadedPackage.versionCode.coerceAtLeast(1L)}.quest_${app.appId}.obb"
                    if (effectivePackage.isNotBlank() && obb.name == syntheticName) {
                        withContext(Dispatchers.IO) {
                            if (!obb.exists()) {
                                obb
                            } else {
                                val renamed = File(obb.parentFile, "main.${downloadedPackage.versionCode.coerceAtLeast(1L)}.$effectivePackage.obb")
                                runCatching {
                                    Files.move(obb.toPath(), renamed.toPath(), StandardCopyOption.REPLACE_EXISTING)
                                    renamed
                                }.getOrElse {
                                    if (obb.renameTo(renamed)) renamed else obb
                                }
                            }
                        }
                    } else {
                        obb
                    }
                }
                val extraObbFiles = buildList {
                    resolvedObbFile?.let { add(it) }
                    addAll(downloadedPackage.assetFiles)
                }

                if (effectivePackage.isNotBlank() && accountSession === session) {
                    resolvedPackages[app.appId] = effectivePackage
                    if (app.packageName.isBlank()) {
                        libraryApps = libraryApps.map { entry ->
                            if (entry.appId == app.appId && entry.packageName.isBlank()) {
                                entry.copy(packageName = effectivePackage)
                            } else {
                                entry
                            }
                        }
                    }
                }
                        triggerInstall(app.appId, patchedApk, extraObbFiles, effectivePackage, session)
                    } finally {
                        withContext(NonCancellable + Dispatchers.IO) {
                            runCatching { patcherContext?.cleanup() }
                        }
                    }
                }
            } catch (error: CancellationException) {
                if (activeJobs[app.appId] === jobRef &&
                    accountSession === session &&
                    appStates[app.appId] is AppInstallState.Working
                ) {
                    val knownPackage = libraryApps.firstOrNull { it.appId == app.appId }?.packageName?.ifBlank { null }
                        ?: resolvedPackages[app.appId]
                        ?: app.packageName
                    if (knownPackage.isNotBlank() && knownPackage in installedPackages) {
                        appStates[app.appId] = AppInstallState.Installed
                    } else {
                        appStates.remove(app.appId)
                    }
                }
                throw error
            } catch (error: Throwable) {
                if (!isActive) {
                    throw CancellationException("Download cancelled", error)
                }
                if (activeJobs[app.appId] === jobRef && accountSession === session) {
                    appStates[app.appId] = AppInstallState.Failed(
                        LibraryErrorMessage(LibraryErrorKind.DOWNLOAD_ADAPT, error.message)
                    )
                }
            } finally {
                if (activeJobs[app.appId] === jobRef) {
                    activeJobs.remove(app.appId)
                }
            }
        }
        jobRef = job
        activeJobs[app.appId] = job
        job.start()
    }

    fun installReadyApp(app: QuestLibraryApp) {
        val ready = appStates[app.appId] as? AppInstallState.ReadyToInstall ?: return
        if (activeJobs[app.appId]?.isActive == true) {
            return
        }
        val session = accountSession ?: return
        val appMutex = appWorkMutexes.getOrPut(app.appId) { Mutex() }
        pendingReadyRestore[app.appId] = ready
        var jobRef: Job? = null
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                appMutex.withLock {
                    ensureActive()
                    triggerInstall(app.appId, ready.patchedApk, ready.obbFiles, ready.packageName, session)
                }
            } catch (error: CancellationException) {
                if (activeJobs[app.appId] === jobRef &&
                    accountSession === session &&
                    appStates[app.appId] is AppInstallState.Working
                ) {
                    appStates[app.appId] = ready
                }
                throw error
            } catch (error: Throwable) {
                if (!isActive) {
                    throw CancellationException("Install cancelled", error)
                }
                if (activeJobs[app.appId] === jobRef && accountSession === session) {
                    appStates[app.appId] = AppInstallState.Failed(
                        LibraryErrorMessage(LibraryErrorKind.DOWNLOAD_ADAPT, error.message)
                    )
                }
            } finally {
                if (activeJobs[app.appId] === jobRef) {
                    if (pendingReadyRestore[app.appId] === ready) {
                        pendingReadyRestore.remove(app.appId)
                    }
                    activeJobs.remove(app.appId)
                }
            }
        }
        jobRef = job
        activeJobs[app.appId] = job
        job.start()
    }

    fun launchApp(app: QuestLibraryApp): Boolean {
        val effectivePackage = app.packageName.ifBlank { resolvedPackages[app.appId].orEmpty() }
        val launched = platformBridge.launchInstalledPackage(effectivePackage)
        if (!launched) {
            statusBanner = LibraryBannerMessage.LaunchFailed(app.displayName)
        }
        return launched
    }

    private suspend fun triggerInstall(
        appId: String,
        patchedApk: File,
        obbFiles: List<File>,
        packageName: String,
        expectedSession: MetaAccountSession? = accountSession,
    ) {
        val baselineUpdateTime = withContext(Dispatchers.IO) {
            platformBridge.packageLastUpdateTimeMillis(packageName)
        }
        if (expectedSession != null && accountSession !== expectedSession) {
            return
        }

        if (obbFiles.isNotEmpty() && packageName.isNotBlank()) {
            appStates[appId] = AppInstallState.Working(
                stage = InstallStage.INSTALLING,
                progress = 0.95f,
                detail = WorkingDetail.StagingObb,
            )
            val obbError = withContext(Dispatchers.IO) {
                platformBridge.stageObbFiles(obbFiles, packageName)
            }
            if (expectedSession != null && accountSession !== expectedSession) {
                return
            }
            if (obbError != null) {
                appStates[appId] = AppInstallState.Failed(
                    LibraryErrorMessage(LibraryErrorKind.DOWNLOAD_ADAPT, obbError)
                )
                return
            }
        }

        if (expectedSession != null && accountSession !== expectedSession) {
            return
        }
        appStates[appId] = AppInstallState.Working(
            stage = InstallStage.INSTALLING,
            progress = 0.98f,
            detail = WorkingDetail.LaunchingInstaller,
        )

        when (val result = platformBridge.installPatchedApk(patchedApk, obbFiles, packageName)) {
            ApkInstallResult.LaunchedInstaller -> {
                appStates[appId] = AppInstallState.ReadyToInstall(
                    patchedApk = patchedApk,
                    obbFiles = obbFiles,
                    packageName = packageName,
                    needsPermission = false,
                    baselineUpdateTimeMillis = baselineUpdateTime,
                )
                statusBanner = LibraryBannerMessage.InstallerOpened
            }
            ApkInstallResult.NeedsInstallPermission -> {
                appStates[appId] = AppInstallState.ReadyToInstall(
                    patchedApk = patchedApk,
                    obbFiles = obbFiles,
                    packageName = packageName,
                    needsPermission = true,
                    baselineUpdateTimeMillis = baselineUpdateTime,
                )
                statusBanner = LibraryBannerMessage.InstallPermissionRequired
            }
            is ApkInstallResult.ExportedLocally -> {
                appStates[appId] = AppInstallState.Exported(result.apkFile)
                statusBanner = LibraryBannerMessage.ExportedLocally(result.apkFile.absolutePath)
            }
            is ApkInstallResult.Failed -> {
                appStates[appId] = AppInstallState.Failed(
                    LibraryErrorMessage(LibraryErrorKind.DOWNLOAD_ADAPT, result.message)
                )
            }
        }
    }
}
