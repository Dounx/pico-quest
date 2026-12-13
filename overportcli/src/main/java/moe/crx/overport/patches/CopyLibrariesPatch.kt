package moe.crx.overport.patches

import moe.crx.overport.patching.Patch
import java.io.File

val PATCH_COPY_LIBRARIES = Patch("patch_copy_libraries") {
    selectWorkspace {
        file.resolve("root/lib").listFiles().orEmpty().forEach { archDirectory ->
            if (!archDirectory.isDirectory) return@forEach
            val arch = getLibraries().resolve("lib/${archDirectory.name}")

            if (arch.isDirectory) {
                arch.listFiles().orEmpty().filter { it.isFile && it.name != "libOVRPlugin.so" }.forEach { library ->
                    library.copyTo(File(archDirectory, library.name), true)
                }
            }
        }
    }
}