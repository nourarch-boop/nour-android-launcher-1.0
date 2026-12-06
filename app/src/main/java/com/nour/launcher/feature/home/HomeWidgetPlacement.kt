package com.nour.launcher.feature.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nour.launcher.core.data.WorkspaceItemEntity

internal val WorkspaceItemEntity.hasWidgetPosition: Boolean
    get() = cellX >= FREE_COORD_OFFSET && cellY >= FREE_COORD_OFFSET

internal val WorkspaceItemEntity.widgetWidthPercent: Int
    get() = spanX.takeIf { it in 40..100 } ?: 100

internal fun boundedWorkspaceRect(
    bounds: Rect,
    size: Size,
    topLeft: Offset
): Rect = Rect(
    Offset(
        topLeft.x.coerceIn(bounds.left, (bounds.right - size.width).coerceAtLeast(bounds.left)),
        topLeft.y.coerceIn(bounds.top, (bounds.bottom - size.height).coerceAtLeast(bounds.top))
    ),
    size
)

internal fun widgetBounds(
    item: WorkspaceItemEntity,
    workspace: Rect,
    widthPercent: Float,
    heightPx: Float
): Rect = boundedWorkspaceRect(
    workspace,
    Size(workspace.width * widthPercent / 100f, heightPx.coerceAtMost(workspace.height)),
    workspace.topLeft + Offset(
        decodeFreeCoord(item.cellX, 1, workspace.width, 0f),
        decodeFreeCoord(item.cellY, 1, workspace.height, 0f)
    )
)

internal fun savedWidgetBounds(
    item: WorkspaceItemEntity,
    workspace: Rect,
    maxHeightDp: Int,
    density: Density
): Rect = widgetBounds(
    item,
    workspace,
    item.widgetWidthPercent.toFloat(),
    with(density) { item.heightDp.coerceIn(72, maxHeightDp).dp.toPx() }
)

internal fun favoritesBounds(
    folder: WorkspaceItemEntity,
    workspace: Rect,
    size: Float
): Rect {
    val side = minOf(size, workspace.width, workspace.height).coerceAtLeast(0f)
    return boundedWorkspaceRect(
        workspace, Size(side, side),
        workspace.topLeft + Offset(
            decodeFreeCoord(folder.cellX, 1, workspace.width, 0f),
            decodeFreeCoord(folder.cellY, 1, workspace.height, 0f)
        )
    )
}

internal data class WorkspaceDrag(
    val item: WorkspaceItemEntity,
    val size: Size,
    val gripOffset: Offset,
    val image: ImageBitmap?
)

internal data class WorkspaceMoveCallbacks(
    val start: (WorkspaceDrag, Offset) -> Unit,
    val moveBy: (Offset) -> Unit,
    val finish: (Boolean) -> Unit
)

internal data class HomeIconMove(val id: Long, val page: Int, val position: IntOffset)

internal data class NewWidgetPosition(val point: IntOffset, val widthPercent: Int)
