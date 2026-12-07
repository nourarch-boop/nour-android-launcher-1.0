package com.nour.launcher.feature.multicenter

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.nour.launcher.core.model.HomeStylePreset
import com.nour.launcher.core.model.IconShape
import com.nour.launcher.core.model.RecentAppCard
import com.nour.launcher.core.system.MultiCenterPreviewService
import com.nour.launcher.core.ui.FramelessAppIcon
import com.nour.launcher.core.ui.LocalNourColorPlate
import kotlin.math.absoluteValue

/**
 * Multi Center — Stacked 3D Standing Card Deck:
 * - Solid opaque cards stacked one behind another in depth (zero see-through bleed)
 * - Progressive scale falloff, shadow separation, and -15° vertical-axis Y rotation
 * - Push any card up to close the app; prominent Close All button cleanly above nav bar
 */
@Composable
fun MultiCenterOverlay(
    wallpaperContent: (@Composable () -> Unit)? = null,
    visible: Boolean,
    recentApps: List<RecentAppCard>,
    tiltDeg: Float,
    iconShape: IconShape,
    onResumeApp: (String) -> Unit,
    onDismissCard: (String) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val plate = LocalNourColorPlate.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        val previewsEnabled by MultiCenterPreviewService.enabled.collectAsState()
        val context = LocalContext.current
        var overlayPullDownY by remember { mutableFloatStateOf(0f) }

        wallpaperContent?.invoke()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (wallpaperContent == null) Color(0xE8060B0F) else Color.Black.copy(alpha = 0.42f))
                .graphicsLayer {
                    translationY = overlayPullDownY * 0.45f
                    alpha = (1f - (overlayPullDownY / 420f)).coerceIn(0.25f, 1f)
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (overlayPullDownY > 85f) onClose()
                            overlayPullDownY = 0f
                        },
                        onDragCancel = { overlayPullDownY = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            if (overlayPullDownY + dragAmount >= 0f) {
                                change.consume()
                                overlayPullDownY += dragAmount
                            }
                        }
                    )
                }
                .clickable { onClose() }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("MULTI CENTER", color = plate.seed, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.4.sp)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !previewsEnabled) {
                    TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                        Text("Enable app previews", color = plate.seed, fontSize = 12.sp)
                    }
                } else {
                    Text("${recentApps.size} recent", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }

            if (recentApps.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No open apps", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp)
                }
            } else {
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { recentApps.size })

                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(horizontal = 54.dp),
                    pageSpacing = (-96).dp,
                    beyondViewportPageCount = 3,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { index ->
                    val card = recentApps[index]
                    val pageOffset = (pagerState.currentPage - index) + pagerState.currentPageOffsetFraction
                    val absOff = pageOffset.absoluteValue.coerceIn(0f, 2f)
                    var dragY by remember(card.packageName) { mutableFloatStateOf(0f) }

                    Column(
                        modifier = Modifier
                            .zIndex(10f - absOff * 3f + index * 0.01f)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val scale = (1f - absOff * 0.10f).coerceIn(0.76f, 1f)
                                scaleX = scale
                                scaleY = scale
                                rotationY = tiltDeg
                                cameraDistance = 12f * density
                                translationY = dragY + absOff * 16f
                                alpha = (1f + (dragY / 320f)).coerceIn(0.15f, 1f) * (1f - absOff * 0.22f).coerceIn(0.45f, 1f)
                            }
                            .pointerInput(card.packageName) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        when {
                                            dragY < -95f -> onDismissCard(card.packageName)
                                            dragY > 85f -> onClose()
                                        }
                                        dragY = 0f
                                    },
                                    onDragCancel = { dragY = 0f },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragY += dragAmount
                                    }
                                )
                            }
                            .clickable {
                                onClose()
                                onResumeApp(card.packageName)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // App Header (Icon + Title floating cleanly above card)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, bottom = 10.dp)
                        ) {
                            FramelessAppIcon(
                                drawable = card.icon,
                                contentDescription = card.label,
                                widthPx = 68,
                                heightPx = 68,
                                iconShape = iconShape,
                                homeStyle = HomeStylePreset.CLEAN_CLASSIC,
                                accentColor = plate.seed
                            )
                            Text(
                                text = card.label,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val preview = if (previewsEnabled) MultiCenterPreviewService.previewOf(card.packageName) else null
                        if (preview != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(468.dp)
                                    .shadow(24.dp, RoundedCornerShape(32.dp))
                                    .clip(RoundedCornerShape(32.dp))
                                    .background(Color(0xFF0C1115))
                                    .border(1.2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(32.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = remember(preview) { preview.asImageBitmap() },
                                    contentDescription = "${card.label} app preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        } else {
                            // Solid Opaque Standing Card with Depth Shadow (no bleed-through!)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(468.dp)
                                    .shadow(elevation = 24.dp, shape = RoundedCornerShape(32.dp), clip = false)
                                    .clip(RoundedCornerShape(32.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF1A242B), Color(0xFF11181D), Color(0xFF0C1115))
                                        )
                                    )
                                    .border(1.2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(32.dp))
                                    .padding(22.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    // Accent top bar
                                    Box(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(plate.seed)
                                    )
                                    FramelessAppIcon(
                                        drawable = card.icon,
                                        contentDescription = card.label,
                                        widthPx = 160,
                                        heightPx = 160,
                                        iconShape = iconShape,
                                        homeStyle = HomeStylePreset.CLEAN_CLASSIC,
                                        accentColor = plate.seed
                                    )
                                    Text(card.label, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    if (previewsEnabled) {
                                        Text("App preview unavailable", color = plate.onSmokedMuted, fontSize = 11.sp)
                                    } else {
                                        Text(card.packageName, color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (!card.notificationSnippet.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Color.White.copy(alpha = 0.09f))
                                                .padding(12.dp)
                                        ) {
                                            Text(
                                                text = card.notificationSnippet,
                                                color = Color.White.copy(alpha = 0.9f),
                                                fontSize = 12.sp,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "Swipe up to close · Pull down for Desktop",
                                    color = plate.seed.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Close All Button (sits cleanly above 3-button nav bar)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(plate.seed)
                        .clickable { onClearAll() }
                        .padding(horizontal = 30.dp, vertical = 12.dp)
                ) {
                    Text("Close All", color = Color(0xFF06130E), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}
