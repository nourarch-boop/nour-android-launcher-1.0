package com.nour.launcher.core.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Direct Compose port of Nour Sketch's Tool Knob (`nour-sketch/src/knob.rs`):
 * - Brushed aluminium conic-gradient rim (exact 9 metallic stops rotated 20 deg)
 * - Recessed matte black felt face with inner bevel & subtle top specular rim
 * - Glowing LED indicator dot at orbit 0.77r in the active Color Plate accent
 *
 * UNIVERSAL DESIGN STANDARD: Replaces all linear Material Sliders across Nour Launcher.
 */

private val AluminiumRimStops = arrayOf(
    0.00f to Color(0xFFE9EBED),
    0.10f to Color(0xFF8D9298),
    0.22f to Color(0xFFF5F6F7),
    0.34f to Color(0xFFA2A7AC),
    0.47f to Color(0xFFE2E5E7),
    0.60f to Color(0xFF7E848A),
    0.73f to Color(0xFFEFF0F1),
    0.86f to Color(0xFF9DA2A7),
    1.00f to Color(0xFFE9EBED)
)

private val RainbowStops = arrayOf(
    0.000f to Color(0xFFE5252A),
    0.125f to Color(0xFFF7A416),
    0.250f to Color(0xFFFBD616),
    0.375f to Color(0xFF2FA84F),
    0.500f to Color(0xFF12A9D6),
    0.625f to Color(0xFF2470E8),
    0.750f to Color(0xFF8F3FD0),
    0.875f to Color(0xFFE0409A),
    1.000f to Color(0xFFE5252A)
)

private fun DrawScope.drawKnobPuck(cx: Float, cy: Float, r: Float) {
    // 1. Soft drop shadow under puck (offset +0.12r, radius 1.3r)
    drawCircle(
        brush = Brush.radialGradient(
            0.00f to Color.Black.copy(alpha = 0.40f),
            0.72f to Color.Black.copy(alpha = 0.22f),
            1.00f to Color.Transparent,
            center = Offset(cx, cy + r * 0.12f),
            radius = r * 1.28f
        ),
        radius = r * 1.28f,
        center = Offset(cx, cy + r * 0.12f)
    )

    // 2. Brushed aluminium rim rotated 20 deg
    rotate(degrees = 20f, pivot = Offset(cx, cy)) {
        drawCircle(
            brush = Brush.sweepGradient(colorStops = AluminiumRimStops, center = Offset(cx, cy)),
            radius = r,
            center = Offset(cx, cy)
        )
    }
    drawCircle(
        color = Color.Black.copy(alpha = 0.22f),
        radius = r - 0.5f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.0f)
    )

    // 3. Recessed matte black felt face (fr = 0.92r)
    val fr = r * 0.92f
    drawCircle(
        brush = Brush.radialGradient(
            0.00f to Color(0xFF2C2C2C),
            0.56f to Color(0xFF121212),
            1.00f to Color(0xFF060606),
            center = Offset(cx - fr * 0.24f, cy - fr * 0.40f),
            radius = fr * 1.15f
        ),
        radius = fr,
        center = Offset(cx, cy)
    )

    // 4. Recessed inner bevel shadow + faint top specular highlight
    drawCircle(
        color = Color.Black.copy(alpha = 0.55f),
        radius = fr - r * 0.02f,
        center = Offset(cx, cy + r * 0.01f),
        style = Stroke(width = (r * 0.04f).coerceAtLeast(1f))
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.07f),
        radius = fr,
        center = Offset(cx, cy),
        style = Stroke(width = 1.0f)
    )
}

