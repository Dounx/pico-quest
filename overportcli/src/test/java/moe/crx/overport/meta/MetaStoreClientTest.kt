package moe.crx.overport.meta

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class MetaStoreClientTest {
    @Test
    fun filtersOwnedQuestAndroidAppsAndExcludesPcOnlyApps() {
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(
                    200,
                    """
                    {
                      "data": {
                        "viewer": {
                          "user": {
                            "active_entitlements": {
                              "nodes": [
                                {
                                  "id": "ent1",
                                  "active_state": "ACTIVE",
                                  "item": {
                                    "id": "2448060205267927",
                                    "display_name": "Beat Saber",
                                    "platform": "ANDROID_6DOF",
                                    "cover_square_image": {"uri": "https://cdn.example/bs.png"},
                                    "latest_supported_binary": {
                                      "__typename": "AndroidBinary",
                                      "id": "bin_bs_1",
                                      "version": "1.37.0",
                                      "version_code": 1037,
                                      "package_name": "com.beatgames.beatsaber",
                                      "size": "120000000"
                                    }
                                  }
                                },
                                {
                                  "id": "ent2",
                                  "active_state": "ACTIVE",
                                  "item": {
                                    "id": "999999",
                                    "display_name": "Rift Only App",
                                    "platform": "PC"
                                  }
                                },
                                {
                                  "id": "ent3",
                                  "active_state": "ACTIVE",
                                  "item": {
                                    "id": "111222",
                                    "display_name": "Superhot VR",
                                    "supported_hmd_platforms": ["HOLLYWOOD", "EUREKA"],
                                    "release_channels": {
                                      "nodes": [
                                        {
                                          "id": "ch1",
                                          "channel_name": "LIVE",
                                          "latest_supported_binary": {
                                            "id": "bin_sh_1",
                                            "version": "2.0.1",
                                            "versionCode": 201,
                                            "package_name": "com.SUPERHOT.SUPERHOTVR"
                                          }
                                        }
                                      ]
                                    }
                                  }
                                }
                              ]
                            }
                          }
                        }
                      }
                    }
                    """.trimIndent()
                )
            }
        }

        val client = MetaStoreClient(transport)
        val apps = client.fetchOwnedQuestApps("FRLUserToken123")
        assertEquals(2, apps.size)
        assertEquals("Beat Saber", apps[0].displayName)
        assertEquals("com.beatgames.beatsaber", apps[0].packageName)
        assertEquals("bin_bs_1", apps[0].latestBinaryId)
        assertEquals(1037L, apps[0].versionCode)
        assertEquals("Superhot VR", apps[1].displayName)
        assertEquals("bin_sh_1", apps[1].latestBinaryId)
    }

    @Test
    fun resolvesBinaryDetailsAndDownloadsApkObbAndRequiredAssets(@TempDir tempDir: File) {
        val downloadedUrls = mutableListOf<String>()

        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return when {
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}") -> MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "node": {
                              "id": "bin_bs_1",
                              "version": "1.37.0",
                              "version_code": 1037,
                              "package_name": "com.beatgames.beatsaber",
                              "size": "1024",
                              "obb_binary": {
                                "id": "obb_bs_1",
                                "file_name": "main.1037.com.beatgames.beatsaber.obb",
                                "size": "2048"
                              }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                    formBody.contains("app_binary_info") -> MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "app_binary_info": {
                              "info": [
                                {
                                  "binary": {
                                    "id": "bin_bs_1",
                                    "asset_files": {
                                      "edges": [
                                        {
                                          "node": {
                                            "id": "asset_1",
                                            "file_name": "pack1.dat",
                                            "uri": "https://cdn.example/pack1.dat",
                                            "size": "512",
                                            "is_required": true
                                          }
                                        },
                                        {
                                          "node": {
                                            "id": "asset_optional",
                                            "file_name": "optional.dat",
                                            "uri": "https://cdn.example/optional.dat",
                                            "size": "512",
                                            "is_required": false
                                          }
                                        }
                                      ]
                                    }
                                  }
                                }
                              ]
                            }
                          }
                        }
                        """.trimIndent()
                    )
                    else -> MetaHttpResponse(200, "{}")
                }
            }
        }

        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                downloadedUrls.add(url)
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(1, 2, 3, 4))
                onBytesRead(4L, 4L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader)
        val app = QuestLibraryApp(
            appId = "2448060205267927",
            displayName = "Beat Saber",
            packageName = "com.beatgames.beatsaber",
            latestBinaryId = "bin_bs_1",
            versionCode = 1037L,
        )

        val progressEvents = mutableListOf<DownloadProgress>()
        val result = client.downloadQuestPackage("FRLToken", app, tempDir) { progress ->
            progressEvents.add(progress)
        }

        assertTrue(result.apkFile.exists())
        assertNotNull(result.obbFile)
        assertTrue(result.obbFile!!.exists())
        assertEquals("main.1037.com.beatgames.beatsaber.obb", result.obbFile!!.name)
        assertEquals(1, result.assetFiles.size)
        assertEquals("pack1.dat", result.assetFiles[0].name)
        assertEquals(3, downloadedUrls.size)
        assertTrue(downloadedUrls[0].contains("id=bin_bs_1"))
        assertTrue(downloadedUrls[1].contains("id=obb_bs_1"))
        assertEquals("https://cdn.example/pack1.dat", downloadedUrls[2])
        assertEquals(3, progressEvents.size)
        assertTrue(progressEvents[0].fraction < progressEvents[1].fraction)
        assertTrue(progressEvents[1].fraction < progressEvents[2].fraction)
        assertEquals(1.0f, progressEvents.last().fraction, 0.001f)
    }

    @Test
    fun keepsPackageNameBlankWhenGraphQlOmitsPackageName(@TempDir tempDir: File) {
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return if (formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}")) {
                    MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "node": {
                              "id": "bin_no_pkg",
                              "version": "1.0.0",
                              "version_code": 10,
                              "size": "128"
                            }
                          }
                        }
                        """.trimIndent()
                    )
                } else {
                    MetaHttpResponse(200, "{}")
                }
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(1, 2, 3))
                onBytesRead(3L, 3L)
            }
        }
        val client = MetaStoreClient(transport, fakeDownloader)
        val app = QuestLibraryApp(
            appId = "777888",
            displayName = "Mystery Quest App",
            packageName = "",
            latestBinaryId = "bin_no_pkg",
            versionCode = 10L,
        )

        val result = client.downloadQuestPackage("FRLToken", app, tempDir)
        assertEquals("", result.packageName)
        assertTrue(result.apkFile.name.startsWith("quest_777888-"))
    }

    @Test
    fun fetchesCoverUrlsPrioritizingTopLevelSquareAndLatestRevisionImages() {
        var capturedFormBody = ""
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                capturedFormBody = formBody
                return MetaHttpResponse(
                    200,
                    """
                    {
                      "data": {
                        "node": {
                          "id": "2448060205267927",
                          "cover_square_image": {
                            "uri": "https://cdn.example/square_360.png"
                          },
                          "firstRevision": {
                            "nodes": [
                              {
                                "pdp_metadata": {
                                  "translations": {
                                    "nodes": [
                                      {
                                        "locale": "ja_JP",
                                        "images": { "nodes": [] }
                                      },
                                      {
                                        "locale": "en_US",
                                        "images": {
                                          "nodes": [
                                            { "image_type": "APP_IMG_COVER_LANDSCAPE", "uri": "https://cdn.example/landscape_new.png" },
                                            { "image_type": "APP_IMG_COVER_SQUARE", "uri": "https://cdn.example/square_new.png" },
                                            { "image_type": "APP_IMG_ICON", "uri": "https://cdn.example/icon_new.png" }
                                          ]
                                        }
                                      }
                                    ]
                                  }
                                }
                              }
                            ]
                          },
                          "lastRevision": {
                            "nodes": [
                              {
                                "pdp_metadata": {
                                  "translations": {
                                    "nodes": [
                                      {
                                        "locale": "en_US",
                                        "images": {
                                          "nodes": [
                                            { "image_type": "APP_IMG_COVER_SQUARE", "uri": "https://cdn.example/square_old.png" },
                                            { "image_type": "APP_IMG_HERO", "uri": "https://cdn.example/hero_old.png" }
                                          ]
                                        }
                                      }
                                    ]
                                  }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                    """.trimIndent()
                )
            }
        }

        val client = MetaStoreClient(transport)
        val urls = client.fetchAppCoverUrls("FRLToken", "2448060205267927")
        assertTrue(capturedFormBody.contains("doc_id=${MetaStoreClient.DOC_ID_APP_STORE_METADATA}"))
        assertEquals(
            listOf(
                "https://cdn.example/square_360.png",
                "https://cdn.example/square_new.png",
                "https://cdn.example/icon_new.png",
                "https://cdn.example/landscape_new.png",
                "https://cdn.example/hero_old.png",
            ),
            urls,
        )
    }

    @Test
    fun returnsEmptyCoverUrlsOnHttpFailure() {
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(500, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(500, "Server error")
            }
        }

        val client = MetaStoreClient(transport)
        assertEquals(emptyList<String>(), client.fetchAppCoverUrls("FRLToken", "2448060205267927"))
    }

    @Test
    fun toleratesExplicitNullFieldsInCoverMetadataResponse() {
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(
                    200,
                    """
                    {
                      "data": {
                        "node": {
                          "id": "2448060205267927",
                          "cover_square_image": null,
                          "firstRevision": {
                            "nodes": [
                              null,
                              {
                                "pdp_metadata": {
                                  "translations": {
                                    "nodes": [
                                      { "locale": null, "images": { "nodes": null } },
                                      {
                                        "locale": "en_US",
                                        "images": {
                                          "nodes": [
                                            null,
                                            { "image_type": null, "uri": "https://cdn.example/ignored.png" },
                                            { "image_type": "APP_IMG_ICON", "uri": null },
                                            { "image_type": "APP_IMG_COVER_SQUARE", "uri": "https://cdn.example/valid_square.png" }
                                          ]
                                        }
                                      }
                                    ]
                                  }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                    """.trimIndent()
                )
            }
        }

        val client = MetaStoreClient(transport)
        assertEquals(
            listOf("https://cdn.example/valid_square.png"),
            client.fetchAppCoverUrls("FRLToken", "2448060205267927"),
        )
    }

    @Test
    fun fallsBackToMoreBinaryDetailsWhenPrimaryBinaryDetailsReturns500(@TempDir tempDir: File) {
        val downloadedUrls = mutableListOf<String>()
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return when {
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}") ->
                        MetaHttpResponse(500, """{"errors":[{"message":"Internal error"}]}""")
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_MORE_BINARY_DETAILS}") ->
                        MetaHttpResponse(
                            200,
                            """
                            {
                              "data": {
                                "node": {
                                  "id": "bin_bs_1",
                                  "package_name": "com.beatgames.beatsaber",
                                  "version": "1.47.0",
                                  "version_code": 3714,
                                  "size": "4096",
                                  "obb_binary": {
                                    "id": "obb_fallback_1",
                                    "file_name": "main.3714.com.beatgames.beatsaber.obb",
                                    "size": "8192"
                                  }
                                }
                              }
                            }
                            """.trimIndent()
                        )
                    else -> MetaHttpResponse(200, "{}")
                }
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                downloadedUrls.add(url)
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(1, 2, 3, 4))
                onBytesRead(4L, 4L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val app = QuestLibraryApp(
            appId = "2448060205267927",
            displayName = "Beat Saber",
            latestBinaryId = "bin_bs_1",
        )

        val result = client.downloadQuestPackage("FRLToken", app, tempDir)
        assertTrue(result.apkFile.exists())
        assertNotNull(result.obbFile)
        assertEquals("main.3714.com.beatgames.beatsaber.obb", result.obbFile!!.name)
        assertEquals("com.beatgames.beatsaber", result.packageName)
        assertEquals(2, downloadedUrls.size)
        assertTrue(downloadedUrls[0].contains("id=bin_bs_1"))
        assertTrue(downloadedUrls[1].contains("id=obb_fallback_1"))
    }

    @Test
    fun fallsBackToReleaseChannelReleasesForObbWhenBothBinaryDetailQueriesReturn500(@TempDir tempDir: File) {
        val downloadedUrls = mutableListOf<String>()
        val encodedStoreToken = URLEncoder.encode(MetaStoreClient.OCULUS_STORE_TOKEN, StandardCharsets.UTF_8.name())

        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return when {
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}") ->
                        MetaHttpResponse(500, "{}")
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_MORE_BINARY_DETAILS}") ->
                        MetaHttpResponse(500, "{}")
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_RELEASE_CHANNELS}") &&
                        formBody.contains("access_token=$encodedStoreToken") ->
                        MetaHttpResponse(
                            200,
                            """
                            {
                              "data": {
                                "node": {
                                  "id": "2448060205267927",
                                  "release_channels": {
                                    "nodes": [
                                      {
                                        "id": "703449633385683",
                                        "channel_name": "LIVE",
                                        "latest_supported_binary": {
                                          "id": "41129280523385746",
                                          "version": "1.47.0",
                                          "version_code": 3714
                                        }
                                      }
                                    ]
                                  }
                                }
                              }
                            }
                            """.trimIndent()
                        )
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_RELEASE_CHANNELS}") ->
                        MetaHttpResponse(500, "{}")
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_RELEASE_CHANNEL_RELEASES}") &&
                        formBody.contains("access_token=$encodedStoreToken") ->
                        MetaHttpResponse(
                            200,
                            """
                            {
                              "data": {
                                "node": {
                                  "id": "703449633385683",
                                  "channel_name": "LIVE",
                                  "latest_supported_binary": {
                                    "id": "41129280523385746",
                                    "version": "1.47.0",
                                    "version_code": 3714,
                                    "obb_binary": {
                                      "id": "41129271000053365"
                                    }
                                  }
                                }
                              }
                            }
                            """.trimIndent()
                        )
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_RELEASE_CHANNEL_RELEASES}") ->
                        MetaHttpResponse(500, "{}")
                    else -> MetaHttpResponse(200, "{}")
                }
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                downloadedUrls.add(url)
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(1, 2, 3))
                onBytesRead(3L, 3L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val app = QuestLibraryApp(
            appId = "2448060205267927",
            displayName = "Beat Saber",
            latestBinaryId = "41129280523385746",
        )

        val result = client.downloadQuestPackage("FRLToken", app, tempDir)
        assertTrue(result.apkFile.exists())
        assertNotNull(result.obbFile)
        assertEquals("main.3714.quest_2448060205267927.obb", result.obbFile!!.name)
        assertEquals(3714L, result.versionCode)
        assertEquals(2, downloadedUrls.size)
        assertTrue(downloadedUrls[0].contains("id=41129280523385746"))
        assertTrue(downloadedUrls[1].contains("id=41129271000053365"))
    }

    @Test
    fun downloadsApkEvenWhenAllBinaryDetailEnrichmentQueriesReturn500(@TempDir tempDir: File) {
        val downloadedUrls = mutableListOf<String>()
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(500, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(500, """{"errors":[{"message":"Meta backend failure"}]}""")
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                downloadedUrls.add(url)
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(7, 8, 9))
                onBytesRead(3L, 3L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val app = QuestLibraryApp(
            appId = "1921533091289407",
            displayName = "SUPERHOT VR",
            latestBinaryId = "28585422647807089",
            versionCode = 178L,
        )

        val result = client.downloadQuestPackage("FRLToken", app, tempDir)
        assertTrue(result.apkFile.exists())
        assertNull(result.obbFile)
        assertEquals(1, downloadedUrls.size)
        assertTrue(downloadedUrls[0].contains("id=28585422647807089"))
    }

    @Test
    fun resolvesBlankLatestBinaryIdViaStoreFallbackWhenReleaseChannelsReturn500(@TempDir tempDir: File) {
        val downloadedUrls = mutableListOf<String>()
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return when {
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_APP_DETAILS_STORE}") ->
                        MetaHttpResponse(
                            200,
                            """
                            {
                              "data": {
                                "item": {
                                  "id": "2448060205267927",
                                  "display_name": "Beat Saber",
                                  "latest_supported_binary": {
                                    "__typename": "AndroidBinary",
                                    "id": "41129280523385746",
                                    "version": "1.47.0",
                                    "total_installed_space": "1821411015"
                                  }
                                }
                              }
                            }
                            """.trimIndent()
                        )
                    else -> MetaHttpResponse(500, "{}")
                }
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                downloadedUrls.add(url)
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(1, 2))
                onBytesRead(2L, 2L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val app = QuestLibraryApp(
            appId = "2448060205267927",
            displayName = "Beat Saber",
        )

        val resolved = client.resolveAppBinary("FRLToken", app)
        assertEquals("41129280523385746", resolved.latestBinaryId)
        assertEquals(1821411015L, resolved.binarySizeBytes)

        val result = client.downloadQuestPackage("FRLToken", app, tempDir)
        assertTrue(result.apkFile.exists())
        assertEquals(1, downloadedUrls.size)
        assertTrue(downloadedUrls[0].contains("id=41129280523385746"))
    }

    @Test
    fun retriesTransient500AndIncludesDocIdAndErrorDetailOnPersistentFailure() {
        var transientAttempts = 0
        val transientTransport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                transientAttempts++
                return if (transientAttempts == 1) {
                    MetaHttpResponse(500, """{"errors":[{"message":"Temporary hiccup"}]}""")
                } else {
                    MetaHttpResponse(200, """{"data":{"viewer":{"user":{"active_entitlements":{"nodes":[]}}}}}""")
                }
            }
        }

        val transientClient = MetaStoreClient(transientTransport, retryDelayMs = 0L)
        assertEquals(emptyList<QuestLibraryApp>(), transientClient.fetchOwnedQuestApps("FRLToken"))
        assertEquals(2, transientAttempts)

        val failingTransport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(500, """{"errors":[{"message":"Server overloaded"}]}""")
            }
        }

        val failingClient = MetaStoreClient(failingTransport, retryDelayMs = 0L)
        val error = assertThrows(MetaStoreException::class.java) {
            failingClient.fetchOwnedQuestApps("FRLToken")
        }
        assertTrue(error.message!!.contains("HTTP 500"))
        assertTrue(error.message!!.contains("doc_id=${MetaStoreClient.DOC_ID_ACTIVE_ENTITLEMENTS}"))
        assertTrue(error.message!!.contains("Server overloaded"))
    }

    @Test
    fun coercesNullFieldsInBinaryDetailsWithoutFailingDeserialization() {
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return if (formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}")) {
                    MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "node": {
                              "id": "bin_null_fields",
                              "package_name": null,
                              "version": null,
                              "size": null,
                              "obb_binary": {
                                "id": "obb_1",
                                "file_name": null,
                                "size": null
                              }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                } else {
                    MetaHttpResponse(200, "{}")
                }
            }
        }

        val client = MetaStoreClient(transport, retryDelayMs = 0L)
        val resolved = client.resolveAppBinary(
            "FRLToken",
            QuestLibraryApp(
                appId = "123",
                displayName = "Null Fields App",
                latestBinaryId = "bin_null_fields",
                obbSizeBytes = 999L,
            ),
        )
        assertEquals("obb_1", resolved.obbBinaryId)
        assertEquals(999L, resolved.obbSizeBytes)
        assertEquals("", resolved.packageName)
    }

    @Test
    fun appendsAccessTokenToOculusAssetUriAndAvoids404(@TempDir tempDir: File) {
        val downloadedUrls = mutableListOf<String>()
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return if (formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}")) {
                    MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "node": {
                              "id": "bin_asset_1",
                              "package_name": "com.example.questgame",
                              "version": "1.2.0",
                              "version_code": 120,
                              "size": "1024",
                              "asset_files": {
                                "nodes": [
                                  {
                                    "id": "asset_oculus_1",
                                    "file_name": "data_pack.obb",
                                    "uri": "https://securecdn-nrt6-1.oculus.com/binaries/download/?id=asset_oculus_1",
                                    "size": "2048",
                                    "is_required": true
                                  }
                                ]
                              }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                } else {
                    MetaHttpResponse(200, "{}")
                }
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                downloadedUrls.add(url)
                if (url.contains("oculus.com/binaries/download") && !url.contains("access_token=FRLToken")) {
                    throw MetaBinaryHttpException(404, "Binary download failed with HTTP 404.")
                }
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(1, 2, 3, 4))
                onBytesRead(4L, 4L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val app = QuestLibraryApp(
            appId = "555111",
            displayName = "Quest Game",
            latestBinaryId = "bin_asset_1",
        )

        val result = client.downloadQuestPackage("FRLToken", app, tempDir)
        assertTrue(result.apkFile.exists())
        assertEquals(1, result.assetFiles.size)
        assertTrue(result.assetFiles[0].exists())
        assertEquals(2, downloadedUrls.size)
        assertEquals(
            "https://securecdn-nrt6-1.oculus.com/binaries/download/?id=asset_oculus_1&access_token=FRLToken",
            downloadedUrls[1],
        )
    }

    @Test
    fun fallsBackToCanonicalBinaryDownloadUrlWhenAssetUriReturns404(@TempDir tempDir: File) {
        val attemptedUrls = mutableListOf<String>()
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return if (formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}")) {
                    MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "node": {
                              "id": "bin_asset_fallback",
                              "package_name": "com.example.fallback",
                              "version_code": 10,
                              "asset_files": {
                                "nodes": [
                                  {
                                    "id": "asset_404_id",
                                    "file_name": "extra.pak",
                                    "uri": "https://scontent-nrt1-1.oculuscdn.com/expired/extra.pak?oh=dead&oe=beef",
                                    "size": "512",
                                    "is_required": true
                                  }
                                ]
                              }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                } else {
                    MetaHttpResponse(200, "{}")
                }
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                attemptedUrls.add(url)
                if (url.contains("oculuscdn.com/expired/")) {
                    throw MetaBinaryHttpException(404, "Binary download failed with HTTP 404.")
                }
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(9, 8, 7))
                onBytesRead(3L, 3L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val app = QuestLibraryApp(
            appId = "555222",
            displayName = "Fallback Asset Game",
            latestBinaryId = "bin_asset_fallback",
        )

        val result = client.downloadQuestPackage("FRLToken", app, tempDir)
        assertTrue(result.apkFile.exists())
        assertEquals(1, result.assetFiles.size)
        assertTrue(result.assetFiles[0].exists())
        assertEquals(3, attemptedUrls.size)
        assertEquals(
            "https://scontent-nrt1-1.oculuscdn.com/expired/extra.pak?oh=dead&oe=beef",
            attemptedUrls[1],
        )
        assertEquals(
            "https://securecdn.oculus.com/binaries/download/?id=asset_404_id&access_token=FRLToken",
            attemptedUrls[2],
        )
    }

    @Test
    fun fallsBackToAlternativeBinaryCandidateAndReEnrichesObbWhenPrimaryApkReturns404(@TempDir tempDir: File) {
        val attemptedUrls = mutableListOf<String>()
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return when {
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}") &&
                        formBody.contains("live_bin_200") -> MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "node": {
                              "id": "live_bin_200",
                              "package_name": "com.example.livegame",
                              "version": "2.0.0",
                              "version_code": 200,
                              "size": "4096",
                              "obb_binary": {
                                "id": "obb_live_200",
                                "file_name": "main.200.com.example.livegame.obb",
                                "size": "8192"
                              }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}") &&
                        formBody.contains("stale_bin_404") -> MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "node": {
                              "id": "stale_bin_404",
                              "package_name": "com.example.livegame",
                              "version": "1.0.0",
                              "version_code": 100,
                              "obb_binary": {
                                "id": "obb_stale_404",
                                "file_name": "main.100.com.example.livegame.obb",
                                "size": "4096"
                              }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                    formBody.contains("doc_id=${MetaStoreClient.DOC_ID_APP_DETAILS_STORE}") -> MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "item": {
                              "id": "777999",
                              "display_name": "Live Game",
                              "viewer_release_channel": {
                                "id": "rc_viewer",
                                "channel_name": "LIVE",
                                "latest_supported_binary": {
                                  "__typename": "AndroidBinary",
                                  "id": "live_bin_200",
                                  "version": "2.0.0",
                                  "version_code": 200
                                }
                              }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                    else -> MetaHttpResponse(200, "{}")
                }
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                attemptedUrls.add(url)
                if (url.contains("id=stale_bin_404") || url.contains("id=obb_stale_404")) {
                    throw MetaBinaryHttpException(404, "Binary download failed with HTTP 404.")
                }
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(4, 5, 6))
                onBytesRead(3L, 3L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val app = QuestLibraryApp(
            appId = "777999",
            displayName = "Live Game",
            latestBinaryId = "stale_bin_404",
            versionCode = 100L,
        )

        val result = client.downloadQuestPackage("FRLToken", app, tempDir)
        assertTrue(result.apkFile.exists())
        assertNotNull(result.obbFile)
        assertTrue(result.obbFile!!.exists())
        assertEquals("main.200.com.example.livegame.obb", result.obbFile!!.name)
        assertEquals(200L, result.versionCode)
        assertEquals("com.example.livegame", result.packageName)
        assertTrue(attemptedUrls.any { it.contains("id=stale_bin_404") })
        assertTrue(attemptedUrls.any { it.contains("id=live_bin_200") })
        assertTrue(attemptedUrls.any { it.contains("id=obb_live_200") })
        assertTrue(attemptedUrls.none { it.contains("id=obb_stale_404") })
    }

    @Test
    fun deduplicatesRequiredAssetMatchingObbBinaryId(@TempDir tempDir: File) {
        val downloadedUrls = mutableListOf<String>()
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return if (formBody.contains("doc_id=${MetaStoreClient.DOC_ID_BINARY_DETAILS}")) {
                    MetaHttpResponse(
                        200,
                        """
                        {
                          "data": {
                            "node": {
                              "id": "bin_dedup",
                              "package_name": "com.example.dedup",
                              "version_code": 5,
                              "obb_binary": {
                                "id": "obb_dup_1",
                                "file_name": "main.5.com.example.dedup.obb",
                                "size": "1024"
                              },
                              "asset_files": {
                                "nodes": [
                                  {
                                    "id": "obb_dup_1",
                                    "file_name": "main.5.com.example.dedup.obb",
                                    "uri": "https://securecdn.oculus.com/binaries/download/?id=obb_dup_1",
                                    "size": "1024",
                                    "is_required": true
                                  }
                                ]
                              }
                            }
                          }
                        }
                        """.trimIndent()
                    )
                } else {
                    MetaHttpResponse(200, "{}")
                }
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                downloadedUrls.add(url)
                destination.parentFile?.mkdirs()
                destination.writeBytes(byteArrayOf(1, 2))
                onBytesRead(2L, 2L)
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val result = client.downloadQuestPackage(
            "FRLToken",
            QuestLibraryApp(appId = "888", displayName = "Dedup", latestBinaryId = "bin_dedup"),
            tempDir,
        )
        assertEquals(2, downloadedUrls.size)
        assertNotNull(result.obbFile)
        assertTrue(result.assetFiles.isEmpty())
    }

    @Test
    fun reportsFailingFileNameAndBinaryIdWhenAll404FallbacksFail(@TempDir tempDir: File) {
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(404, "{}")
            }

            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(200, "{}")
            }
        }
        val fakeDownloader = object : MetaBinaryDownloader {
            override fun downloadFile(
                url: String,
                destination: File,
                onBytesRead: (downloadedBytes: Long, totalBytes: Long) -> Unit,
            ) {
                throw MetaBinaryHttpException(404, "Binary download failed with HTTP 404.")
            }
        }

        val client = MetaStoreClient(transport, fakeDownloader, retryDelayMs = 0L)
        val error = assertThrows(MetaBinaryHttpException::class.java) {
            client.downloadQuestPackage(
                "FRLToken",
                QuestLibraryApp(
                    appId = "999",
                    displayName = "Missing Binary App",
                    packageName = "com.example.missing",
                    latestBinaryId = "missing_bin_999",
                    versionCode = 7L,
                ),
                tempDir,
            )
        }
        assertEquals(404, error.statusCode)
        assertTrue(error.message!!.contains("HTTP 404"))
        assertTrue(error.message!!.contains("com.example.missing-7.apk"))
        assertTrue(error.message!!.contains("id=missing_bin_999"))
    }

    @Test
    fun resolvesOculusBinaryUrisWithAccessTokenWithoutMutatingPresignedOrAlreadyAuthenticatedUrls() {
        val client = MetaStoreClient(
            transport = object : MetaHttpTransport {
                override fun postJson(url: String, jsonBody: String, headers: Map<String, String>) = MetaHttpResponse(404, "{}")
                override fun postForm(url: String, formBody: String, headers: Map<String, String>) = MetaHttpResponse(404, "{}")
            }
        )

        assertEquals(
            "https://securecdn-nrt6-1.oculus.com/binaries/download/?id=12345&access_token=FRLTok",
            client.resolveDownloadUrl(
                "https://securecdn-nrt6-1.oculus.com/binaries/download/?id=12345",
                "12345",
                "FRLTok",
            ),
        )
        assertEquals(
            "https://securecdn.oculus.com/binaries/download/?id=12345&access_token=FRLTok",
            client.resolveDownloadUrl(
                "https://securecdn.oculus.com/binaries/download/?id=12345&access_token=",
                "12345",
                "FRLTok",
            ),
        )
        assertEquals(
            "https://securecdn.oculus.com/binaries/download/?id=12345&access_token=AlreadySet",
            client.resolveDownloadUrl(
                "https://securecdn.oculus.com/binaries/download/?id=12345&access_token=AlreadySet",
                "12345",
                "FRLTok",
            ),
        )
        assertEquals(
            "https://scontent-nrt1-1.oculuscdn.com/v/asset.dat?oh=abc&oe=def",
            client.resolveDownloadUrl(
                "https://scontent-nrt1-1.oculuscdn.com/v/asset.dat?oh=abc&oe=def",
                "12345",
                "FRLTok",
            ),
        )
    }

    @Test
    fun prefersViewerReleaseChannelAndAndroidBinaryOverPcBinary() {
        val transport = object : MetaHttpTransport {
            override fun postJson(url: String, jsonBody: String, headers: Map<String, String>) = MetaHttpResponse(404, "{}")
            override fun postForm(url: String, formBody: String, headers: Map<String, String>): MetaHttpResponse {
                return MetaHttpResponse(
                    200,
                    """
                    {
                      "data": {
                        "item": {
                          "id": "333444",
                          "display_name": "Crossbuy App",
                          "latest_supported_binary": {
                            "__typename": "PCBinary",
                            "id": "pc_bin_1",
                            "platform": "PC"
                          },
                          "viewer_release_channel": {
                            "id": "rc_viewer_1",
                            "channel_name": "PTC",
                            "latest_supported_binary": {
                              "__typename": "AndroidBinary",
                              "id": "android_viewer_bin_1",
                              "platform": "ANDROID_6DOF",
                              "version": "3.1.0",
                              "version_code": 310
                            }
                          }
                        }
                      }
                    }
                    """.trimIndent()
                )
            }
        }

        val client = MetaStoreClient(transport, retryDelayMs = 0L)
        val resolved = client.resolveAppBinary(
            "FRLToken",
            QuestLibraryApp(appId = "333444", displayName = "Crossbuy App"),
        )
        assertEquals("android_viewer_bin_1", resolved.latestBinaryId)
        assertEquals(310L, resolved.versionCode)
    }
}
