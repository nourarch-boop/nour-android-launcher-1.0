package com.nour.launcher.feature.home

import android.app.ActivityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.HomeStylePreset
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.core.system.LauncherAppWidgetController
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.feature.prehome.WorkspaceWidgetCard
import com.nour.launcher.feature.prehome.RamWidget
import com.nour.launcher.feature.prehome.addWidgetOnLongPress
import com.nour.launcher.feature.prehome.maximumHomeWidgetHeight
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.core.ui.NourToggleKnob
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Unrestricted Free-Placement Workspace Grid (All 3 Home Style Presets):
 * - Icons can be placed at ANY (cellX, cellY) with arbitrary blank cells (zero forced top-left packing)
 * - Supports dropping icons dragged from End Page (EP) or moving/removing existing Home icons freely
 * - Frameless icons (no background boxes) at exact user-selected X * Y px
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeGridPage(
    pageIndex: Int,
    dateRowWidget: WorkspaceItemEntity?,
    favoritesShortcut: @Composable (Modifier) -> Unit,
    showDefaultFavorites: Boolean,
    positionedFavorites: WorkspaceItemEntity?,
    itemsOnPage: List<WorkspaceItemEntity>,
    appsByKey: Map<String, AppInfo>,
    settings: LauncherSettingsState,
    speed: NetworkSpeedSample,
    widgets: List<WorkspaceItemEntity>,
    widgetController: LauncherAppWidgetController,
    onShowWidgetPicker: () -> Unit,
    onRemoveWidget: (WorkspaceItemEntity) -> Unit,
    onResizeWidget: (WorkspaceItemEntity, widthPercent: Int, heightDp: Int) -> Unit,
    onWidgetResizeDragChanged: (Boolean) -> Unit,
    workspaceMoveCallbacks: WorkspaceMoveCallbacks,
    movingWidgetId: Long?,
    onWorkspaceBoundsChanged: (Rect) -> Unit,
    pendingDropApp: AppInfo?,
    movingHomeItem: WorkspaceItemEntity?,
    onDropOnCell: (Offset) -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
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
            Row(
                Modifier.fillMaxWidth().heightIn(min = FavoritesShortcutSize),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (dateRowWidget != null) {
                    DateAndRamRow(settings.homeStylePreset, Modifier.weight(1f)) { slot ->
                        RamWidget(dateRowWidget.id, speed, slot, compact = true)
                    }
                } else HomeStyleHeader(
                    preset = settings.homeStylePreset,
                    speed = speed,
                    ramRefreshTick = ramRefreshTick,
                    onCleanRam = onCleanRam,
                    modifier = Modifier.weight(1f)
                )
                if (showDefaultFavorites) favoritesShortcut(Modifier)
            }
            Spacer(Modifier.height(8.dp))
        }

        val density = LocalDensity.current
        val maxWidgetHeight = maximumHomeWidgetHeight(LocalConfiguration.current.screenHeightDp)
        val (placedWidgets, shelfWidgets) = remember(widgets) { widgets.partition { it.hasWidgetPosition } }
        var workspaceBounds by remember { mutableStateOf(Rect.Zero) }
        var canvasBounds by remember { mutableStateOf(Rect.Zero) }
        val visibleApps = itemsOnPage.filter { it.componentKey in appsByKey }
        val occupiedWidgets = placedWidgets.associate { widget ->
            widget.id to savedWidgetBounds(widget, workspaceBounds, maxWidgetHeight, density)
        }

        val favoriteSizePx = with(density) { FavoritesShortcutSize.roundToPx().toFloat() }
        val favoriteRect = positionedFavorites?.let { favoritesBounds(it, workspaceBounds, favoriteSizePx) }
        val occupiedOverlays = occupiedWidgets.values + listOfNotNull(favoriteRect)

        Box(
            Modifier.fillMaxWidth().weight(1f).onGloballyPositioned { coords ->
                val bounds = Rect(coords.positionInWindow(), Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
                workspaceBounds = bounds
                onWorkspaceBoundsChanged(bounds)
            }
        ) {
            Column(Modifier.fillMaxSize()) {
                if (shelfWidgets.isNotEmpty()) {
                    val shelfHeight = shelfWidgets.maxOf { it.heightDp.coerceIn(72, maxWidgetHeight) }
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().heightIn(min = shelfHeight.dp, max = maxWidgetHeight.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        userScrollEnabled = movingWidgetId == null
                    ) {
                        items(shelfWidgets, key = { it.id }) { widget ->
                            WorkspaceWidgetCard(
                                widget, widgetController, onRemoveWidget, onResizeWidget, speed,
                                modifier = Modifier.fillParentMaxWidth(),
                                maxHeightDp = maxWidgetHeight,
                                onResizeDragChanged = onWidgetResizeDragChanged,
                                canResizeTo = { _, heightPx ->
                                    favoriteRect == null || workspaceBounds.top + heightPx <= favoriteRect.top
                                },
                                moveCallbacks = workspaceMoveCallbacks,
                                moving = movingWidgetId == widget.id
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
                            val bounds = Rect(coords.positionInWindow(), Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
                            canvasBounds = bounds
                            onCanvasBoundsChanged(bounds)
                        }
                        .then(
                            if (isPlacing && !isRootDragging) {
                                Modifier.pointerInput(pendingDropApp, movingHomeItem) {
                                    detectTapGestures { currentDropCallback(it) }
                                }
                            } else Modifier
                        )
                ) {
                    val overlayObstacles = occupiedOverlays.map { it.translate(-canvasBounds.topLeft) }
                    val placement = HomeIconPlacement(
                        constraints.maxWidth, constraints.maxHeight, settings.iconWidthPx,
                        settings.iconHeightPx, settings.gridColumns, settings.gridRows, overlayObstacles
                    )
                    val visibleItems = visibleApps
                    val positions = remember(visibleItems, constraints, settings.iconWidthPx, settings.iconHeightPx,
                        settings.gridColumns, settings.gridRows, overlayObstacles) { placement.resolve(visibleItems) }
                    val slotWDp = with(density) { placement.slotWidth.toDp() }
                    val slotHDp = with(density) { placement.slotHeight.toDp() }

                    if (positions.size < visibleItems.size) {
                        Text(
                            text = "Reduce icon size to show all apps on this page",
                            color = Color.White,
                            modifier = Modifier.align(Alignment.BottomCenter).zIndex(1f)
                        )
                    }

                    if (!isPlacing && !isRootDragging && movingWidgetId == null) {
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
            }

            if (placedWidgets.isNotEmpty() && workspaceBounds.width > 0f && workspaceBounds.height > 0f) {
                val iconPlacement = HomeIconPlacement(
                    canvasBounds.width.roundToInt(), canvasBounds.height.roundToInt(),
                    settings.iconWidthPx, settings.iconHeightPx, settings.gridColumns, settings.gridRows,
                    occupiedOverlays.map { it.translate(-canvasBounds.topLeft) }
                )
                val occupiedIcons = remember(visibleApps, canvasBounds, occupiedOverlays, settings.iconWidthPx,
                    settings.iconHeightPx, settings.gridColumns, settings.gridRows) {
                    iconPlacement.resolve(visibleApps).values.map {
                        iconPlacement.slotBounds(it).translate(canvasBounds.topLeft)
                    }
                }
                for (widget in placedWidgets) {
                    key(widget.id) {
                        WorkspaceWidgetCard(
                            widget, widgetController, onRemoveWidget, onResizeWidget, speed,
                            modifier = Modifier.matchParentSize(),
                            maxHeightDp = maxWidgetHeight,
                            onResizeDragChanged = onWidgetResizeDragChanged,
                            positionForSize = { width, height ->
                                val point = widgetBounds(widget, workspaceBounds, width, height).topLeft - workspaceBounds.topLeft
                                IntOffset(point.x.roundToInt(), point.y.roundToInt())
                            },
                            canResizeTo = { width, height ->
                                val candidate = widgetBounds(widget, workspaceBounds, width, height)
                                val shelfBottom = if (shelfWidgets.isEmpty()) workspaceBounds.top else canvasBounds.top
                                candidate.top >= shelfBottom - 0.5f &&
                                    (favoriteRect == null || !candidate.overlaps(favoriteRect)) &&
                                    occupiedIcons.none(candidate::overlaps) &&
                                    occupiedWidgets.none { (id, bounds) -> id != widget.id && candidate.overlaps(bounds) }
                            },
                            moveCallbacks = workspaceMoveCallbacks,
                            moving = movingWidgetId == widget.id
                        )
                    }
                }
            }
            if (favoriteRect != null && !favoriteRect.isEmpty) {
                favoritesShortcut(Modifier.offset {
                    val offset = favoriteRect.topLeft - workspaceBounds.topLeft
                    IntOffset(offset.x.roundToInt(), offset.y.roundToInt())
                })
            }

        }
    }
}

@Composable
internal fun DateAndRamRow(
    preset: HomeStylePreset,
    modifier: Modifier = Modifier,
    widget: @Composable (Modifier) -> Unit
) {
    val today = LocalDate.now()
    val plate = LocalNourColorPlate.current
    val dateSurface = if (preset == HomeStylePreset.COLOR_PLATE_MINIMAL)
        Modifier.background(plate.smokedSurface, RoundedCornerShape(16.dp)) else Modifier
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(.9f).then(dateSurface).padding(horizontal = 6.dp, vertical = 6.dp)) {
            Text(today.format(DateTimeFormatter.ofPattern("EEEE")), color = plate.onSmokedMuted,
                fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(today.format(DateTimeFormatter.ofPattern("MMM d")), color = Color.White,
                fontWeight = FontWeight.SemiBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(4.dp))
        widget(Modifier.weight(1.75f).aspectRatio(2.4f))
    }
}

@Composable
private fun HomeStyleHeader(
    preset: HomeStylePreset,
    speed: NetworkSpeedSample,
    ramRefreshTick: Int,
    onCleanRam: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    val dateStr = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d")) }

    when (preset) {
        HomeStylePreset.CLEAN_CLASSIC -> {
            Column(
                modifier = modifier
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
                modifier = modifier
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
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Text(dateStr, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("${speed.formattedDownload}  ·  ${speed.formattedUpload}", color = plate.seed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
