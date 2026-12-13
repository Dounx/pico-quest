package moe.crx.overport.app.composables

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import moe.crx.overport.app.AndroidPlatform
import moe.crx.overport.app.getPlatform
import moe.crx.overport.app.i18n.LocalAppStrings
import moe.crx.overport.app.input.LocalPicoInputMode
import moe.crx.overport.app.input.PicoInputMode
import moe.crx.overport.app.screenWidthDp

data class BottomNavItem(
    val name: String,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
    val content: @Composable () -> Unit,
)

@Composable
fun DynamicScaffold(
    snackbarHost: @Composable () -> Unit,
    topBar: @Composable () -> Unit,
    navigationItems: List<BottomNavItem>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    itemsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val isTablet = screenWidthDp() > 600.dp
    val stateHolder = rememberSaveableStateHolder()
    val activeInputMode = LocalPicoInputMode.current
    val strings = LocalAppStrings.current
    val hintText = when (activeInputMode) {
        PicoInputMode.EYE_HAND -> strings.inputHintEyeHand
        PicoInputMode.CONTROLLER -> strings.inputHintController
        PicoInputMode.SMARTYPE_KEYBOARD -> strings.inputHintSmartype
    }

    Scaffold(
        snackbarHost = snackbarHost,
        modifier = modifier
            .fillMaxSize()
            .then(
                if (getPlatform() !is AndroidPlatform) Modifier else {
                    Modifier.clip(RoundedCornerShape(32.dp))
                }
            ),
        topBar = topBar,
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AnimatedContent(
                        targetState = hintText,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "inputHintFade",
                    ) { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                if (!isTablet && navigationItems.size > 1) {
                    NavigationBar {
                        navigationItems.forEachIndexed { index, item ->
                            NavigationBarItem(
                                icon = {
                                    androidx.compose.material3.Icon(
                                        if (selectedIndex == index) item.selectedIcon else item.icon,
                                        contentDescription = item.name
                                    )
                                },
                                label = { Text(item.name) },
                                selected = selectedIndex == index,
                                onClick = { onSelectIndex(index) },
                                enabled = itemsEnabled
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isTablet && navigationItems.size > 1) {
                NavigationRail(modifier = Modifier.width(104.dp)) {
                    navigationItems.forEachIndexed { index, item ->
                        NavigationRailItem(
                            icon = {
                                androidx.compose.material3.Icon(
                                    if (selectedIndex == index) item.selectedIcon else item.icon,
                                    contentDescription = item.name
                                )
                            },
                            label = { Text(item.name, maxLines = 1) },
                            selected = selectedIndex == index,
                            onClick = { onSelectIndex(index) },
                            enabled = itemsEnabled
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                AnimatedContent(
                    targetState = selectedIndex,
                    transitionSpec = {
                        val forward = targetState > initialState
                        val enterOffset: (Int) -> Int = { size ->
                            val delta = (size * 0.04f).toInt().coerceIn(16, 48)
                            if (forward) delta else -delta
                        }
                        val exitOffset: (Int) -> Int = { size ->
                            val delta = (size * 0.03f).toInt().coerceIn(12, 36)
                            if (forward) -delta else delta
                        }
                        if (isTablet) {
                            (slideInVertically(tween(220), enterOffset) + fadeIn(tween(220))) togetherWith
                                (slideOutVertically(tween(150), exitOffset) + fadeOut(tween(150)))
                        } else {
                            (slideInHorizontally(tween(220), enterOffset) + fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(150), exitOffset) + fadeOut(tween(150)))
                        }
                    },
                    label = "tabTransition",
                ) { index ->
                    stateHolder.SaveableStateProvider(key = index) {
                        navigationItems.getOrNull(index)?.content?.invoke()
                    }
                }
            }
        }
    }
}
