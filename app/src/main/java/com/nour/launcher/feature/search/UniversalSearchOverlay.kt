package com.nour.launcher.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate

/**
 * Swipe-Down Universal Search Overlay:
 * - Auto-focuses keyboard immediately on pull-down
 * - Ranked name, initial, and category matches across installed apps
 * - Press Enter/Search on keyboard to launch the top result immediately
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun UniversalSearchOverlay(
    visible: Boolean,
    searchIndex: LauncherAppSearchIndex,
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
    val dismissSearch = {
        keyboard?.hide()
        onDismiss()
    }

    BackHandler(enabled = visible, onBack = dismissSearch)

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(80)),
        modifier = modifier.fillMaxSize()
    ) {
        val results = remember(query, searchIndex) {
            if (query.isBlank()) searchIndex.apps.take(12) else searchIndex.search(query)
        }
        val listState = rememberLazyListState()
        LaunchedEffect(visible) {
            if (visible) {
                focusRequester.requestFocus()
                keyboard?.show()
            }
        }
        LaunchedEffect(query) {
            listState.scrollToItem(0)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xE6080E12))
                .clickable(onClick = dismissSearch)
                .statusBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps & categories...", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = plate.seed) },
                trailingIcon = {
                    IconButton(onClick = {
                        if (query.isNotEmpty()) query = "" else dismissSearch()
                    }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = if (query.isNotEmpty()) "Clear search" else "Close search",
                            tint = Color.White
                        )
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(
                    onGo = {
                        if (query.isNotBlank()) results.firstOrNull()?.let {
                            dismissSearch()
                            onLaunchApp(it)
                        }
                    }
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .clickable(enabled = false) {}
            )

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (results.isEmpty() && query.isNotBlank()) {
                    item {
                        Text("No apps found", color = plate.onSmokedMuted, fontSize = 14.sp)
                    }
                }
                items(results, key = { it.key }) { app ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(plate.smokedSurface)
                            .border(1.dp, plate.cardBorder, RoundedCornerShape(18.dp))
                            .combinedClickable(
                                onClick = {
                                    dismissSearch()
                                    onLaunchApp(app)
                                },
                                onLongClick = {
                                    dismissSearch()
                                    onDragAppToHome(app)
                                }
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FramelessAppIcon(
                            drawable = app.icon,
                            contentDescription = app.label,
                            widthPx = 104,
                            heightPx = 104,
                            iconShape = settings.iconShape,
                            homeStyle = settings.homeStylePreset,
                            accentColor = plate.seed
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(app.category.displayName, color = plate.onSmokedMuted, fontSize = 11.sp)
                        }
                        Text(
                            text = "+ Home",
                            color = plate.seed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(plate.seed.copy(alpha = 0.14f))
                                .clickable {
                                    dismissSearch()
                                    onDragAppToHome(app)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}
