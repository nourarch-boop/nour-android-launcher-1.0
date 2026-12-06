package com.nour.launcher.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import com.nour.launcher.core.model.AppInfo

@Composable
internal fun Modifier.workspaceAppDrag(
    app: AppInfo?,
    onTap: () -> Unit,
    onStart: (AppInfo, Offset) -> Unit,
    onMove: (Offset) -> Unit,
    onEnd: (Boolean?) -> Unit,
    onHoldWithoutMove: (() -> Unit)? = null
): Modifier {
    if (app == null) return this

    val haptic = LocalHapticFeedback.current
    var coordinates by remember(app.key) { mutableStateOf<LayoutCoordinates?>(null) }
    val appState by rememberUpdatedState(app)
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val holdWithoutMove by rememberUpdatedState(onHoldWithoutMove)

    return onGloballyPositioned { coordinates = it }
        .pointerInput(app.key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                val startPosition = coordinates?.takeIf { it.isAttached }?.localToWindow(held.position)
                    ?: return@awaitEachGesture
                if (!startPosition.x.isFinite() || !startPosition.y.isFinite()) return@awaitEachGesture

                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                start(appState, startPosition)
                var furthestDistance = 0f
                var released = false
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes
                            .firstOrNull { it.id == down.id } ?: break
                        val position = coordinates?.takeIf { it.isAttached }?.localToWindow(change.position)
                        if (position != null && position.x.isFinite() && position.y.isFinite()) {
                            // Keep tracking the finger when the source moves with the page or keyboard.
                            move(position)
                            furthestDistance = maxOf(furthestDistance, (position - startPosition).getDistance())
                        }
                        val cancelled = change.isConsumed
                        change.consume()
                        if (!change.pressed) {
                            released = !cancelled
                            break
                        }
                    }
                } finally {
                    val dragged = furthestDistance > viewConfiguration.touchSlop
                    val placeAfterHold = holdWithoutMove
                    if (released && !dragged && placeAfterHold != null) {
                        end(null)
                        placeAfterHold()
                    } else {
                        end(if (released) dragged else null)
                    }
                }
            }
        }
        .clickable(onClick = onTap)
}
