package moe.crx.overport.utils

import moe.crx.overport.patching.PatcherContext

object NameFormatter {

    const val DEFAULT_FORMAT = "{filename}.output.{ext}"

    fun format(format: String, context: PatcherContext): String {
        val cleanName = context.inputFileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .ifBlank { "application.apk" }
        val dotIndex = cleanName.lastIndexOf('.')
        val hasValidExtension = dotIndex > 0 && dotIndex < cleanName.lastIndex
        val baseName = if (dotIndex > 0) cleanName.substring(0, dotIndex) else cleanName
        val extension = if (hasValidExtension) cleanName.substring(dotIndex + 1) else "apk"
        val fileNameWithExt = if (hasValidExtension) cleanName else "$baseName.$extension"

        var result = format.takeIf { it.isNotBlank() } ?: DEFAULT_FORMAT
        if (result.contains("{package}")) result = result.replace("{package}", context.appPackage())
        if (result.contains("{label}")) result = result.replace("{label}", context.appName())
        if (result.contains("{code}")) result = result.replace("{code}", context.appVersionCode())
        if (result.contains("{version}")) result = result.replace("{version}", context.appVersionName())
        if (result.contains("{overport}")) result = result.replace("{overport}", context.overportVersion())
        return result
            .replace("{filename}", baseName)
            .replace("{ext}", extension)
            .replace("{filenameext}", fileNameWithExt)
    }
}