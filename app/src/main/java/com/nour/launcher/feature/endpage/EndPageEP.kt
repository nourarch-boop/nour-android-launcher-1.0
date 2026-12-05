package com.nour.launcher.feature.endpage

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.model.AppFunctionalCategory
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate

/**
 * Approved End Page ("EP") — Artistic iPhone-style functional app grouping:
 * - Sculpted smoked-glass 2x2 smart pods with frameless icons (NO icon background boxes)
 * - Top 3 slots launch directly; 4th slot recessed matte-felt mini cluster expands full category
 * - Top EP Search bar for instant A-Z filtering
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EndPageEP(
    apps: List<AppInfo>,
    settings: LauncherSettingsState,
    onLaunchApp: (AppInfo) -> Unit,
    onDragAppToHome: (AppInfo) -> Unit,
    onStartRootDragFromEp: (app: AppInfo, startScreenPos: Offset) -> Unit,
    onUpdateRootDragFromEp: (delta: Offset) -> Unit,
    onEndRootDragFromEp: (didDrag: Boolean) -> Unit,
    onBatchAddAppsToHome: (List<AppInfo>) -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    var query by remember { mutableStateOf("") }
    var expandedCategory by remember { mutableStateOf<Pair<String, List<AppInfo>>?>(null) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun toggleSelect(app: AppInfo) {
        selectedKeys = if (app.key in selectedKeys) selectedKeys - app.key else selectedKeys + app.key
    }

    val groupedCategories = remember(apps) {
        val buckets = mutableListOf<Pair<String, List<AppInfo>>>()
        if (apps.isNotEmpty()) {
            val recent = apps.sortedByDescending { it.firstInstallTime }.take(8)
            buckets += "Suggestions" to recent
        }
        AppFunctionalCategory.entries
            .filter { it != AppFunctionalCategory.SUGGESTIONS }
            .forEach { cat ->
                val list = apps.filter { it.category == cat }
                if (list.isNotEmpty()) buckets += cat.displayName to list
            }
        buckets
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // EP Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(plate.seed)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("EP", color = Color(0xFF06130E), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }
                    Text("App Library", color = plate.onSmoked, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (multiSelectMode) "Cancel" else "Select",
                        color = plate.seed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(plate.seed.copy(alpha = 0.16f))
                            .clickable {
                                multiSelectMode = !multiSelectMode
                                if (!multiSelectMode) selectedKeys = emptySet()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    Text("${apps.size} apps", color = plate.onSmokedMuted, fontSize = 11.sp)
                }
            }

            // Live Search Bar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps (A–Z)...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))

            if (query.isNotBlank()) {
                val filtered = remember(query, apps) {
                    apps.filter {
                        it.label.contains(query, ignoreCase = true) ||
                            it.category.displayName.contains(query, ignoreCase = true)
                    }
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filtered, key = { it.key }) { app ->
                        val isSelected = app.key in selectedKeys
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isSelected) plate.seed.copy(alpha = 0.22f) else plate.smokedSurface.copy(alpha = settings.podGlassOpacity))
                                .border(1.dp, if (isSelected) plate.seed else plate.cardBorder, RoundedCornerShape(18.dp))
                                .combinedClickable(
                                    onClick = { if (multiSelectMode) toggleSelect(app) else onLaunchApp(app) },
                                    onLongClick = { onDragAppToHome(app) }
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FramelessAppIcon(
                                drawable = app.icon,
                                contentDescription = app.label,
                                widthPx = 104,
                                heightPx = 104,
                                iconShape = settings.iconShape,
                                homeStyle = settings.homeStylePreset,
                                accentColor = plate.seed
                            )
                            Column {
                                Text(app.label, color = plate.onSmoked, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(app.category.displayName, color = plate.onSmokedMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            } else {
                // Artistic 2-Column Smart Category Pods
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(groupedCategories, key = { it.first }) { (title, catApps) ->
                        val isFeatured = title == "Suggestions"
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(plate.smokedSurface.copy(alpha = settings.podGlassOpacity))
                                    .border(
                                        width = 1.dp,
                                        color = if (isFeatured) plate.seed.copy(alpha = 0.45f) else plate.cardBorder,
                                        shape = RoundedCornerShape(26.dp)
                                    )
                                    .clickable { expandedCategory = title to catApps }
                                    .padding(10.dp)
                            ) {
                                // Subtle Color Plate micro-LED
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(if (isFeatured) plate.seed else Color.White.copy(alpha = 0.22f))
                                )

                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Row 1: Top 2 direct-launch frameless icons
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        for (slot in 0..1) {
                                            val app = catApps.getOrNull(slot)
                                            val isSelected = app != null && app.key in selectedKeys
                                            val haptic = LocalHapticFeedback.current
                                            var slotCoords by remember(app?.key) { mutableStateOf<LayoutCoordinates?>(null) }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxSize()
                                                    .onGloballyPositioned { slotCoords = it }
                                                    .pointerInput(app?.key, multiSelectMode) {
                                                        if (app == null) return@pointerInput
                                                        awaitEachGesture {
                                                            val down = awaitFirstDown(requireUnconsumed = false)
                                                            val downPos = down.position
                                                            var moved = false
                                                            var up = false
                                                            val deadline = System.currentTimeMillis() + 400L
                                                            while (System.currentTimeMillis() < deadline) {
                                                                val rem = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
                                                                val ev = withTimeoutOrNull(rem) { awaitPointerEvent() } ?: break
                                                                val ch = ev.changes.firstOrNull { it.id == down.id }
                                                                if (ch == null || !ch.pressed) { up = true; break }
                                                                if ((ch.position - downPos).getDistance() > 24f) { moved = true; break }
                                                            }
                                                            if (up && !moved) {
                                                                if (multiSelectMode) toggleSelect(app) else onLaunchApp(app)
                                                                return@awaitEachGesture
                                                            }
                                                            if (moved) return@awaitEachGesture
                                                            val winPos = slotCoords?.localToWindow(downPos) ?: downPos
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onStartRootDragFromEp(app, winPos)
                                                            var lastPos = downPos
                                                            var dist = 0f
                                                            try {
                                                                while (true) {
                                                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                                                    val ch = ev.changes.firstOrNull { it.id == down.id }
                                                                    if (ch == null || !ch.pressed) break
                                                                    val delta = ch.position - lastPos
                                                                    lastPos = ch.position
                                                                    ch.consume()
                                                                    dist += delta.getDistance()
                                                                    onUpdateRootDragFromEp(delta)
                                                                }
                                                            } finally {
                                                                onEndRootDragFromEp(dist > 16f)
                                                            }
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (app != null) {
                                                    FramelessAppIcon(
                                                        drawable = app.icon,
                                                        contentDescription = app.label,
                                                        widthPx = 128,
                                                        heightPx = 128,
                                                        iconShape = settings.iconShape,
                                                        homeStyle = settings.homeStylePreset,
                                                        accentColor = plate.seed
                                                    )
                                                    if (isSelected) {
                                                        SelectionBadge(Modifier.align(Alignment.TopEnd))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Row 2: 3rd direct-launch icon + 4th recessed dark-felt mini cluster
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val app3 = catApps.getOrNull(2)
                                        val isSelected3 = app3 != null && app3.key in selectedKeys
                                        val haptic3 = LocalHapticFeedback.current
                                        var slot3Coords by remember(app3?.key) { mutableStateOf<LayoutCoordinates?>(null) }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .onGloballyPositioned { slot3Coords = it }
                                                .pointerInput(app3?.key, multiSelectMode) {
                                                    if (app3 == null) return@pointerInput
                                                    awaitEachGesture {
                                                        val down = awaitFirstDown(requireUnconsumed = false)
                                                        val downPos = down.position
                                                        var moved = false
                                                        var up = false
                                                        val deadline = System.currentTimeMillis() + 400L
                                                        while (System.currentTimeMillis() < deadline) {
                                                            val rem = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
                                                            val ev = withTimeoutOrNull(rem) { awaitPointerEvent() } ?: break
                                                            val ch = ev.changes.firstOrNull { it.id == down.id }
                                                            if (ch == null || !ch.pressed) { up = true; break }
                                                            if ((ch.position - downPos).getDistance() > 24f) { moved = true; break }
                                                        }
                                                        if (up && !moved) {
                                                            if (multiSelectMode) toggleSelect(app3) else onLaunchApp(app3)
                                                            return@awaitEachGesture
                                                        }
                                                        if (moved) return@awaitEachGesture
                                                        val winPos = slot3Coords?.localToWindow(downPos) ?: downPos
                                                        haptic3.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onStartRootDragFromEp(app3, winPos)
                                                        var lastPos = downPos
                                                        var dist = 0f
                                                        try {
                                                            while (true) {
                                                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                                                val ch = ev.changes.firstOrNull { it.id == down.id }
                                                                if (ch == null || !ch.pressed) break
                                                                val delta = ch.position - lastPos
                                                                lastPos = ch.position
                                                                ch.consume()
                                                                dist += delta.getDistance()
                                                                onUpdateRootDragFromEp(delta)
                                                            }
                                                        } finally {
                                                            onEndRootDragFromEp(dist > 16f)
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (app3 != null) {
                                                FramelessAppIcon(
                                                    drawable = app3.icon,
                                                    contentDescription = app3.label,
                                                    widthPx = 128,
                                                    heightPx = 128,
                                                    iconShape = settings.iconShape,
                                                    homeStyle = settings.homeStylePreset,
                                                    accentColor = plate.seed
                                                )
                                                if (isSelected3) {
                                                    SelectionBadge(Modifier.align(Alignment.TopEnd))
                                                }
                                            }
                                        }

                                        val rest = catApps.drop(3).take(4)
                                        if (rest.isNotEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(plate.seed.copy(alpha = 0.05f))
                                                    .border(1.dp, plate.seed.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                                                    .clickable { expandedCategory = title to catApps }
                                                    .padding(4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    for (r in 0..1) {
                                                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                            for (c in 0..1) {
                                                                val sub = rest.getOrNull(r * 2 + c)
                                                                Box(
                                                                    modifier = Modifier.size(22.dp),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    if (sub != null) {
                                                                        FramelessAppIcon(
                                                                            drawable = sub.icon,
                                                                            contentDescription = sub.label,
                                                                            widthPx = 56,
                                                                            heightPx = 56,
                                                                            iconShape = settings.iconShape,
                                                                            homeStyle = settings.homeStylePreset,
                                                                            accentColor = plate.seed
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            Text(
                                text = title,
                                color = plate.onSmoked,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Expanded Category Full Overlay
        expandedCategory?.let { (catName, catApps) ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE80A1014))
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(catName, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { expandedCategory = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(14.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    items(catApps, key = { it.key }) { app ->
                        val isSelected = app.key in selectedKeys
                        Box(contentAlignment = Alignment.TopEnd) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.combinedClickable(
                                    onClick = {
                                        if (multiSelectMode) {
                                            toggleSelect(app)
                                        } else {
                                            expandedCategory = null
                                            onLaunchApp(app)
                                        }
                                    },
                                    onLongClick = {
                                        expandedCategory = null
                                        onDragAppToHome(app)
                                    }
                                )
                            ) {
                                FramelessAppIcon(
                                    drawable = app.icon,
                                    contentDescription = app.label,
                                    widthPx = settings.iconWidthPx,
                                    heightPx = settings.iconHeightPx,
                                    iconShape = settings.iconShape,
                                    homeStyle = settings.homeStylePreset,
                                    accentColor = plate.seed
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = app.label,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                SelectionBadge(Modifier.align(Alignment.TopEnd))
                            }
                        }
                    }
                }
            }
        }

        // Floating Multi-Select Action Bar at bottom of EP
        if (multiSelectMode && selectedKeys.isNotEmpty()) {
            val selectedApps = apps.filter { it.key in selectedKeys }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(plate.smokedSurfaceHigh)
                    .border(1.dp, plate.seed, RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "${selectedApps.size} selected",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(plate.seed)
                        .clickable {
                            expandedCategory = null
                            multiSelectMode = false
                            selectedKeys = emptySet()
                            onBatchAddAppsToHome(selectedApps)
                        }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Drop to Home →",
                        color = Color(0xFF06130E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionBadge(modifier: Modifier = Modifier) {
    val plate = LocalNourColorPlate.current
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(plate.seed)
            .border(1.5.dp, Color(0xFF06130E), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "Selected",
            tint = Color(0xFF06130E),
            modifier = Modifier.size(13.dp)
        )
    }
}
