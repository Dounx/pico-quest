package moe.crx.overport.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import moe.crx.overport.feedback.DeviceDiagnostics
import moe.crx.overport.versions.VersionManager
import java.io.File
import java.util.concurrent.TimeUnit

class AndroidPlatformAppBridge(
    private val context: Context,
    private val onRequestEyeTrackingPermission: () -> Unit = {},
) : PlatformAppBridge {
    companion object {
        const val PICO_EYE_TRACKING_PERMISSION = "com.picovr.permission.EYE_TRACKING"
    }
    override val isPicoSpacePro: Boolean
        get() {
            val brand = Build.BRAND.lowercase()
            val manufacturer = Build.MANUFACTURER.lowercase()
            val model = Build.MODEL.lowercase()
            val device = Build.DEVICE.lowercase()
            val product = Build.PRODUCT.lowercase()
            return brand.contains("pico") ||
                manufacturer.contains("pico") ||
                manufacturer.contains("bytedance") ||
                model.contains("pico") ||
                model.contains("space") ||
                model.contains("swan") ||
                device.contains("pico") ||
                product.contains("spaceos") ||
                product.contains("pico") ||
                product.contains("swan")
        }

    override val supportsDirectApkInstall: Boolean = true
    override val supportsEmbeddedMetaLogin: Boolean = true

    override fun isPackageInstalled(packageName: String): Boolean {
        if (packageName.isBlank()) {
            return false
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    override fun launchInstalledPackage(packageName: String): Boolean {
        if (packageName.isBlank()) {
            return false
        }
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(packageName)
            ?: queryVrLaunchIntent(pm, packageName)
            ?: return false

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    override fun canRequestPackageInstalls(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    override fun openUnknownSourcesSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching {
            context.startActivity(intent)
        }
    }

    override fun isEyeTrackingPermissionGranted(): Boolean {
        return runCatching {
            ContextCompat.checkSelfPermission(context, PICO_EYE_TRACKING_PERMISSION) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    override fun requestEyeTrackingPermission() {
        runCatching {
            onRequestEyeTrackingPermission()
        }
    }

    override fun installPatchedApk(apkFile: File, obbFiles: List<File>, packageName: String): ApkInstallResult {
        if (!apkFile.exists()) {
            return ApkInstallResult.Failed("Patched APK file does not exist.")
        }

        if (obbFiles.isNotEmpty() && packageName.isNotBlank()) {
            stageObbFiles(obbFiles, packageName)
        }

        if (!canRequestPackageInstalls()) {
            openUnknownSourcesSettings()
            return ApkInstallResult.NeedsInstallPermission
        }

        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, MainActivity.APK_MIMETYPE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            ApkInstallResult.LaunchedInstaller
        }.getOrElse { error ->
            ApkInstallResult.Failed(error.message ?: "Failed to launch Android package installer.")
        }
    }

    override fun openExternalUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }
    }

    override fun collectDeviceDiagnostics(activeInputMode: String): DeviceDiagnostics {
        val platformLabel = if (isPicoSpacePro) "Android (PICO OS 6 / SpaceOS)" else "Android"
        val deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE} / ${Build.PRODUCT})"
        val osLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        return DeviceDiagnostics(
            picoQuestVersion = VersionManager.VERSION,
            platformName = platformLabel,
            deviceModel = deviceLabel,
            osVersion = osLabel,
            isPicoSpacePro = isPicoSpacePro,
            activeInputMode = activeInputMode,
        )
    }

    override fun collectRecentLogExcerpt(packageName: String): String {
        return runCatching {
            val process = ProcessBuilder("logcat", "-d", "-t", "60", "*:W")
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(2, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return@runCatching ""
            }
            val lines = process.inputStream.bufferedReader().use { it.readLines() }
            val needle = packageName.trim()
            val filtered = if (needle.isNotBlank()) {
                lines.filter { line ->
                    line.contains(needle, ignoreCase = true) ||
                        line.contains("AndroidRuntime", ignoreCase = true) ||
                        line.contains("OpenXR", ignoreCase = true) ||
                        line.contains("Overport", ignoreCase = true)
                }
            } else {
                lines
            }
            filtered.takeLast(25).joinToString("\n")
        }.getOrDefault("")
    }

    override fun copyToClipboard(label: String, text: String): Boolean {
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
    }

    private fun stageObbFiles(obbFiles: List<File>, packageName: String) {
        val obbRoot = context.obbDir?.parentFile ?: return
        val targetDir = File(obbRoot, packageName)
        runCatching {
            targetDir.mkdirs()
            obbFiles.forEach { file ->
                if (file.isFile) {
                    file.copyTo(File(targetDir, file.name), overwrite = true)
                }
            }
        }
    }

    private fun queryVrLaunchIntent(pm: PackageManager, packageName: String): Intent? {
        val categories = listOf(
            "org.khronos.openxr.intent.category.IMMERSIVE_HMD",
            "com.oculus.intent.category.VR",
            Intent.CATEGORY_LAUNCHER,
        )
        categories.forEach { category ->
            val probe = Intent(Intent.ACTION_MAIN).apply {
                setPackage(packageName)
                addCategory(category)
            }
            val resolved = pm.queryIntentActivities(probe, 0).firstOrNull()
            if (resolved != null) {
                return Intent(Intent.ACTION_MAIN).apply {
                    addCategory(category)
                    setClassName(resolved.activityInfo.packageName, resolved.activityInfo.name)
                }
            }
        }
        return null
    }
}
