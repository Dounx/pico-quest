package moe.crx.overport.foveation

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
enum class FoveatedRenderingMode(val configValue: String) {
    DISABLED("disabled"),
    FIXED("fixed"),
    EYE_TRACKED("eye_tracked");

    companion object {
        fun fromConfigValue(raw: String?): FoveatedRenderingMode? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.configValue == normalized }
                ?: when (normalized) {
                    "off", "none", "0" -> DISABLED
                    "ffr", "static" -> FIXED
                    "etfr", "eye", "gaze" -> EYE_TRACKED
                    else -> null
                }
        }
    }
}

@Serializable
enum class FoveationLevel(val configValue: String, val levelValue: Int) {
    LOW("low", 1),
    MEDIUM("medium", 2),
    HIGH("high", 3),
    TOP_HIGH("top_high", 4);

    companion object {
        fun fromConfigValue(raw: String?): FoveationLevel? {
            val normalized = raw?.trim()?.lowercase() ?: return null
            return entries.firstOrNull {
                it.configValue == normalized || it.levelValue.toString() == normalized
            } ?: when (normalized) {
                "med" -> MEDIUM
                "ultra", "max", "tophigh" -> TOP_HIGH
                else -> null
            }
        }
    }
}

@Serializable
data class FoveationPreferences(
    val mode: FoveatedRenderingMode = FoveatedRenderingMode.EYE_TRACKED,
    val level: FoveationLevel = FoveationLevel.HIGH,
    val dynamicFoveation: Boolean = true,
    val subsampledLayout: Boolean = true,
) {
    fun toPatchArgs(): List<String> = listOf(
        "mode=${mode.configValue}",
        "level=${level.configValue}",
        "dynamic=${if (dynamicFoveation) 1 else 0}",
        "subsampled=${if (subsampledLayout) 1 else 0}",
    )

    companion object {
        fun fromPatchArgs(args: List<String>): FoveationPreferences {
            var resolved = FoveationPreferences()
            args.forEach { rawArg ->
                val token = rawArg.trim()
                if (token.isEmpty()) {
                    return@forEach
                }
                val parts = token.split("=", limit = 2)
                if (parts.size == 2) {
                    val key = parts[0].trim().lowercase()
                    val value = parts[1].trim()
                    when (key) {
                        "mode" -> FoveatedRenderingMode.fromConfigValue(value)?.let {
                            resolved = resolved.copy(mode = it)
                        }
                        "level" -> FoveationLevel.fromConfigValue(value)?.let {
                            resolved = resolved.copy(level = it)
                        }
                        "dynamic" -> parseBooleanArg(value)?.let {
                            resolved = resolved.copy(dynamicFoveation = it)
                        }
                        "subsampled" -> parseBooleanArg(value)?.let {
                            resolved = resolved.copy(subsampledLayout = it)
                        }
                    }
                } else {
                    FoveatedRenderingMode.fromConfigValue(token)?.let {
                        resolved = resolved.copy(mode = it)
                    } ?: FoveationLevel.fromConfigValue(token)?.let {
                        resolved = resolved.copy(level = it)
                    }
                }
            }
            return resolved
        }

        private fun parseBooleanArg(value: String): Boolean? = when (value.lowercase()) {
            "1", "true", "on", "yes" -> true
            "0", "false", "off", "no" -> false
            else -> null
        }
    }
}

class FoveationPreferencesStore(private val dataDirectory: File) {
    companion object {
        private const val FILE_NAME = "foveation_preferences.json"
        private val json = Json { ignoreUnknownKeys = true }
    }

    private val file: File
        get() = File(dataDirectory, FILE_NAME)

    fun load(): FoveationPreferences {
        if (!file.isFile) {
            return FoveationPreferences()
        }
        return runCatching {
            json.decodeFromString<FoveationPreferences>(file.readText())
        }.getOrDefault(FoveationPreferences())
    }

    fun save(preferences: FoveationPreferences) {
        runCatching {
            dataDirectory.mkdirs()
            file.writeText(json.encodeToString(preferences))
        }
    }
}
