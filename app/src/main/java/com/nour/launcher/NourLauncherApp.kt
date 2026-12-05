package com.nour.launcher

import android.app.Application
import com.nour.launcher.core.data.LauncherDatabase
import com.nour.launcher.core.data.LauncherPreferencesRepository
import com.nour.launcher.core.system.AppRepository
import com.nour.launcher.core.system.HardwareControlBridge
import com.nour.launcher.core.system.LauncherAppWidgetController
import com.nour.launcher.core.system.MonthlyDataCycleMonitor
import com.nour.launcher.core.system.NetworkSpeedMonitor
import com.nour.launcher.core.system.PermissionOrchestrator
import com.nour.launcher.core.system.RecentAppsProvider

class NourLauncherApp : Application() {
    lateinit var preferences: LauncherPreferencesRepository private set
    lateinit var database: LauncherDatabase private set
    lateinit var permissions: PermissionOrchestrator private set
    lateinit var appRepository: AppRepository private set
    lateinit var hardwareBridge: HardwareControlBridge private set
    lateinit var speedMonitor: NetworkSpeedMonitor private set
    lateinit var dataCycleMonitor: MonthlyDataCycleMonitor private set
    lateinit var recentAppsProvider: RecentAppsProvider private set
    lateinit var widgetController: LauncherAppWidgetController private set

    override fun onCreate() {
        super.onCreate()
        preferences = LauncherPreferencesRepository(this)
        database = LauncherDatabase.getInstance(this)
        permissions = PermissionOrchestrator(this)
        appRepository = AppRepository(this)
        hardwareBridge = HardwareControlBridge(this)
        speedMonitor = NetworkSpeedMonitor()
        dataCycleMonitor = MonthlyDataCycleMonitor(this, permissions)
        recentAppsProvider = RecentAppsProvider(this, appRepository)
        widgetController = LauncherAppWidgetController(this)
    }
}
