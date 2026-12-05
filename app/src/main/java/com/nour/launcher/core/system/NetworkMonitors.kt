package com.nour.launcher.core.system

import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.TrafficStats
import com.nour.launcher.core.model.MonthlyDataUsage
import com.nour.launcher.core.model.NetworkSpeedSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Lifecycle-scoped live internet download/upload monitor for the Top Info Bar
 * and 00 Page default hero card. Zero special permissions required.
 */
class NetworkSpeedMonitor {
    fun observeSpeed(intervalMs: Long = 1000L): Flow<NetworkSpeedSample> = flow {
        var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        var lastTime = System.currentTimeMillis()
        emit(NetworkSpeedSample())
        while (currentCoroutineContext().isActive) {
            delay(intervalMs)
            val now = System.currentTimeMillis()
            val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            val elapsedSec = ((now - lastTime).coerceAtLeast(1L)) / 1000.0
            val dl = ((rx - lastRx).coerceAtLeast(0L) / elapsedSec).toLong()
            val ul = ((tx - lastTx).coerceAtLeast(0L) / elapsedSec).toLong()
            lastRx = rx
            lastTx = tx
            lastTime = now
            emit(NetworkSpeedSample(downloadBytesPerSec = dl, uploadBytesPerSec = ul))
        }
    }.flowOn(Dispatchers.IO)
}

/**
 * Queries monthly Mobile & Wi-Fi data usage across the Day 1 - Day 30 cycle
 * (auto-resetting on the 1st of every month) for the default 00 Page hero widget.
 */
class MonthlyDataCycleMonitor(
    private val context: Context,
    private val permissionOrchestrator: PermissionOrchestrator
) {
    fun queryMonthlyCycle(cycleStartDay: Int = 1): MonthlyDataUsage {
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val startDay = cycleStartDay.coerceIn(1, 28)
        val cycleStart = if (today.dayOfMonth >= startDay) {
            today.withDayOfMonth(startDay)
        } else {
            today.minusMonths(1).withDayOfMonth(startDay)
        }
        val maxEndDay = minOf(30, cycleStart.lengthOfMonth())
        val cycleEnd = cycleStart.withDayOfMonth(maxEndDay)
        val dayIndex = ((today.toEpochDay() - cycleStart.toEpochDay()).toInt() + 1).coerceIn(1, 30)
        val fmt = DateTimeFormatter.ofPattern("MMM d")
        val label = "${cycleStart.format(fmt)} – ${cycleEnd.format(fmt)}"

        if (!permissionOrchestrator.isUsageAccessGranted()) {
            return MonthlyDataUsage(
                cycleDay = dayIndex,
                cycleTotalDays = 30,
                cycleRangeLabel = label,
                hasUsagePermission = false
            )
        }

        val startMs = cycleStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = System.currentTimeMillis()
        val nsm = context.getSystemService(NetworkStatsManager::class.java)
            ?: return MonthlyDataUsage(cycleDay = dayIndex, cycleRangeLabel = label, hasUsagePermission = false)

        val mobileBytes = runCatching {
            val bucket = nsm.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, null, startMs, endMs)
            bucket.rxBytes + bucket.txBytes
        }.getOrDefault(0L)

        val wifiBytes = runCatching {
            val bucket = nsm.querySummaryForDevice(ConnectivityManager.TYPE_WIFI, "", startMs, endMs)
            bucket.rxBytes + bucket.txBytes
        }.getOrDefault(0L)

        return MonthlyDataUsage(
            mobileBytes = mobileBytes,
            wifiBytes = wifiBytes,
            cycleDay = dayIndex,
            cycleTotalDays = 30,
            cycleRangeLabel = label,
            hasUsagePermission = true
        )
    }
}
