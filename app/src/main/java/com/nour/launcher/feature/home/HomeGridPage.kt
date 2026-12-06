package com.nour.launcher.feature.home

import android.app.ActivityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.DockStyle
import com.nour.launcher.core.model.HomeStylePreset
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.core.system.LauncherAppWidgetController
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.feature.prehome.WorkspaceWidgetCard
import com.nour.launcher.feature.prehome.addWidgetOnLongPress
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.core.ui.NourToggleKnob
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Unrestricted Free-Placement Workspace Grid (All 3 Home Style Presets):
 * - Icons can be placed at ANY (cellX, cellY) with arbitrary blank cells (zero forced top-left packing)
 * - Supports dropping icons dragged from End Page (EP) or moving/removing existing Home icons freely
 * - Frameless icons (no background boxes) at exact user-selected X * Y px
 * - 100% Transparent Main Dock by default, NO bottom search bar
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeGridPage(
    pageIndex: Int,
    itemsOnPage: List<WorkspaceItemEntity>,
    dockEntities: List<WorkspaceItemEntity>,
    appsByKey: Map<String, AppInfo>,
    settings: LauncherSettingsState,
    speed: NetworkSpeedSample,
    widgets: List<WorkspaceItemEntity>,
    widgetController: LauncherAppWidgetController,
    onShowWidgetPicker: () -> Unit,
    onRemoveWidget: (WorkspaceItemEntity) -> Unit,
    pendingDropApp: AppInfo?,
    movingHomeItem: WorkspaceItemEntity?,
    onDropOnCell: (Offset) -> Unit,
    onDropInDock: () -> Unit,
    onStartMoveHomeItem: (WorkspaceItemEntity) -> Unit,
    onRemoveHomeItem: (WorkspaceItemEntity) -> Unit,
    onCancelDropMode: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onOpenAppDrawer: () -> Unit,
    activeDragEntityId: Long?,
    isRootDragging: Boolean,
    onCanvasBoundsChanged: (Rect) -> Unit,
    onStartRootDrag: (entity: WorkspaceItemEntity?, app: AppInfo, startScreenPos: Offset) -> Unit,
    onUpdateRootDrag: (delta: Offset) -> Unit,
    onEndRootDrag: (didDrag: Boolean) -> Unit,
    onCleanRam: () -> Unit,
    ramRefreshTick: Int,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    val currentDropCallback by rememberUpdatedState(onDropOnCell)
    val isPlacing = pendingDropApp != null || movingHomeItem != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (pageIndex == 0) {
            HomeStyleHeader(
                preset = settings.homeStylePreset,
                speed = speed,
                ramRefreshTick = ramRefreshTick,
                onCleanRam = onCleanRam
            )
            Spacer(Modifier.height(8.dp))
        }

        if (widgets.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().height(180.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(widgets, key = { it.id }) { widget ->
                    WorkspaceWidgetCard(
                        widget, widgetController, onRemoveWidget,
                        modifier = Modifier.fillParentMaxWidth()
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Freeform Icon Canvas (ZERO grid restrictions; faint reference lines shown only while moving/placing)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coords ->
                    onCanvasBoundsChanged(
                        Rect(coords.positionInWindow(), Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
                    )
                }
                .then(
                    if (isPlacing && !isRootDragging) {
                        Modifier.pointerInput(pendingDropApp, movingHomeItem) {
                            detectTapGestures { currentDropCallback(it) }
                        }
                    } else Modifier
                )
        ) {
            val density = LocalDensity.current
            val placement = HomeIconPlacement(
                constraints.maxWidth, constraints.maxHeight, settings.iconWidthPx,
                settings.iconHeightPx, settings.gridColumns, settings.gridRows
            )
            val visibleItems = itemsOnPage.filter { it.componentKey in appsByKey }
            val positions = remember(visibleItems, constraints, settings.iconWidthPx, settings.iconHeightPx,
                settings.gridColumns, settings.gridRows) { placement.resolve(visibleItems) }
            val slotWDp = with(density) { placement.slotWidth.toDp() }
            val slotHDp = with(density) { placement.slotHeight.toDp() }

            if (positions.size < visibleItems.size) {
                Text(
                    text = "Reduce icon size to show all apps on this page",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.BottomCenter).zIndex(1f)
                )
            }

            if (!isPlacing && !isRootDragging) {
                Box(Modifier.matchParentSize().addWidgetOnLongPress(onShowWidgetPicker))
            }

            // Show the faint grid while dragging or placing.
            if (isPlacing || isRootDragging) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cols = settings.gridColumns.coerceAtLeast(2)
                    val rows = settings.gridRows.coerceAtLeast(2)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    val lineColor = plate.seed.copy(alpha = 0.28f)
                    for (c in 1 until cols) {
                        val x = size.width * c / cols
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f, pathEffect = dash)
                    }
                    for (r in 1 until rows) {
                        val y = size.height * r / rows
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f, pathEffect = dash)
                    }
                }
            }

            val haptic = LocalHapticFeedback.current
            val curOnLaunch by rememberUpdatedState(onLaunchApp)
            val curOnStartDrag by rememberUpdatedState(onStartRootDrag)
            val curOnUpdateDrag by rememberUpdatedState(onUpdateRootDrag)
            val curOnEndDrag by rememberUpdatedState(onEndRootDrag)
            val curIsPlacing by rememberUpdatedState(isPlacing)

            visibleItems.forEach { entity ->
                val position = positions[entity.id] ?: return@forEach
                val app = entity.componentKey?.let { appsByKey[it] } ?: return@forEach
                key("free_item_${entity.id}") {
                    var itemCoords by remember(entity.id) { mutableStateOf<LayoutCoordinates?>(null) }
                    val curEntity by rememberUpdatedState(entity)
                    val curApp by rememberUpdatedState(app)
                    val curCoords by rememberUpdatedState(itemCoords)
                    val isDraggingThis = activeDragEntityId == entity.id

                    Column(
                        modifier = Modifier
                            .offset { position }
                            .size(width = slotWDp, height = slotHDp)
                            .onGloballyPositioned { itemCoords = it }
                            .alpha(if (isDraggingThis) 0f else 1f)
                            .pointerInput(entity.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (curIsPlacing) return@awaitEachGesture
                                    val downPos = down.position
                                    var movedBeforeHold = false
                                    var upBeforeHold = false
                                    val holdDeadline = System.currentTimeMillis() + 400L

                                    while (System.currentTimeMillis() < holdDeadline) {
                                        val remaining = (holdDeadline - System.currentTimeMillis()).coerceAtLeast(1L)
                                        val ev = withTimeoutOrNull(remaining) {
                                            awaitPointerEvent(PointerEventPass.Final)
                                        } ?: break
                                        val ch = ev.changes.firstOrNull { it.id == down.id }
                                        if (ch == null || !ch.pressed) {
                                            upBeforeHold = true
                                            break
                                        }
                                        if (ch.isConsumed || (ch.position - downPos).getDistance() > viewConfiguration.touchSlop) {
                                            movedBeforeHold = true
                                            break
                                        }
                                    }

                                    if (upBeforeHold && !movedBeforeHold) {
                                        if (!curIsPlacing) curOnLaunch(curApp)
                                        return@awaitEachGesture
                                    }
                                    if (movedBeforeHold) return@awaitEachGesture

                                    val startWinPos = curCoords?.takeIf { it.isAttached }
                                        ?.localToWindow(downPos) ?: return@awaitEachGesture
                                    if (!startWinPos.x.isFinite() || !startWinPos.y.isFinite()) return@awaitEachGesture
                                    android.util.Log.d("NourDrag", "START ${curApp.label} winPos=$startWinPos")
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    curOnStartDrag(curEntity, curApp, startWinPos)

                                    var lastPos = startWinPos
                                    var totalDrag = 0f
                                    try {
                                        while (true) {
                                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                                            val ch = ev.changes.firstOrNull { it.id == down.id }
                                            if (ch == null || !ch.pressed) break
                                            val windowPos = curCoords?.takeIf { it.isAttached }
                                                ?.localToWindow(ch.position) ?: break
                                            ch.consume()
                                            if (!windowPos.x.isFinite() || !windowPos.y.isFinite()) continue
                                            val delta = windowPos - lastPos
                                            lastPos = windowPos
                                            totalDrag += delta.getDistance()
                                            curOnUpdateDrag(delta)
                                        }
                                    } finally {
                                        android.util.Log.d("NourDrag", "END ${curApp.label} totalDrag=$totalDrag")
                                        curOnEndDrag(totalDrag > 16f)
                                    }
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        FramelessAppIcon(
                            drawable = app.icon,
                            contentDescription = app.label,
                            widthPx = settings.iconWidthPx,
                            heightPx = settings.iconHeightPx,
                            iconShape = settings.iconShape,
                            homeStyle = settings.homeStylePreset,
                            accentColor = plate.seed
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = app.label,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Persistent Main Dock (100% Transparent by default, NO bottom search bar)
        val dockBg = when (settings.dockStyle) {
            DockStyle.TRANSPARENT -> Color.Transparent
            DockStyle.FROSTED_GLASS -> plate.smokedSurface
            DockStyle.PILL -> plate.smokedSurfaceHigh
            DockStyle.SOLID -> Color(0xEE10161A)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp, top = 6.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(dockBg)
                .then(
                    if (settings.dockStyle != DockStyle.TRANSPARENT) {
                        Modifier.border(1.dp, plate.cardBorder, RoundedCornerShape(28.dp))
                    } else Modifier
                )
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (dockEntities.isEmpty() && isPlacing) {
                Text(
                    text = "+ Tap here to drop in Dock",
                    color = plate.seed,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                val resolvedDock = dockEntities
                    .mapNotNull { entity ->
                        val app = entity.componentKey?.let { appsByKey[it] } ?: return@mapNotNull null
                        entity to app
                    }
                    .take(settings.dockCount)
                val midIndex = resolvedDock.size / 2
                val leftDock = resolvedDock.take(midIndex)
                val rightDock = resolvedDock.drop(midIndex)

                leftDock.forEach { (entity, app) ->
                    key("dock_${entity.id}") {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            FramelessAppIcon(
                                drawable = app.icon,
                                contentDescription = app.label,
                                widthPx = settings.iconWidthPx,
                                heightPx = settings.iconHeightPx,
                                iconShape = settings.iconShape,
                                homeStyle = settings.homeStylePreset,
                                accentColor = plate.seed,
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        if (isPlacing) onDropInDock() else onLaunchApp(app)
                                    },
                                    onLongClick = { onStartMoveHomeItem(entity) }
                                )
                            )
                        }
                    }
                }

                key("dock_center_app_drawer") {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                            .clickable { onOpenAppDrawer() },
                        contentAlignment = Alignment.Center
                    ) {
                        AppDrawerLauncherIcon(
                            widthPx = settings.iconWidthPx,
                            heightPx = settings.iconHeightPx,
                            onClick = onOpenAppDrawer
                        )
                    }
                }

                rightDock.forEach { (entity, app) ->
                    key("dock_${entity.id}") {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            FramelessAppIcon(
                                drawable = app.icon,
                                contentDescription = app.label,
                                widthPx = settings.iconWidthPx,
                                heightPx = settings.iconHeightPx,
                                iconShape = settings.iconShape,
                                homeStyle = settings.homeStylePreset,
                                accentColor = plate.seed,
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        if (isPlacing) onDropInDock() else onLaunchApp(app)
                                    },
                                    onLongClick = { onStartMoveHomeItem(entity) }
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStyleHeader(
    preset: HomeStylePreset,
    speed: NetworkSpeedSample,
    ramRefreshTick: Int,
    onCleanRam: () -> Unit
) {
    val plate = LocalNourColorPlate.current
    val dateStr = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d")) }

    when (preset) {
        HomeStylePreset.CLEAN_CLASSIC -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(dateStr, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Text("${speed.formattedDownload}  ·  ${speed.formattedUpload}", color = plate.seed, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        HomeStylePreset.COLOR_PLATE_MINIMAL -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(plate.smokedSurface)
                    .border(1.dp, plate.cardBorder, RoundedCornerShape(24.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(speed.formattedDownload, color = plate.seed, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text("$dateStr · ${speed.formattedUpload}", color = plate.onSmokedMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
                NourToggleKnob(checked = true, onCheckedChange = {}, size = 44.dp)
            }
        }

        HomeStylePreset.GOOGLE_NATIVE_FRAMELESS -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text(dateStr, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("${speed.formattedDownload}  ·  ${speed.formattedUpload}", color = plate.seed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Custom Center Dock App Drawer Icon:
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
