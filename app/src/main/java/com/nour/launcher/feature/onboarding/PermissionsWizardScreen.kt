package com.nour.launcher.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nour.launcher.core.system.PermissionChecklistItem
import com.nour.launcher.core.ui.LocalNourColorPlate

@Composable
fun PermissionsWizardScreen(
    items: List<PermissionChecklistItem>,
    onRequestPermission: (PermissionChecklistItem) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current
    val grantedCount = items.count { it.isGranted }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A1014))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text(
            text = "NOUR LAUNCHER SETUP",
            color = plate.seed,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Grant Full System Access",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Enable these permissions so Nour Launcher can control Brightness/Volume knobs, 3-Finger Screenshots, Monthly 1–30 Data Tracking, Multi Center, and Media Playback ($grantedCount/${items.size} granted).",
            color = Color(0xFFA2B0B8),
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { it.id }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(plate.smokedSurface)
                        .border(
                            width = 1.dp,
                            color = if (item.isGranted) plate.seed.copy(alpha = 0.55f) else plate.cardBorder,
                            shape = RoundedCornerShape(18.dp)
                        )
                        .clickable { onRequestPermission(item) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (item.isGranted) plate.seed else Color.White.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.isGranted) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF06130E), modifier = Modifier.size(16.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(item.subtitle, color = Color(0xFFA2B0B8), fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    Text(
                        text = if (item.isGranted) "Active" else "Grant",
                        color = if (item.isGranted) plate.seed else Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val nextUngranted = items.firstOrNull { !it.isGranted }
        Button(
            onClick = {
                if (nextUngranted != null) onRequestPermission(nextUngranted) else onContinue()
            },
            colors = ButtonDefaults.buttonColors(containerColor = plate.seed, contentColor = Color(0xFF06130E)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                text = if (nextUngranted != null) "Grant Next: ${nextUngranted.title}" else "Enter Nour Launcher",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        if (nextUngranted != null) {
            TextButton(
                onClick = onContinue,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Continue to Launcher (Grant Remaining Later)", color = Color(0xFFA2B0B8), fontSize = 12.sp)
            }
        }
    }
}
