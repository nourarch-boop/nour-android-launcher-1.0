package com.nour.launcher.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.model.RecentAppCard
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate
import kotlin.math.abs

/**
 * Full App Drawer launched from the center Dock Drawer Icon:
 * - Top Search Bar auto-focused & ready to type immediately
 * - Section 1: Most Recently Used apps
 * - Section 2: All Installed Apps (A-Z) below
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppDrawerOverlay(
    wallpaperContent: (@Composable () -> Unit)? = null,
    visible: Boolean,
    dockPicker: Boolean,
    searchIndex: LauncherAppSearchIndex,
    recentApps: List<RecentAppCard>,
    settings: LauncherSettingsState,
    onLaunchApp: (AppInfo) -> Unit,
    onDragAppToHome: (AppInfo) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    var query by remember(visible) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = visible) {
        keyboard?.hide()
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(animationSpec = tween(80)),
        modifier = modifier.fillMaxSize()
    ) {
        LaunchedEffect(visible) {
            if (visible) {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }

        val appsByPkg = remember(searchIndex) { searchIndex.apps.associateBy { it.packageName } }
        val mostRecent = remember(recentApps, appsByPkg) {
            recentApps.mapNotNull { appsByPkg[it.packageName] }.distinctBy { it.key }.take(8)
        }
        val filteredAll = remember(query, searchIndex) { searchIndex.search(query) }
        val gridState = rememberLazyGridState()
        LaunchedEffect(query) {
            gridState.scrollToItem(0)
        }

        wallpaperContent?.invoke()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (wallpaperContent == null) Color(0xEE090E12) else Color.Black.copy(alpha = 0.42f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Instant-Focus Top Search Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            if (dockPicker) "Add app to Dock" else "Search apps...",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = plate.seed) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = Color.White.copy(alpha = 0.7f))
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        if (query.isNotBlank()) filteredAll.firstOrNull()?.let {
                            keyboard?.hide()
                            onDismiss()
                            onLaunchApp(it)
                        }
                    }),
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = plate.seed,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                        focusedContainerColor = Color.White.copy(alpha = 0.08f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                        cursorColor = plate.seed
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                )
                IconButton(
                    onClick = {
                        keyboard?.hide()
                        onDismiss()
                    }
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Drawer", tint = Color.White)
                }
            }

            Spacer(Modifier.height(12.dp))

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(keyboard, focusManager) {
                        val swipeThreshold = minOf(viewConfiguration.touchSlop, 8.dp.toPx())
                        // Observe the swipe even when the filtered grid has nothing to scroll.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            while (true) {
                                val change = awaitPointerEvent(PointerEventPass.Initial)
                                    .changes.firstOrNull { it.id == down.id && it.pressed } ?: break
                                val delta = change.position - down.position
                                if (-delta.y >= swipeThreshold && -delta.y > abs(delta.x)) {
                                    focusManager.clearFocus(force = true)
                                    keyboard?.hide()
                                    break
                                }
                            }
                        }
                    }
            ) {
                // Section 1: Most Recently Used (shown when not typing a search query)
                if (query.isBlank() && mostRecent.isNotEmpty()) {
                    item(span = { GridItemSpan(4) }) {
                        Text(
                            text = "MOST RECENTLY USED",
                            color = plate.seed,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp, start = 4.dp)
                        )
                    }
                    items(mostRecent, key = { "recent_${it.key}" }) { app ->
                        DrawerAppTile(
                            app = app,
                            settings = settings,
                            accentColor = plate.seed,
                            onClick = {
                                keyboard?.hide()
                                onDismiss()
                                onLaunchApp(app)
                            },
                            onLongClick = {
                                keyboard?.hide()
                                onDismiss()
                                onDragAppToHome(app)
                            }
                        )
                    }
                    item(span = { GridItemSpan(4) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .height(1.dp)
                                .background(Color.White.copy(alpha = 0.12f))
                        )
                    }
                }

                // Section 2: All Apps (or live filtered results)
                item(span = { GridItemSpan(4) }) {
                    Text(
                        text = when {
                            query.isBlank() -> "ALL APPS (${filteredAll.size})"
                            filteredAll.isEmpty() -> "No apps found"
                            else -> "RESULTS (${filteredAll.size})"
                        },
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp, start = 4.dp)
                    )
                }

                items(filteredAll, key = { "all_${it.key}" }) { app ->
                    DrawerAppTile(
                        app = app,
                        settings = settings,
                        accentColor = plate.seed,
                        onClick = {
                            keyboard?.hide()
                            onDismiss()
                            onLaunchApp(app)
                        },
                        onLongClick = {
                            keyboard?.hide()
                            onDismiss()
                            onDragAppToHome(app)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerAppTile(
    app: AppInfo,
    settings: LauncherSettingsState,
    accentColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp)
    ) {
        FramelessAppIcon(
            drawable = app.icon,
            contentDescription = app.label,
            widthPx = settings.iconWidthPx,
            heightPx = settings.iconHeightPx,
            iconShape = settings.iconShape,
            homeStyle = settings.homeStylePreset,
            accentColor = accentColor
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = app.label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
