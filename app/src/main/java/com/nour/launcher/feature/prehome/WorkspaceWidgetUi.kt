package com.nour.launcher.feature.prehome

import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.drawToBitmap
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.data.RAM_WIDGET_KEY
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.core.system.LauncherAppWidgetController
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.feature.home.WorkspaceDrag
import com.nour.launcher.feature.home.WorkspaceMoveCallbacks
import com.nour.launcher.feature.home.widgetWidthPercent
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
internal fun Modifier.addWidgetOnLongPress(onLongPress: () -> Unit): Modifier {
    val openPicker by rememberUpdatedState(onLongPress)
    val haptic = LocalHapticFeedback.current
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            if (down.isConsumed) return@awaitEachGesture

            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            held.consume()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            openPicker()
        }
    }
}

// The widget still receives normal taps. A held touch is claimed before the provider handles release.
private fun Modifier.revealWidgetControls(haptic: () -> Unit, reveal: () -> Unit): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val endedBeforeHold = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var holding = true
                while (holding) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                    holding = change != null && change.pressed && change.id == down.id &&
                        (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
                }
            }
            if (endedBeforeHold != null) return@awaitEachGesture
            haptic()
            reveal()
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            reveal()
        }
    }

internal fun maximumHomeWidgetHeight(screenHeightDp: Int): Int =
    (screenHeightDp * 0.36f).roundToInt().coerceIn(100, 320)

