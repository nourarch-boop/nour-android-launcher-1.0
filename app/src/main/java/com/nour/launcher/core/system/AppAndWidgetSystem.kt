package com.nour.launcher.core.system

import android.app.usage.UsageStatsManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import com.nour.launcher.core.model.AppFunctionalCategory
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.RecentAppCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Multi-profile app discovery via LauncherApps + 3-tier offline functional
 * categorization for End Page (EP).
 */
class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val catalogScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val catalogLock = Mutex()
    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    init {
        // The repository lives for the process, including while a store is in the foreground.
        launcherApps?.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) =
                updatePackages(setOf(packageName), user)

            override fun onPackageChanged(packageName: String, user: UserHandle) =
                updatePackages(setOf(packageName), user)

            override fun onPackageRemoved(packageName: String, user: UserHandle) =
                updatePackages(setOf(packageName), user, available = false)

            override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) =
                updatePackages(packageNames.toSet(), user)

            override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) {
                if (!replacing) updatePackages(packageNames.toSet(), user, available = false)
            }
        }, Handler(Looper.getMainLooper()))
    }

    suspend fun loadInstalledApps() = catalogLock.withLock {
        val installed = withContext(Dispatchers.IO) {
            userManager?.userProfiles.orEmpty().flatMap { loadActivities(null, it) }
        }
        _apps.value = installed.sortedBy { it.label.lowercase() }
    }

    private fun updatePackages(packages: Set<String>, user: UserHandle, available: Boolean = true) {
        if (packages.isEmpty()) return
        catalogScope.launch {
            catalogLock.withLock {
                val updated = if (available) {
                    withContext(Dispatchers.IO) { packages.flatMap { loadActivities(it, user) } }
                } else {
                    emptyList()
                }
                val unchanged = _apps.value.filterNot { it.userHandle == user && it.packageName in packages }
                _apps.value = (unchanged + updated).sortedBy { it.label.lowercase() }
            }
        }
    }

    private fun loadActivities(packageName: String?, profile: UserHandle): List<AppInfo> {
        val activities = try {
            launcherApps?.getActivityList(packageName, profile).orEmpty()
        } catch (_: SecurityException) {
            // A work profile can become unavailable while the package event is in flight.
            emptyList()
        }
        return activities.mapNotNull { activity ->
            val info = activity.applicationInfo
            if (info.packageName == context.packageName) return@mapNotNull null

            val label = activity.label.toString()
            AppInfo(
                packageName = info.packageName,
                className = activity.componentName.className,
                label = label,
                category = classifyApp(info, label),
                userHandle = profile,
                icon = runCatching { activity.getIcon(0) }.getOrNull(),
                firstInstallTime = activity.firstInstallTime
            )
        }
    }

    fun launchApp(app: AppInfo) {
        runCatching {
            launcherApps?.startMainActivity(app.componentName, app.userHandle, null, null)
        }
    }

    fun launchPackage(packageName: String) {
        val target = _apps.value.firstOrNull { it.packageName == packageName }
        if (target != null) {
            launchApp(target)
        } else {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) context.startActivity(intent)
        }
    }

    private fun classifyApp(info: ApplicationInfo, label: String): AppFunctionalCategory {
        return when (info.category) {
            ApplicationInfo.CATEGORY_GAME -> AppFunctionalCategory.GAMES
            ApplicationInfo.CATEGORY_SOCIAL -> AppFunctionalCategory.SOCIAL
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppFunctionalCategory.PRODUCTIVITY
            ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> AppFunctionalCategory.MEDIA
            ApplicationInfo.CATEGORY_IMAGE -> AppFunctionalCategory.PHOTOGRAPHY
            ApplicationInfo.CATEGORY_MAPS, ApplicationInfo.CATEGORY_NEWS -> AppFunctionalCategory.UTILITIES
            else -> classifyByHeuristics(info.packageName.lowercase(), label.lowercase())
        }
    }

    private fun classifyByHeuristics(pkg: String, label: String): AppFunctionalCategory = when {
        listOf("whatsapp", "telegram", "instagram", "facebook", "discord", "signal", "messenger", "chat", "sms", "dialer", "phone")
            .any { pkg.contains(it) || label.contains(it) } -> AppFunctionalCategory.SOCIAL
        listOf("gmail", "mail", "docs", "sheets", "slides", "drive", "calendar", "notes", "keep", "notion", "office", "slack", "teams")
            .any { pkg.contains(it) || label.contains(it) } -> AppFunctionalCategory.PRODUCTIVITY
        listOf("spotify", "youtube", "music", "netflix", "podcast", "vlc", "player", "radio", "soundcloud")
            .any { pkg.contains(it) || label.contains(it) } -> AppFunctionalCategory.MEDIA
        listOf("camera", "photo", "gallery", "lightroom", "snapseed", "sketch")
            .any { pkg.contains(it) || label.contains(it) } -> AppFunctionalCategory.PHOTOGRAPHY
        listOf("bank", "pay", "wallet", "finance", "amazon", "shop", "uber", "careem", "talabat", "noon")
            .any { pkg.contains(it) || label.contains(it) } -> AppFunctionalCategory.FINANCE
        listOf("calc", "clock", "files", "settings", "browser", "chrome", "firefox", "vpn", "weather", "compass")
            .any { pkg.contains(it) || label.contains(it) } -> AppFunctionalCategory.UTILITIES
        else -> AppFunctionalCategory.OTHER
    }
}

