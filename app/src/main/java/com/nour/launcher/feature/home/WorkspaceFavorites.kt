package com.nour.launcher.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.feature.search.LauncherAppSearchIndex
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val MAX_FAVORITES = 8
internal val FavoritesShortcutSize = 84.dp

private fun orbitPosition(index: Int, count: Int, radiusPx: Float): Offset {
    val angle = -PI / 2 + 2 * PI * index / count
    return Offset((cos(angle) * radiusPx).toFloat(), (sin(angle) * radiusPx).toFloat())
}

private val wallpaperShadow = Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, 1.5f), 5f)

@Composable
internal fun FavoritesShortcut(
    apps: List<AppInfo>,
    settings: LauncherSettingsState,
    folder: WorkspaceItemEntity?,
    moving: Boolean,
    moveCallbacks: WorkspaceMoveCallbacks,
    onOpen: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val item by rememberUpdatedState(folder)
    val movement by rememberUpdatedState(moveCallbacks)
    val haptic = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }
    val hubAlpha by rememberHubAlpha(interactions, canFade = !moving, idleAlpha = if (apps.isEmpty()) .25f else 0f)

    FavoritesRing(
        apps, settings,
        modifier = modifier
            .onGloballyPositioned { coordinates = it }
            .alpha(if (moving) 0f else 1f)
            .pointerInput(folder?.id) {
                awaitEachGesture {
                    val target = item ?: return@awaitEachGesture
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    val origin = coordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                    val point = origin.localToWindow(held.position)
                    val size = Size(origin.size.width.toFloat(), origin.size.height.toFloat())
                    held.consume()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    movement.start(WorkspaceDrag(target, size, held.position, image = null), point)
                    var released = false
                    var maxDistance = 0f
                    var previous = point
                    try {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial)
                                .changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            val current = coordinates?.takeIf { it.isAttached }?.localToWindow(change.position)
                            if (current != null && current.x.isFinite() && current.y.isFinite()) {
                                movement.moveBy(current - previous)
                                previous = current
                                maxDistance = maxOf(maxDistance, (current - point).getDistance())
                            }
                            change.consume()
                            if (!change.pressed) {
                                released = true
                                break
                            }
                        }
                    } finally {
                        movement.finish(released && maxDistance >= viewConfiguration.touchSlop)
                    }
                }
            }
            .semantics { contentDescription = "Favorites" }
            .clickable(
                interactionSource = interactions,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open Favorites"
            ) {
                val source = coordinates?.takeIf { it.isAttached }
                if (source != null) onOpen(source.windowCenter())
            },
        hubAlpha = { hubAlpha }
    )
}

@Composable
internal fun FavoritesRing(
    apps: List<AppInfo>,
    settings: LauncherSettingsState,
    modifier: Modifier = Modifier,
    hubAlpha: () -> Float = { 1f }
) {
    val density = LocalDensity.current
    val radius = with(density) { 29.dp.toPx() }
    Box(
        modifier.size(FavoritesShortcutSize),
        contentAlignment = Alignment.Center
    ) {
        apps.forEachIndexed { index, app ->
            Box(
                Modifier.offset {
                    val position = orbitPosition(index, apps.size, radius)
                    IntOffset(position.x.roundToInt(), position.y.roundToInt())
                },
                contentAlignment = Alignment.Center
            ) {
                FavoriteAppIcon(app, settings, 17.dp, contentDescription = "")
            }
        }
        FavoritesHub(size = 35.dp, modifier = Modifier.graphicsLayer { alpha = hubAlpha() })
    }
}

private fun LayoutCoordinates.windowCenter() = localToWindow(Offset(size.width / 2f, size.height / 2f))