@Composable
internal fun WorkspaceWidgetCard(
    item: WorkspaceItemEntity,
    widgetController: LauncherAppWidgetController,
    onRemove: (WorkspaceItemEntity) -> Unit,
    onResize: (WorkspaceItemEntity, widthPercent: Int, heightDp: Int) -> Unit,
    speed: NetworkSpeedSample,
    modifier: Modifier = Modifier,
    maxHeightDp: Int = 480,
    positionForSize: ((widthPercent: Float, heightPx: Float) -> IntOffset)? = null,
    canResizeTo: (widthPercent: Float, heightPx: Float) -> Boolean = { _, _ -> true },
    moveCallbacks: WorkspaceMoveCallbacks? = null,
    moving: Boolean = false,
    onResizeDragChanged: (Boolean) -> Unit = {}
) {
    val builtIn = item.componentKey == RAM_WIDGET_KEY
    if (!builtIn && item.appWidgetId == null) return
    val widgetId = item.id
    val plate = LocalNourColorPlate.current
    val gripColors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val savedWidth = item.widgetWidthPercent
    val savedHeight = item.heightDp.coerceIn(72, maxHeightDp)
    val savedSize = Size(savedWidth.toFloat(), savedHeight.toFloat())
    var draftSize by remember(widgetId, savedSize) { mutableStateOf(savedSize) }
    var widgetCoordinates by remember(widgetId) { mutableStateOf<LayoutCoordinates?>(null) }
    var gripCoordinates by remember(widgetId) { mutableStateOf<LayoutCoordinates?>(null) }
    val latestItem by rememberUpdatedState(item)
    val latestMoveCallbacks by rememberUpdatedState(moveCallbacks)
    val resizeDragChanged by rememberUpdatedState(onResizeDragChanged)
    val latestCanResize by rememberUpdatedState(canResizeTo)
    var bodySize by remember(widgetId) { mutableStateOf(IntSize.Zero) }
    var resizing by remember(widgetId) { mutableStateOf(false) }
    var controlsVisible by remember(widgetId) { mutableStateOf(true) }
    var revealCount by remember(widgetId) { mutableIntStateOf(0) }

    fun revealControls() {
        controlsVisible = true
        revealCount++
    }

    LaunchedEffect(revealCount, resizing, moving) {
        if (!resizing && !moving && controlsVisible) {
            delay(2_000)
            controlsVisible = false
        }
    }
    val hostedWidget = remember(item.appWidgetId) { item.appWidgetId?.let(widgetController::getOrCreateView) }

    LaunchedEffect(hostedWidget, bodySize, density, resizing) {
        if (hostedWidget != null && bodySize.width > 0 && bodySize.height > 0) {
            if (resizing) delay(120)
            val widthDp = with(density) { bodySize.width.toDp().value }
            val heightDp = with(density) { bodySize.height.toDp().value }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                hostedWidget.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
            } else {
                @Suppress("DEPRECATION")
                hostedWidget.updateAppWidgetSize(
                    null, widthDp.roundToInt(), heightDp.roundToInt(), widthDp.roundToInt(), heightDp.roundToInt()
                )
            }
        }
    }

    fun changeSize(widthDelta: Float, heightDelta: Float) {
        val candidate = Size(
            width = (draftSize.width + widthDelta).coerceIn(40f, 100f),
            height = (draftSize.height + heightDelta).coerceIn(72f, maxHeightDp.toFloat())
        )
        if (latestCanResize(candidate.width, with(density) { candidate.height.dp.toPx() })) {
            draftSize = candidate
        }
    }

    fun cancelResize() {
        draftSize = savedSize
        resizing = false
    }

    BackHandler(enabled = resizing, onBack = ::cancelResize)

    BoxWithConstraints(
        modifier.fillMaxWidth(),
        contentAlignment = if (positionForSize == null) Alignment.TopCenter else Alignment.TopStart
    ) {
        val availableWidthPx = with(density) { maxWidth.toPx() }
        Box(
            Modifier
                .offset {
                    positionForSize?.invoke(draftSize.width, draftSize.height.dp.toPx()) ?: IntOffset.Zero
                }
                .fillMaxWidth(draftSize.width / 100f)
                .height(draftSize.height.dp)
                .onGloballyPositioned { widgetCoordinates = it }
                .alpha(if (moving) 0f else 1f)
                .then(
                    if (resizing) Modifier.border(2.dp, plate.seed, RoundedCornerShape(12.dp))
                    else Modifier
                )
        ) {
            val bodyModifier = Modifier.fillMaxSize().onSizeChanged { bodySize = it }
                    .semantics {
                        customActions = listOf(CustomAccessibilityAction("Show widget controls") {
                            revealControls()
                            true
                        })
                    }
                    .then(
                        if (resizing) Modifier
                        else Modifier.revealWidgetControls(
                            haptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                            reveal = ::revealControls
                        )
                    )
            if (builtIn) {
                RamWidget(item.id, speed, bodyModifier)
            } else {
                AndroidView(
                    factory = { context ->
                        (hostedWidget?.parent as? ViewGroup)?.removeView(hostedWidget)
                        hostedWidget ?: View(context)
                    },
                    modifier = bodyModifier
                )
            }
            if (resizing) {
                Box(
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .size(48.dp)
                        .semantics(mergeDescendants = true) {
                            customActions = listOf(
                                CustomAccessibilityAction("Widen widget") {
                                    changeSize(5f, 0f)
                                    true
                                },
                                CustomAccessibilityAction("Narrow widget") {
                                    changeSize(-5f, 0f)
                                    true
                                },
                                CustomAccessibilityAction("Make widget taller") {
                                    changeSize(0f, 16f)
                                    true
                                },
                                CustomAccessibilityAction("Make widget shorter") {
                                    changeSize(0f, -16f)
                                    true
                                }
                            )
                        }
                        .pointerInput(availableWidthPx, maxHeightDp) {
                            if (availableWidthPx <= 0f) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                resizeDragChanged(true)
                                try {
                                    drag(down.id) { change ->
                                        val delta = change.positionChange()
                                        val widthScale = if (positionForSize == null) 200f else 100f
                                        changeSize(delta.x * widthScale / availableWidthPx, delta.y.toDp().value)
                                        change.consume()
                                    }
                                } finally {
                                    resizeDragChanged(false)
                                }
                            }
                        },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Box(
                        Modifier.padding(4.dp).size(32.dp).background(gripColors.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.OpenInFull,
                            contentDescription = "Drag to resize widget",
                            tint = gripColors.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (moveCallbacks != null && !resizing && (controlsVisible || moving)) {
                Box(
                    modifier = Modifier.align(Alignment.TopStart)
                        .size(44.dp)
                        .onGloballyPositioned { gripCoordinates = it }
                        .pointerInput(widgetId) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val grip = gripCoordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                                val widget = widgetCoordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                                val callbacks = latestMoveCallbacks ?: return@awaitEachGesture
                                val start = grip.localToWindow(down.position)
                                val topLeft = widget.positionInWindow()
                                val size = Size(widget.size.width.toFloat(), widget.size.height.toFloat())
                                val image = hostedWidget?.takeIf { it.width > 0 && it.height > 0 }?.let { view ->
                                    runCatching { view.drawToBitmap().asImageBitmap() }.getOrNull()
                                }
                                down.consume()
                                callbacks.start(WorkspaceDrag(latestItem, size, start - topLeft, image), start)
                                var completed = false
                                var travel = Offset.Zero
                                try {
                                    completed = drag(down.id) { change ->
                                        val delta = change.positionChange()
                                        travel += delta
                                        callbacks.moveBy(delta)
                                        change.consume()
                                    }
                                } finally {
                                    (latestMoveCallbacks ?: callbacks).finish(completed && travel.getDistance() >= viewConfiguration.touchSlop)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.OpenWith, contentDescription = "Drag to move widget", tint = Color.White)
                }
            }
            Row(Modifier.align(Alignment.TopEnd)) {
                val buttonSize = if (moveCallbacks == null) 48.dp else 38.dp
                if (resizing) {
                    IconButton(onClick = ::cancelResize, modifier = Modifier.size(buttonSize)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel resize", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            val width = draftSize.width.roundToInt()
                            val height = draftSize.height.roundToInt()
                            if (latestCanResize(width.toFloat(), with(density) { height.dp.toPx() })) {
                                draftSize = Size(width.toFloat(), height.toFloat())
                                if (width != savedWidth || height != savedHeight) onResize(item, width, height)
                                resizing = false
                            }
                        },
                        modifier = Modifier.size(buttonSize)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = "Save widget size", tint = plate.seed)
                    }
                } else if (controlsVisible) {
                    IconButton(onClick = { resizing = true }, modifier = Modifier.size(buttonSize)) {
                        Icon(Icons.Rounded.AspectRatio, contentDescription = "Resize widget", tint = Color.White)
                    }
                    IconButton(onClick = { onRemove(item) }, modifier = Modifier.size(buttonSize)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove widget", tint = Color.White)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkspaceWidgetPicker(
    title: String,
    widgetController: LauncherAppWidgetController,
    onDismiss: () -> Unit,
    onSelect: (AppWidgetProviderInfo?) -> Unit
) {
    val context = LocalContext.current
    val plate = LocalNourColorPlate.current
    var query by remember { mutableStateOf("") }
    val providers = remember(widgetController) {
        widgetController.installedProviders().map { it to it.loadLabel(context.packageManager) }
    }
    val thumbnails = remember(providers) { mutableMapOf<String, WidgetThumbnail>() }
    val filtered = remember(query, providers) {
        providers.filter { (_, label) -> label.contains(query.trim(), ignoreCase = true) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF10171C)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search installed widgets…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val showRam = "Nour RAM Widget".contains(query.trim(), ignoreCase = true)
                if (showRam) item(key = RAM_WIDGET_KEY) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.06f)).clickable { onSelect(null) }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Nour RAM Widget", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("Add", color = plate.seed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (filtered.isEmpty() && !showRam) item { Text("No matching widgets", color = plate.onSmokedMuted) }
                items(filtered, key = { (provider, _) -> provider.provider.flattenToString() }) { (provider, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable { onSelect(provider) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WidgetPickerThumbnail(provider, label, thumbnails)
                        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        Text("Add", color = plate.seed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
