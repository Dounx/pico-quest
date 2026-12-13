package moe.crx.overport.app

import moe.crx.overport.feedback.DeviceDiagnostics
import moe.crx.overport.versions.VersionManager
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI

class DesktopPlatformAppBridge : PlatformAppBridge {
    override val isPicoSpacePro: Boolean = false
    override val supportsDirectApkInstall: Boolean = false
    override val supportsEmbeddedMetaLogin: Boolean = false

    override fun isPackageInstalled(packageName: String): Boolean = false

    override fun launchInstalledPackage(packageName: String): Boolean = false

    override fun installPatchedApk(apkFile: File, obbFiles: List<File>, packageName: String): ApkInstallResult {
        return ApkInstallResult.ExportedLocally(apkFile)
    }

    override fun canRequestPackageInstalls(): Boolean = false

    override fun openUnknownSourcesSettings() {
    }

    override fun isEyeTrackingPermissionGranted(): Boolean = false

    override fun requestEyeTrackingPermission() {
    }

    override fun openExternalUrl(url: String) {
        runCatching {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI(url))
            }
        }
    }

    override fun collectDeviceDiagnostics(activeInputMode: String): DeviceDiagnostics {
        val osName = System.getProperty("os.name") ?: "Desktop"
        val osVersion = System.getProperty("os.version") ?: ""
        val osArch = System.getProperty("os.arch") ?: ""
        return DeviceDiagnostics(
            picoQuestVersion = VersionManager.VERSION,
            platformName = "Desktop ($osName)",
            deviceModel = "$osName $osArch".trim(),
            osVersion = osVersion,
            isPicoSpacePro = false,
            activeInputMode = activeInputMode,
        )
    }

    override fun collectRecentLogExcerpt(packageName: String): String = ""

    override fun copyToClipboard(label: String, text: String): Boolean {
        return runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
            true
        }.getOrDefault(false)
    }
}
