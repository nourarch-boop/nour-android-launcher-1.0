package com.nour.launcher.feature.home

import android.widget.Toast

import android.app.ActivityManager
import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nour.launcher.core.ui.FramelessAppIcon
import kotlin.math.ceil
import kotlin.math.roundToInt
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.GestureAction
import com.nour.launcher.core.model.GestureTrigger
import com.nour.launcher.core.model.HomeStylePreset
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.model.MediaPlaybackState
import com.nour.launcher.core.model.MonthlyDataUsage
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.core.model.PageTransitionEffect
import com.nour.launcher.core.model.RecentAppCard
import com.nour.launcher.core.model.VolumeControlOption
import com.nour.launcher.core.system.HardwareControlBridge
import com.nour.launcher.core.system.HardwareControlState
import com.nour.launcher.core.system.LauncherAppWidgetController
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.feature.controlcenter.ControlCenterOverlay
import com.nour.launcher.feature.controlcenter.FloatingVolumeKnobHud
import com.nour.launcher.feature.endpage.EndPageEP
import com.nour.launcher.feature.multicenter.MultiCenterOverlay
import com.nour.launcher.feature.prehome.PreHome00Page
import com.nour.launcher.feature.prehome.WorkspaceWidgetPicker
import com.nour.launcher.feature.prehome.addWidgetOnLongPress
import com.nour.launcher.feature.prehome.maximumHomeWidgetHeight
import com.nour.launcher.feature.search.AppDrawerOverlay
import com.nour.launcher.feature.search.LauncherAppSearchIndex
import com.nour.launcher.feature.search.RecentSearchResults
import com.nour.launcher.feature.search.SearchHistoryItem
import com.nour.launcher.feature.search.UniversalSearchOverlay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * Root 3-Zone Nour Launcher Workspace:
 * - Visual Page 0: 00 Page (Pre-Home Stacked Widgets + Default Date/Speed/1-30 Data Cycle)
 * - Visual Page 1: Primary Home Screen (Free-placement grid + Transparent Main Dock)
 * - Visual Page 2: End Page (EP — Artistic 2x2 Functional App Library)
 * Includes Top Info Bar (Live Internet Download Speed), all 5 Page Control transitions,
 * Control Center overlay, Floating Volume Knob HUD, and -15° Multi Center.
 */