private fun DrawScope.drawIndicatorDot(
    cx: Float,
    cy: Float,
    r: Float,
    angDeg: Float,
    dotColor: Color,
    glowing: Boolean
) {
    val rad = Math.toRadians(angDeg.toDouble())
    val rr = r * 0.77f
    val x = cx + (rr * sin(rad)).toFloat()
    val y = cy - (rr * cos(rad)).toFloat()
    val dr = (r * 0.085f).coerceAtLeast(2.4f)

    if (glowing) {
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to dotColor.copy(alpha = 0.58f),
                1.0f to Color.Transparent,
                center = Offset(x, y),
                radius = dr * 2.8f
            ),
            radius = dr * 2.8f,
            center = Offset(x, y)
        )
    }
    drawCircle(color = dotColor, radius = dr, center = Offset(x, y))
    drawCircle(
        color = Color.Black.copy(alpha = 0.28f),
        radius = dr * 0.85f,
        center = Offset(x, y + dr * 0.08f),
        style = Stroke(width = (dr * 0.25f).coerceAtLeast(0.6f))
    )
}

/** Tactile On/Off Toggle Knob (-45° OFF dim dot <-> +45° ON glowing Color Plate dot). */
@Composable
fun NourToggleKnob(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    accentColor: Color = LocalNourColorPlate.current.seed
) {
    val haptic = LocalHapticFeedback.current
    val angle by animateFloatAsState(
        targetValue = if (checked) 45f else -45f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "toggle_knob_angle"
    )

    Box(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val r = (this.size.minDimension / 2f) * 0.84f
            drawKnobPuck(cx, cy, r)
            drawIndicatorDot(
                cx = cx,
                cy = cy,
                r = r,
                angDeg = angle,
                dotColor = if (checked) accentColor else Color(0xFF5A6066),
                glowing = checked
            )
        }
    }
}

/**
 * Universal Nour Sketch Rotary Knob (replaces all linear sliders across Nour Launcher).
 * Sweeps -135° (0.0) to +135° (1.0) with optional etched tick ring and haptic detents.
 */
