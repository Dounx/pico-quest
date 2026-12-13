package moe.crx.overport.patches

import com.reandroid.apk.ApkModule
import com.reandroid.json.JSONArray
import com.reandroid.json.JSONObject
import kotlinx.serialization.json.Json
import moe.crx.overport.config.OverportConfig
import moe.crx.overport.patching.PatchExecutor
import moe.crx.overport.patching.PatchStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class PicoSpaceProPatchTest {
    @Test
    fun registeredAsRecommendedPatch() {
        val patch = PatchStore.get("patch_pico_space_pro")
        assertNotNull(patch)
        assertTrue(patch!!.isRecommended)
    }

    @Test
    fun injectsPicoSpaceProManifestAndConfig(@TempDir tempDir: File) {
        val workingDir = tempDir.resolve("working").apply { mkdirs() }
        val libDir = workingDir.resolve("root/lib/arm64-v8a").apply { mkdirs() }
        val librariesDir = tempDir.resolve("libs").apply { mkdirs() }

        val manifest = JSONObject().put(
            "nodes", JSONArray().put(
                JSONObject()
                    .put("node_type", "element")
                    .put("name", "manifest")
                    .put(
                        "nodes", JSONArray()
                            .put(createUsesPermission("com.picovr.permission.EYE_TRACKING"))
                            .put(
                                JSONObject()
                                    .put("node_type", "element")
                                    .put("name", "application")
                                    .put("attributes", JSONArray())
                                    .put(
                                        "nodes", JSONArray()
                                            .put(createMetadata("pvr.app.type", "2d"))
                                            .put(
                                                JSONObject()
                                                    .put("node_type", "element")
                                                    .put("name", "activity")
                                                    .put("nodes", JSONArray())
                                            )
                                    )
                            )
                    )
            )
        )

        val manifestFile = workingDir.resolve("AndroidManifest.xml.json")
        manifestFile.writeText(manifest.toString())

        val executor = PatchExecutor(librariesDir, workingDir, ApkModule())
        PATCH_PICO_SPACE_PRO.executor(executor, emptyList())

        val updated = JSONObject(manifestFile.readText())
        val manifestNode = updated.getJSONArray("nodes").getJSONObject(0)
        val manifestChildren = manifestNode.getJSONArray("nodes")

        val permissions = mutableListOf<String>()
        val features = mutableListOf<String>()
        var applicationNode: JSONObject? = null
        for (i in 0 until manifestChildren.length()) {
            val child = manifestChildren.getJSONObject(i)
            when (child.getString("name")) {
                "uses-permission" -> permissions.add(child.getJSONArray("attributes").getJSONObject(0).getString("data"))
                "uses-feature" -> features.add(child.getJSONArray("attributes").getJSONObject(0).getString("data"))
                "application" -> applicationNode = child
            }
        }

        assertEquals(1, permissions.count { it == "com.picovr.permission.EYE_TRACKING" })
        assertTrue("com.picovr.permission.HAND_TRACKING" in permissions)
        assertTrue("com.picovr.permission.SPATIAL_DATA" in permissions)
        assertTrue("android.hardware.xr.input.eye_tracking" in features)

        assertNotNull(applicationNode)
        val appAttrs = applicationNode!!.getJSONArray("attributes")
        var extractNativeLibsFound = false
        for (i in 0 until appAttrs.length()) {
            val attr = appAttrs.getJSONObject(i)
            if (attr.getString("name") == "extractNativeLibs") {
                extractNativeLibsFound = true
                assertEquals(16844010, attr.getInt("id"))
                assertEquals(true, attr.getBoolean("data"))
            }
        }
        assertTrue(extractNativeLibsFound)

        val metadataMap = mutableMapOf<String, String>()
        val appChildren = applicationNode.getJSONArray("nodes")
        for (i in 0 until appChildren.length()) {
            val child = appChildren.getJSONObject(i)
            if (child.getString("name") == "meta-data") {
                val attrs = child.getJSONArray("attributes")
                metadataMap[attrs.getJSONObject(0).getString("data")] = attrs.getJSONObject(1).getString("data")
            }
        }
        assertEquals("vr", metadataMap["pvr.app.type"])
        assertEquals("180", metadataMap["pvr.display.orientation"])
        assertEquals("1", metadataMap["picovr.software.eye_tracking"])
        assertEquals("2", metadataMap["handtrackingVersion"])

        val configFile = libDir.resolve("liboverport.config.so")
        assertTrue(configFile.exists())
        val config = Json { ignoreUnknownKeys = true }.decodeFromString<OverportConfig>(configFile.readText())
        assertEquals(1, config.picoSpacePro)
        assertEquals("pico_space_pro", config.inputProfile)
    }
}
