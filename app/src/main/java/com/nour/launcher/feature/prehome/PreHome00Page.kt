package com.nour.launcher.feature.prehome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.MonthlyDataUsage
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.core.system.LauncherAppWidgetController
import com.nour.launcher.core.ui.LocalNourColorPlate
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Pre-Home Page ("00 Page"):
 * - Default top hero card: Date, Live Download/Upload Speed, and Monthly Data Cycle (Day 1 - 30)
 * - Unlimited additional user-added Android AppWidgets via "+ Add Widget" bottom sheet
 */
@Composable
fun PreHome00Page(
    speed: NetworkSpeedSample,
    monthlyUsage: MonthlyDataUsage,
    monthlyCapGb: Float,
    widgetItems: List<WorkspaceItemEntity>,
    widgetController: LauncherAppWidgetController,
    onShowWidgetPicker: () -> Unit,
    onRemoveWidget: (WorkspaceItemEntity) -> Unit,
    onResizeWidget: (WorkspaceItemEntity, widthPercent: Int, heightDp: Int) -> Unit,
    onRequestUsagePermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current

    LazyColumn(
        modifier = modifier.fillMaxSize().addWidgetOnLongPress(onShowWidgetPicker),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Default Built-In Hero Card: Date · Live Data Speed · Monthly Cycle (1-30)
        item(key = "default_data_cycle_card") {
            DefaultDateSpeedCycleCard(
                speed = speed,
                usage = monthlyUsage,
                capGb = monthlyCapGb,
                onRequestUsagePermission = onRequestUsagePermission
            )
        }

        // 2. Unlimited User-Added Stacked Android AppWidgets
        items(widgetItems, key = { it.id }) { item ->
            WorkspaceWidgetCard(item, widgetController, onRemoveWidget, onResizeWidget, speed)
        }

        // 3. "+ Add Widget" Pill at bottom of 00 Page
        item(key = "add_widget_button") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(plate.smokedSurfaceHigh)
                        .border(1.dp, plate.cardBorder, RoundedCornerShape(50))
                        .clickable(onClick = onShowWidgetPicker)
                        .padding(horizontal = 20.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = plate.seed, modifier = Modifier.size(18.dp))
                    Text("Add Widget to 00 Page", color = plate.onSmoked, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }

}

@Composable
private fun DefaultDateSpeedCycleCard(
    speed: NetworkSpeedSample,
    usage: MonthlyDataUsage,
    capGb: Float,
    onRequestUsagePermission: () -> Unit
) {
    val plate = LocalNourColorPlate.current
    val todayText = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d")) }
    val progress = (usage.mobileGb / capGb.coerceAtLeast(1f)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(plate.smokedSurface)
            .border(1.dp, plate.cardBorder, RoundedCornerShape(28.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Date + Brushed Aluminium Cycle Day Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = todayText,
                color = plate.onSmoked,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFFE2E5E7), Color(0xFF8D9298), Color(0xFFEFF0F1))
                        )
                    )
                    .padding(1.5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF101518))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Cycle: Day ${usage.cycleDay} / ${usage.cycleTotalDays}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Live Download & Upload Speed
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = speed.formattedDownload,
                color = plate.seed,
                fontSize = 20.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = speed.formattedUpload,
                color = plate.onSmokedMuted,
                fontSize = 16.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium
            )
        }

        // Monthly Data Download Tracker (1-30 Cycle)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Monthly Data Download Tracker", color = plate.onSmoked, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(usage.cycleRangeLabel, color = plate.onSmokedMuted, fontSize = 11.sp)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(plate.seed)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format("Mobile: %.1f / %.0f GB", usage.mobileGb, capGb),
                    color = plate.onSmokedMuted,
                    fontSize = 12.sp
                )
                Text(
                    text = String.format("Wi-Fi: %.1f GB", usage.wifiGb),
                    color = plate.onSmokedMuted,
                    fontSize = 12.sp
                )
            }

            if (!usage.hasUsagePermission) {
                Text(
                    text = "Tap to grant Usage Access for exact monthly totals →",
                    color = plate.seed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clickable { onRequestUsagePermission() }
                )
            }
        }
    }
}
