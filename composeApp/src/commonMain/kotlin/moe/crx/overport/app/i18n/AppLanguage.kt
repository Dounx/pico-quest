package moe.crx.overport.app.i18n

import java.io.File
import java.util.Locale

enum class AppLanguage(
    val code: String,
    val badge: String,
    val nativeName: String,
    val englishName: String,
    val locale: Locale,
) {
    CHINESE("zh", "ZH", "简体中文", "Simplified Chinese", Locale.SIMPLIFIED_CHINESE),
    JAPANESE("ja", "JA", "日本語", "Japanese", Locale.JAPANESE),
    ENGLISH("en", "EN", "English", "English", Locale.ENGLISH);

    companion object {
        fun fromCode(code: String?): AppLanguage? {
            val normalized = code?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.code == normalized }
        }

        fun detectSystemDefault(): AppLanguage {
            return when (Locale.getDefault().language.lowercase()) {
                "zh" -> CHINESE
                "ja" -> JAPANESE
                else -> ENGLISH
            }
        }
    }
}

class AppLanguageStore(private val dataDirectory: File) {
    companion object {
        private const val FILE_NAME = "app_language.txt"
    }

    private val preferenceFile: File
        get() = File(dataDirectory, FILE_NAME)

    fun load(): AppLanguage {
        val saved = runCatching {
            if (preferenceFile.isFile) {
                AppLanguage.fromCode(preferenceFile.readText())
            } else {
                null
            }
        }.getOrNull()
        return saved ?: AppLanguage.detectSystemDefault()
    }

    fun save(language: AppLanguage) {
        runCatching {
            dataDirectory.mkdirs()
            preferenceFile.writeText(language.code)
        }
    }
}