@Composable
internal fun FavoritesOverlay(
    anchor: Offset,
    entries: List<Pair<WorkspaceItemEntity, AppInfo>>,
    searchIndex: LauncherAppSearchIndex,
    settings: LauncherSettingsState,
    onAdd: (AppInfo) -> Unit,
    onRemove: (WorkspaceItemEntity) -> Unit,
    onUninstall: (AppInfo) -> Unit,
    onLaunch: (AppInfo) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    val density = LocalDensity.current
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var showingPicker by remember { mutableStateOf(false) }
    val selected = entries.firstOrNull { it.first.id == selectedId }

    val travelDuration = 360
    val revealDuration = 500
    val openDuration = travelDuration + revealDuration
    val travelShare = travelDuration.toFloat() / openDuration
    var progress by remember { mutableFloatStateOf(0f) }
    val onClosed by rememberUpdatedState(onClose)
    var orbitCenter by remember { mutableStateOf<Offset?>(null) }
    var closing by remember { mutableStateOf(false) }
    var touchingOverlay by remember { mutableStateOf(false) }
    val controlsEnabled by remember { derivedStateOf { progress >= 1f && !closing } }
    val revealStarted by remember { derivedStateOf { progress > travelShare } }
    val favoriteApps = remember(entries) { entries.map { it.second } }
    val hubInteractions = remember { MutableInteractionSource() }
    val hubAlpha by rememberHubAlpha(hubInteractions, canFade = controlsEnabled, idleAlpha = 0f)
    fun collapse() { closing = true }

    suspend fun moveProgressTo(target: Float, durationMs: Int) {
        val start = progress
        val duration = durationMs * 1_000_000L
        var lastFrame = withFrameNanos { it }
        var elapsed = 0L
        while (elapsed < duration) {
            val now = withFrameNanos { it }
            // Keep the ring moving between drawn frames even if the first layout stalls.
            elapsed = (elapsed + (now - lastFrame).coerceIn(0L, 40_000_000L)).coerceAtMost(duration)
            lastFrame = now
            progress = start + (target - start) * (elapsed.toFloat() / duration)
        }
        progress = target
    }

    LaunchedEffect(orbitCenter != null, closing) {
        if (orbitCenter == null) return@LaunchedEffect
        if (closing) {
            val duration = (440 * progress).roundToInt()
            if (duration > 0) moveProgressTo(0f, duration)
            onClosed()
        } else {
            moveProgressTo(1f, openDuration)
        }
    }

    LaunchedEffect(controlsEnabled, touchingOverlay, showingPicker, selectedId) {
        if (controlsEnabled && !touchingOverlay && !showingPicker) {
            delay(4_000)
            collapse()
        }
    }

    fun revealProgress() = ((progress - travelShare) / (1f - travelShare)).coerceIn(0f, 1f)

    BackHandler(enabled = !showingPicker, onBack = ::collapse)

    Box(
        Modifier.fillMaxSize().then(modifier).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touchingOverlay = true
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                    } while (event.changes.any { it.pressed })
                } finally {
                    touchingOverlay = false
                }
            }
        }
    ) {
        Box(
            Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "Close Favorites",
                onClick = ::collapse
            )
        )
        BoxWithConstraints(
            Modifier.align(Alignment.Center).statusBarsPadding().navigationBarsPadding().padding(12.dp)
        ) {
            val orbitSize = minOf(290.dp, maxWidth, (maxHeight - 105.dp).coerceAtLeast(134.dp))
            val outerRadius = with(density) { (orbitSize * .34f).toPx() }
            val innerRadius = with(density) { 29.dp.toPx() }
            val iconSize = (orbitSize * .17f).coerceIn(27.dp, 49.dp)
            val tileWidth = (orbitSize * .24f).coerceIn(44.dp, 71.dp)

            Column(
                Modifier.widthIn(max = 352.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(orbitSize).onGloballyPositioned { orbitCenter = it.windowCenter() }
                ) {
                    Box(
                        Modifier.matchParentSize().graphicsLayer {
                            val center = orbitCenter
                            if (center == null) {
                                alpha = 0f
                            } else {
                                val travel = FastOutSlowInEasing.transform((progress / travelShare).coerceIn(0f, 1f))
                                val distance = anchor - center
                                translationX = distance.x * (1f - travel)
                                translationY = distance.y * (1f - travel)
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!revealStarted) {
                            FavoritesRing(
                                favoriteApps, settings,
                                Modifier.clickable(role = Role.Button, onClickLabel = "Collapse Favorites", onClick = ::collapse)
                            )
                            return@Box
                        }
                        Canvas(Modifier.matchParentSize()) {
                            val outlineWidth = 4.dp.toPx()
                            val diameter = (size.minDimension - outlineWidth).coerceAtLeast(0f)
                            val bounds = Size(diameter, diameter)
                            val topLeft = center - Offset(diameter / 2f, diameter / 2f)
                            val sweep = 360f * revealProgress()
                            drawArc(
                                color = plate.seed.copy(alpha = .05f),
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = true,
                                topLeft = topLeft,
                                size = bounds
                            )
                            drawArc(
                                color = plate.seed,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = bounds,
                                style = Stroke(width = outlineWidth, cap = StrokeCap.Round)
                            )
                        }
                        entries.forEachIndexed { index, (item, app) ->
                            val expanded = orbitPosition(index, entries.size, outerRadius)
                            val collapsed = orbitPosition(index, entries.size, innerRadius)
                            val delay = if (entries.size < 2) 0f else .52f * index / (entries.size - 1)
                            val duration = if (entries.size < 2) 1f else .48f
                            val isSelected = selectedId == item.id

                            Column(
                                modifier = Modifier
                                    .width(tileWidth)
                                    .graphicsLayer {
                                        val fraction = FastOutSlowInEasing.transform(((revealProgress() - delay) / duration).coerceIn(0f, 1f))
                                        translationX = collapsed.x + (expanded.x - collapsed.x) * fraction
                                        translationY = collapsed.y + (expanded.y - collapsed.y) * fraction
                                        val closedScale = 17.dp / iconSize
                                        scaleX = closedScale + (1f - closedScale) * fraction
                                        scaleY = scaleX
                                    }
                                    .clip(RoundedCornerShape(12.dp))
                                    .semantics { this.selected = isSelected }
                                    .clickable(
                                        enabled = controlsEnabled,
                                        role = Role.Button,
                                        onClickLabel = if (isSelected) "Open ${app.label}" else "Select ${app.label}"
                                    ) {
                                        if (isSelected) {
                                            onClose()
                                            onLaunch(app)
                                        } else {
                                            selectedId = item.id
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    Modifier
                                        .border(if (isSelected) 2.dp else 0.dp, if (isSelected) plate.seed else Color.Transparent,
                                            RoundedCornerShape(12.dp))
                                        .padding(3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FavoriteAppIcon(app, settings, iconSize, contentDescription = "")
                                }
                                Text(
                                    app.label,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = (((revealProgress() - delay) / duration - .55f) / .45f).coerceIn(0f, 1f)
                                    },
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    style = TextStyle(shadow = wallpaperShadow),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            Modifier.size(54.dp)
                                .clip(CircleShape)
                                .semantics { contentDescription = "Collapse Favorites" }
                                .clickable(
                                    interactionSource = hubInteractions,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = ::collapse
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            FavoritesHub(
                                size = 49.dp,
                                modifier = Modifier.graphicsLayer {
                                    val expansion = revealProgress()
                                    val closedScale = 35f / 49f
                                    scaleX = closedScale + (1f - closedScale) * expansion
                                    scaleY = scaleX
                                    alpha = hubAlpha
                                }
                            )
                        }
                    }
                }
                Text(
                    selected?.second?.label ?: "Favorites",
                    modifier = Modifier.graphicsLayer { alpha = revealProgress() },
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    style = TextStyle(shadow = wallpaperShadow),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.padding(top = 4.dp).graphicsLayer { alpha = revealProgress() },
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FavoritesAction("Add", Icons.Rounded.Add, plate.seed, entries.size < MAX_FAVORITES && controlsEnabled) {
                        showingPicker = true
                    }
                    FavoritesAction("Remove", Icons.Rounded.Remove, Color.White, selected != null && controlsEnabled) {
                        selected?.let { onRemove(it.first) }
                        selectedId = null
                    }
                    FavoritesAction("Uninstall", Icons.Rounded.DeleteOutline, Color(0xFFFFA3A3), selected != null && controlsEnabled) {
                        selected?.let { onUninstall(it.second) }
                    }
                }
                if (entries.size >= MAX_FAVORITES) {
                    Text(
                        "$MAX_FAVORITES favorites", modifier = Modifier.graphicsLayer { alpha = revealProgress() },
                        color = Color.White, fontSize = 11.sp, style = TextStyle(shadow = wallpaperShadow)
                    )
                }
            }
        }
    }

    if (showingPicker) {
        FavoriteAppPicker(
            searchIndex = searchIndex,
            favorites = entries.map { it.second.key }.toSet(),
            settings = settings,
            onDismiss = { showingPicker = false },
            onPick = { app ->
                showingPicker = false
                onAdd(app)
            }
        )
    }
}

@Composable
private fun rememberHubAlpha(
    interactions: MutableInteractionSource,
    canFade: Boolean,
    idleAlpha: Float
): State<Float> {
    val pressed by interactions.collectIsPressedAsState()
    var idle by remember { mutableStateOf(false) }
    LaunchedEffect(canFade, pressed) {
        idle = false
        if (canFade && !pressed) {
            delay(2_000)
            idle = true
        }
    }
    return animateFloatAsState(
        targetValue = if (idle && canFade && !pressed) idleAlpha else 1f,
        animationSpec = tween(if (idle) 300 else 120),
        label = "Favorites center opacity"
    )
}

@Composable
private fun FavoritesHub(size: Dp, modifier: Modifier = Modifier) {
    val plate = LocalNourColorPlate.current
    Box(
        Modifier.size(size).then(modifier).background(plate.seed, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF10221E), modifier = Modifier.size(size * .61f))
    }
}

@Composable
private fun FavoriteAppIcon(app: AppInfo, settings: LauncherSettingsState, size: Dp, contentDescription: String) {
    val plate = LocalNourColorPlate.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    FramelessAppIcon(
        drawable = app.icon,
        contentDescription = contentDescription,
        widthPx = pixels,
        heightPx = pixels,
        iconShape = settings.iconShape,
        homeStyle = settings.homeStylePreset,
        accentColor = plate.seed
    )
}

@Composable
private fun FavoritesAction(label: String, icon: ImageVector, color: Color, enabled: Boolean, onClick: () -> Unit) {
    val tint = color.copy(alpha = if (enabled) 1f else .46f)
    TextButton(onClick = onClick, enabled = enabled) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        Text(label, color = tint, modifier = Modifier.padding(start = 4.dp), style = TextStyle(shadow = wallpaperShadow))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoriteAppPicker(
    searchIndex: LauncherAppSearchIndex,
    favorites: Set<String>,
    settings: LauncherSettingsState,
    onDismiss: () -> Unit,
    onPick: (AppInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val available = remember(query, favorites, searchIndex) {
        searchIndex.search(query).filterNot { it.key in favorites }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF152028)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("Add to Favorites", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = query, onValueChange = { query = it }, placeholder = { Text("Search apps") },
                singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            LazyColumn(Modifier.heightIn(max = 330.dp)) {
                if (available.isEmpty()) item { Text("No apps found", color = Color.White) }
                items(available, key = { it.key }) { app ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(app) }.padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FavoriteAppIcon(app, settings, 36.dp, contentDescription = "")
                        Text(app.label, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
