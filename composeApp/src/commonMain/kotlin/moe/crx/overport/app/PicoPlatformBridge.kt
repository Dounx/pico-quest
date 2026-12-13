package moe.crx.overport.app

import androidx.compose.runtime.Composable
import java.io.File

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
    fun launchInstalledPackage(packageName: String): Boolean
    fun stageObbFiles(obbFiles: List<File>, packageName: String): String? = null
    fun installPatchedApk(apkFile: File, obbFiles: List<File>, packageName: String): ApkInstallResult
    fun canRequestPackageInstalls(): Boolean
    fun openUnknownSourcesSettings()
    fun isEyeTrackingPermissionGranted(): Boolean
    fun requestEyeTrackingPermission()
    fun openExternalUrl(url: String)
}

@Composable
expect fun MetaSsoLoginView(
    loginUrl: String,
    onCallbackUri: (String) -> Unit,
    onCancel: () -> Unit,
)
