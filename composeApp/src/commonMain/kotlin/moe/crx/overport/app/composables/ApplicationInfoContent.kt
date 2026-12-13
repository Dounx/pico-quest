package moe.crx.overport.app.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.picoSpatialInteractive
import moe.crx.overport.app.util.PatchLocalizer.localizedPatch
import moe.crx.overport.foveation.FoveatedRenderingMode
import moe.crx.overport.foveation.FoveationLevel
import moe.crx.overport.foveation.FoveationPreferences
import moe.crx.overport.patches.PATCH_FOVEATED_RENDERING
import moe.crx.overport.patches.PATCH_REPLACE_ICON_LABEL
import moe.crx.overport.patching.Patch
import moe.crx.overport.patching.PatchStore
import org.jetbrains.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalLayoutApi::class)
@Composable
@Preview
fun ApplicationInfoContent(
    applicationName: String,
    applicationPackage: String,
    applicationVersion: String,
    applicationIcon: ImageBitmap? = null,
    defaultFoveation: FoveationPreferences = FoveationPreferences(),
    listState: LazyListState = rememberLazyListState(),
    onCancel: () -> Unit = {},
    onConfirm: (Map<String, List<String>>) -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val allPatches = remember { PatchStore.all() }
    val enabledPatches = remember(applicationPackage, defaultFoveation.mode) {
        val defaults = PatchStore.recommended()
            .filterNot { patch ->
                patch == PATCH_FOVEATED_RENDERING && defaultFoveation.mode == FoveatedRenderingMode.DISABLED
            }
            .map { it.name to listOf<String>() }
        mutableStateMapOf(*defaults.toTypedArray())
    }

    var patchIconArgument by remember(applicationPackage) {
        mutableStateOf("icon")
    }

    var foveationConfig by remember(applicationPackage, defaultFoveation) {
        mutableStateOf(
            if (defaultFoveation.mode == FoveatedRenderingMode.DISABLED) {
                defaultFoveation.copy(mode = FoveatedRenderingMode.EYE_TRACKED)
            } else {
                defaultFoveation
            }
        )
    }

    fun togglePatch(patch: Patch) {
        val checked = enabledPatches.containsKey(patch.name)

        if (checked) {
            enabledPatches.remove(patch.name)
        } else {
            enabledPatches[patch.name] = listOf()
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                modifier = Modifier.height(48.dp),
                onClick = onCancel,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.actionBack)
            }
            Box(modifier = Modifier.weight(1f)) {
                ApplicationInfo(
                    applicationName,
                    applicationPackage,
                    applicationVersion,
                    applicationIcon,
                    !enabledPatches.containsKey(PATCH_REPLACE_ICON_LABEL.name),
                    patchIconArgument != "icon",
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(state = listState) {
                items(allPatches, key = { it.name }) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = {
                                Text(localizedPatch(it))
                            },
                            supportingContent = {
                                if (!it.isRecommended) {
                                    Text(strings.useAtYourRisk)
                                }
                            },
                            trailingContent = {
                                Checkbox(
                                    checked = enabledPatches.containsKey(it.name),
                                    onCheckedChange = null,
                                )
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 3.dp)
                                .picoSpatialInteractive(
                                    shape = RoundedCornerShape(14.dp),
                                    enableScale = false,
                                    role = Role.Checkbox,
                                    onClick = { togglePatch(it) },
                                )
                        )
                        if (PATCH_REPLACE_ICON_LABEL == it) {
                            AnimatedVisibility(
                                visible = enabledPatches.containsKey(it.name),
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                            ) {
                                Column {
                                    ListItem(
                                        headlineContent = {
                                            Text(strings.replaceIconWithIcon)
                                        },
                                        trailingContent = {
                                            RadioButton(
                                                selected = patchIconArgument == "icon",
                                                onClick = null,
                                            )
                                        },
                                        modifier = Modifier
                                            .padding(start = 28.dp, end = 12.dp, top = 2.dp, bottom = 2.dp)
                                            .picoSpatialInteractive(
                                                shape = RoundedCornerShape(12.dp),
                                                enableScale = false,
                                                role = Role.RadioButton,
                                                onClick = { patchIconArgument = "icon" },
                                            )
                                    )
                                    ListItem(
                                        headlineContent = {
                                            Text(strings.replaceIconWithCover)
                                        },
                                        trailingContent = {
                                            RadioButton(
                                                selected = patchIconArgument == "cover",
                                                onClick = null,
                                            )
                                        },
                                        modifier = Modifier
                                            .padding(start = 28.dp, end = 12.dp, top = 2.dp, bottom = 2.dp)
                                            .picoSpatialInteractive(
                                                shape = RoundedCornerShape(12.dp),
                                                enableScale = false,
                                                role = Role.RadioButton,
                                                onClick = { patchIconArgument = "cover" },
                                            )
                                    )
                                }
                            }
                        }
                        if (PATCH_FOVEATED_RENDERING == it) {
                            AnimatedVisibility(
                                visible = enabledPatches.containsKey(it.name),
                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 28.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilterChip(
                                            selected = foveationConfig.mode == FoveatedRenderingMode.EYE_TRACKED,
                                            onClick = {
                                                foveationConfig = foveationConfig.copy(mode = FoveatedRenderingMode.EYE_TRACKED)
                                            },
                                            label = { Text(strings.foveationModeEyeTracked) },
                                        )
                                        FilterChip(
                                            selected = foveationConfig.mode == FoveatedRenderingMode.FIXED,
                                            onClick = {
                                                foveationConfig = foveationConfig.copy(mode = FoveatedRenderingMode.FIXED)
                                            },
                                            label = { Text(strings.foveationModeFixed) },
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FoveationLevel.entries.forEach { level ->
                                            val label = when (level) {
                                                FoveationLevel.LOW -> strings.foveationLevelLow
                                                FoveationLevel.MEDIUM -> strings.foveationLevelMedium
                                                FoveationLevel.HIGH -> strings.foveationLevelHigh
                                                FoveationLevel.TOP_HIGH -> strings.foveationLevelTopHigh
                                            }
                                            FilterChip(
                                                selected = foveationConfig.level == level,
                                                onClick = {
                                                    foveationConfig = foveationConfig.copy(level = level)
                                                },
                                                label = { Text(label) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
                onClick = onCancel
            ) {
                Text(strings.actionCancel)
            }
            Button(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
                onClick = {
                    val selected = enabledPatches.toMutableMap()
                    if (selected.containsKey(PATCH_REPLACE_ICON_LABEL.name)) {
                        selected[PATCH_REPLACE_ICON_LABEL.name] = listOf(patchIconArgument)
                    }
                    if (selected.containsKey(PATCH_FOVEATED_RENDERING.name)) {
                        selected[PATCH_FOVEATED_RENDERING.name] = foveationConfig.toPatchArgs()
                    }
                    onConfirm(selected)
                }
            ) {
                Text(strings.actionConfirm)
            }
        }
    }
}