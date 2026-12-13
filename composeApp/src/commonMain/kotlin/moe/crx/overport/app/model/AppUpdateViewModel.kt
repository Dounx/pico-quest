package moe.crx.overport.app.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import moe.crx.overport.app.ApkInstallResult
import moe.crx.overport.app.PlatformAppBridge
import moe.crx.overport.update.AppUpdateClient
import moe.crx.overport.update.AppUpdateInfo
import moe.crx.overport.update.UpdateChannel
import moe.crx.overport.update.UpdateCheckResult
import moe.crx.overport.update.UpdatePreferencesStore
import moe.crx.overport.versions.VersionManager
import java.io.File

enum class UpdateErrorKind {
    CHECK_FAILED,
    DOWNLOAD_FAILED,
    INSTALL_FAILED,
}

sealed class AppUpdateState {
    data object Idle : AppUpdateState()
    data object Checking : AppUpdateState()
    data class UpToDate(val currentVersion: String) : AppUpdateState()
    data class Available(val update: AppUpdateInfo) : AppUpdateState()
    data class Downloading(
        val update: AppUpdateInfo,
        val progress: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateState()
    data class ReadyToInstall(
        val update: AppUpdateInfo,
        val apkFile: File,
        val needsPermission: Boolean = false,
    ) : AppUpdateState()
    data class Exported(
        val update: AppUpdateInfo,
        val apkFile: File,
    ) : AppUpdateState()
    data class Error(
        val kind: UpdateErrorKind,
        val rawMessage: String? = null,
        val update: AppUpdateInfo? = null,
    ) : AppUpdateState()
}

class AppUpdateViewModel(
    private val dataDirectory: File,
    private val platformBridge: PlatformAppBridge,
    private val updateClient: AppUpdateClient = AppUpdateClient(),
) : ViewModel() {
    companion object {
        private const val SELF_PACKAGE_NAME = "moe.crx.overport.app"
    }

    private val preferencesStore = UpdatePreferencesStore(dataDirectory)
    private val downloadMutex = Mutex()
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var checkGeneration = 0L
    private var downloadGeneration = 0L

    var preferences by mutableStateOf(preferencesStore.load())
        private set

    var updateState by mutableStateOf<AppUpdateState>(AppUpdateState.Idle)
        private set

    var showUpdateDialog by mutableStateOf(false)
        private set

    val currentVersion: String = VersionManager.VERSION

    init {
        reconcilePendingLatestInstall()
        if (preferences.autoCheckOnStartup) {
            checkForUpdates(userInitiated = false)
        }
    }

    private fun reconcilePendingLatestInstall() {
        val pendingId = preferences.pendingLatestReleaseId
        if (pendingId.isBlank()) {
            return
        }
        val currentUpdateTime = platformBridge.currentAppUpdateTimeMillis()
        if (currentUpdateTime > preferences.pendingLatestBaselineUpdateTime &&
            preferences.pendingLatestBaselineUpdateTime > 0L
        ) {
            preferences = preferences.copy(
                installedLatestReleaseId = pendingId,
                pendingLatestReleaseId = "",
                pendingLatestBaselineUpdateTime = 0L,
            )
            preferencesStore.save(preferences)
        }
    }

    fun availableUpdate(): AppUpdateInfo? {
        return when (val state = updateState) {
            is AppUpdateState.Available -> state.update
            is AppUpdateState.Downloading -> state.update
            is AppUpdateState.ReadyToInstall -> state.update
            is AppUpdateState.Exported -> state.update
            is AppUpdateState.Error -> state.update
            else -> null
        }
    }

    fun openDialog() {
        if (availableUpdate() != null) {
            showUpdateDialog = true
        }
    }

    fun dismissDialog() {
        showUpdateDialog = false
    }

    fun setAutoCheckOnStartup(enabled: Boolean) {
        preferences = preferences.copy(autoCheckOnStartup = enabled)
        preferencesStore.save(preferences)
    }

    fun setUpdateChannel(channel: UpdateChannel) {
        if (preferences.channel == channel) {
            return
        }
        preferences = preferences.copy(
            channel = channel,
            skippedVersion = "",
        )
        preferencesStore.save(preferences)
        if (updateState !is AppUpdateState.Downloading) {
            checkGeneration++
            checkJob?.cancel()
            checkJob = null
            showUpdateDialog = false
            updateState = AppUpdateState.Idle
            checkForUpdates(userInitiated = false)
        }
    }

    fun skipCurrentUpdate() {
        val update = availableUpdate() ?: return
        val skipKey = update.releaseId.ifBlank { update.version }
        preferences = preferences.copy(skippedVersion = skipKey)
        preferencesStore.save(preferences)
        showUpdateDialog = false
    }

    fun cancelDownload() {
        val downloading = updateState as? AppUpdateState.Downloading ?: return
        downloadGeneration++
        downloadJob?.cancel()
        downloadJob = null
        updateState = AppUpdateState.Available(downloading.update)
    }

    fun checkForUpdates(userInitiated: Boolean) {
        if (updateState is AppUpdateState.Downloading) {
            return
        }
        if (checkJob?.isActive == true) {
            if (!userInitiated) {
                return
            }
            checkJob?.cancel()
        }
        reconcilePendingLatestInstall()
        val activeChannel = preferences.channel
        val installedLatestId = preferences.installedLatestReleaseId
        val generation = ++checkGeneration
        checkJob = viewModelScope.launch {
            updateState = AppUpdateState.Checking
            try {
                val result = withContext(Dispatchers.IO) {
                    updateClient.checkForUpdate(
                        currentVersion = currentVersion,
                        channel = activeChannel,
                        installedLatestReleaseId = installedLatestId,
                    )
                }
                if (generation != checkGeneration || preferences.channel != activeChannel) {
                    return@launch
                }
                when (result) {
                    is UpdateCheckResult.UpToDate -> {
                        updateState = AppUpdateState.UpToDate(result.currentVersion)
                    }
                    is UpdateCheckResult.UpdateAvailable -> {
                        updateState = AppUpdateState.Available(result.update)
                        val skipKey = result.update.releaseId.ifBlank { result.update.version }
                        val isSkipped = !userInitiated && preferences.skippedVersion == skipKey
                        if (userInitiated || !isSkipped) {
                            showUpdateDialog = true
                        }
                    }
                }
            } catch (error: CancellationException) {
                if (generation == checkGeneration && updateState is AppUpdateState.Checking) {
                    updateState = AppUpdateState.Idle
                }
                throw error
            } catch (error: Throwable) {
                if (generation == checkGeneration) {
                    updateState = if (userInitiated) {
                        AppUpdateState.Error(UpdateErrorKind.CHECK_FAILED, error.message)
                    } else {
                        AppUpdateState.Idle
                    }
                }
            } finally {
                if (generation == checkGeneration) {
                    checkJob = null
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val update = availableUpdate() ?: return
        if (downloadJob?.isActive == true || updateState is AppUpdateState.Downloading) {
            return
        }

        if (!platformBridge.supportsDirectApkInstall || update.apkDownloadUrl.isNullOrBlank()) {
            if (update.releaseUrl.isNotBlank()) {
                platformBridge.openExternalUrl(update.releaseUrl)
            }
            return
        }

        val generation = ++downloadGeneration
        downloadJob = viewModelScope.launch {
            updateState = AppUpdateState.Downloading(
                update = update,
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = update.apkSizeBytes,
            )

            var lastEmitMs = 0L
            var lastProgress = -1f

            try {
                downloadMutex.withLock {
                    ensureActive()
                    val updatesDir = File(dataDirectory, "updates")
                    val apkFile = runInterruptible(Dispatchers.IO) {
                        updateClient.downloadUpdateApk(update, updatesDir) { downloaded, total ->
                            ensureActive()
                            val fraction = if (total > 0L) {
                                (downloaded.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val now = System.currentTimeMillis()
                            val isComplete = total > 0L && downloaded >= total
                            if (isComplete || now - lastEmitMs >= 100L || abs(fraction - lastProgress) >= 0.01f) {
                                lastEmitMs = now
                                lastProgress = fraction
                                viewModelScope.launch(Dispatchers.Main.immediate) {
                                    if (generation == downloadGeneration && updateState is AppUpdateState.Downloading) {
                                        updateState = AppUpdateState.Downloading(
                                            update = update,
                                            progress = fraction,
                                            downloadedBytes = downloaded,
                                            totalBytes = total,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (generation != downloadGeneration) {
                        return@withLock
                    }
                    triggerInstall(update, apkFile)
                }
            } catch (error: CancellationException) {
                if (generation == downloadGeneration && updateState is AppUpdateState.Downloading) {
                    updateState = AppUpdateState.Available(update)
                }
                throw error
            } catch (error: Throwable) {
                if (!isActive) {
                    throw CancellationException("Update download cancelled", error)
                }
                if (generation == downloadGeneration) {
                    updateState = AppUpdateState.Error(UpdateErrorKind.DOWNLOAD_FAILED, error.message, update)
                }
            } finally {
                if (generation == downloadGeneration) {
                    downloadJob = null
                }
            }
        }
    }

    fun installDownloadedUpdate() {
        val ready = updateState as? AppUpdateState.ReadyToInstall ?: return
        triggerInstall(ready.update, ready.apkFile)
    }

    fun openReleasePage() {
        val url = availableUpdate()?.releaseUrl ?: return
        if (url.isNotBlank()) {
            platformBridge.openExternalUrl(url)
        }
    }

    private fun triggerInstall(update: AppUpdateInfo, apkFile: File) {
        when (val result = platformBridge.installPatchedApk(apkFile, emptyList(), SELF_PACKAGE_NAME)) {
            ApkInstallResult.LaunchedInstaller -> {
                if (update.channel == UpdateChannel.LATEST && update.releaseId.isNotBlank()) {
                    preferences = preferences.copy(
                        pendingLatestReleaseId = update.releaseId,
                        pendingLatestBaselineUpdateTime = platformBridge.currentAppUpdateTimeMillis(),
                    )
                    preferencesStore.save(preferences)
                }
                updateState = AppUpdateState.ReadyToInstall(
                    update = update,
                    apkFile = apkFile,
                    needsPermission = false,
                )
            }
            ApkInstallResult.NeedsInstallPermission -> {
                updateState = AppUpdateState.ReadyToInstall(
                    update = update,
                    apkFile = apkFile,
                    needsPermission = true,
                )
            }
            is ApkInstallResult.ExportedLocally -> {
                if (update.channel == UpdateChannel.LATEST && update.releaseId.isNotBlank()) {
                    preferences = preferences.copy(installedLatestReleaseId = update.releaseId)
                    preferencesStore.save(preferences)
                }
                updateState = AppUpdateState.Exported(update, result.apkFile)
            }
            is ApkInstallResult.Failed -> {
                updateState = AppUpdateState.Error(UpdateErrorKind.INSTALL_FAILED, result.message, update)
            }
        }
    }
}
