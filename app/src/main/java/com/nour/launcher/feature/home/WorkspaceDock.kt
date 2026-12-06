package com.nour.launcher.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.DockStyle
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WorkspaceDock(
    items: List<WorkspaceItemEntity>,
    appsByKey: Map<String, AppInfo>,
    settings: LauncherSettingsState,
    isPlacing: Boolean,
    isDropTarget: Boolean,
    onBoundsChanged: (Rect) -> Unit,
    onPlacePending: () -> Unit,
    onOpenDrawer: () -> Unit,
    onAddApp: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onAppMenu: (WorkspaceItemEntity, AppInfo, Offset) -> Unit
) {
    val plate = LocalNourColorPlate.current
    val density = LocalDensity.current
    val resolvedItems = remember(items, appsByKey) {
        items.mapNotNull { item -> appsByKey[item.componentKey]?.let { item to it } }
    }
    val listState = rememberLazyListState()
    var previousCount by remember { mutableIntStateOf(resolvedItems.size) }
    LaunchedEffect(resolvedItems.size) {
        val added = resolvedItems.size > previousCount
        previousCount = resolvedItems.size
        if (added) listState.animateScrollToItem(resolvedItems.lastIndex)
    }

    val shape = RoundedCornerShape(24.dp)
    val shelf = when (settings.dockStyle) {
        DockStyle.TRANSPARENT -> Color(0xFF344754).copy(alpha = 0.25f)
        DockStyle.FROSTED_GLASS -> plate.smokedSurface
        DockStyle.PILL -> plate.smokedSurfaceHigh
        DockStyle.SOLID -> Color(0xEE10161A)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .height(70.dp)
            .onGloballyPositioned { onBoundsChanged(it.boundsInWindow()) }
            .clip(shape)
            .background(shelf)
            .border(
                width = if (isDropTarget || isPlacing) 2.dp else 1.dp,
                color = if (isDropTarget || isPlacing) plate.seed else Color.White.copy(alpha = 0.22f),
                shape = shape
            )
            .clickable(enabled = isPlacing, onClickLabel = "Place app in Dock", onClick = onPlacePending)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val drawerSize = with(density) { 46.dp.roundToPx() }
        AppDrawerLauncherIcon(
            widthPx = drawerSize,
            heightPx = drawerSize,
            onClick = if (isPlacing) onPlacePending else onOpenDrawer
        )

        BoxWithConstraints(
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val slotWidth = (maxWidth / settings.dockCount.coerceIn(1, 7)).coerceAtLeast(36.dp)
            val maxIconPx = with(density) { (slotWidth - 6.dp).coerceAtMost(50.dp).roundToPx() }
            if (resolvedItems.isEmpty()) {
                Text(
                    text = if (isPlacing || isDropTarget) "Drop app here" else "Add apps",
                    color = plate.onSmokedMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable(
                        enabled = !isDropTarget,
                        onClick = if (isPlacing) onPlacePending else onAddApp
                    )
                )
            } else {
                LazyRow(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(resolvedItems, key = { it.first.id }) { (entity, app) ->
                        var center by remember(entity.id) { mutableStateOf(Offset.Zero) }
                        Box(
                            modifier = Modifier.size(width = slotWidth, height = 60.dp)
                                .onGloballyPositioned { center = it.boundsInWindow().center }
                                .combinedClickable(
                                    onClick = { if (isPlacing) onPlacePending() else onLaunchApp(app) },
                                    onLongClick = { if (!isPlacing) onAppMenu(entity, app, center) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            FramelessAppIcon(
                                drawable = app.icon,
                                contentDescription = app.label,
                                widthPx = minOf(settings.iconWidthPx, maxIconPx),
                                heightPx = minOf(settings.iconHeightPx, maxIconPx),
                                iconShape = settings.iconShape,
                                homeStyle = settings.homeStylePreset,
                                accentColor = plate.seed
                            )
                        }
                    }
                }
            }
        }

        IconButton(onClick = if (isPlacing) onPlacePending else onAddApp) {
            Icon(
                Icons.Rounded.Add,
                contentDescription = if (isPlacing) "Place app in Dock" else "Add app to Dock",
                tint = if (isPlacing || isDropTarget) plate.seed else Color.White
            )
        }
    }
}

/**
 * Dock App Drawer Icon:
 * Soft white squircle with top search pill + 3x2 colorful rounded mini app tiles.
 */
@Composable
private fun AppDrawerLauncherIcon(
    widthPx: Int,
    heightPx: Int,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val wDp = with(density) { widthPx.toDp() }
    val hDp = with(density) { heightPx.toDp() }
    val tileColorsRow1 = listOf(Color(0xFFFF9F43), Color(0xFFFF5E9C), Color(0xFF34D399))
    val tileColorsRow2 = listOf(Color(0xFFC084FC), Color(0xFF60A5FA), Color(0xFFCBD5E1))

    Column(
        modifier = Modifier
            .size(width = wDp, height = hDp)
            .clip(RoundedCornerShape(percent = 26))
            .background(Color(0xFFF3F4F6))
            .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(percent = 26))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top mini search bar pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFFD5D9E0))
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "App Drawer",
                tint = Color(0xFF6B7280),
                modifier = Modifier.size(8.dp)
            )
        }
        // Row 1 of 3 colorful mini tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tileColorsRow1.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color)
                )
            }
        }
        // Row 2 of 3 colorful mini tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tileColorsRow2.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color)
                )
            }
        }
    }
}
