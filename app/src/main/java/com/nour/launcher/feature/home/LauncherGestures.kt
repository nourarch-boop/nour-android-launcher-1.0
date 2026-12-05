package com.nour.launcher.feature.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.nour.launcher.core.model.GestureTrigger
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Unified Multi-Touch Gesture Recognizer for Nour Launcher:
 * - 1-finger Swipe Up / Down
 * - 2-finger Swipe Up / Down
 * - 3-finger Pull Down (default: Take Screenshot!)
 * - Double-Tap
 */
@Composable
fun Modifier.launcherGestures(
    fastControlPullEnabled: Boolean,
    fastNotificationsPullEnabled: Boolean,
    fastMultiCenterSwipeEnabled: Boolean,
    onTrigger: (GestureTrigger) -> Unit
): Modifier {
    val trigger by rememberUpdatedState(onTrigger)
    val canPullControl by rememberUpdatedState(fastControlPullEnabled)
    val canPullNotifications by rememberUpdatedState(fastNotificationsPullEnabled)
    val canOpenMultiCenter by rememberUpdatedState(fastMultiCenterSwipeEnabled)

    return pointerInput(Unit) {
        var lastTapTime = 0L
        val swipeThresholdPx = 110f
        val fastSwipeThresholdPx = maxOf(24.dp.toPx(), viewConfiguration.touchSlop * 2)

        awaitEachGesture {
            val firstDown = awaitFirstDown(requireUnconsumed = false)
            val startY = firstDown.position.y
            val startX = firstDown.position.x
            var maxPointers = 1
            var maxDy = 0f
            var maxDx = 0f
            var fired = false
            var consumedByChild = false
            val startedOnHome = canOpenMultiCenter
            val fastPullTrigger = when {
                canPullNotifications && startX < size.width * 0.38f -> GestureTrigger.TOP_LEFT_SWIPE_DOWN
                canPullControl && startX > size.width * 0.62f -> GestureTrigger.TOP_RIGHT_SWIPE_DOWN
                else -> null
            }
            var singlePointer = true
            var ownsPull = false

            while (true) {
                val initial = awaitPointerEvent(PointerEventPass.Initial)
                if (ownsPull) {
                    initial.changes.forEach { it.consume() }
                    if (initial.changes.none { it.pressed }) break
                    continue
                }

                val pointer = initial.changes.singleOrNull()
                if (pointer == null) singlePointer = false
                val fastPullStillEnabled = when (fastPullTrigger) {
                    GestureTrigger.TOP_LEFT_SWIPE_DOWN -> canPullNotifications
                    GestureTrigger.TOP_RIGHT_SWIPE_DOWN -> canPullControl
                    else -> false
                }
                if (singlePointer && !consumedByChild && pointer?.pressed == true) {
                    val dx = pointer.position.x - startX
                    val dy = pointer.position.y - startY
                    val verticalSwipe = abs(dy) >= fastSwipeThresholdPx &&
                        abs(dy) > maxOf(abs(dx), abs(maxDx)) * 1.3f
                    val fastTrigger = when {
                        !verticalSwipe -> null
                        dy > 0 && fastPullStillEnabled -> fastPullTrigger
                        dy < 0 && startedOnHome && canOpenMultiCenter -> GestureTrigger.SWIPE_UP
                        else -> null
                    }
                    if (fastTrigger != null) {
                        ownsPull = true
                        fired = true
                        pointer.consume()
                        trigger(fastTrigger)
                        continue
                    }
                }

                val event = awaitPointerEvent()
                if (event.changes.any { it.isConsumed }) {
                    consumedByChild = true
                }
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size > maxPointers) maxPointers = pressed.size
                if (pressed.isEmpty()) break
                if (consumedByChild) continue

                val avgY = pressed.map { it.position.y }.average().toFloat()
                val avgX = pressed.map { it.position.x }.average().toFloat()
                val dy = avgY - startY
                val dx = avgX - startX
                if (abs(dy) > abs(maxDy)) maxDy = dy
                if (abs(dx) > abs(maxDx)) maxDx = dx

                // Immediate 3-Finger Pull Down trigger -> Take Screenshot
                if (!fired && maxPointers >= 3 && dy > swipeThresholdPx && abs(dy) > abs(dx)) {
                    fired = true
                    pressed.forEach { it.consume() }
                    trigger(GestureTrigger.THREE_FINGER_DOWN)
                }
            }

            if (!fired && !consumedByChild) {
                val isVertical = abs(maxDy) > swipeThresholdPx && abs(maxDy) > abs(maxDx) * 1.25f
                val isLeftZone = startX < size.width * 0.30f
                val isRightZone = startX > size.width * 0.70f
                when {
                    isVertical && maxPointers == 2 && maxDy > 0 -> trigger(GestureTrigger.TWO_FINGER_DOWN)
                    isVertical && maxPointers == 2 && maxDy < 0 -> trigger(GestureTrigger.TWO_FINGER_UP)
                    isVertical && maxPointers == 1 && maxDy > 0 && isLeftZone -> trigger(GestureTrigger.TOP_LEFT_SWIPE_DOWN)
                    isVertical && maxPointers == 1 && maxDy > 0 && isRightZone -> trigger(GestureTrigger.TOP_RIGHT_SWIPE_DOWN)
                    isVertical && maxPointers == 1 && maxDy > 0 -> trigger(GestureTrigger.SWIPE_DOWN)
                    isVertical && maxPointers == 1 && maxDy < 0 -> trigger(GestureTrigger.SWIPE_UP)
                    maxPointers == 1 && abs(maxDx) < 24f && abs(maxDy) < 24f -> {
                        val now = System.currentTimeMillis()
                        if (now - lastTapTime < 280L) {
                            lastTapTime = 0L
                            trigger(GestureTrigger.DOUBLE_TAP)
                        } else {
                            lastTapTime = now
                        }
                    }
                }
            }
        }
    }
}

/** Opens multitasking on an upward swipe starting on the bottom handle. */
@Composable
fun Modifier.bottomFloatingLineMultiCenterTrigger(
    enabled: Boolean,
    onOpenMultiCenter: () -> Unit
): Modifier {
    val openMultiCenter by rememberUpdatedState(onOpenMultiCenter)
    return pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val threshold = maxOf(24.dp.toPx(), viewConfiguration.touchSlop * 2)
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var triggered = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (change.isConsumed && !triggered) break
                val offset = change.position - down.position
                if (!triggered && -offset.y >= threshold && -offset.y > abs(offset.x) * 1.3f) {
                    triggered = true
                    openMultiCenter()
                }
                if (triggered) change.consume()
            }
        }
    }
}
