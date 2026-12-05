package com.nour.launcher.feature.home

import android.app.ActivityManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nour.launcher.core.ui.FramelessAppIcon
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
import com.nour.launcher.core.system.HardwareControlBridge
import com.nour.launcher.core.system.HardwareControlState
import com.nour.launcher.core.system.LauncherAppWidgetController
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.feature.controlcenter.ControlCenterOverlay
import com.nour.launcher.feature.controlcenter.FloatingVolumeKnobHud
import com.nour.launcher.feature.endpage.EndPageEP
import com.nour.launcher.feature.multicenter.MultiCenterOverlay
import com.nour.launcher.feature.prehome.PreHome00Page
import com.nour.launcher.feature.search.AppDrawerOverlay
import com.nour.launcher.feature.search.LauncherAppSearchIndex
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
fun LauncherRootScreen(
    settings: LauncherSettingsState,
    apps: List<AppInfo>,
    homeItems: List<WorkspaceItemEntity>,
    dockItems: List<WorkspaceItemEntity>,
    preHomeWidgets: List<WorkspaceItemEntity>,
    speed: NetworkSpeedSample,
    monthlyUsage: MonthlyDataUsage,
    hwState: HardwareControlState,
    mediaState: MediaPlaybackState,
    recentApps: List<RecentAppCard>,
    controlCenterVisible: Boolean,
    searchVisible: Boolean,
    drawerVisible: Boolean,
    volumeHudVisible: Boolean,
    multiCenterVisible: Boolean,
    homePressTick: Int,
    widgetController: LauncherAppWidgetController,
    hwBridge: HardwareControlBridge,
    onLaunchApp: (AppInfo) -> Unit,
    onResumePackage: (String) -> Unit,
    onPlaceAppOnHome: (app: AppInfo, homePageIndex: Int, cellX: Int, cellY: Int) -> Unit,
    onBatchAddAppsToHome: (apps: List<AppInfo>, homePageIndex: Int) -> Unit,
    onPlaceAppInDock: (app: AppInfo) -> Unit,
    onMoveHomeItem: (item: WorkspaceItemEntity, homePageIndex: Int, cellX: Int, cellY: Int) -> Unit,
    onMoveItemToDock: (item: WorkspaceItemEntity) -> Unit,
    onRemoveHomeItem: (WorkspaceItemEntity) -> Unit,
    onAddHomePage: () -> Unit,
    onRemoveLastHomePage: () -> Unit,
    onGestureAction: (GestureAction, suspend (Int) -> Unit) -> Unit,
    onRequestAddWidget: (AppWidgetProviderInfo) -> Unit,
    onRemoveWidget: (WorkspaceItemEntity) -> Unit,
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
    onCleanRam: () -> Unit,
    ramRefreshTick: Int
) {
    val plate = LocalNourColorPlate.current
    val scope = rememberCoroutineScope()
    val homePageCount = settings.homePageCount.coerceIn(1, 9)
    val epVisualPage = homePageCount + 1
    val totalPages = homePageCount + 2 // Page 0 = 00, Pages 1..homePageCount = Home, Last = EP
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { totalPages })
    val appsByKey = remember(apps) { apps.associateBy { it.key } }
    val searchIndex = remember(apps) { LauncherAppSearchIndex(apps) }
    val homeItemsByPage = remember(homeItems) { homeItems.groupBy { it.pageIndex } }
    var pendingDropApp by remember { mutableStateOf<AppInfo?>(null) }
    var movingHomeItem by remember { mutableStateOf<WorkspaceItemEntity?>(null) }
    var activeDragApp by remember { mutableStateOf<AppInfo?>(null) }
    var activeDragEntity by remember { mutableStateOf<WorkspaceItemEntity?>(null) }
    var dragScreenPos by remember { mutableStateOf(Offset.Zero) }
    var dragStartScreenPos by remember { mutableStateOf(Offset.Zero) }
    var dragMovedDistance by remember { mutableStateOf(0f) }
    var homeCanvasBounds by remember { mutableStateOf(Rect.Zero) }
    var rootWidthPx by remember { mutableStateOf(1080f) }

    // Frameless transparent 3-word popup state (Remove · Uninstall · Relocate)
    var popupApp by remember { mutableStateOf<AppInfo?>(null) }
    var popupEntity by remember { mutableStateOf<WorkspaceItemEntity?>(null) }
    var popupPos by remember { mutableStateOf(Offset.Zero) }

    val isDraggingIcon = activeDragApp != null
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rootContext = LocalContext.current

    // 2x faster snappy 90 FPS page animation specs
    val pageScrollSpec = remember(settings.transitionDurationMs) {
        tween<Float>(
            durationMillis = settings.transitionDurationMs.coerceIn(90, 400),
            easing = FastOutSlowInEasing
        )
    }

    // Edge-switching while holding a caught icon: drag to left/right edge to smoothly flip pages!
    val edgeThresholdPx = with(density) { 54.dp.toPx() }
    val isAtLeftEdge = isDraggingIcon && dragScreenPos.x < edgeThresholdPx && pagerState.currentPage > 1
    val isAtRightEdge = isDraggingIcon && dragScreenPos.x > (rootWidthPx - edgeThresholdPx) && pagerState.currentPage in 1 until homePageCount
    LaunchedEffect(isAtLeftEdge, isAtRightEdge, pagerState.currentPage) {
        if (isAtLeftEdge) {
            delay(420L)
            val target = (pagerState.currentPage - 1).coerceAtLeast(1)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            pagerState.animateScrollToPage(target, animationSpec = pageScrollSpec)
        } else if (isAtRightEdge) {
            delay(420L)
            val target = (pagerState.currentPage + 1).coerceAtMost(homePageCount)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            pagerState.animateScrollToPage(target, animationSpec = pageScrollSpec)
        }
    }

    fun finishRootDrag(didDrag: Boolean) {
        val draggedApp = activeDragApp
        val draggedEnt = activeDragEntity
        val dropPos = dragScreenPos
        activeDragApp = null
        activeDragEntity = null

        if (draggedApp == null) return

        android.util.Log.d("NourDrag", "FINISH didDrag=$didDrag app=${draggedApp.label} page=${pagerState.currentPage} dropPos=$dropPos bounds=$homeCanvasBounds")
        if (!didDrag) {
            // Held 0.5s & released without dragging -> show transparent 3-word popup (Remove / Uninstall / Relocate)
            popupApp = draggedApp
            popupEntity = draggedEnt
            popupPos = dropPos
            return
        }

        // Dropped after dragging -> place at exact free pixel on CURRENT Home page (or Dock if dropped below canvas)
        if (pagerState.currentPage in 1..homePageCount) {
            val homeIdx = pagerState.currentPage - 1
            val bounds = homeCanvasBounds
            if (bounds.height > 10f && dropPos.y > bounds.bottom) {
                if (draggedEnt != null) onMoveItemToDock(draggedEnt) else onPlaceAppInDock(draggedApp)
            } else if (bounds.width > 10f && bounds.height > 10f) {
                val slotW = (settings.iconWidthPx + 48).toFloat().coerceAtLeast(120f)
                val slotH = (settings.iconHeightPx + 72).toFloat().coerceAtLeast(140f)
                val maxW = (bounds.width - slotW).coerceAtLeast(1f)
                val maxH = (bounds.height - slotH).coerceAtLeast(1f)
                val localX = (dropPos.x - bounds.left - slotW / 2f).coerceIn(0f, maxW)
                val localY = (dropPos.y - bounds.top - slotH / 2f).coerceIn(0f, maxH)
                val encX = encodeFreeCoord(localX, maxW)
                val encY = encodeFreeCoord(localY, maxH)
                if (draggedEnt != null) {
                    onMoveHomeItem(draggedEnt, homeIdx, encX, encY)
                } else {
                    onPlaceAppOnHome(draggedApp, homeIdx, encX, encY)
                }
            }
        }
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
            pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec)
        }
    }

    val launcherGesturesBlocked = controlCenterVisible || searchVisible || drawerVisible ||
        isDraggingIcon || movingHomeItem != null || pendingDropApp != null || popupApp != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { rootWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .launcherGestures(
                fastControlPullEnabled = !launcherGesturesBlocked && !multiCenterVisible &&
                    settings.gestureBindings[GestureTrigger.TOP_RIGHT_SWIPE_DOWN] == GestureAction.OPEN_CONTROL_CENTER,
                fastNotificationsPullEnabled = !launcherGesturesBlocked && !multiCenterVisible &&
                    settings.gestureBindings[GestureTrigger.TOP_LEFT_SWIPE_DOWN] == GestureAction.EXPAND_NOTIFICATIONS,
                fastMultiCenterSwipeEnabled = !launcherGesturesBlocked && !multiCenterVisible &&
                    pagerState.currentPage in 1..homePageCount &&
                    settings.gestureBindings[GestureTrigger.SWIPE_UP] == GestureAction.OPEN_MULTI_CENTER
            ) { trigger ->
                // Pulling down while Multi Center is open always returns straight back to Desktop
                if (multiCenterVisible) {
                    if (trigger == GestureTrigger.SWIPE_DOWN || trigger == GestureTrigger.TOP_RIGHT_SWIPE_DOWN) {
                        onCloseMultiCenter()
                        if (pagerState.currentPage !in 1..homePageCount) {
                            scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
                        }
                    }
                    return@launcherGestures
                }
                if (launcherGesturesBlocked) return@launcherGestures
                // 1-finger Center Swipe Up / Down only trigger on Home Pages so 00 Page & EP scroll freely;
                // Left-Side (Notifications) & Right-Side (Control Center) work on EVERY page!
                val isHomePage = pagerState.currentPage in 1..homePageCount
                if (!isHomePage && (trigger == GestureTrigger.SWIPE_UP || trigger == GestureTrigger.SWIPE_DOWN)) {
                    return@launcherGestures
                }
                val action = settings.gestureBindings[trigger] ?: GestureAction.NONE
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.End
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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

            // 3-Zone HorizontalPager with 2x faster 90 FPS GPU-accelerated transitions
            // (Keep userScrollEnabled = true so toggling mid-gesture never cancels active icon drag!)
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                flingBehavior = fastFlingBehavior,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds()
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .applyPageTransition(settings.pageTransition) {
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
                            onRequestAddWidget = onRequestAddWidget,
                            onRemoveWidget = onRemoveWidget,
                            onRequestUsagePermission = onRequestUsagePermission
                        )

                        page == epVisualPage -> EndPageEP(
                            apps = apps,
                            settings = settings,
                            onLaunchApp = onLaunchApp,
                            onDragAppToHome = { appToAdd ->
                                movingHomeItem = null
                                pendingDropApp = appToAdd
                                scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
                            },
                            onStartRootDragFromEp = { appToDrag, startPos ->
                                popupApp = null
                                popupEntity = null
                                activeDragEntity = null
                                activeDragApp = appToDrag
                                dragScreenPos = startPos
                                dragStartScreenPos = startPos
                                dragMovedDistance = 0f
                            },
                            onUpdateRootDragFromEp = { delta ->
                                dragScreenPos += delta
                            },
                            onEndRootDragFromEp = { didDrag ->
                                finishRootDrag(didDrag)
                            },
                            onBatchAddAppsToHome = { selectedApps ->
                                onBatchAddAppsToHome(selectedApps, 0)
                                scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
                            }
                        )

                        else -> {
                            val homeIdx = page - 1
                            HomeGridPage(
                                pageIndex = homeIdx,
                                itemsOnPage = homeItemsByPage[homeIdx].orEmpty(),
                                dockEntities = dockItems,
                                appsByKey = appsByKey,
                                settings = settings,
                                speed = speed,
                                pendingDropApp = pendingDropApp,
                                movingHomeItem = movingHomeItem,
                                onDropOnCell = { cx, cy ->
                                    pendingDropApp?.let { appToAdd ->
                                        onPlaceAppOnHome(appToAdd, homeIdx, cx, cy)
                                        pendingDropApp = null
                                    }
                                    movingHomeItem?.let { itemToMove ->
                                        onMoveHomeItem(itemToMove, homeIdx, cx, cy)
                                        movingHomeItem = null
                                    }
                                },
                                onDropInDock = {
                                    pendingDropApp?.let { appToAdd ->
                                        onPlaceAppInDock(appToAdd)
                                        pendingDropApp = null
                                    }
                                    movingHomeItem?.let { itemToMove ->
                                        onMoveItemToDock(itemToMove)
                                        movingHomeItem = null
                                    }
                                },
                                onStartMoveHomeItem = { item ->
                                    pendingDropApp = null
                                    movingHomeItem = item
                                },
                                onRemoveHomeItem = onRemoveHomeItem,
                                onCancelDropMode = {
                                    pendingDropApp = null
                                    movingHomeItem = null
                                },
                                onLaunchApp = onLaunchApp,
                                onOpenAppDrawer = onOpenAppDrawer,
                                activeDragEntityId = activeDragEntity?.id,
                                isRootDragging = isDraggingIcon,
                                onCanvasBoundsChanged = { bounds ->
                                    if (bounds.width > 10f && bounds.height > 10f) {
                                        homeCanvasBounds = Rect(
                                            left = bounds.left.coerceIn(0f, 120f),
                                            top = bounds.top,
                                            right = bounds.left.coerceIn(0f, 120f) + bounds.width,
                                            bottom = bounds.bottom
                                        )
                                    }
                                },
                                onStartRootDrag = { entity, app, startPos ->
                                    popupApp = null
                                    popupEntity = null
                                    activeDragEntity = entity
                                    activeDragApp = app
                                    dragScreenPos = startPos
                                    dragStartScreenPos = startPos
                                    dragMovedDistance = 0f
                                },
                                onUpdateRootDrag = { delta ->
                                    dragScreenPos += delta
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

            // Workspace page indicator and multitasking handle.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp, top = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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

                // Bottom Floating Line Pill
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .height(5.dp)
                        .bottomFloatingLineMultiCenterTrigger(
                            enabled = !launcherGesturesBlocked && !multiCenterVisible,
                            onOpenMultiCenter = onOpenMultiCenter
                        )
                        .clickable(
                            enabled = !launcherGesturesBlocked && !multiCenterVisible,
                            onClickLabel = "Open multitasking",
                            onClick = onOpenMultiCenter
                        )
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.55f))
                )
            }
        }

        // Center Dock App Drawer (Instant-Focus Search + Most Recent + All Apps)
        AppDrawerOverlay(
            visible = drawerVisible,
            searchIndex = searchIndex,
            recentApps = recentApps,
            settings = settings,
            onLaunchApp = onLaunchApp,
            onDragAppToHome = { appToAdd ->
                movingHomeItem = null
                pendingDropApp = appToAdd
                if (pagerState.currentPage !in 1..homePageCount) {
                    scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
                }
            },
            onDismiss = onDismissAppDrawer
        )

        // Swipe-Down Universal Search Overlay
        UniversalSearchOverlay(
            visible = searchVisible,
            searchIndex = searchIndex,
            settings = settings,
            onLaunchApp = onLaunchApp,
            onDragAppToHome = { appToAdd ->
                movingHomeItem = null
                pendingDropApp = appToAdd
                if (pagerState.currentPage !in 1..homePageCount) {
                    scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
                }
            },
            onDismiss = onDismissSearch
        )

        // Control Center Drop-Down Overlay (Concept C + Concept A Playback)
        ControlCenterOverlay(
            visible = controlCenterVisible,
            hwState = hwState,
            mediaState = mediaState,
            bridge = hwBridge,
            onRefreshHwState = onRefreshHwState,
            onCycleColorPlate = onCycleColorPlate,
            onDismiss = onDismissControlCenter
        )

        // Floating Hardware Volume Knob HUD (2s Auto-Dismiss + Mute & Vibrate)
        FloatingVolumeKnobHud(
            visible = volumeHudVisible,
            hwState = hwState,
            onVolumeChange = onVolumeHudChange,
            onDragStateChange = onVolumeHudDragChange,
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
            onClose = {
                onCloseMultiCenter()
                if (pagerState.currentPage !in 1..homePageCount) {
                    scope.launch { pagerState.animateScrollToPage(1, animationSpec = pageScrollSpec) }
                }
            }
        )

        // Floating Caught Icon Ghost (follows finger across pages & edges)
        activeDragApp?.let { dragged ->
            val cleanClassic = settings.homeStylePreset == HomeStylePreset.CLEAN_CLASSIC
            val squareSize = minOf(settings.iconWidthPx, settings.iconHeightPx)
            val halfW = (if (cleanClassic) squareSize else settings.iconWidthPx) / 2f
            val halfH = (if (cleanClassic) squareSize else settings.iconHeightPx) / 2f
            Box(
                modifier = Modifier
                    .zIndex(100f)
                    .offset {
                        IntOffset(
                            (dragScreenPos.x - halfW).roundToInt(),
                            (dragScreenPos.y - halfH).roundToInt()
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
                            val pkg = targetApp.packageName
                            popupApp = null
                            popupEntity = null
                            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { rootContext.startActivity(intent) }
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

private fun Modifier.applyPageTransition(
    effect: PageTransitionEffect,
    offsetProvider: () -> Float
): Modifier = this.graphicsLayer {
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