@Composable
internal fun LauncherRootScreen(
    settings: LauncherSettingsState,
    apps: List<AppInfo>,
    homeItems: List<WorkspaceItemEntity>,
    dockItems: List<WorkspaceItemEntity>,
    favoriteItems: List<WorkspaceItemEntity>,
    onAddFavorite: (AppInfo) -> Unit,
    onMoveFavorites: (WorkspaceItemEntity, Int, IntOffset) -> Unit,
    preHomeWidgets: List<WorkspaceItemEntity>,
    homeWidgets: List<WorkspaceItemEntity>,
    speed: NetworkSpeedSample,
    monthlyUsage: MonthlyDataUsage,
    hwState: HardwareControlState,
    mediaState: MediaPlaybackState,
    recentApps: List<RecentAppCard>,
    controlCenterVisible: Boolean,
    hubVisible: Boolean,
    onOpenHub: () -> Unit,
    onDismissHub: () -> Unit,
    screenRecording: Boolean,
    onToggleScreenRecording: () -> Unit,
    searchVisible: Boolean,
    canSearchContacts: Boolean,
    onRequestContactsAccess: () -> Unit,
    drawerVisible: Boolean,
    volumeHudVisible: Boolean,
    soundBarsAllowed: Boolean,
    soundBarsActive: Boolean,
    onRequestSoundBars: () -> Unit,
    onHomeVolumeChange: (Float) -> Unit,
    onHomeToggleMute: () -> Unit,
    multiCenterVisible: Boolean,
    homePressTick: Int,
    widgetController: LauncherAppWidgetController,
    hwBridge: HardwareControlBridge,
    onLaunchApp: (AppInfo) -> Unit,
    onUninstallApp: (AppInfo) -> Unit,
    onResumePackage: (String) -> Unit,
    onPlaceAppOnHome: (app: AppInfo, homePageIndex: Int, cellX: Int, cellY: Int) -> Unit,
    onBatchAddAppsToHome: (apps: List<Pair<AppInfo, IntOffset>>, homePageIndex: Int) -> Unit,
    onPlaceAppInDock: (app: AppInfo) -> Unit,
    onMoveHomeItem: (item: WorkspaceItemEntity, homePageIndex: Int, cellX: Int, cellY: Int) -> Unit,
    onMoveItemToDock: (item: WorkspaceItemEntity) -> Unit,
    onReorderDock: (source: Long, target: Long) -> Unit,
    onGroupDockApps: (source: Long, target: Long) -> Unit,
    onUngroupDockApp: (WorkspaceItemEntity) -> Unit,
    onRemoveHomeItem: (WorkspaceItemEntity) -> Unit,
    onAddHomePage: () -> Unit,
    onRemoveLastHomePage: () -> Unit,
    onGestureAction: (GestureAction, suspend (Int) -> Unit) -> Unit,
    onRequestAddWidget: (AppWidgetProviderInfo?, homePage: Int?, NewWidgetPosition?) -> Unit,
    onRemoveWidget: (WorkspaceItemEntity) -> Unit,
    onMoveWidget: (WorkspaceItemEntity, Int, IntOffset, List<HomeIconMove>) -> Unit,
    onResizeWidget: (WorkspaceItemEntity, widthPercent: Int, heightDp: Int) -> Unit,
    onRequestUsagePermission: () -> Unit,
    onRefreshHwState: () -> Unit,
    onCycleColorPlate: () -> Unit,
    onOpenControlCenter: () -> Unit,
    onDismissControlCenter: () -> Unit,
    onDismissSearch: () -> Unit,
    onOpenAppDrawer: () -> Unit,
    onDismissAppDrawer: () -> Unit,
    onVolumeHudChange: (Float) -> Unit,
    onVolumeHudDragChange: (Boolean) -> Unit,
    onToggleMute: () -> Unit,
    onToggleVibrate: () -> Unit,
    onOpenMultiCenter: () -> Unit,
    onDismissRecentApp: (String) -> Unit,
    onClearRecentApps: () -> Unit,
    onCloseMultiCenter: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVolumeSettings: () -> Unit,
    onCleanRam: () -> Unit,
    ramRefreshTick: Int
) {
    val plate = LocalNourColorPlate.current
    val scope = rememberCoroutineScope()
    val currentSettings by rememberUpdatedState(settings)
    val homePageCount by rememberUpdatedState(settings.homePageCount.coerceIn(1, 9))
    val epVisualPage = homePageCount + 1
    val totalPages = homePageCount + 2 // Page 0 = 00, Pages 1..homePageCount = Home, Last = EP
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { totalPages })
    val appsByKey by rememberUpdatedState(remember(apps) { apps.associateBy { it.key } })
    val favorites = remember(favoriteItems, appsByKey) {
        favoriteItems.mapNotNull { item -> appsByKey[item.componentKey]?.let { item to it } }
    }
    val favoriteApps = remember(favorites) { favorites.map { it.second } }
    val favoritesFolder = favoriteItems.firstOrNull { it.type == "FOLDER" }
    val positionedFavorites by rememberUpdatedState(favoritesFolder?.takeIf { it.pageIndex in 0 until homePageCount })
    var favoritesAnchor by remember { mutableStateOf<Offset?>(null) }
    var dockGroup by remember { mutableStateOf<Pair<Long, Offset>?>(null) }
    var dockGroupVisible by remember { mutableStateOf(false) }
    val favoritesOpen = favoritesAnchor != null
    val workspaceAlpha by animateFloatAsState(
        targetValue = if (favoritesOpen) .3f else 1f,
        animationSpec = tween(180),
        label = "Favorites background icons"
    )
    val searchIndex = remember(apps) { LauncherAppSearchIndex(apps) }
    val homeItemsByPage by rememberUpdatedState(remember(homeItems) { homeItems.groupBy { it.pageIndex } })
    val dateRowWidget = homeWidgets.find {
        it.id == settings.dateRowWidgetId && it.pageIndex == 0 && it.componentKey == com.nour.launcher.core.data.RAM_WIDGET_KEY
    }
    val homeWidgetsByPage by rememberUpdatedState(remember(homeWidgets, dateRowWidget) {
        homeWidgets.filter { it.id != dateRowWidget?.id }.sortedBy { it.id }.groupBy { it.pageIndex }
    })
    var widgetPickerPage by remember { mutableStateOf<Int?>(null) }
    var pendingDropApp by remember { mutableStateOf<AppInfo?>(null) }
    var dockPicker by remember { mutableStateOf(false) }
    var dockBounds by remember { mutableStateOf(Rect.Zero) }
    var movingHomeItem by remember { mutableStateOf<WorkspaceItemEntity?>(null) }
    var resizingWidget by remember { mutableStateOf(false) }
    var activeWorkspaceDrag by remember { mutableStateOf<WorkspaceDrag?>(null) }
    var searchDragActive by remember { mutableStateOf(false) }
    var activeDragApp by remember { mutableStateOf<AppInfo?>(null) }
    var activeDragEntity by remember { mutableStateOf<WorkspaceItemEntity?>(null) }
    var dragScreenPos by remember { mutableStateOf(Offset.Zero) }
    var dragStartPos by remember { mutableStateOf(Offset.Zero) }
    fun moveDragBy(delta: Offset) {
        val position = dragScreenPos + delta
        if (position.x.isFinite() && position.y.isFinite()) dragScreenPos = position
    }
    val homeWorkspaceBounds = remember { mutableStateMapOf<Int, Rect>() }
    val homeCanvasBounds = remember { mutableStateMapOf<Int, Rect>() }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var volumeKnobBounds by remember { mutableStateOf(Rect.Zero) }
    var volumePopupBounds by remember { mutableStateOf(Rect.Zero) }
    var rootWidthPx by remember { mutableStateOf(1080f) }

    // Frameless transparent 3-word popup state (Remove · Uninstall · Relocate)
    var popupApp by remember { mutableStateOf<AppInfo?>(null) }
    var popupEntity by remember { mutableStateOf<WorkspaceItemEntity?>(null) }
    var popupPos by remember { mutableStateOf(Offset.Zero) }

    val isDraggingIcon = activeDragApp != null
    val isDraggingWorkspaceItem = isDraggingIcon || activeWorkspaceDrag != null
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rootContext = LocalContext.current
    val recentSearchResults = remember(rootContext) { RecentSearchResults(rootContext) }
    val configuration = LocalConfiguration.current
    val maxWidgetHeight = maximumHomeWidgetHeight(configuration.screenHeightDp)

    // 2x faster snappy 90 FPS page animation specs
    val pageScrollSpec = remember(settings.transitionDurationMs) {
        tween<Float>(
            durationMillis = settings.transitionDurationMs.coerceIn(90, 400),
            easing = FastOutSlowInEasing
        )
    }

    // A held edge turns one page. Return to the canvas before turning another.
    val edgeWidth = with(density) { 48.dp.toPx() }
    val edgeDragSlop = with(density) { 8.dp.toPx() }
    val dragX = dragScreenPos.x - rootOrigin.x
    val dragEdge = when {
        !isDraggingWorkspaceItem || (dragScreenPos - dragStartPos).getDistance() < edgeDragSlop -> 0
        activeWorkspaceDrag != null && (dragScreenPos.x - dragStartPos.x).absoluteValue < edgeDragSlop -> 0
        dragX < edgeWidth -> -1
        dragX > rootWidthPx - edgeWidth -> 1
        else -> 0
    }
    LaunchedEffect(dragEdge) {
        if (dragEdge != 0) {
            delay(300L)
            val page = pagerState.currentPage
            val target = page + dragEdge
            if (target in 1..homePageCount) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                pagerState.scrollToPage(target)
            }
        }
    }

    val alignmentDistance = with(density) { 10.dp.roundToPx() }

    fun placedWidgetBounds(page: Int): Map<Long, Rect> {
        val workspace = homeWorkspaceBounds[page] ?: return emptyMap()
        return homeWidgetsByPage[page].orEmpty().filter { it.hasWidgetPosition }.associate {
            it.id to savedWidgetBounds(it, workspace, maxWidgetHeight, density)
        }
    }

    fun favoritesBoundsOnPage(page: Int): Rect? {
        val folder = positionedFavorites?.takeIf { it.pageIndex == page } ?: return null
        val workspace = homeWorkspaceBounds[page]?.takeUnless { it.isEmpty } ?: return null
        val size = with(density) { FavoritesShortcutSize.roundToPx().toFloat() }
        return favoritesBounds(folder, workspace, size)
    }

    fun placementFor(page: Int, bounds: Rect) = HomeIconPlacement(
        bounds.width.roundToInt(), bounds.height.roundToInt(),
        currentSettings.iconWidthPx, currentSettings.iconHeightPx, currentSettings.gridColumns, currentSettings.gridRows,
        (placedWidgetBounds(page).values + listOfNotNull(favoritesBoundsOnPage(page)))
            .map { it.translate(-bounds.topLeft) }
    )

    fun pageItems(page: Int) = homeItemsByPage[page].orEmpty().filter { it.componentKey in appsByKey }

    fun iconBoundsForPage(page: Int, canvas: Rect): List<Rect> {
        val placement = placementFor(page, canvas)
        return placement.resolve(pageItems(page)).values.map {
            placement.slotBounds(it).translate(canvas.topLeft)
        }
    }

    fun findNewWidgetPosition(page: Int, provider: AppWidgetProviderInfo?): NewWidgetPosition? {
        val workspace = homeWorkspaceBounds[page]?.takeUnless { it.isEmpty } ?: return null
        val canvas = homeCanvasBounds[page]?.takeUnless { it.isEmpty } ?: return null
        val obstacles = placedWidgetBounds(page).values + listOfNotNull(favoritesBoundsOnPage(page)) +
            iconBoundsForPage(page, canvas)
        val height = with(density) { minOf(180, maxWidgetHeight).dp.roundToPx().toFloat() }
        val minimumPx = provider?.minWidth ?: with(density) { 180.dp.roundToPx() }
        val minWidth = ceil(minimumPx / workspace.width * 100f).toInt().coerceIn(40, 100)
        val widths = ((100 downTo minWidth step 10).toList() + minWidth).distinct()
        val xs = (listOf(workspace.left) + obstacles.map { ceil(it.right) + 1f }).distinct().sorted()
        val ys = (listOf(canvas.top) + obstacles.map { ceil(it.bottom) + 1f })
            .filter { it >= canvas.top }.distinct().sorted()
        for (widthPercent in widths) {
            val size = Size((workspace.width * widthPercent / 100f).roundToInt().toFloat(), height)
            for (y in ys) {
                for (x in xs) {
                    val rect = Rect(Offset(x, y), size)
                    if (rect.right <= workspace.right && rect.bottom <= workspace.bottom &&
                        obstacles.none(rect::overlaps)
                    ) {
                        return NewWidgetPosition(
                            IntOffset(
                                encodeFreeCoord(x - workspace.left, workspace.width),
                                encodeFreeCoord(y - workspace.top, workspace.height)
                            ),
                            widthPercent
                        )
                    }
                }
            }
        }
        return null
    }

    fun workspaceDropTarget(page: Int, drag: WorkspaceDrag): Pair<Rect, Boolean>? {
        val workspace = homeWorkspaceBounds[page]?.takeUnless { it.isEmpty } ?: return null
        val iconCanvas = homeCanvasBounds[page]?.takeUnless { it.isEmpty } ?: return null
        if (!workspace.contains(dragScreenPos) || pagerState.isScrollInProgress ||
            drag.size.width > workspace.width || drag.size.height > workspace.height
        ) return null

        val target = boundedWorkspaceRect(workspace, drag.size, dragScreenPos - drag.gripOffset)
        val hasOtherShelfWidgets = homeWidgetsByPage[page].orEmpty().any {
            !it.hasWidgetPosition && it.id != drag.item.id
        }
        val shelfClear = !hasOtherShelfWidgets || target.top >= iconCanvas.top
        val otherWidgets = placedWidgetBounds(page).filterKeys { it != drag.item.id }
        val fixedFavorites = if (drag.item.type == "FOLDER") null else favoritesBoundsOnPage(page)
        val iconRects = iconBoundsForPage(page, iconCanvas)
        val free = shelfClear && otherWidgets.values.none(target::overlaps) &&
            (fixedFavorites == null || !target.overlaps(fixedFavorites)) && iconRects.none(target::overlaps)
        return target to free
    }

    fun rebaseIconsAfterShelfMove(item: WorkspaceItemEntity): List<HomeIconMove> {
        if (item.hasWidgetPosition) return emptyList()
        val page = item.pageIndex
        val workspace = homeWorkspaceBounds[page] ?: return emptyList()
        val oldCanvas = homeCanvasBounds[page] ?: return emptyList()
        val nextShelfHeight = homeWidgetsByPage[page].orEmpty()
            .filter { !it.hasWidgetPosition && it.id != item.id }
            .maxOfOrNull { it.heightDp.coerceIn(72, maxWidgetHeight) }
        val nextCanvasTop = workspace.top + with(density) {
            if (nextShelfHeight == null) 0f else nextShelfHeight.dp.roundToPx() + 8.dp.roundToPx().toFloat()
        }
        val expansion = (oldCanvas.top - nextCanvasTop).roundToInt()
        if (expansion <= 0 || oldCanvas.isEmpty) return emptyList()
        val newCanvas = Rect(oldCanvas.left, nextCanvasTop, oldCanvas.right, oldCanvas.bottom)
        val oldPlacement = placementFor(page, oldCanvas)
        val newPlacement = placementFor(page, newCanvas)
        return oldPlacement.resolve(pageItems(page)).map { (id, position) ->
            val stored = newPlacement.encode(IntOffset(position.x, position.y + expansion))
            HomeIconMove(id, page, stored)
        }
    }

    fun finishWorkspaceDrag(completed: Boolean) {
        val drag = activeWorkspaceDrag ?: return
        activeWorkspaceDrag = null
        if (!completed || pagerState.currentPage !in 1..homePageCount) return
        val page = pagerState.currentPage - 1
        val workspace = homeWorkspaceBounds[page] ?: return
        val (target, isFree) = workspaceDropTarget(page, drag) ?: return
        if (isFree) {
            val stored = IntOffset(
                encodeFreeCoord(target.left - workspace.left, workspace.width),
                encodeFreeCoord(target.top - workspace.top, workspace.height)
            )
            if (drag.item.type == "FOLDER") {
                onMoveFavorites(drag.item, page, stored)
            } else {
                onMoveWidget(drag.item, page, stored, rebaseIconsAfterShelfMove(drag.item))
            }
        } else {
            Toast.makeText(rootContext, "That spot is occupied", Toast.LENGTH_SHORT).show()
        }
    }

    val workspaceMoveCallbacks = WorkspaceMoveCallbacks(
        start = { drag, point ->
            popupApp = null
            popupEntity = null
            pendingDropApp = null
            movingHomeItem = null
            activeWorkspaceDrag = drag
            dragStartPos = point
            dragScreenPos = point
        },
        moveBy = ::moveDragBy,
        finish = ::finishWorkspaceDrag
    )

    fun placeOnHome(page: Int, point: Offset, app: AppInfo?, item: WorkspaceItemEntity?): Boolean {
        val bounds = homeCanvasBounds[page] ?: return false
        val placement = placementFor(page, bounds)
        val occupied = placement.resolve(pageItems(page)).filterKeys { it != item?.id }
        val target = placement.dropTarget(point.x, point.y, occupied.values, alignmentDistance)
        if (!target.isFree) {
            Toast.makeText(rootContext, "That spot is occupied", Toast.LENGTH_SHORT).show()
            return false
        }
        val stored = placement.encode(target.position)
        if (item != null) onMoveHomeItem(item, page, stored.x, stored.y)
        else if (app != null) onPlaceAppOnHome(app, page, stored.x, stored.y)
        return true
    }

    fun startRootDrag(entity: WorkspaceItemEntity?, app: AppInfo, start: Offset) {
        popupApp = null
        popupEntity = null
        activeDragEntity = entity
        activeDragApp = app
        dragScreenPos = start
        dragStartPos = start
    }

    fun chooseHomeSpot(app: AppInfo) {
        movingHomeItem = null
        pendingDropApp = app
        if (pagerState.currentPage !in 1..homePageCount) {
            scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
        }
    }

    fun finishRootDrag(didDrag: Boolean?, allowDock: Boolean = true): Boolean {
        val draggedApp = activeDragApp
        val draggedEnt = activeDragEntity
        val dropPos = dragScreenPos
        activeDragApp = null
        activeDragEntity = null

        if (draggedApp == null || didDrag == null) return false
        if (!didDrag) {
            popupApp = draggedApp
            popupEntity = draggedEnt
            popupPos = dropPos
            return false
        }

        if (allowDock && dockBounds.contains(dropPos)) {
            if (draggedEnt != null) onMoveItemToDock(draggedEnt) else onPlaceAppInDock(draggedApp)
            return true
        }

        if (pagerState.currentPage !in 1..homePageCount || pagerState.isScrollInProgress) return false
        val homeIndex = pagerState.currentPage - 1
        val bounds = homeCanvasBounds[homeIndex] ?: return false
        return bounds.contains(dropPos) && placeOnHome(homeIndex, dropPos - bounds.topLeft, draggedApp, draggedEnt)
    }

    val fastFlingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapAnimationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1400f
        ),
        snapPositionalThreshold = 0.22f
    )

    LaunchedEffect(homePressTick) {
        if (homePressTick > 0) {
            pendingDropApp = null
            movingHomeItem = null
            popupApp = null
            popupEntity = null
            activeDragApp = null
            activeDragEntity = null
            searchDragActive = false
            favoritesAnchor = null
            dockGroupVisible = false
            widgetPickerPage = null
            activeWorkspaceDrag = null
            pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec)
        }
    }

    val topPullBoundary = WindowInsets.statusBars.getTop(density) + with(density) { 48.dp.toPx() }
    val showHomeVolume = settings.volumeControl.enabled(VolumeControlOption.SHOW_CONTROL)
    val launcherGesturesBlocked = dockGroupVisible || favoritesOpen || resizingWidget || controlCenterVisible || hubVisible || searchVisible || drawerVisible ||
        isDraggingWorkspaceItem || movingHomeItem != null || pendingDropApp != null || popupApp != null
    BackHandler(dockGroupVisible) { dockGroupVisible = false }

    fun closeMultiCenterToHome() {
        onCloseMultiCenter()
        if (pagerState.currentPage !in 1..homePageCount) {
            scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.positionInWindow() }
            .onSizeChanged { rootWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .launcherGestures(
                topPullBoundaryPx = topPullBoundary,
                excludeStart = { position ->
                    val pointInWindow = position + rootOrigin
                    volumePopupBounds.contains(pointInWindow) ||
                        (showHomeVolume && !launcherGesturesBlocked && !multiCenterVisible &&
                            volumeKnobBounds.contains(pointInWindow))
                },
                fastSearchPullEnabled = !launcherGesturesBlocked && !multiCenterVisible &&
                    pagerState.currentPage in 1..homePageCount &&
                    settings.gestureBindings[GestureTrigger.SWIPE_DOWN] == GestureAction.OPEN_SEARCH,
                fastControlPullEnabled = !launcherGesturesBlocked && !multiCenterVisible &&
                    settings.gestureBindings[GestureTrigger.TOP_RIGHT_SWIPE_DOWN] == GestureAction.OPEN_CONTROL_CENTER,
                fastNotificationsPullEnabled = !launcherGesturesBlocked && !multiCenterVisible &&
                    settings.gestureBindings[GestureTrigger.TOP_LEFT_SWIPE_DOWN] == GestureAction.EXPAND_NOTIFICATIONS,
                fastMultiCenterSwipeEnabled = !launcherGesturesBlocked && !multiCenterVisible &&
                    pagerState.currentPage in 1..homePageCount &&
                    settings.gestureBindings[GestureTrigger.SWIPE_UP] == GestureAction.OPEN_MULTI_CENTER
            ) { trigger, startedAtTop ->
                // Pulling down while Multi Center is open always returns straight back to Desktop
                if (multiCenterVisible) {
                    if (trigger == GestureTrigger.SWIPE_DOWN || trigger == GestureTrigger.TOP_RIGHT_SWIPE_DOWN) {
                        closeMultiCenterToHome()
                    }
                    return@launcherGestures
                }
                if (launcherGesturesBlocked) return@launcherGestures
                // The Home pull stays separate from scrolling on the 00 Page and End Page.
                val isHomePage = pagerState.currentPage in 1..homePageCount
                if (!isHomePage && (trigger == GestureTrigger.SWIPE_UP || trigger == GestureTrigger.SWIPE_DOWN)) {
                    return@launcherGestures
                }
                val action = settings.gestureBindings[trigger] ?: GestureAction.NONE
                val isDownwardPull = trigger == GestureTrigger.SWIPE_DOWN ||
                    trigger == GestureTrigger.TWO_FINGER_DOWN || trigger == GestureTrigger.THREE_FINGER_DOWN
                val opensPanel = action == GestureAction.EXPAND_NOTIFICATIONS || action == GestureAction.OPEN_CONTROL_CENTER
                if (isDownwardPull && opensPanel && !startedAtTop) return@launcherGestures
                onGestureAction(action) { targetPage ->
                    val resolved = if (targetPage == 2) epVisualPage else targetPage.coerceIn(0, epVisualPage)
                    scope.launch { pagerState.animateScrollToPage(resolved, animationSpec = pageScrollSpec) }
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Info Bar (Control Center & Settings + frameless tappable RAM readout right below Settings)
            val context = LocalContext.current
            var ramText by remember { mutableStateOf("") }
            LaunchedEffect(ramRefreshTick) {
                val am = context.getSystemService(ActivityManager::class.java)
                val info = ActivityManager.MemoryInfo()
                while (true) {
                    if (am != null) {
                        am.getMemoryInfo(info)
                        val totalGb = info.totalMem / 1_073_741_824.0
                        val usedGb = (info.totalMem - info.availMem) / 1_073_741_824.0
                        ramText = String.format("%.1f/%.0f GB", usedGb, totalGb)
                    }
                    delay(2000L)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (showHomeVolume) {
                    HomeVolumeControl(
                        settings = settings.volumeControl,
                        hardware = hwState,
                        soundBarsAllowed = soundBarsAllowed,
                        visualizerActive = soundBarsActive && !launcherGesturesBlocked &&
                            !multiCenterVisible && widgetPickerPage == null,
                        onRequestSoundBars = onRequestSoundBars,
                        onVolumeChange = onHomeVolumeChange,
                        onToggleMute = onHomeToggleMute,
                        onKnobBounds = { volumeKnobBounds = it },
                        onOpenSettings = onOpenVolumeSettings
                    )
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        com.nour.launcher.feature.hub.HubButton(plate.seed, onOpenHub)
                        Text(
                            text = "Control",
                            color = plate.seed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onOpenControlCenter() }
                        )
                        Text(
                            text = "Settings",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { onOpenSettings() }
                        )
                    }
                    if (ramText.isNotEmpty()) {
                        Text(
                            text = ramText,
                            color = plate.seed,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clickable(onClickLabel = "Open memory cleanup", onClick = onCleanRam)
                        )
                    }
                }
            }

            // 3-Zone HorizontalPager with 2x faster 90 FPS GPU-accelerated transitions
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isDraggingWorkspaceItem && !favoritesOpen && !dockGroupVisible,
                // Keep the icon that owns the pointer gesture composed across page turns.
                beyondViewportPageCount = if (isDraggingWorkspaceItem) totalPages - 1 else 1,
                flingBehavior = fastFlingBehavior,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .graphicsLayer { alpha = workspaceAlpha }
                    .clipToBounds()
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .applyPageTransition(settings.pageTransition, isDraggingWorkspaceItem) {
                            (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        }
                ) {
                    when {
                        page == 0 -> PreHome00Page(
                            speed = speed,
                            monthlyUsage = monthlyUsage,
                            monthlyCapGb = settings.monthlyDataCapGb,
                            widgetItems = preHomeWidgets,
                            widgetController = widgetController,
                            onShowWidgetPicker = { widgetPickerPage = 0 },
                            onRemoveWidget = onRemoveWidget,
                            onResizeWidget = onResizeWidget,
                            onRequestUsagePermission = onRequestUsagePermission
                        )

                        page == epVisualPage -> EndPageEP(
                            modifier = Modifier.addWidgetOnLongPress { widgetPickerPage = homePageCount },
                            apps = apps,
                            settings = settings,
                            onLaunchApp = onLaunchApp,
                            onDragAppToHome = { appToAdd ->
                                movingHomeItem = null
                                pendingDropApp = appToAdd
                                scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
                            },
                            onStartRootDragFromEp = { app, position -> startRootDrag(null, app, position) },
                            onUpdateRootDragFromEp = { position ->
                                dragScreenPos = position
                            },
                            onEndRootDragFromEp = { didDrag ->
                                finishRootDrag(didDrag)
                            },
                            onBatchAddAppsToHome = { selectedApps ->
                                scope.launch {
                                    pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec)
                                    val bounds = homeCanvasBounds[0] ?: return@launch
                                    val placement = placementFor(0, bounds)
                                    val occupied = placement.resolve(pageItems(0)).values.toMutableList()
                                    val additions = buildList {
                                        for (app in selectedApps) {
                                            val slot = placement.nearestFree(IntOffset.Zero, occupied) ?: break
                                            occupied.add(slot)
                                            add(app to placement.encode(slot))
                                        }
                                    }
                                    onBatchAddAppsToHome(additions, 0)
                                    if (additions.size < selectedApps.size) {
                                        Toast.makeText(rootContext, "Some apps did not fit on this page", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )

                        else -> {
                            val homeIdx = page - 1
                            HomeGridPage(
                                dateRowWidget = dateRowWidget,
                                pageIndex = homeIdx,
                                favoritesShortcut = { shortcutModifier ->
                                    FavoritesShortcut(
                                        favoriteApps, settings, folder = favoritesFolder,
                                        moving = favoritesOpen || activeWorkspaceDrag?.item?.type == "FOLDER",
                                        moveCallbacks = workspaceMoveCallbacks,
                                        onOpen = { favoritesAnchor = it },
                                        modifier = shortcutModifier
                                    )
                                },
                                showDefaultFavorites = positionedFavorites == null && homeIdx == 0,
                                positionedFavorites = positionedFavorites?.takeIf { it.pageIndex == homeIdx },
                                itemsOnPage = homeItemsByPage[homeIdx].orEmpty(),
                                appsByKey = appsByKey,
                                settings = settings,
                                speed = speed,
                                widgets = homeWidgetsByPage[homeIdx].orEmpty(),
                                widgetController = widgetController,
                                onShowWidgetPicker = { widgetPickerPage = page },
                                onRemoveWidget = onRemoveWidget,
                                onResizeWidget = onResizeWidget,
                                onWidgetResizeDragChanged = { resizingWidget = it },
                                workspaceMoveCallbacks = workspaceMoveCallbacks,
                                movingWidgetId = activeWorkspaceDrag?.item?.id,
                                onWorkspaceBoundsChanged = { bounds -> homeWorkspaceBounds[homeIdx] = bounds },
                                pendingDropApp = pendingDropApp,
                                movingHomeItem = movingHomeItem,
                                onDropOnCell = { point ->
                                    if (placeOnHome(homeIdx, point, pendingDropApp, movingHomeItem)) {
                                        pendingDropApp = null
                                        movingHomeItem = null
                                    }
                                },
                                onLaunchApp = onLaunchApp,
                                activeDragEntityId = activeDragEntity?.id,
                                isRootDragging = isDraggingIcon,
                                onCanvasBoundsChanged = { bounds ->
                                    if (bounds.width > 0f && bounds.height > 0f) {
                                        homeCanvasBounds[homeIdx] = bounds
                                    }
                                },
                                onStartRootDrag = ::startRootDrag,
                                onUpdateRootDrag = { delta ->
                                    moveDragBy(delta)
                                },
                                onEndRootDrag = { didDrag ->
                                    finishRootDrag(didDrag)
                                },
                                onCleanRam = onCleanRam,
                                ramRefreshTick = ramRefreshTick
                            )
                        }
                    }
                }
            }

            WorkspaceDock(
                items = dockItems,
                appsByKey = appsByKey,
                settings = settings,
                isPlacing = pendingDropApp != null || movingHomeItem != null,
                isDropTarget = isDraggingIcon && !searchDragActive && dockBounds.contains(dragScreenPos),
                onBoundsChanged = { dockBounds = it },
                onPlacePending = {
                    pendingDropApp?.let(onPlaceAppInDock)
                    movingHomeItem?.let(onMoveItemToDock)
                    pendingDropApp = null
                    movingHomeItem = null
                },
                onOpenDrawer = {
                    dockPicker = false
                    onOpenAppDrawer()
                },
                onAddApp = {
                    dockPicker = true
                    onOpenAppDrawer()
                },
                onLaunchApp = onLaunchApp,
                onAppMenu = { item, app, position ->
                    popupEntity = item
                    popupApp = app
                    popupPos = position
                },
                onOpenGroup = { id, position ->
                    dockGroup = id to (position - rootOrigin)
                    dockGroupVisible = true
                },
                onGroup = onGroupDockApps,
                onReorder = onReorderDock
            )

            // Keep room below the dock for the page controls and Multi Center shortcut.
            Row(
                modifier = Modifier.fillMaxWidth().height(43.dp),
                horizontalArrangement = Arrangement.spacedBy(
                    if (configuration.screenWidthDp < 360) 6.dp else 10.dp,
                    Alignment.CenterHorizontally
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "00",
                    color = if (pagerState.currentPage == 0) plate.seed else Color.White.copy(alpha = 0.45f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { scope.launch { pagerState.animateScrollToPage(0, animationSpec = pageScrollSpec) } }
                )
                for (p in 1..homePageCount) {
                    Box(
                        modifier = Modifier
                            .size(if (pagerState.currentPage == p) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (pagerState.currentPage == p) plate.seed else Color.White.copy(alpha = 0.35f))
                            .clickable { scope.launch { pagerState.animateScrollToPage(p, animationSpec = pageScrollSpec) } }
                    )
                }
                // "-" Icon at bottom to remove a Home page (when > 1 page)
                if (homePageCount > 1) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable {
                                val targetAfterRemove = pagerState.currentPage.coerceAtMost(homePageCount - 1)
                                onRemoveLastHomePage()
                                scope.launch { pagerState.animateScrollToPage(targetAfterRemove.coerceAtLeast(1), animationSpec = pageScrollSpec) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("−", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                // "+" Icon at bottom to add a new Home page
                if (homePageCount < 9) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(plate.seed.copy(alpha = 0.22f))
                            .clickable {
                                onAddHomePage()
                                scope.launch { pagerState.animateScrollToPage(homePageCount + 1, animationSpec = pageScrollSpec) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = plate.seed, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(
                    text = "EP",
                    color = if (pagerState.currentPage == epVisualPage) plate.seed else Color.White.copy(alpha = 0.45f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { scope.launch { pagerState.animateScrollToPage(epVisualPage, animationSpec = pageScrollSpec) } }
                )
            }
        }

        widgetPickerPage?.let { destination ->
            WorkspaceWidgetPicker(
                title = if (destination == 0) "Add widget to 00 Page" else "Add widget to Home $destination",
                widgetController = widgetController,
                onDismiss = { widgetPickerPage = null },
                onSelect = { provider ->
                    widgetPickerPage = null
                    scope.launch {
                        if (pagerState.currentPage != destination) pagerState.scrollToPage(destination)
                        val homePage = destination.takeIf { it > 0 }?.minus(1)
                        val hasPlacedWidgets = homePage != null &&
                            homeWidgetsByPage[homePage].orEmpty().any { it.hasWidgetPosition }
                        val position = if (hasPlacedWidgets) {
                            findNewWidgetPosition(homePage, provider) ?: run {
                                Toast.makeText(rootContext, "No room for this widget on this page", Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                        } else null
                        onRequestAddWidget(provider, homePage, position)
                    }
                }
            )
        }

        // Center Dock App Drawer (Instant-Focus Search + Most Recent + All Apps)
        AppDrawerOverlay(
            visible = drawerVisible,
            dockPicker = dockPicker,
            searchIndex = searchIndex,
            recentApps = recentApps,
            settings = settings,
            onLaunchApp = if (dockPicker) onPlaceAppInDock else onLaunchApp,
            onDragAppToHome = if (dockPicker) onPlaceAppInDock else { appToAdd ->
                movingHomeItem = null
                pendingDropApp = appToAdd
                if (pagerState.currentPage !in 1..homePageCount) {
                    scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
                }
            },
            onDismiss = onDismissAppDrawer
        )

        favoritesAnchor?.let { anchor ->
            FavoritesOverlay(
                anchor = anchor,
                entries = favorites,
                searchIndex = searchIndex,
                settings = settings,
                onAdd = onAddFavorite,
                onRemove = onRemoveHomeItem,
                onUninstall = onUninstallApp,
                onLaunch = onLaunchApp,
                onClose = { favoritesAnchor = null },
                modifier = Modifier.zIndex(101f)
            )
        }

        dockGroup?.let { (id, anchor) ->
            val entries = remember(id, dockItems, appsByKey) {
                dockItems.filter { it.dockGroupId == id }.mapNotNull { item ->
                    appsByKey[item.componentKey]?.let { item to it }
                }
            }
            LaunchedEffect(id, dockItems) {
                if (dockItems.none { it.id == id }) dockGroupVisible = false
            }
            DockGroupOverlay(
                visible = dockGroupVisible,
                anchor = anchor,
                entries = entries,
                settings = settings,
                onDismiss = { dockGroupVisible = false },
                onLaunch = {
                    dockGroupVisible = false
                    onLaunchApp(it)
                },
                onUngroup = onUngroupDockApp,
                modifier = Modifier.zIndex(100f)
            )
        }

        // Swipe-Down Universal Search Overlay
        UniversalSearchOverlay(
            visible = searchVisible,
            searchIndex = searchIndex,
            recentResults = recentSearchResults,
            canSearchContacts = canSearchContacts,
            onRequestContactsAccess = onRequestContactsAccess,
            settings = settings,
            onLaunchApp = onLaunchApp,
            dragging = searchDragActive,
            onAddToHome = ::chooseHomeSpot,
            onStartDrag = { app, position ->
                searchDragActive = true
                startRootDrag(null, app, position)
                if (pagerState.currentPage !in 1..homePageCount) {
                    scope.launch { pagerState.scrollToPage(1) }
                }
            },
            onMoveDrag = { dragScreenPos = it },
            onEndDrag = { didDrag ->
                val app = activeDragApp
                val placed = finishRootDrag(didDrag?.takeIf { it }, allowDock = false)
                searchDragActive = false
                if (placed) {
                    app?.let { recentSearchResults.record(SearchHistoryItem.App(it.key)) }
                    onDismissSearch()
                } else if (didDrag == false && app != null) {
                    recentSearchResults.record(SearchHistoryItem.App(app.key))
                    chooseHomeSpot(app)
                    onDismissSearch()
                }
            },
            onDismiss = onDismissSearch
        )

        // Control Center Drop-Down Overlay (Concept C + Concept A Playback)
        ControlCenterOverlay(
            visible = controlCenterVisible,
            screenRecording = screenRecording,
            onToggleScreenRecording = onToggleScreenRecording,
            hwState = hwState,
            mediaState = mediaState,
            bridge = hwBridge,
            onRefreshHwState = onRefreshHwState,
            onCycleColorPlate = onCycleColorPlate,
            onDismiss = onDismissControlCenter
        )

        // Nour Hub: every app's notifications in one inbox
        com.nour.launcher.feature.hub.HubOverlay(visible = hubVisible, onDismiss = onDismissHub)

        // Floating Hardware Volume Knob HUD (2s Auto-Dismiss + Mute & Vibrate)
        FloatingVolumeKnobHud(
            visible = volumeHudVisible,
            hwState = hwState,
            onVolumeChange = onVolumeHudChange,
            onDragStateChange = onVolumeHudDragChange,
            onBoundsChanged = { volumePopupBounds = it },
            onToggleMute = onToggleMute,
            onToggleVibrate = onToggleVibrate,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        )

        // Multi Center (-15° Standing Overlapping Cards)
        MultiCenterOverlay(
            visible = multiCenterVisible,
            recentApps = recentApps,
            tiltDeg = settings.multiCenterTiltDeg,
            iconShape = settings.iconShape,
            onResumeApp = onResumePackage,
            onDismissCard = onDismissRecentApp,
            onClearAll = onClearRecentApps,
            onClose = ::closeMultiCenterToHome
        )

        if (!launcherGesturesBlocked && widgetPickerPage == null) {
            MultiCenterShortcut(
                open = multiCenterVisible,
                onClick = if (multiCenterVisible) ::closeMultiCenterToHome else onOpenMultiCenter,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 14.dp)
            )
        }

        if (movingHomeItem != null) {
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                        .padding(bottom = 50.dp).fillMaxWidth().background(plate.smokedSurfaceHigh)
                        .padding(horizontal = 14.dp, vertical = 6.dp).zIndex(2f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Swipe pages, then tap an empty spot", color = Color.White, fontSize = 12.sp)
                    Text("Cancel", color = plate.seed, fontSize = 12.sp,
                        modifier = Modifier.clickable { movingHomeItem = null })
                }
            }

        activeWorkspaceDrag?.let { drag ->
            val (target, isFree) = workspaceDropTarget(pagerState.currentPage - 1, drag)
                ?: (Rect(dragScreenPos - drag.gripOffset, drag.size) to false)
            val position = target.topLeft - rootOrigin
            val outline = if (isFree) Color(0xFF69E6A4) else Color(0xFFFB7185)
            Box(
                Modifier.zIndex(99f)
                    .offset { IntOffset(position.x.roundToInt(), position.y.roundToInt()) }
                    .size(with(density) { target.width.toDp() }, with(density) { target.height.toDp() })
                    .border(2.dp, outline, RoundedCornerShape(12.dp))
                    .background(outline.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (drag.item.type == "FOLDER") {
                    FavoritesRing(favoriteApps, settings, Modifier.alpha(.9f))
                } else {
                    drag.image?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize().alpha(0.85f)) }
                }
            }
        }

        // Floating Caught Icon Ghost (follows finger across pages & edges)
        activeDragApp?.let { dragged ->
            val currentHomePage = pagerState.currentPage - 1
            val currentPageItems = pageItems(currentHomePage)
            val currentBounds = homeCanvasBounds[currentHomePage]
            val dragPlacement = currentBounds?.let { placementFor(currentHomePage, it) }
            val dragOccupied = remember(dragPlacement, currentPageItems, activeDragEntity?.id) {
                dragPlacement?.resolve(currentPageItems)?.filterKeys { it != activeDragEntity?.id }?.values.orEmpty()
            }

            if (currentBounds != null && dragPlacement != null &&
                currentBounds.contains(dragScreenPos) && !pagerState.isScrollInProgress
            ) {
                val target = dragPlacement.dropTarget(
                    dragScreenPos.x - currentBounds.left, dragScreenPos.y - currentBounds.top,
                    dragOccupied, alignmentDistance
                )
                val position = target.position
                val outline = if (target.isFree) Color(0xFF69E6A4) else Color(0xFFFB7185)
                val origin = currentBounds.topLeft - rootOrigin
                if (target.alignsColumn || target.alignsRow) {
                    Canvas(
                        Modifier
                            .zIndex(98f)
                            .offset { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) }
                            .size(
                                with(density) { currentBounds.width.toDp() },
                                with(density) { currentBounds.height.toDp() }
                            )
                    ) {
                        val guide = outline.copy(alpha = 0.65f)
                        val stroke = 1.dp.toPx()
                        if (target.alignsColumn) {
                            val x = position.x + dragPlacement.slotWidth / 2f
                            drawLine(guide, Offset(x, 0f), Offset(x, size.height), stroke)
                        }
                        if (target.alignsRow) {
                            val y = position.y + dragPlacement.slotHeight / 2f
                            drawLine(guide, Offset(0f, y), Offset(size.width, y), stroke)
                        }
                    }
                }
                Box(
                    Modifier
                        .zIndex(99f)
                        .offset { IntOffset(origin.x.roundToInt() + position.x, origin.y.roundToInt() + position.y) }
                        .size(
                            with(density) { dragPlacement.slotWidth.toDp() },
                            with(density) { dragPlacement.slotHeight.toDp() }
                        )
                        .border(2.dp, outline, RoundedCornerShape(12.dp))
                )
            }
            val cleanClassic = settings.homeStylePreset == HomeStylePreset.CLEAN_CLASSIC
            val squareSize = minOf(settings.iconWidthPx, settings.iconHeightPx)
            val halfW = (if (cleanClassic) squareSize else settings.iconWidthPx) / 2f
            val halfH = (if (cleanClassic) squareSize else settings.iconHeightPx) / 2f
            Box(
                modifier = Modifier
                    .zIndex(100f)
                    .offset {
                        IntOffset(
                            (dragScreenPos.x - rootOrigin.x - halfW).roundToInt(),
                            (dragScreenPos.y - rootOrigin.y - halfH).roundToInt()
                        )
                    }
                    .scale(1.14f)
                    .alpha(0.95f)
            ) {
                FramelessAppIcon(
                    drawable = dragged.icon,
                    contentDescription = dragged.label,
                    widthPx = settings.iconWidthPx,
                    heightPx = settings.iconHeightPx,
                    iconShape = settings.iconShape,
                    homeStyle = settings.homeStylePreset,
                    accentColor = plate.seed
                )
            }
        }

        // Transparent Frameless 3-Word Popup (NO box, NO background: Remove · Uninstall · Relocate)
        popupApp?.let { targetApp ->
            val shadowStyle = TextStyle(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(0f, 2f),
                    blurRadius = 8f
                )
            )
            val popupX = (popupPos.x - with(density) { 105.dp.toPx() }).coerceIn(16f, (rootWidthPx - with(density) { 220.dp.toPx() }).coerceAtLeast(16f))
            val popupY = (popupPos.y - with(density) { 64.dp.toPx() }).coerceAtLeast(with(density) { 70.dp.toPx() })
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(110f)
                    .clickable {
                        popupApp = null
                        popupEntity = null
                    }
            ) {
                Row(
                    modifier = Modifier
                        .offset { IntOffset(popupX.roundToInt(), popupY.roundToInt()) },
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (popupEntity != null) {
                        Text(
                            text = "Remove",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            style = shadowStyle,
                            modifier = Modifier.clickable {
                                popupEntity?.let(onRemoveHomeItem)
                                popupApp = null
                                popupEntity = null
                            }
                        )
                    }
                    Text(
                        text = "Uninstall",
                        color = Color(0xFFFB7185),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        style = shadowStyle,
                        modifier = Modifier.clickable {
                            popupApp = null
                            popupEntity = null
                            onUninstallApp(targetApp)
                        }
                    )
                    Text(
                        text = "Relocate",
                        color = plate.seed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        style = shadowStyle,
                        modifier = Modifier.clickable {
                            val ent = popupEntity
                            popupApp = null
                            popupEntity = null
                            if (ent != null) {
                                pendingDropApp = null
                                movingHomeItem = ent
                            } else {
                                movingHomeItem = null
                                pendingDropApp = targetApp
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiCenterShortcut(open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalNourColorPlate.current.seed
    val label = if (open) "Close Multi Center" else "Open Multi Center"
    Box(
        modifier = modifier.size(48.dp)
            .semantics { contentDescription = label }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(32.dp)) {
            val unit = size.width / 24f
            val stroke = 2 * unit
            // The two exposed card edges lead into the outlined front card.
            drawLine(accent, Offset(2 * unit, 7 * unit), Offset(2 * unit, 17 * unit), stroke, StrokeCap.Round)
            drawLine(accent, Offset(6 * unit, 5 * unit), Offset(6 * unit, 19 * unit), stroke, StrokeCap.Round)
            drawRoundRect(
                color = accent,
                topLeft = Offset(10 * unit, 3 * unit),
                size = Size(12 * unit, 18 * unit),
                cornerRadius = CornerRadius(2 * unit),
                style = Stroke(width = stroke)
            )
        }
    }
}

private fun Modifier.applyPageTransition(
    effect: PageTransitionEffect,
    isDraggingIcon: Boolean,
    offsetProvider: () -> Float
): Modifier = this.graphicsLayer {
    // The source page still receives pointer events after an edge turn.
    // Keep its coordinate transform invertible while it tracks the held icon.
    if (isDraggingIcon) return@graphicsLayer

    val pageOffset = offsetProvider()
    val absOff = pageOffset.absoluteValue.coerceIn(0f, 1f)
    if (absOff >= 0.99f) {
        // Completely offscreen pre-composed page: collapse so 3D rotation never overlaps/steals touches!
        alpha = 0f
        scaleX = 0f
        scaleY = 0f
        return@graphicsLayer
    }
    when (effect) {
        PageTransitionEffect.SIMPLE_SLIDE -> Unit

        PageTransitionEffect.CARD_STACK -> {
            if (pageOffset < 0f) {
                val scale = 0.86f + 0.14f * (1f - absOff)
                scaleX = scale
                scaleY = scale
                alpha = 0.30f + 0.70f * (1f - absOff)
            }
        }

        PageTransitionEffect.CUBE_3D -> {
            cameraDistance = 14f * density
            transformOrigin = if (pageOffset < 0f) TransformOrigin(1f, 0.5f) else TransformOrigin(0f, 0.5f)
            rotationY = -65f * pageOffset.coerceIn(-1f, 1f)
            alpha = 0.35f + 0.65f * (1f - absOff)
        }

        PageTransitionEffect.ZOOM_FADE -> {
            val scale = 0.85f + 0.15f * (1f - absOff)
            scaleX = scale
            scaleY = scale
            alpha = 1f - absOff * 0.75f
        }

        PageTransitionEffect.ACCORDION -> {
            transformOrigin = if (pageOffset < 0f) TransformOrigin(0f, 0.5f) else TransformOrigin(1f, 0.5f)
            scaleX = (1f - absOff).coerceAtLeast(0.02f)
            alpha = 0.40f + 0.60f * (1f - absOff)
        }
    }
}
