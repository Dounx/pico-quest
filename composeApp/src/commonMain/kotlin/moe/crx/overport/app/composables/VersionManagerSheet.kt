package moe.crx.overport.app.composables

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.crx.overport.app.LocalOverlayBackHandlerRegistry
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.model.MainViewModel
import moe.crx.overport.versions.OverportRelease

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionManagerSheet(viewModel: MainViewModel, onSelected: (String) -> Unit, onCancel: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val strings = LocalAppStrings.current
    val backRegistry = LocalOverlayBackHandlerRegistry.current
    val currentOnSelected by rememberUpdatedState(onSelected)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val scope = rememberCoroutineScope()
    var selectionTriggered by remember { mutableStateOf(false) }
    var isDisposed by remember { mutableStateOf(false) }
    var loadedReleases by remember {
        mutableStateOf<Pair<List<OverportRelease>, List<OverportRelease>>?>(null)
    }

    DisposableEffect(Unit) {
        onDispose { isDisposed = true }
    }

    DisposableEffect(backRegistry) {
        val handler: () -> Boolean = {
            if (!selectionTriggered) {
                currentOnCancel()
            }
            true
        }
        backRegistry.push(handler)
        onDispose { backRegistry.remove(handler) }
    }

    LaunchedEffect(viewModel.versionManager) {
        loadedReleases = withContext(Dispatchers.IO) {
            val available = viewModel.versionManager.available()
            val installed = viewModel.versionManager.installed()
            available to installed
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!selectionTriggered) {
                onCancel()
            }
        },
        sheetState = sheetState,
    ) {
        val releasesPair = loadedReleases
        if (releasesPair == null) {
            Row(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
            }
            return@ModalBottomSheet
        }

        val (available, installed) = releasesPair
        val installedVersions = remember(installed) { installed.mapTo(mutableSetOf()) { it.version } }
        val combinedReleases = remember(available, installed) {
            val availableVersions = available.mapTo(mutableSetOf()) { it.version }
            available + installed.filter { it.version !in availableVersions }
        }

        Text(
            text = strings.selectVersionTitle,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            style = MaterialTheme.typography.headlineSmall,
        )

        if (combinedReleases.isEmpty()) {
            Text(
                text = strings.youHaveNoVersions,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            ) {
                itemsIndexed(combinedReleases, key = { _, item -> item.version }) { index, release ->
                    val isInstalled = release.version in installedVersions
                    VersionListItem(release, index, isInstalled) {
                        if (selectionTriggered) {
                            return@VersionListItem
                        }
                        selectionTriggered = true
                        scope.launch {
                            try {
                                sheetState.hide()
                            } finally {
                                if (!isDisposed) {
                                    currentOnSelected(release.version)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}