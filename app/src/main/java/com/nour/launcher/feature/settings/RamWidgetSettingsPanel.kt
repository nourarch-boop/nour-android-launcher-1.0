package com.nour.launcher.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nour.launcher.core.data.WorkspaceContainer
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.feature.prehome.RamAppearanceControls
import com.nour.launcher.feature.prehome.RamReadout
import com.nour.launcher.feature.prehome.rememberRamAppearance

@Composable
internal fun RamWidgetSettingsPanel(
    widgets: List<WorkspaceItemEntity>,
    speed: NetworkSpeedSample,
    settings: LauncherSettingsState,
    setDateRowWidget: (Long) -> Unit
) {
    if (widgets.isEmpty()) {
        Text("Add Nour RAM Widget from the Home widget picker to edit it here.",
            color = Color.White, modifier = Modifier.padding(horizontal = 18.dp))
        return
    }
    val labels = remember(widgets) {
        val byPage = widgets.groupBy {
            if (it.container == WorkspaceContainer.HOME_WIDGET) "Home ${it.pageIndex + 1}" else "00 Page"
        }
        buildMap {
            byPage.forEach { (page, items) ->
                items.forEachIndexed { i, item -> put(item.id, if (items.size == 1) page else "$page · ${i + 1}") }
            }
        }
    }
    var selectedId by rememberSaveable { mutableLongStateOf(settings.dateRowWidgetId) }
    val selected = widgets.find { it.id == selectedId } ?: widgets.first()
    var menuOpen by remember { mutableStateOf(false) }
    key(selected.id) {
        val appearance = rememberRamAppearance(selected.id)
        val onFirstPage = selected.container == WorkspaceContainer.HOME_WIDGET && selected.pageIndex == 0
        val besideDate = onFirstPage && settings.dateRowWidgetId == selected.id
        val preview: @Composable () -> Unit = {
            SettingsCard("Live preview") {
                if (widgets.size > 1) {
                    Box {
                        OutlinedButton(onClick = { menuOpen = true }) { Text(labels.getValue(selected.id) + " ▾", color = Color.White) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            widgets.forEach { item ->
                                DropdownMenuItem(text = { Text(labels.getValue(item.id)) },
                                    onClick = { selectedId = item.id; menuOpen = false })
                            }
                        }
                    }
                }
                RamReadout(appearance, speed,
                    if (besideDate) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().height(116.dp),
                    compact = besideDate, showMemoryDetails = true,
                    datePreview = settings.homeStylePreset.takeIf { besideDate })
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            val pinPreview = maxHeight >= 440.dp
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pinPreview) preview()
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!pinPreview) preview()
                    if (onFirstPage) {
                        SettingsCard("Home 1 layout") {
                            Row(Modifier.fillMaxWidth().toggleable(value = besideDate, role = Role.Switch,
                                onValueChange = { enabled -> setDateRowWidget(if (enabled) selected.id else 0L) }),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("Beside the date", color = Color.White, modifier = Modifier.weight(1f))
                                Switch(checked = besideDate, onCheckedChange = null)
                            }
                        }
                    }
                    SettingsCard("Widget appearance") { RamAppearanceControls(appearance) }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}
