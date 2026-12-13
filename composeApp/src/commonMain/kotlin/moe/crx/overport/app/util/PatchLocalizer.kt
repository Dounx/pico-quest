package moe.crx.overport.app.util

import androidx.compose.runtime.Composable
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.patching.Patch

object PatchLocalizer {
    @Composable
    fun localizedPatch(patch: Patch): String {
        val strings = LocalAppStrings.current
        return strings.patchNames[patch.name] ?: patch.name
    }
}
