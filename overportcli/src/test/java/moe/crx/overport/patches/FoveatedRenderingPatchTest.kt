package moe.crx.overport.patches

import com.reandroid.apk.ApkModule
import com.reandroid.json.JSONArray
import com.reandroid.json.JSONObject
import kotlinx.serialization.json.Json
import moe.crx.overport.config.OverportConfig
import moe.crx.overport.foveation.FoveatedRenderingMode
import moe.crx.overport.foveation.FoveationLevel
import moe.crx.overport.foveation.FoveationPreferences
import moe.crx.overport.foveation.FoveationPreferencesStore
import moe.crx.overport.patching.PatchExecutor
import moe.crx.overport.patching.PatchStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FoveatedRenderingPatchTest {
    private val testJson = Json { ignoreUnknownKeys = true }

    @Test
    fun registeredAsRecommendedPatch() {
        val patch = PatchStore.get("patch_foveated_rendering")
        assertNotNull(patch)
        assertTrue(patch!!.isRecommended)
    }

    @Test
    fun injectsEyeTrackedFoveationByDefault(@TempDir tempDir: File) {
        val (manifestFile, libDir, executor) = createTestWorkspace(tempDir)

        PATCH_FOVEATED_RENDERING.executor(executor, emptyList())

        val (permissions, features, metadata) = parseManifest(manifestFile)
        assertTrue("com.picovr.permission.EYE_TRACKING" in permissions)
        assertTrue("android.permission.EYE_TRACKING_FINE" in permissions)
        assertTrue("android.hardware.xr.input.eye_tracking" in features)
        assertEquals("1", metadata["enable_etfr"])
        assertEquals("1", metadata["picovr.software.eye_tracking"])
        assertEquals("1", metadata["pvr.app.foveation.enable"])
        assertEquals("eye_tracked", metadata["pvr.app.foveation.mode"])
        assertEquals("3", metadata["pvr.app.foveation.level"])
        assertEquals("1", metadata["pvr.app.foveation.dynamic"])
        assertEquals("1", metadata["pvr.app.foveation.subsampled"])
        assertEquals("3", metadata["com.oculus.foveation.level"])

        val config = parseConfig(libDir)
        assertEquals("eye_tracked", config.foveationMode)
        assertEquals(3, config.foveationLevel)
        assertEquals(1, config.foveationDynamic)
        assertEquals(1, config.foveationEyeTracked)
        assertEquals(1, config.foveationSubsampled)
    }

    @Test
    fun configuresFixedFoveationFromArguments(@TempDir tempDir: File) {
        val (manifestFile, libDir, executor) = createTestWorkspace(tempDir)
        val prefs = FoveationPreferences(
            mode = FoveatedRenderingMode.FIXED,
            level = FoveationLevel.MEDIUM,
            dynamicFoveation = false,
            subsampledLayout = true,
        )

        PATCH_FOVEATED_RENDERING.executor(executor, prefs.toPatchArgs())

        val (permissions, _, metadata) = parseManifest(manifestFile)
        assertFalse("com.picovr.permission.EYE_TRACKING" in permissions)
        assertEquals("0", metadata["enable_etfr"])
        assertEquals("1", metadata["pvr.app.foveation.enable"])
        assertEquals("fixed", metadata["pvr.app.foveation.mode"])
        assertEquals("2", metadata["pvr.app.foveation.level"])
        assertEquals("0", metadata["pvr.app.foveation.dynamic"])

        val config = parseConfig(libDir)
        assertEquals("fixed", config.foveationMode)
        assertEquals(2, config.foveationLevel)
        assertEquals(0, config.foveationDynamic)
        assertEquals(0, config.foveationEyeTracked)
        assertEquals(1, config.foveationSubsampled)
    }

    @Test
    fun disablesFoveationCleanlyWhenDisabled(@TempDir tempDir: File) {
        val (manifestFile, libDir, executor) = createTestWorkspace(tempDir)

        PATCH_FOVEATED_RENDERING.executor(executor, listOf("mode=disabled"))

        val (_, _, metadata) = parseManifest(manifestFile)
        assertEquals("0", metadata["enable_etfr"])
        assertEquals("0", metadata["pvr.app.foveation.enable"])
        assertEquals("disabled", metadata["pvr.app.foveation.mode"])
        assertEquals("0", metadata["pvr.app.foveation.level"])

        val config = parseConfig(libDir)
        assertEquals("disabled", config.foveationMode)
        assertEquals(0, config.foveationLevel)
        assertEquals(0, config.foveationEyeTracked)
    }

    @Test
    fun roundTripsFoveationPreferencesAndStore(@TempDir tempDir: File) {
        val expected = FoveationPreferences(
            mode = FoveatedRenderingMode.EYE_TRACKED,
            level = FoveationLevel.TOP_HIGH,
            dynamicFoveation = false,
            subsampledLayout = false,
        )
        assertEquals(expected, FoveationPreferences.fromPatchArgs(expected.toPatchArgs()))

        val store = FoveationPreferencesStore(tempDir)
        store.save(expected)
        assertEquals(expected, store.load())
    }

    private fun createTestWorkspace(tempDir: File): Triple<File, File, PatchExecutor> {
        val workingDir = tempDir.resolve("working").apply { mkdirs() }
        val libDir = workingDir.resolve("root/lib/arm64-v8a").apply { mkdirs() }
        val librariesDir = tempDir.resolve("libs").apply { mkdirs() }

        val manifest = JSONObject().put(
            "nodes", JSONArray().put(
                JSONObject()
                    .put("node_type", "element")
                    .put("name", "manifest")
                    .put(
                        "nodes", JSONArray().put(
                            JSONObject()
                                .put("node_type", "element")
                                .put("name", "application")
                                .put("attributes", JSONArray())
                                .put("nodes", JSONArray())
                        )
                    )
            )
        )
        val manifestFile = workingDir.resolve("AndroidManifest.xml.json")
        manifestFile.writeText(manifest.toString())
        val executor = PatchExecutor(librariesDir, workingDir, ApkModule())
        return Triple(manifestFile, libDir, executor)
    }

    private fun parseManifest(manifestFile: File): Triple<List<String>, List<String>, Map<String, String>> {
        val updated = JSONObject(manifestFile.readText())
        val manifestNode = updated.getJSONArray("nodes").getJSONObject(0)
        val manifestChildren = manifestNode.getJSONArray("nodes")
        val permissions = mutableListOf<String>()
        val features = mutableListOf<String>()
        val metadata = mutableMapOf<String, String>()
        for (i in 0 until manifestChildren.length()) {
            val child = manifestChildren.getJSONObject(i)
            when (child.getString("name")) {
                "uses-permission" -> permissions.add(child.getJSONArray("attributes").getJSONObject(0).getString("data"))
                "uses-feature" -> features.add(child.getJSONArray("attributes").getJSONObject(0).getString("data"))
                "application" -> {
                    val appChildren = child.getJSONArray("nodes")
                    for (j in 0 until appChildren.length()) {
                        val appChild = appChildren.getJSONObject(j)
                        if (appChild.getString("name") == "meta-data") {
                            val attrs = appChild.getJSONArray("attributes")
                            metadata[attrs.getJSONObject(0).getString("data")] = attrs.getJSONObject(1).getString("data")
                        }
                    }
                }
            }
        }
        return Triple(permissions, features, metadata)
    }

    private fun parseConfig(libDir: File): OverportConfig {
        val configFile = libDir.resolve("liboverport.config.so")
        assertTrue(configFile.exists())
        return testJson.decodeFromString(configFile.readText())
    }
}
