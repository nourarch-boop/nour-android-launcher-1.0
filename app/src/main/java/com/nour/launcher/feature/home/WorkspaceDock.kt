package com.nour.launcher.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nour.launcher.core.data.DOCK_GROUP_ITEM
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.DockStyle
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val DockGlass = Color(0xFF151B26)
private val DockGold = Color(0xFFFBBF24)

private data class DockSlot(
    val item: WorkspaceItemEntity,
    val app: AppInfo?,
    val members: List<AppInfo>
)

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
    onAppMenu: (WorkspaceItemEntity, AppInfo, Offset) -> Unit,
    onOpenGroup: (Long, Offset) -> Unit,
    onReorder: (Long, Long) -> Unit,
    onGroup: (Long, Long) -> Unit
) {
    val plate = LocalNourColorPlate.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val slots = remember(items, appsByKey) {
        val members = items.filter { it.dockGroupId != null }.groupBy { it.dockGroupId }
        items.filter { it.dockGroupId == null }.mapNotNull { item ->
            val app = appsByKey[item.componentKey]
            val groupApps = members[item.id].orEmpty().mapNotNull { appsByKey[it.componentKey] }
            if (app != null || item.type == DOCK_GROUP_ITEM) DockSlot(item, app, groupApps) else null
        }
    }
    val scrollState = rememberScrollState()
    var previousCount by remember { mutableIntStateOf(slots.size) }
    var rowLeft by remember { mutableFloatStateOf(0f) }
    var rowRight by remember { mutableFloatStateOf(0f) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var pointerX by remember { mutableFloatStateOf(0f) }
    var groupTarget by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(draggingId) {
        if (draggingId == null) return@LaunchedEffect
        val edge = with(density) { 16.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val amount = when {
                pointerX < rowLeft + edge -> -edge / 4f
                pointerX > rowRight - edge -> edge / 4f
                else -> 0f
            }
            if (amount != 0f) scrollState.scrollBy(amount)
        }
    }
    LaunchedEffect(slots.size) {
        val added = slots.size > previousCount
        previousCount = slots.size
        if (added) {
            withFrameNanos { }
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    val shelf = when (settings.dockStyle) {
        DockStyle.TRANSPARENT -> DockGlass.copy(alpha = .76f)
        DockStyle.FROSTED_GLASS -> plate.smokedSurface
        DockStyle.PILL -> plate.smokedSurfaceHigh
        DockStyle.SOLID -> Color(0xEE10161A)
    }
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = shelf,
        border = BorderStroke(
            if (isDropTarget || isPlacing) 2.dp else 1.2.dp,
            if (isDropTarget || isPlacing) plate.seed else Color.White.copy(alpha = .24f)
        ),
        shadowElevation = 14.dp,
        modifier = Modifier
            .padding(horizontal = 18.dp, vertical = 7.dp)
            .fillMaxWidth()
            .height(65.dp)
            .onGloballyPositioned { onBoundsChanged(it.boundsInWindow()) }
    ) {
        Row(
            modifier = Modifier
                .clickable(enabled = isPlacing, onClickLabel = "Place app in Dock", onClick = onPlacePending)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val drawerSize = with(density) { 39.dp.roundToPx() }
            AppDrawerLauncherIcon(
                widthPx = drawerSize,
                heightPx = drawerSize,
                onClick = if (isPlacing) onPlacePending else onOpenDrawer
            )
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp)
                    .onGloballyPositioned {
                        val bounds = it.boundsInWindow()
                        rowLeft = bounds.left
                        rowRight = bounds.right
                    },
                contentAlignment = Alignment.Center
            ) {
                val slotWidth = (maxWidth / settings.dockCount.coerceIn(1, 7)).coerceAtLeast(36.dp)
                val maxIconPx = with(density) { (slotWidth - 8.dp).coerceAtMost(46.dp).roundToPx() }
                val slotPx = with(density) { slotWidth.roundToPx().coerceAtLeast(1) }
                val slotIds = remember(slots) { slots.map { it.item.id } }
                val dragPosition by remember(slotPx, scrollState) {
                    derivedStateOf { (pointerX - rowLeft + scrollState.value) / slotPx }
                }
                val destination = dragPosition.toInt().coerceIn(0, slots.lastIndex.coerceAtLeast(0))
                val sourceIndex = slotIds.indexOf(draggingId)
                val hover = slots.getOrNull(destination)?.item?.id?.takeIf {
                    sourceIndex >= 0 && slots[sourceIndex].app != null && sourceIndex != destination &&
                        abs(dragPosition - destination - .5f) < .28f
                }
                LaunchedEffect(hover) {
                    groupTarget = null
                    if (hover != null) {
                        delay(550)
                        groupTarget = hover
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                if (slots.isEmpty()) {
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
                    Row(
                        modifier = Modifier.fillMaxSize().horizontalScroll(scrollState, enabled = draggingId == null),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        slots.forEachIndexed { index, slot ->
                            key(slot.item.id) {
                                val id = slot.item.id
                                var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                                val dragFinish by rememberUpdatedState<(Boolean, Offset) -> Unit> { didDrag, position ->
                                    if (didDrag) {
                                        val targetId = slotIds.getOrNull(destination)
                                        if (targetId != null && targetId != id) {
                                            if (targetId == hover && targetId == groupTarget) onGroup(id, targetId)
                                            else onReorder(id, targetId)
                                        }
                                    } else {
                                        slot.app?.let { onAppMenu(slot.item, it, position) }
                                    }
                                }
                                val grouping = hover == id
                                val groupArmed = grouping && groupTarget == id
                                Box(
                                    modifier = Modifier.size(slotWidth, 58.dp).zIndex(if (draggingId == id) 1f else 0f)
                                        .onGloballyPositioned { coordinates = it }
                                        .pointerInput(id, isPlacing) {
                                            if (isPlacing) return@pointerInput
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                                                val origin = coordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                                                val center = origin.boundsInWindow().center
                                                val initial = origin.localToWindow(held.position)
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                var didDrag = false
                                                try {
                                                    while (true) {
                                                        val change = awaitPointerEvent(PointerEventPass.Initial)
                                                            .changes.firstOrNull { it.id == down.id } ?: break
                                                        if (change.isConsumed) break
                                                        val point = origin.localToWindow(change.position)
                                                        if (abs(point.x - initial.x) > viewConfiguration.touchSlop) {
                                                            didDrag = true
                                                            draggingId = id
                                                        }
                                                        if (didDrag) pointerX = point.x
                                                        change.consume()
                                                        if (!change.pressed) {
                                                            dragFinish(didDrag, center)
                                                            break
                                                        }
                                                    }
                                                } finally {
                                                    if (draggingId == id) draggingId = null
                                                    groupTarget = null
                                                }
                                            }
                                        }
                                        .then(
                                            if (slot.app == null) Modifier.semantics {
                                                contentDescription = "Dock group, ${slot.members.size} apps"
                                            } else Modifier
                                        )
                                        .clickable(role = Role.Button) {
                                            when {
                                                isPlacing -> onPlacePending()
                                                slot.app != null -> onLaunchApp(slot.app)
                                                else -> coordinates?.takeIf { it.isAttached }?.let {
                                                    onOpenGroup(id, it.boundsInWindow().center)
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (sourceIndex >= 0 && index == destination && index != sourceIndex && !grouping) {
                                        Box(
                                            Modifier.align(if (index < sourceIndex) Alignment.CenterStart else Alignment.CenterEnd)
                                                .size(width = 2.dp, height = 26.dp)
                                                .background(plate.seed, RoundedCornerShape(50))
                                        )
                                    }
                                    Box(
                                        Modifier.graphicsLayer {
                                            val dragging = draggingId == id
                                            translationX = if (dragging) {
                                                val layout = coordinates
                                                val centerX = layout?.takeIf { it.isAttached }?.let {
                                                    it.localToWindow(Offset(it.size.width / 2f, 0f)).x
                                                }
                                                pointerX - (centerX ?: pointerX)
                                            } else 0f
                                            translationY = if (dragging) -9.dp.toPx() else 0f
                                            alpha = if (dragging) .50f else 1f
                                        }.then(
                                            if (!grouping) Modifier else Modifier.border(
                                                if (groupArmed) 2.dp else 1.dp,
                                                DockGold.copy(alpha = if (groupArmed) 1f else .55f),
                                                RoundedCornerShape(14.dp)
                                            )
                                        ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (slot.app == null) DockGroupBadge(slot.members, settings)
                                        else DockAppIcon(slot.app, settings, maxIconPx, slot.app.label)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            IconButton(onClick = if (isPlacing) onPlacePending else onAddApp, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = if (isPlacing) "Place app in Dock" else "Add app to Dock",
                    tint = if (isPlacing || isDropTarget) plate.seed else Color.White
                )
            }
        }
    }
}

@Composable
private fun DockGroupBadge(apps: List<AppInfo>, settings: LauncherSettingsState) {
    val size = with(LocalDensity.current) { 12.dp.roundToPx() }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = .12f),
        border = BorderStroke(1.dp, DockGold.copy(alpha = .65f))
    ) {
        Column(
            Modifier.size(36.dp).padding(4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            apps.take(4).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { DockAppIcon(it, settings, size, description = null) }
                }
            }
        }
    }
}

@Composable
internal fun DockGroupOverlay(
    visible: Boolean,
    anchor: Offset,
    entries: List<Pair<WorkspaceItemEntity, AppInfo>>,
    settings: LauncherSettingsState,
    onDismiss: () -> Unit,
    onLaunch: (AppInfo) -> Unit,
    onUngroup: (WorkspaceItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 3 } + scaleIn(initialScale = .78f),
        exit = fadeOut() + slideOutVertically { it / 3 } + scaleOut(targetScale = .78f),
        modifier = modifier
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Box(
                Modifier.matchParentSize().background(Color.Black.copy(alpha = .24f)).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close dock group",
                    onClick = onDismiss
                )
            )
            val width = minOf(224.dp, maxWidth - 38.dp)
            val density = LocalDensity.current
            val anchorX = with(density) { anchor.x.toDp() }
            val anchorY = with(density) { anchor.y.toDp() }
            val left = (anchorX - width / 2).coerceIn(12.dp, maxOf(12.dp, maxWidth - width - 26.dp))
            val bottom = (maxHeight - anchorY + 34.dp).coerceIn(44.dp, maxOf(44.dp, maxHeight - 90.dp))
            val iconSize = with(density) { 28.dp.roundToPx() }
            LazyColumn(
                modifier = Modifier.align(Alignment.BottomStart).offset(x = left)
                    .padding(bottom = bottom)
                    .heightIn(max = (maxHeight - bottom - 30.dp).coerceAtLeast(60.dp)).width(width),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                itemsIndexed(entries, key = { _, entry -> entry.first.id }) { index, (item, app) ->
                    val fraction = if (entries.size <= 1) .5f else index.toFloat() / (entries.size - 1)
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = DockGlass.copy(alpha = .86f),
                        border = BorderStroke(1.2.dp, DockGold.copy(alpha = .55f)),
                        shadowElevation = 12.dp,
                        modifier = Modifier.graphicsLayer {
                            translationX = (sin(fraction * PI).toFloat() * 34 - 8).dp.toPx()
                            rotationZ = cos(fraction * PI).toFloat() * -2.6f
                        }.width(width - 54.dp)
                    ) {
                        Row(
                            Modifier.padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                Modifier.weight(1f).clickable(role = Role.Button) { onLaunch(app) }
                                    .padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DockAppIcon(app, settings, iconSize, description = null)
                                Text(app.label, color = Color.White, fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onUngroup(item) }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Move ${app.label} out of group",
                                    tint = Color.White.copy(alpha = .78f), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockAppIcon(app: AppInfo, settings: LauncherSettingsState, pixels: Int, description: String?) {
    FramelessAppIcon(
        drawable = app.icon,
        contentDescription = description.orEmpty(),
        widthPx = minOf(settings.iconWidthPx, pixels),
        heightPx = minOf(settings.iconHeightPx, pixels),
        iconShape = settings.iconShape,
        homeStyle = settings.homeStylePreset,
        accentColor = LocalNourColorPlate.current.seed
    )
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