@Composable
fun NourRotaryKnob(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    steps: Int = 0,
    showTicks: Boolean = true,
    accentColor: Color = LocalNourColorPlate.current.seed,
    onDragStateChange: (Boolean) -> Unit = {},
    onPress: (() -> Unit)? = null,
    dragRange: Dp = 360.dp,
    dialTrackColor: Color? = null,
    dialLabelStyle: Int? = null,
    haloColor: Color? = null,
    wheelStep: Float = 0f
) {
    val clamped = value.coerceIn(0f, 1f)
    val haptic = LocalHapticFeedback.current
    val latestValue by rememberUpdatedState(clamped)
    val latestValueChange by rememberUpdatedState(onValueChange)
    val latestDragStateChange by rememberUpdatedState(onDragStateChange)
    val canPress = onPress != null

    Canvas(
        modifier = modifier
            .size(size)
            .pointerInput(steps, canPress, dragRange) {
                val fullSweepPx = dragRange.toPx().coerceAtLeast(1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragging = !canPress
                    var prevY = down.position.y
                    var running = latestValue
                    var lastStep = -1
                    if (dragging) latestDragStateChange(true)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                ?: break
                            if (!change.pressed) break
                            if (!dragging) {
                                if ((change.position - down.position).getDistance() < viewConfiguration.touchSlop) {
                                    continue
                                }
                                dragging = true
                                latestDragStateChange(true)
                            }
                            change.consume()
                            val dy = change.position.y - prevY
                            prevY = change.position.y
                            if (dy == 0f) continue

                            // Finger up increases the value, finger down decreases it.
                            running = (running - dy / fullSweepPx).coerceIn(0f, 1f)
                            val bucketCount = if (steps > 0) steps else 20
                            val bucket = (running * bucketCount).roundToInt()
                            if (bucket != lastStep) {
                                lastStep = bucket
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestValueChange(if (steps > 0) bucket.toFloat() / steps else running)
                        }
                    } finally {
                        if (dragging) latestDragStateChange(false)
                    }
                }
            }
            .then(if (wheelStep == 0f) Modifier else Modifier.pointerInput(wheelStep) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val delta = change.scrollDelta.y
                        if (delta != 0f) {
                            latestValueChange((latestValue - wheelStep * delta).coerceIn(0f, 1f))
                            change.consume()
                        }
                    }
                }
            })
            .then(if (onPress != null) Modifier.clickable(onClick = onPress) else Modifier)
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outerR = this.size.minDimension / 2f
        val puckR = when {
            dialTrackColor != null -> outerR * .60f
            showTicks -> outerR * .74f
            else -> outerR * .84f
        }

        if (haloColor != null) {
            val center = Offset(cx, cy)
            drawCircle(
                Brush.radialGradient(
                    .48f to Color.Transparent, .71f to haloColor.copy(alpha = .46f),
                    1f to Color.Transparent, center = center, radius = outerR
                ),
                radius = outerR,
                center = center
            )
        }

        if (showTicks) {
            if (dialTrackColor != null) {
                val trackRadius = outerR * if (dialLabelStyle == 1) .83f else .95f
                drawArc(
                    color = dialTrackColor,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(cx - trackRadius, cy - trackRadius),
                    size = Size(trackRadius * 2f, trackRadius * 2f),
                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            val tickCount = 27
            val litCount = (clamped * tickCount).roundToInt()
            for (i in 0..tickCount) {
                val deg = -135f + (i.toFloat() / tickCount) * 270f
                val rad = Math.toRadians((deg - 90f).toDouble())
                val r1 = outerR * if (dialLabelStyle == 1) .73f else if (dialTrackColor == null) .85f else .82f
                val r2 = outerR * if (dialLabelStyle == 1) .79f else if (dialTrackColor != null) .90f else if (i % 9 == 0) .98f else .93f
                val start = Offset(cx + (r1 * cos(rad)).toFloat(), cy + (r1 * sin(rad)).toFloat())
                val end = Offset(cx + (r2 * cos(rad)).toFloat(), cy + (r2 * sin(rad)).toFloat())
                val isLit = i <= litCount && clamped > 0.01f
                drawLine(
                    color = dialTrackColor ?: if (isLit) accentColor else Color.White.copy(alpha = 0.24f),
                    start = start,
                    end = end,
                    strokeWidth = if (i % 9 == 0) 2.2f else 1.3f,
                    cap = StrokeCap.Round
                )
            }
            if (dialLabelStyle != null && dialTrackColor != null) {
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = dialTrackColor.toArgb()
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = 4.dp.toPx()
                }
                val radius = outerR * if (dialLabelStyle == 1) .94f else .71f
                for (index in 0..5) {
                    val angle = index * 54f - 225f
                    val rad = Math.toRadians(angle.toDouble())
                    val x = cx + (radius * cos(rad)).toFloat()
                    val y = cy + (radius * sin(rad)).toFloat()
                    val label = if (dialLabelStyle == 2) index * 2 else index * 20
                    rotate(if (dialLabelStyle == 3) angle + 90f else 0f, Offset(x, y)) {
                        drawIntoCanvas { it.nativeCanvas.drawText(label.toString(), x, y - (paint.ascent() + paint.descent()) / 2f, paint) }
                    }
                }
            }
        }

        drawKnobPuck(cx, cy, puckR)
        val angleDeg = -135f + clamped * 270f
        drawIndicatorDot(
            cx = cx,
            cy = cy,
            r = puckR,
            angDeg = angleDeg,
            dotColor = if (clamped > 0.01f) accentColor else Color(0xFF5A6066),
            glowing = clamped > 0.01f
        )
    }
}

/** Nour Sketch Rainbow-Ring Color Plate Selector Badge (`knob::colour_badge`). */
@Composable
fun NourColourBadge(
    selectedColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val ro = this.size.minDimension / 2f * 0.92f
        drawCircle(
            brush = Brush.sweepGradient(colorStops = RainbowStops, center = Offset(cx, cy)),
            radius = ro,
            center = Offset(cx, cy)
        )
        drawCircle(color = Color(0xFF101518), radius = ro * 0.62f, center = Offset(cx, cy))
        drawCircle(color = selectedColor, radius = ro * 0.50f, center = Offset(cx, cy))
    }
}
