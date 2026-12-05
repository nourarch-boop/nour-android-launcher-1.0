package com.nour.launcher.feature.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.nour.launcher.core.model.GestureTrigger
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Unified Multi-Touch Gesture Recognizer for Nour Launcher:
 * - 1-finger Swipe Up / Down
 * - 2-finger Swipe Up / Down
 * - 3-finger Pull Down (default: Take Screenshot!)
 * - Double-Tap
 */
fun Modifier.launcherGestures(
    onTrigger: (GestureTrigger) -> Unit
): Modifier = this.pointerInput(onTrigger) {
    var lastTapTime = 0L
    val swipeThresholdPx = 110f

    awaitEachGesture {
        val firstDown = awaitFirstDown(requireUnconsumed = false)
        val startY = firstDown.position.y
        val startX = firstDown.position.x
        var maxPointers = 1
        var maxDy = 0f
        var maxDx = 0f
        var fired = false
        var consumedByChild = false

        while (true) {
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
                onTrigger(GestureTrigger.THREE_FINGER_DOWN)
            }
        }

        if (!fired && !consumedByChild) {
            val isVertical = abs(maxDy) > swipeThresholdPx && abs(maxDy) > abs(maxDx) * 1.25f
            val isLeftZone = startX < size.width * 0.30f
            val isRightZone = startX > size.width * 0.70f
            when {
                isVertical && maxPointers == 2 && maxDy > 0 -> onTrigger(GestureTrigger.TWO_FINGER_DOWN)
                isVertical && maxPointers == 2 && maxDy < 0 -> onTrigger(GestureTrigger.TWO_FINGER_UP)
                isVertical && maxPointers == 1 && maxDy > 0 && isLeftZone -> onTrigger(GestureTrigger.TOP_LEFT_SWIPE_DOWN)
                isVertical && maxPointers == 1 && maxDy > 0 && isRightZone -> onTrigger(GestureTrigger.TOP_RIGHT_SWIPE_DOWN)
                isVertical && maxPointers == 1 && maxDy > 0 -> onTrigger(GestureTrigger.SWIPE_DOWN)
                isVertical && maxPointers == 1 && maxDy < 0 -> onTrigger(GestureTrigger.SWIPE_UP)
                maxPointers == 1 && abs(maxDx) < 24f && abs(maxDy) < 24f -> {
                    val now = System.currentTimeMillis()
                    if (now - lastTapTime < 280L) {
                        lastTapTime = 0L
                        onTrigger(GestureTrigger.DOUBLE_TAP)
                    } else {
                        lastTapTime = now
                    }
                }
            }
        }
    }
}

/**
 * Bottom Floating Line Pull-Up & Hold 0.5s Gesture -> Opens Multi Center.
 */
fun Modifier.bottomFloatingLineMultiCenterTrigger(
    onOpenMultiCenter: () -> Unit
): Modifier = this.pointerInput(onOpenMultiCenter) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val startY = down.position.y
        var holdTriggered = false
        var pulledUpEnough = false
        var holdStartMs = 0L

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull() ?: break
            if (!change.pressed) break

            val dy = change.position.y - startY
            if (dy < -42f) {
                if (!pulledUpEnough) {
                    pulledUpEnough = true
                    holdStartMs = System.currentTimeMillis()
                } else if (!holdTriggered && System.currentTimeMillis() - holdStartMs >= 500L) {
                    holdTriggered = true
                    change.consume()
                    onOpenMultiCenter()
                }
            } else {
                pulledUpEnough = false
            }
        }
    }
}
