package moe.crx.overport.patches

import moe.crx.overport.patching.Patch

val PATCH_REMOVE_VRAPI = Patch("patch_remove_vrapi", false) {
    selectWorkspace {
        file.resolve("root/lib").listFiles().orEmpty().forEach { archDirectory ->
            if (!archDirectory.isDirectory) return@forEach
            val arch = getLibraries().resolve("lib/${archDirectory.name}")

            if (arch.isDirectory) {
                val vrApi = archDirectory.listFiles().orEmpty().find { it.name.lowercase() == "libvrapi.so" }
                vrApi?.delete()
            }
        }
    }
}