package moe.crx.overport.patches

import com.reandroid.json.JSONArray
import com.reandroid.json.JSONObject
import moe.crx.overport.foveation.FoveatedRenderingMode
import moe.crx.overport.foveation.FoveationPreferences
import moe.crx.overport.patching.Patch
import moe.crx.overport.utils.elemEach
import moe.crx.overport.utils.nameAttribute
import moe.crx.overport.utils.named
import moe.crx.overport.utils.takeNodes
import moe.crx.overport.utils.takeNodesEach

private val FOVEATION_EYE_TRACKING_PERMISSIONS = listOf(
    "com.picovr.permission.EYE_TRACKING",
    "android.permission.EYE_TRACKING_COARSE",
    "android.permission.EYE_TRACKING_FINE",
)

private val FOVEATION_METADATA_KEYS = setOf(
    "enable_etfr",
    "picovr.software.eye_tracking",
    "pvr.app.foveation.enable",
    "pvr.app.foveation.mode",
    "pvr.app.foveation.level",
    "pvr.app.foveation.dynamic",
    "pvr.app.foveation.subsampled",
    "com.oculus.foveation.level",
)

private fun JSONArray.hasFoveationElement(elementName: String, androidName: String): Boolean {
    return elemEach<JSONObject> { named(elementName) && nameAttribute() == androidName }.isNotEmpty()
}

private fun JSONArray.putFoveationIfMissing(elementName: String, androidName: String, node: JSONObject): JSONArray {
    if (!hasFoveationElement(elementName, androidName)) {
        put(node)
    }
    return this
}

val PATCH_FOVEATED_RENDERING = Patch("patch_foveated_rendering", true) { args ->
    val prefs = FoveationPreferences.fromPatchArgs(args)
    val enabled = prefs.mode != FoveatedRenderingMode.DISABLED
    val eyeTracked = prefs.mode == FoveatedRenderingMode.EYE_TRACKED

    val metadataValues = linkedMapOf(
        "pvr.app.foveation.enable" to if (enabled) "1" else "0",
        "pvr.app.foveation.mode" to prefs.mode.configValue,
        "pvr.app.foveation.level" to if (enabled) prefs.level.levelValue.toString() else "0",
        "pvr.app.foveation.dynamic" to if (enabled && prefs.dynamicFoveation) "1" else "0",
        "pvr.app.foveation.subsampled" to if (enabled && prefs.subsampledLayout) "1" else "0",
        "enable_etfr" to if (eyeTracked) "1" else "0",
        "com.oculus.foveation.level" to if (enabled) prefs.level.levelValue.toString() else "0",
    ).apply {
        if (eyeTracked) {
            put("picovr.software.eye_tracking", "1")
        }
    }

    selectManifestJson {
        takeNodesEach({ named("manifest") }) {
            if (eyeTracked) {
                takeNodes {
                    this?.apply {
                        FOVEATION_EYE_TRACKING_PERMISSIONS.forEach { permission ->
                            putFoveationIfMissing("uses-permission", permission, createUsesPermission(permission))
                        }
                        putFoveationIfMissing(
                            "uses-feature",
                            "android.hardware.xr.input.eye_tracking",
                            createUsesFeature("android.hardware.xr.input.eye_tracking", false),
                        )
                    }
                }
            }
            takeNodesEach({ named("application") }) {
                takeNodesEach({ named("meta-data") }) {
                    val key = nameAttribute()
                    if (key in FOVEATION_METADATA_KEYS && (eyeTracked || key != "picovr.software.eye_tracking")) {
                        null
                    } else {
                        this
                    }
                }
                takeNodes {
                    this?.apply {
                        metadataValues.forEach { (key, value) ->
                            put(createMetadata(key, value))
                        }
                    }
                }
            }
        }
    }

    selectConfig {
        foveationMode = prefs.mode.configValue
        foveationLevel = if (enabled) prefs.level.levelValue else 0
        foveationDynamic = if (enabled && prefs.dynamicFoveation) 1 else 0
        foveationEyeTracked = if (eyeTracked) 1 else 0
        foveationSubsampled = if (enabled && prefs.subsampledLayout) 1 else 0
    }
}
