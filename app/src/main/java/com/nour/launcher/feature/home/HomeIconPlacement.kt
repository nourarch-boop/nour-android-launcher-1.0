package com.nour.launcher.feature.home

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import com.nour.launcher.core.data.WorkspaceItemEntity
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

internal const val FREE_COORD_OFFSET = 1000
internal const val FREE_COORD_SCALE = 10_000f

internal fun encodeFreeCoord(posPx: Float, maxRangePx: Float): Int {
    val frac = (posPx / maxRangePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return FREE_COORD_OFFSET + (frac * FREE_COORD_SCALE).roundToInt()
}

internal fun decodeFreeCoord(stored: Int, gridCount: Int, canvasPx: Float, itemPx: Float): Float {
    val maxPos = (canvasPx - itemPx).coerceAtLeast(1f)
    return if (stored >= FREE_COORD_OFFSET) {
        ((stored - FREE_COORD_OFFSET) / FREE_COORD_SCALE).coerceIn(0f, 1f) * maxPos
    } else {
        val count = gridCount.coerceAtLeast(1)
        val cellSize = canvasPx / count
        val idx = stored.coerceIn(0, count - 1)
        (idx * cellSize + (cellSize - itemPx) / 2f).coerceIn(0f, maxPos)
    }
}

internal class HomeIconPlacement(
    canvasWidth: Int,
    canvasHeight: Int,
    iconWidth: Int,
    iconHeight: Int,
    private val columns: Int,
    private val rows: Int,
    private val blocked: List<Rect> = emptyList()
) {
    val slotWidth = (iconWidth + 48).coerceAtLeast(120).coerceAtMost(canvasWidth)
    val slotHeight = (iconHeight + 72).coerceAtLeast(140).coerceAtMost(canvasHeight)
    private val maxX = canvasWidth - slotWidth
    private val maxY = canvasHeight - slotHeight

    fun fromCenter(x: Float, y: Float) = IntOffset(
        (x - slotWidth / 2f).roundToInt().coerceIn(0, maxX),
        (y - slotHeight / 2f).roundToInt().coerceIn(0, maxY)
    )

    data class DropTarget(
        val position: IntOffset,
        val isFree: Boolean,
        val alignsColumn: Boolean = false,
        val alignsRow: Boolean = false
    )

    fun dropTarget(x: Float, y: Float, occupied: Collection<IntOffset>, snapDistance: Int): DropTarget {
        val original = fromCenter(x, y)
        if (!isFree(original, occupied)) return DropTarget(original, isFree = false)

        val column = alignmentFor(original.x, occupied.map { it.x }, columns, maxX, slotWidth, snapDistance)
        val row = alignmentFor(original.y, occupied.map { it.y }, rows, maxY, slotHeight, snapDistance)
        if (column != null && row != null) {
            val aligned = IntOffset(column, row)
            if (isFree(aligned, occupied)) return DropTarget(aligned, true, alignsColumn = true, alignsRow = true)
        }

        val columnOnly = column?.let { IntOffset(it, original.y) }?.takeIf { isFree(it, occupied) }
        val rowOnly = row?.let { IntOffset(original.x, it) }?.takeIf { isFree(it, occupied) }
        return when {
            columnOnly != null && (rowOnly == null || abs(columnOnly.x - original.x) <= abs(rowOnly.y - original.y)) ->
                DropTarget(columnOnly, true, alignsColumn = true)
            rowOnly != null -> DropTarget(rowOnly, true, alignsRow = true)
            else -> DropTarget(original, true)
        }
    }

    private fun alignmentFor(
        requested: Int,
        existing: List<Int>,
        gridSize: Int,
        limit: Int,
        slotSize: Int,
        snapDistance: Int
    ): Int? {
        val neighbor = existing.minByOrNull { abs(it - requested) }
        if (neighbor != null && abs(neighbor - requested) <= snapDistance) return neighbor

        return (0 until gridSize.coerceAtLeast(1)).asSequence()
            .map { cell ->
                decodeFreeCoord(cell, gridSize, (limit + slotSize).toFloat(), slotSize.toFloat())
                    .roundToInt().coerceIn(0, limit)
            }
            .minByOrNull { abs(it - requested) }
            ?.takeIf { abs(it - requested) <= snapDistance }
    }

    fun encode(position: IntOffset) = IntOffset(
        encodeFreeCoord(position.x.toFloat(), maxX.toFloat()),
        encodeFreeCoord(position.y.toFloat(), maxY.toFloat())
    )

    fun isFree(position: IntOffset, occupied: Collection<IntOffset>): Boolean =
        occupied.none {
            abs(it.x - position.x) < slotWidth &&
                abs(it.y - position.y) < slotHeight
        } && blocked.none { it.overlaps(slotBounds(position)) }

    fun slotBounds(position: IntOffset) = Rect(
        position.x.toFloat(), position.y.toFloat(),
        (position.x + slotWidth).toFloat(), (position.y + slotHeight).toFloat()
    )

    fun resolve(items: List<WorkspaceItemEntity>): Map<Long, IntOffset> = buildMap {
        val preferred = items.sortedBy { it.id }.associate { item ->
            item.id to IntOffset(
                decodeFreeCoord(item.cellX, columns, (maxX + slotWidth).toFloat(), slotWidth.toFloat())
                    .roundToInt().coerceIn(0, maxX),
                decodeFreeCoord(item.cellY, rows, (maxY + slotHeight).toFloat(), slotHeight.toFloat())
                    .roundToInt().coerceIn(0, maxY)
            )
        }
        for ((id, position) in preferred) {
            if (isFree(position, values)) put(id, position)
        }
        for ((id, position) in preferred) {
            if (id !in this) nearestFree(position, values)?.let { put(id, it) }
        }
    }

    fun nearestFree(preferred: IntOffset, occupied: Collection<IntOffset>): IntOffset? {
        // Each free rectangle starts or ends at a canvas edge or an occupied slot edge.
        val xs = (listOf(0, preferred.x, maxX) +
            occupied.flatMap { listOf(it.x - slotWidth, it.x + slotWidth) } +
            blocked.flatMap { listOf(floor(it.left - slotWidth).toInt(), ceil(it.right).toInt()) })
            .distinct().filter { it in 0..maxX }
        val ys = (listOf(0, preferred.y, maxY) +
            occupied.flatMap { listOf(it.y - slotHeight, it.y + slotHeight) } +
            blocked.flatMap { listOf(floor(it.top - slotHeight).toInt(), ceil(it.bottom).toInt()) })
            .distinct().filter { it in 0..maxY }
        return ys.asSequence().flatMap { y -> xs.asSequence().map { x -> IntOffset(x, y) } }
            .filter { isFree(it, occupied) }
            .minByOrNull {
                val dx = (it.x - preferred.x).toLong()
                val dy = (it.y - preferred.y).toLong()
                dx * dx + dy * dy
            }
    }
}
