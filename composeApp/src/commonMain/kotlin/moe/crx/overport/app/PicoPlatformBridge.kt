package moe.crx.overport.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateListOf
import java.io.File

data class PlatformPermissionSnapshot(
    val canRequestPackageInstalls: Boolean = false,
    val eyeTrackingPermissionGranted: Boolean = false,
)

val LocalPermissionSnapshot = compositionLocalOf { PlatformPermissionSnapshot() }

class OverlayBackHandlerRegistry {
    private val handlers = mutableStateListOf<() -> Boolean>()

    val hasActiveOverlay: Boolean
        get() = handlers.isNotEmpty()

    fun push(handler: () -> Boolean) {
        handlers.add(handler)
    }

    fun remove(handler: () -> Boolean) {
        handlers.remove(handler)
    }

    fun dispatchBack(): Boolean {
        for (index in handlers.lastIndex downTo 0) {
            if (handlers[index].invoke()) {
                return true
            }
        }
        return false
    }
}

val LocalOverlayBackHandlerRegistry = compositionLocalOf { OverlayBackHandlerRegistry() }

sealed class ApkInstallResult {
    data object LaunchedInstaller : ApkInstallResult()
    data object NeedsInstallPermission : ApkInstallResult()
    data class ExportedLocally(val apkFile: File) : ApkInstallResult()
    data class Failed(val message: String) : ApkInstallResult()
}

interface PlatformAppBridge {
    val isPicoSpacePro: Boolean
    val supportsDirectApkInstall: Boolean
    val supportsEmbeddedMetaLogin: Boolean

    fun isPackageInstalled(packageName: String): Boolean
    fun packageLastUpdateTimeMillis(packageName: String): Long = 0L
    fun launchInstalledPackage(packageName: String): Boolean
    fun stageObbFiles(obbFiles: List<File>, packageName: String): String? = null
    fun installPatchedApk(apkFile: File, obbFiles: List<File>, packageName: String): ApkInstallResult
    fun canRequestPackageInstalls(): Boolean
    fun openUnknownSourcesSettings()
    fun isEyeTrackingPermissionGranted(): Boolean
    fun requestEyeTrackingPermission()
    fun currentAppUpdateTimeMillis(): Long = 0L
    fun clearAuthCookies() {}
    fun openExternalUrl(url: String)
}

@Composable
expect fun MetaSsoLoginView(
    loginUrl: String,
    onCallbackUri: (String) -> Unit,
    onCancel: () -> Unit,
)
