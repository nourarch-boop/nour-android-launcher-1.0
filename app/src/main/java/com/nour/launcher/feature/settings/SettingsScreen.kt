package com.nour.launcher.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.DockStyle
import com.nour.launcher.core.model.GestureAction
import com.nour.launcher.core.model.GestureTrigger
import com.nour.launcher.core.model.HomeStylePreset
import com.nour.launcher.core.model.IconShape
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.model.PageTransitionEffect
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate
import com.nour.launcher.core.ui.NourRotaryKnob
import com.nour.launcher.core.ui.NourToggleKnob
import kotlin.math.roundToInt

private enum class SettingsTab(val title: String) {
    APPEARANCE("Appearance"),
    PAGE_CONTROL("Page Control"),
    GESTURES("Gestures"),
    VOLUME_CONTROL("Volume Control"), WALLPAPER("Wallpaper"), RAM_WIDGET("RAM Widget")
}

private val PresetSeedColors = listOf(
    0xFF2EE59D, // Emerald Mint
    0xFF22D3EE, // Cyan
    0xFF3B82F6, // Pixel Blue
    0xFFFF9F1C, // Amber
    0xFFA78BFA, // Lavender
    0xFFFB7185  // Rose
)

/**
 * Nour Launcher Settings (Appearance · Page Control · Gestures):
 * Strictly follows the Universal Nour Sketch Knob Standard (ZERO linear sliders anywhere).
 */