/** Provides recently used apps for Multi Center via UsageStatsManager + real device-wide background closing. */
class RecentAppsProvider(
    private val context: Context,
    private val appRepository: AppRepository
) {
    private val activityManager = context.getSystemService(android.app.ActivityManager::class.java)
    private val prefs = context.getSharedPreferences("nour_recents_prefs", Context.MODE_PRIVATE)
    private val dismissedAt = mutableMapOf<String, Long>()
    private var clearedAllAt: Long = prefs.getLong("cleared_all_at", 0L)

    fun closeApp(packageName: String) {
        dismissedAt[packageName] = System.currentTimeMillis()
        runCatching { activityManager?.killBackgroundProcesses(packageName) }
    }

    /**
     * Closes ALL opened / background apps across the entire device (not just the cards on screen):
     * kills background processes for every visible card, every recently used app in the last 24h,
     * every running app process, and every installed launchable app (excluding Nour Launcher itself).
     */
    fun closeAll(visiblePackages: List<String>): Int {
        val now = System.currentTimeMillis()
        clearedAllAt = now
        prefs.edit().putLong("cleared_all_at", now).apply()

        val targets = linkedSetOf<String>()
        targets.addAll(visiblePackages)

        // All apps used in the last 24 hours
        val usm = context.getSystemService(UsageStatsManager::class.java)
        runCatching {
            usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 1000L * 60 * 60 * 24, now)
                ?.forEach { targets.add(it.packageName) }
        }

        // All currently running app processes
        runCatching {
            activityManager?.runningAppProcesses?.forEach { proc ->
                proc.pkgList?.forEach { targets.add(it) }
            }
        }

        // All installed user-launchable apps (catches any backgrounded app missed by usage stats)
        appRepository.apps.value.forEach { targets.add(it.packageName) }

        // Never kill Nour Launcher itself or Android SystemUI
        targets.remove(context.packageName)
        targets.remove("com.android.systemui")
        targets.remove("android")

        targets.forEach { pkg ->
            dismissedAt[pkg] = now
            runCatching { activityManager?.killBackgroundProcesses(pkg) }
        }
        return targets.size
    }

    fun loadRecentApps(limit: Int = 20): List<RecentAppCard> {
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val end = System.currentTimeMillis()
        val start = end - 1000L * 60 * 60 * 24 // last 24h
        val stats = runCatching {
            usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end).orEmpty()
        }.getOrDefault(emptyList())

        val snippets = LauncherNotificationListener.notificationSnippets.value
        val byPkg = appRepository.apps.value.associateBy { it.packageName }

        val fromUsage = stats
            .filter {
                val closedTime = maxOf(dismissedAt[it.packageName] ?: 0L, clearedAllAt)
                it.lastTimeUsed > closedTime &&
                    it.packageName != context.packageName &&
                    byPkg.containsKey(it.packageName)
            }
            .sortedByDescending { it.lastTimeUsed }
            .distinctBy { it.packageName }
            .take(limit)
            .map { st ->
                val app = byPkg.getValue(st.packageName)
                RecentAppCard(
                    packageName = app.packageName,
                    label = app.label,
                    icon = app.icon,
                    lastUsedMillis = st.lastTimeUsed,
                    notificationSnippet = snippets[app.packageName]
                )
            }

        if (fromUsage.isNotEmpty() || dismissedAt.isNotEmpty() || clearedAllAt > 0L) return fromUsage

        // Graceful fallback before Usage Access is granted
        return appRepository.apps.value.take(limit).map { app ->
            RecentAppCard(
                packageName = app.packageName,
                label = app.label,
                icon = app.icon,
                lastUsedMillis = System.currentTimeMillis(),
                notificationSnippet = snippets[app.packageName]
            )
        }
    }
}

/** Manages AppWidgetHost + cached AppWidgetHostViews for 00 Page & Home widgets. */
class LauncherAppWidgetController(private val context: Context) {
    val appWidgetManager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val appWidgetHost: AppWidgetHost = AppWidgetHost(context, HOST_ID)
    private val viewPool = mutableMapOf<Int, AppWidgetHostView>()

    fun startListening() = runCatching { appWidgetHost.startListening() }
    fun stopListening() = runCatching { appWidgetHost.stopListening() }

    fun installedProviders(): List<AppWidgetProviderInfo> =
        appWidgetManager.installedProviders.sortedBy { it.loadLabel(context.packageManager) }

    fun getOrCreateView(appWidgetId: Int): AppWidgetHostView? {
        viewPool[appWidgetId]?.let { return it }
        val info = appWidgetManager.getAppWidgetInfo(appWidgetId) ?: return null
        val view = appWidgetHost.createView(context, appWidgetId, info)
        view.setAppWidget(appWidgetId, info)
        viewPool[appWidgetId] = view
        return view
    }

    fun deleteWidget(appWidgetId: Int) {
        viewPool.remove(appWidgetId)
        appWidgetHost.deleteAppWidgetId(appWidgetId)
    }

    companion object {
        const val HOST_ID = 1042
    }
}
