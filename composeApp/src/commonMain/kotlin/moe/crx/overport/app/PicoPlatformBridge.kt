package moe.crx.overport.app

import androidx.compose.runtime.Composable
import moe.crx.overport.feedback.DeviceDiagnostics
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
    fun installPatchedApk(apkFile: File, obbFiles: List<File>, packageName: String): ApkInstallResult
    fun canRequestPackageInstalls(): Boolean
    fun openUnknownSourcesSettings()
    fun isEyeTrackingPermissionGranted(): Boolean
    fun requestEyeTrackingPermission()
    fun openExternalUrl(url: String)
    fun collectDeviceDiagnostics(activeInputMode: String): DeviceDiagnostics
    fun collectRecentLogExcerpt(packageName: String): String
    fun copyToClipboard(label: String, text: String): Boolean
}

@Composable
expect fun MetaSsoLoginView(
    loginUrl: String,
    onCallbackUri: (String) -> Unit,
    onCancel: () -> Unit,
)