@Composable
fun SettingsScreen(
    startOnVolume: Boolean,
    ramWidgets: List<WorkspaceItemEntity>,
    speed: NetworkSpeedSample,
    settings: LauncherSettingsState,
    previewApp: AppInfo?,
    onUpdateSettings: ((LauncherSettingsState) -> LauncherSettingsState) -> Unit,
    onSetGesture: (GestureTrigger, GestureAction) -> Unit,
    onOpenPermissionsWizard: () -> Unit,
    soundBarsAllowed: Boolean,
    onRequestSoundBars: () -> Unit,
    volumePreview: @Composable () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    var activeTab by rememberSaveable { mutableStateOf(if (startOnVolume) SettingsTab.VOLUME_CONTROL else SettingsTab.APPEARANCE) }
    var showSeedPicker by rememberSaveable { mutableStateOf(false) }
    var showIconSizePreview by rememberSaveable { mutableStateOf(false) }

    if (showIconSizePreview) {
        IconSizePreviewDialog(
            settings = settings,
            previewApp = previewApp,
            onDismiss = { showIconSizePreview = false },
            onApply = { width, height, locked ->
                onUpdateSettings {
                    it.copy(iconWidthPx = width, iconHeightPx = height, lockIconAspectRatio = locked)
                }
                showIconSizePreview = false
            }
        )
    }

    if (showSeedPicker) {
        SeedColorPickerDialog(
            initialArgb = settings.seedColorArgb,
            onApply = { argb ->
                onUpdateSettings { it.copy(seedColorArgb = argb) }
                showSeedPicker = false
            },
            onDismiss = { showSeedPicker = false }
        )
    }


    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF50A1014))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("NOUR LAUNCHER", color = plate.seed, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text("Settings", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Settings", tint = Color.White)
            }
        }

        // Section Tabs
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val columns = if (maxWidth >= 600.dp) SettingsTab.entries.size else 3
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                SettingsTab.entries.chunked(columns).forEach { tabs ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        tabs.forEach { tab ->
                            val selected = tab == activeTab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) plate.seed else Color.White.copy(alpha = 0.08f))
                                    .clickable { activeTab = tab }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.title,
                                    color = if (selected) Color(0xFF06130E) else Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (activeTab == SettingsTab.RAM_WIDGET) {
            RamWidgetSettingsPanel(ramWidgets, speed, settings) { id ->
                onUpdateSettings { it.copy(dateRowWidgetId = id) }
            }
            return@Column
        }
        val wallpaperDraft = if (activeTab == SettingsTab.WALLPAPER) wallpaperImage(settings) else null
        if (activeTab == SettingsTab.WALLPAPER && settings.wallpaperUri.isNotEmpty()) {
            WallpaperPreview(wallpaperDraft, settings) { x, y, zoom ->
                onUpdateSettings { it.copy(wallpaperX = x, wallpaperY = y, wallpaperZoom = zoom) }
            }
        }
        if (activeTab == SettingsTab.VOLUME_CONTROL) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                volumePreview()
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (activeTab) {
                SettingsTab.RAM_WIDGET -> Unit // This tab keeps its preview above the scrolling controls.
                SettingsTab.APPEARANCE -> {
                    // 1. Home Style Preset (All 3 Options)
                    item {
                        SettingsCard("Home Style Preset (All 3 Options)") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                HomeStylePreset.entries.forEach { preset ->
                                    SelectableRow(
                                        title = preset.label,
                                        selected = settings.homeStylePreset == preset,
                                        onClick = { onUpdateSettings { it.copy(homeStylePreset = preset) } }
                                    )
                                }
                            }
                        }
                    }

                    // 2. Color Plate Seed Selector
                    item {
                        SettingsCard("Color Plate Seed") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                PresetSeedColors.forEach { argb ->
                                    val selected = settings.seedColorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                                shape = CircleShape
                                            )
                                            .clickable { onUpdateSettings { it.copy(seedColorArgb = argb) } }
                                    )
                                }
                            }
                            OutlinedButton(onClick = { showSeedPicker = true }) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .size(16.dp)
                                            .background(Color(settings.seedColorArgb), CircleShape)
                                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                                    )
                                    Text("Choose color · #${seedHex(settings.seedColorArgb)}", color = plate.onSmoked)
                                }
                            }
                        }
                    }

                    item {
                        SettingsCard("Icon Shape") {
                            if (settings.homeStylePreset == HomeStylePreset.CLEAN_CLASSIC) {
                                Text(
                                    "Clean Classic uses a fixed rounded square. Its size follows the smaller icon dimension.",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    IconShape.entries.forEach { shape ->
                                        SelectableRow(
                                            title = shape.label,
                                            selected = settings.iconShape == shape,
                                            onClick = { onUpdateSettings { it.copy(iconShape = shape) } },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SettingsCard("Icon Size") {
                            Text("${settings.iconWidthPx} × ${settings.iconHeightPx} px", color = plate.onSmoked)
                            OutlinedButton(onClick = { showIconSizePreview = true }) {
                                Text("Preview and adjust", color = plate.onSmoked)
                            }
                        }
                    }

                    // 5. Screen Icon Count (Grid Columns & Rows + Dock) via Rotary Knobs
                    item {
                        SettingsCard("Home Grid and Dock Shelf") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                KnobControlRow(
                                    title = "Home Columns",
                                    valueLabel = "${settings.gridColumns} cols",
                                    fraction = ((settings.gridColumns - 3f) / 4f).coerceIn(0f, 1f),
                                    steps = 4,
                                    onFractionChange = { f ->
                                        onUpdateSettings { it.copy(gridColumns = (3 + f * 4).roundToInt()) }
                                    }
                                )
                                KnobControlRow(
                                    title = "Home Rows",
                                    valueLabel = "${settings.gridRows} rows",
                                    fraction = ((settings.gridRows - 3f) / 5f).coerceIn(0f, 1f),
                                    steps = 5,
                                    onFractionChange = { f ->
                                        onUpdateSettings { it.copy(gridRows = (3 + f * 5).roundToInt()) }
                                    }
                                )
                                KnobControlRow(
                                    title = "EP Pod Glass Opacity",
                                    valueLabel = "${(settings.podGlassOpacity * 100).roundToInt()}%",
                                    fraction = ((settings.podGlassOpacity - 0.25f) / 0.70f).coerceIn(0f, 1f),
                                    onFractionChange = { f ->
                                        onUpdateSettings { it.copy(podGlassOpacity = 0.25f + f * 0.70f) }
                                    }
                                )
                                KnobControlRow(
                                    title = "Visible Dock Icons",
                                    valueLabel = "${settings.dockCount}",
                                    fraction = ((settings.dockCount - 1f) / 6f).coerceIn(0f, 1f),
                                    steps = 6,
                                    onFractionChange = { f ->
                                        onUpdateSettings { it.copy(dockCount = (1 + 6 * f).roundToInt()) }
                                    }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(DockStyle.TRANSPARENT, DockStyle.FROSTED_GLASS).forEach { style ->
                                        SelectableRow(
                                            title = style.label,
                                            selected = settings.dockStyle == style,
                                            onClick = { onUpdateSettings { it.copy(dockStyle = style) } },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 6. Floated Internet Speed Location (Rotary Knobs + Direct Drag Unlock)
                    item {
                        SettingsCard("Floated Speed Pill Location (Knob Control)") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                KnobControlRow(
                                    title = "Horizontal Position (X)",
                                    valueLabel = "${settings.speedOverlayXdp} dp",
                                    fraction = (settings.speedOverlayXdp / 320f).coerceIn(0f, 1f),
                                    onFractionChange = { f ->
                                        onUpdateSettings { it.copy(speedOverlayXdp = (f * 320f).roundToInt()) }
                                    }
                                )
                                KnobControlRow(
                                    title = "Vertical Position (Y)",
                                    valueLabel = "${settings.speedOverlayYdp} dp",
                                    fraction = (settings.speedOverlayYdp / 140f).coerceIn(0f, 1f),
                                    onFractionChange = { f ->
                                        onUpdateSettings { it.copy(speedOverlayYdp = (f * 140f).roundToInt()) }
                                    }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Unlock Direct Finger Drag", color = Color.White, fontSize = 13.sp)
                                        Text(
                                            text = if (settings.speedOverlayDraggable) "Drag the speed pill anywhere now!" else "Locked (passes touches through)",
                                            color = plate.onSmokedMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                    NourToggleKnob(
                                        checked = settings.speedOverlayDraggable,
                                        onCheckedChange = { unlocked ->
                                            onUpdateSettings { it.copy(speedOverlayDraggable = unlocked) }
                                        },
                                        size = 44.dp
                                    )
                                }
                            }
                        }
                    }

                    // 7. System Permissions Shortcut
                    item {
                        SettingsCard("System Permissions") {
                            SelectableRow(
                                title = "Open Full Permissions Setup Checklist →",
                                selected = false,
                                onClick = onOpenPermissionsWizard
                            )
                        }
                    }
                }

                SettingsTab.PAGE_CONTROL -> {
                    item {
                        SettingsCard("Page-to-Page Transition (5 Options)") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PageTransitionEffect.entries.forEach { effect ->
                                    val selected = settings.pageTransition == effect
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) plate.seed.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                                            .border(1.dp, if (selected) plate.seed else plate.cardBorder, RoundedCornerShape(14.dp))
                                            .clickable { onUpdateSettings { it.copy(pageTransition = effect) } }
                                            .padding(horizontal = 14.dp, vertical = 11.dp)
                                    ) {
                                        Text(effect.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text(effect.description, color = plate.onSmokedMuted, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SettingsCard("Transition & Multi Center Tuning (Knob Control)") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                KnobControlRow(
                                    title = "Transition Duration (90 FPS)",
                                    valueLabel = "${settings.transitionDurationMs} ms",
                                    fraction = ((settings.transitionDurationMs - 90f) / 310f).coerceIn(0f, 1f),
                                    onFractionChange = { f ->
                                        onUpdateSettings { it.copy(transitionDurationMs = (90 + f * 310).roundToInt()) }
                                    }
                                )
                                KnobControlRow(
                                    title = "Multi Center Tilt (Y)",
                                    valueLabel = "${settings.multiCenterTiltDeg.roundToInt()}°",
                                    fraction = ((settings.multiCenterTiltDeg + 30f) / 30f).coerceIn(0f, 1f),
                                    onFractionChange = { f ->
                                        onUpdateSettings { it.copy(multiCenterTiltDeg = -30f + f * 30f) }
                                    }
                                )
                            }
                        }
                    }
                }

                SettingsTab.GESTURES -> {
                    item {
                        SettingsCard("Fully Customizable Gestures (Tap to Cycle Action)") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                GestureTrigger.entries.forEach { trigger ->
                                    val currentAction = settings.gestureBindings[trigger] ?: GestureAction.NONE
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.05f))
                                            .border(1.dp, plate.cardBorder, RoundedCornerShape(14.dp))
                                            .clickable {
                                                val all = GestureAction.entries
                                                val next = all[(all.indexOf(currentAction) + 1) % all.size]
                                                onSetGesture(trigger, next)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(trigger.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text(currentAction.label, color = plate.seed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
                SettingsTab.WALLPAPER -> item { WallpaperOptions(settings, wallpaperDraft, onUpdateSettings) }
                SettingsTab.VOLUME_CONTROL -> item {
                    VolumeControlSettingsPanel(
                        settings = settings.volumeControl,
                        soundBarsAllowed = soundBarsAllowed,
                        onRequestSoundBars = onRequestSoundBars,
                        onUpdate = { transform ->
                            onUpdateSettings { it.copy(volumeControl = transform(it.volumeControl)) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun IconSizePreviewDialog(
    settings: LauncherSettingsState,
    previewApp: AppInfo?,
    onDismiss: () -> Unit,
    onApply: (width: Int, height: Int, locked: Boolean) -> Unit
) {
    var width by rememberSaveable { mutableIntStateOf(settings.iconWidthPx) }
    var height by rememberSaveable { mutableIntStateOf(settings.iconHeightPx) }
    var locked by rememberSaveable { mutableStateOf(settings.lockIconAspectRatio) }
    val plate = LocalNourColorPlate.current
    val previewHeight = with(LocalDensity.current) { 240.toDp() } + 40.dp
    val squareSize = minOf(width, height)
    val visibleSize = if (settings.homeStylePreset == HomeStylePreset.CLEAN_CLASSIC) {
        "$squareSize × $squareSize px"
    } else {
        "$width × $height px"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Icon size preview") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .height(previewHeight)
                        .clip(RoundedCornerShape(18.dp))
                        .background(plate.smokedSurface),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    FramelessAppIcon(
                        drawable = previewApp?.icon,
                        contentDescription = "Sample Home icon",
                        widthPx = width,
                        heightPx = height,
                        iconShape = settings.iconShape,
                        homeStyle = settings.homeStylePreset,
                        accentColor = plate.seed
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(visibleSize, color = plate.onSmoked, fontSize = 12.sp)
                }
                KnobControlRow(
                    title = "Icon Width (X)",
                    valueLabel = "$width px",
                    fraction = ((width - 72f) / 168f).coerceIn(0f, 1f),
                    onFractionChange = { fraction ->
                        width = (72 + fraction * 168).roundToInt()
                        if (locked) height = width
                    }
                )
                KnobControlRow(
                    title = "Icon Height (Y)",
                    valueLabel = "$height px",
                    fraction = ((height - 72f) / 168f).coerceIn(0f, 1f),
                    onFractionChange = { fraction ->
                        height = (72 + fraction * 168).roundToInt()
                        if (locked) width = height
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Lock X × Y aspect ratio", fontSize = 13.sp)
                    NourToggleKnob(checked = locked, onCheckedChange = { locked = it }, size = 44.dp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(width, height, locked) }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    val plate = LocalNourColorPlate.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(plate.smokedSurface)
            .border(1.dp, plate.cardBorder, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, color = plate.seed, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        content()
    }
}

@Composable
private fun SelectableRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) plate.seed.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .border(1.dp, if (selected) plate.seed else plate.cardBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun KnobControlRow(
    title: String,
    valueLabel: String,
    fraction: Float,
    steps: Int = 0,
    onFractionChange: (Float) -> Unit
) {
    val plate = LocalNourColorPlate.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(valueLabel, color = plate.seed, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        NourRotaryKnob(
            value = fraction,
            onValueChange = onFractionChange,
            steps = steps,
            size = 64.dp,
            showTicks = true
        )
    }
}
