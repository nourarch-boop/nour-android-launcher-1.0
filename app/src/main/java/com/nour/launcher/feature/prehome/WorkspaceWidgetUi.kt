package com.nour.launcher.feature.prehome

import android.appwidget.AppWidgetProviderInfo
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.system.LauncherAppWidgetController
import com.nour.launcher.core.ui.LocalNourColorPlate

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

@Composable
internal fun WorkspaceWidgetCard(
    item: WorkspaceItemEntity,
    widgetController: LauncherAppWidgetController,
    onRemove: (WorkspaceItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val widgetId = item.appWidgetId ?: return
    val plate = LocalNourColorPlate.current
    Box(
        modifier = modifier.fillMaxWidth()
            .height(item.heightDp.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(plate.smokedSurface)
            .border(1.dp, plate.cardBorder, RoundedCornerShape(26.dp))
            .padding(10.dp)
    ) {
        AndroidView(
            factory = { context ->
                val view = widgetController.getOrCreateView(widgetId)
                (view?.parent as? ViewGroup)?.removeView(view)
                view ?: View(context)
            },
            modifier = Modifier.fillMaxSize()
        )
        IconButton(
            onClick = { onRemove(item) },
            modifier = Modifier.align(Alignment.TopEnd).size(32.dp)
        ) {
            Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = "Remove widget",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkspaceWidgetPicker(
    title: String,
    widgetController: LauncherAppWidgetController,
    onDismiss: () -> Unit,
    onSelect: (AppWidgetProviderInfo) -> Unit
) {
    val context = LocalContext.current
    val plate = LocalNourColorPlate.current
    var query by remember { mutableStateOf("") }
    val providers = remember(widgetController) {
        widgetController.installedProviders().map { it to it.loadLabel(context.packageManager) }
    }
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
                if (filtered.isEmpty()) item { Text("No matching widgets", color = plate.onSmokedMuted) }
                items(filtered, key = { (provider, _) -> provider.provider.flattenToString() }) { (provider, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .clickable { onSelect(provider) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Add", color = plate.seed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
