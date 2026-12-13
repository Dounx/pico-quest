package moe.crx.overport.patches

import com.reandroid.json.JSONArray
import com.reandroid.json.JSONObject
import moe.crx.overport.patching.Patch
import moe.crx.overport.utils.*

fun createExtractNativeLibs(): JSONObject {
    return JSONObject().put("name", "extractNativeLibs").put("id", 16844010)
        .put("uri", "http://schemas.android.com/apk/res/android").put("prefix", "android")
        .put("value_type", "BOOLEAN").put("data", true)
}

private fun JSONArray.hasElementWithName(elementName: String, androidName: String): Boolean {
    return elemEach<JSONObject> { named(elementName) && nameAttribute() == androidName }.isNotEmpty()
}

private fun JSONArray.putIfMissing(elementName: String, androidName: String, node: JSONObject): JSONArray {
    if (!hasElementWithName(elementName, androidName)) {
        put(node)
    }
    return this
}

private val PICO_SPACE_PRO_PERMISSIONS = listOf(
    "com.picovr.permission.EYE_TRACKING",
    "com.picovr.permission.FACE_TRACKING",
    "com.picovr.permission.HAND_TRACKING",
    "com.picovr.permission.SPATIAL_DATA",
)

private val PICO_SPACE_PRO_FEATURES = listOf(
    "android.hardware.vr.headtracking",
    "android.hardware.xr.input.controller",
    "android.hardware.xr.input.hand_tracking",
    "android.hardware.xr.input.eye_tracking",
)

private val PICO_SPACE_PRO_METADATA = mapOf(
    "pvr.app.type" to "vr",
    "pvr.display.orientation" to "180",
    "picovr.software.eye_tracking" to "1",
    "handtrackingVersion" to "2",
    "com.picovr.handtracking.enable" to "1",
    "pvr.app.content.protect" to "0",
)

val PATCH_PICO_SPACE_PRO = Patch("patch_pico_space_pro", true) {
    selectManifestJson {
        takeNodesEach({ named("manifest") }) {
            takeNodes {
                this?.apply {
                    PICO_SPACE_PRO_PERMISSIONS.forEach { permission ->
                        putIfMissing("uses-permission", permission, createUsesPermission(permission))
                    }
                    PICO_SPACE_PRO_FEATURES.forEach { feature ->
                        putIfMissing("uses-feature", feature, createUsesFeature(feature, false))
                    }
                }
            }
            takeNodesEach({ named("application") }) {
                takeAttributes {
                    val existing = elemEach<JSONObject> { named("extractNativeLibs") }
                    if (existing.isEmpty()) {
                        this?.put(createExtractNativeLibs())
                    } else {
                        takeEach<JSONObject>({ named("extractNativeLibs") }) {
                            take<Boolean>("data") { true }
                        }
                    }
                    this
                }
                takeNodesEach({ named("meta-data") }) {
                    if (nameAttribute() in PICO_SPACE_PRO_METADATA.keys) null else this
                }
                takeNodes {
                    this?.apply {
                        PICO_SPACE_PRO_METADATA.forEach { (key, value) ->
                            put(createMetadata(key, value))
                        }
                    }
                }
                takeNodesEach({ named("activity") }) {
                    takeNodes {
                        this?.apply {
                            putIfMissing(
                                "property",
                                "android.window.PROPERTY_XR_ACTIVITY_START_MODE",
                                createProperty(
                                    "android.window.PROPERTY_XR_ACTIVITY_START_MODE",
                                    "XR_ACTIVITY_START_MODE_FULL_SPACE_UNMANAGED"
                                )
                            )
                            putIfMissing(
                                "property",
                                "android.window.PROPERTY_XR_BOUNDARY_TYPE_RECOMMENDED",
                                createProperty(
                                    "android.window.PROPERTY_XR_BOUNDARY_TYPE_RECOMMENDED",
                                    "XR_BOUNDARY_TYPE_LARGE"
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    selectConfig {
        picoSpacePro = 1
        inputProfile = "pico_space_pro"
    }
}
