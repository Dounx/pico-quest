package moe.crx.overport.app

import java.awt.Desktop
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
}
