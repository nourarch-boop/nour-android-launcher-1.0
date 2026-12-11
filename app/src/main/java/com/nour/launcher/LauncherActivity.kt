package com.nour.launcher

import android.Manifest
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.lifecycleScope
import androidx.room.withTransaction
import com.nour.launcher.core.data.DOCK_GROUP_ITEM
import com.nour.launcher.core.data.WorkspaceContainer
import com.nour.launcher.core.data.WorkspaceItemEntity
import com.nour.launcher.core.model.AppInfo
import com.nour.launcher.core.model.GestureAction
import com.nour.launcher.core.model.LauncherSettingsState
import com.nour.launcher.core.model.MonthlyDataUsage
import com.nour.launcher.core.model.NetworkSpeedSample
import com.nour.launcher.core.data.RAM_WIDGET_KEY
import com.nour.launcher.core.model.RecentAppCard
import com.nour.launcher.core.system.HardwareControlState
import com.nour.launcher.core.system.LauncherAccessibilityService
import com.nour.launcher.core.system.LauncherNotificationListener
import com.nour.launcher.core.system.MultiCenterPreviewService
import com.nour.launcher.core.system.NetworkSpeedStatusService
import com.nour.launcher.core.system.PermissionChecklistItem
import com.nour.launcher.core.system.ScreenRecordingService
import com.nour.launcher.core.ui.NourLauncherTheme
import com.nour.launcher.core.ui.clearIconBitmapCache
import com.nour.launcher.feature.home.LauncherRootScreen
import com.nour.launcher.feature.home.MAX_FAVORITES
import com.nour.launcher.feature.home.NewWidgetPosition
import com.nour.launcher.feature.onboarding.PermissionsWizardScreen
import com.nour.launcher.feature.settings.SettingsScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LauncherActivity : ComponentActivity() {

    private lateinit var app: NourLauncherApp
    private val favoritesFlow by lazy { app.database.workspaceDao().observeByContainer(WorkspaceContainer.FAVORITES) }

    private var permissionItems by mutableStateOf<List<PermissionChecklistItem>>(emptyList())
    private var showPermissionsWizard by mutableStateOf(false)
    private var openVolumeTab by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)
    private var canSearchContacts by mutableStateOf(false)
    private var contactsPermissionBlocked = false
    private var controlCenterVisible by mutableStateOf(false)
    private var hubVisible by mutableStateOf(false)
    private var searchVisible by mutableStateOf(false)
    private var drawerVisible by mutableStateOf(false)
    private var multiCenterVisible by mutableStateOf(false)
    private var homePressTick by mutableStateOf(0)
    private var ramRefreshTick by mutableStateOf(0)
    private var volumeHudVisible by mutableStateOf(false)
    private var volumeHudDragging by mutableStateOf(false)
    private var soundBarsAllowed by mutableStateOf(false)
    private var launcherResumed by mutableStateOf(false)
    private var soundBarsPermissionBlocked = false
    private var hwState by mutableStateOf(HardwareControlState())
    private val soundModeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            hwState = app.hardwareBridge.readState()
        }
    }
    private var monthlyUsage by mutableStateOf(MonthlyDataUsage())
    private var recentApps by mutableStateOf<List<RecentAppCard>>(emptyList())
    private var volumeDismissJob: Job? = null
    private var pendingWidgetId: Int = -1
    private var pendingWidgetHomePage: Int? = null
    private var pendingWidgetPosition: NewWidgetPosition? = null

    private val runtimePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshPermissions() }

    private val contactsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        contactsPermissionBlocked = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
        refreshPermissions()
    }

    private val soundBarsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        soundBarsAllowed = granted
        soundBarsPermissionBlocked = !granted && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
    }

    private fun requestSoundBarsAccess() {
        if (soundBarsPermissionBlocked) {
            roleAndSettingsLauncher.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        } else {
            soundBarsPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestContactsAccess() {
        if (contactsPermissionBlocked) {
            roleAndSettingsLauncher.launch(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            )
        } else {
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    private val roleAndSettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshPermissions() }

    private val screenRecordConsent = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val consent = result.data ?: return@registerForActivityResult
        if (result.resultCode == RESULT_OK) {
            runCatching { ScreenRecordingService.start(this, consent) }
                .onFailure {
                    Toast.makeText(this, "Couldn't start screen recording", Toast.LENGTH_SHORT).show()
                }
        }
    }

    private fun toggleScreenRecording() {
        if (ScreenRecordingService.isRecording.value) {
            ScreenRecordingService.stop(this)
            return
        }

        val manager = getSystemService(MediaProjectionManager::class.java)
        val request = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        controlCenterVisible = false
        try {
            screenRecordConsent.launch(request)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Screen recording is unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && pendingWidgetId != -1) {
            saveBoundWidget(pendingWidgetId, pendingWidgetHomePage, pendingWidgetPosition)
        } else if (pendingWidgetId != -1) {
            app.widgetController.deleteWidget(pendingWidgetId)
        }
        pendingWidgetId = -1
        pendingWidgetHomePage = null
        pendingWidgetPosition = null
    }

    private var pendingUninstallKey: String? = null

    private val uninstallApp = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uninstallKey = pendingUninstallKey
        pendingUninstallKey = null
        when (result.resultCode) {
            RESULT_OK -> lifecycleScope.launch {
                app.appRepository.loadInstalledApps()
                if (uninstallKey != null && app.appRepository.apps.value.none { it.key == uninstallKey }) {
                    app.database.workspaceDao().deleteEntryByKey(WorkspaceContainer.FAVORITES, uninstallKey)
                }
            }
            RESULT_FIRST_USER -> showUninstallUnavailable()
        }
    }

    private fun requestUninstall(appInfo: AppInfo) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", appInfo.packageName, null))
            .putExtra(Intent.EXTRA_USER, appInfo.userHandle)
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        pendingUninstallKey = appInfo.key
        try {
            uninstallApp.launch(intent)
        } catch (_: ActivityNotFoundException) {
            pendingUninstallKey = null
            showUninstallUnavailable()
        } catch (_: SecurityException) {
            pendingUninstallKey = null
            showUninstallUnavailable()
        }
    }

    private fun showUninstallUnavailable() {
        Toast.makeText(this, "Android couldn't uninstall this app", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingUninstallKey = savedInstanceState?.getString("pending_uninstall_key")
        pendingWidgetId = savedInstanceState?.getInt("pending_widget_id", -1) ?: -1
        pendingWidgetHomePage = savedInstanceState?.getInt("pending_widget_home_page", -1)?.takeIf { it >= 0 }
        pendingWidgetPosition = savedInstanceState?.getIntArray("pending_widget_position")?.let { values ->
            NewWidgetPosition(IntOffset(values[0], values[1]), values[2])
        }
        enableEdgeToEdge()
        enableHighRefreshRate()
        app = application as NourLauncherApp

        lifecycleScope.launch {
            app.appRepository.loadInstalledApps()
            seedInitialHomeItemsIfEmpty()
            seedFavorites()
            seedRamWidget()
            if (intent.action == LauncherAccessibilityService.ACTION_OPEN_MULTI_CENTER && !multiCenterVisible) {
                openMultiCenter()
            }
            if (intent.action == ACTION_OPEN_HUB) openHub()
        }
        NetworkSpeedStatusService.start(this)

        setContent {
            val loadedSettings by app.preferences.settingsFlow.collectAsState(initial = null)
            val settings = loadedSettings ?: return@setContent
            val apps by app.appRepository.apps.collectAsState()
            val homeItems by app.database.workspaceDao().observeByContainer(WorkspaceContainer.HOME).collectAsState(initial = emptyList())
            val favoriteItems by favoritesFlow.collectAsState(initial = emptyList())
            val dockItems by app.database.workspaceDao().observeByContainer(WorkspaceContainer.DOCK).collectAsState(initial = emptyList())
            val preHomeWidgets by app.database.workspaceDao().observeByContainer(WorkspaceContainer.PRE_HOME_00).collectAsState(initial = emptyList())
            val homeWidgets by app.database.workspaceDao().observeByContainer(WorkspaceContainer.HOME_WIDGET).collectAsState(initial = emptyList())
            val speed by remember { app.speedMonitor.observeSpeed(1000L) }
                .collectAsStateWithLifecycle(initialValue = NetworkSpeedSample())
            val mediaState by LauncherNotificationListener.mediaState.collectAsState()
            val screenRecording by ScreenRecordingService.isRecording.collectAsState()

            LaunchedEffect(loadedSettings?.onboardingCompleted) {
                val done = loadedSettings?.onboardingCompleted ?: return@LaunchedEffect
                if (!done) {
                    refreshPermissions()
                    showPermissionsWizard = true
                }
            }

            NourLauncherTheme(
                seedColorArgb = settings.seedColorArgb,
                darkMode = settings.darkMode
            ) {
                when {
                    showPermissionsWizard -> {
                        PermissionsWizardScreen(
                            items = permissionItems,
                            onRequestPermission = { item -> requestPermissionItem(item) },
                            onContinue = {
                                showPermissionsWizard = false
                                lifecycleScope.launch { app.preferences.setOnboardingCompleted(true) }
                            }
                        )
                    }

                    showSettings -> {
                        SettingsScreen(
                            startOnVolume = openVolumeTab,
                            ramWidgets = remember(homeWidgets, preHomeWidgets) {
                                (homeWidgets + preHomeWidgets).filter { it.componentKey == RAM_WIDGET_KEY }
                            },
                            speed = speed,
                            settings = settings,
                            soundBarsAllowed = soundBarsAllowed,
                            onRequestSoundBars = ::requestSoundBarsAccess,
                            volumePreview = {
                                com.nour.launcher.feature.home.HomeVolumeControl(
                                    settings.volumeControl, hwState, soundBarsAllowed, launcherResumed,
                                    ::requestSoundBarsAccess, ::changeLinkedVolume, ::toggleAllMute, {}
                                )
                            },
                            previewApp = apps.firstOrNull { it.packageName == "com.android.settings" } ?: apps.firstOrNull(),
                            onUpdateSettings = { transform ->
                                lifecycleScope.launch { app.preferences.updateSettings(transform) }
                            },
                            onSetGesture = { trigger, action ->
                                lifecycleScope.launch { app.preferences.setGestureBinding(trigger, action) }
                            },
                            onOpenPermissionsWizard = {
                                refreshPermissions()
                                showSettings = false
                                showPermissionsWizard = true
                            },
                            onClose = { showSettings = false }
                        )
                    }

                    else -> {
                        LauncherRootScreen(
                            settings = settings,
                            apps = apps,
                            homeItems = homeItems,
                            dockItems = dockItems,
                            favoriteItems = favoriteItems,
                            onAddFavorite = ::addFavorite,
                            onMoveFavorites = { folder, page, position ->
                                lifecycleScope.launch {
                                    app.database.workspaceDao().moveItem(folder.id, page, position.x, position.y)
                                }
                            },
                            preHomeWidgets = preHomeWidgets,
                            homeWidgets = homeWidgets,
                            speed = speed,
                            monthlyUsage = monthlyUsage,
                            hwState = hwState,
                            mediaState = mediaState,
                            recentApps = recentApps,
                            controlCenterVisible = controlCenterVisible,
                            hubVisible = hubVisible,
                            onOpenHub = ::openHub,
                            onDismissHub = { hubVisible = false },
                            screenRecording = screenRecording,
                            onToggleScreenRecording = ::toggleScreenRecording,
                            searchVisible = searchVisible,
                            canSearchContacts = canSearchContacts,
                            onRequestContactsAccess = ::requestContactsAccess,
                            drawerVisible = drawerVisible,
                            volumeHudVisible = volumeHudVisible,
                            soundBarsAllowed = soundBarsAllowed,
                            soundBarsActive = launcherResumed,
                            onRequestSoundBars = ::requestSoundBarsAccess,
                            onHomeVolumeChange = ::changeLinkedVolume,
                            onHomeToggleMute = ::toggleAllMute,
                            multiCenterVisible = multiCenterVisible,
                            homePressTick = homePressTick,
                            widgetController = app.widgetController,
                            hwBridge = app.hardwareBridge,
                            onLaunchApp = { app.appRepository.launchApp(it) },
                            onUninstallApp = ::requestUninstall,
                            onResumePackage = { app.appRepository.launchPackage(it) },
                            onPlaceAppOnHome = { appToAdd, homePageIdx, cx, cy ->
                                lifecycleScope.launch {
                                    app.database.workspaceDao().upsert(
                                        WorkspaceItemEntity(
                                            type = "APP",
                                            container = WorkspaceContainer.HOME,
                                            pageIndex = homePageIdx,
                                            cellX = cx,
                                            cellY = cy,
                                            componentKey = appToAdd.key
                                        )
                                    )
                                }
                            },
                            onBatchAddAppsToHome = { placements, targetHomeIdx ->
                                lifecycleScope.launch {
                                    app.database.workspaceDao().insertAll(
                                        placements.map { (appToAdd, position) ->
                                            WorkspaceItemEntity(
                                                type = "APP",
                                                container = WorkspaceContainer.HOME,
                                                pageIndex = targetHomeIdx,
                                                cellX = position.x,
                                                cellY = position.y,
                                                componentKey = appToAdd.key
                                            )
                                        }
                                    )
                                }
                            },
                            onPlaceAppInDock = { appInfo -> placeInDock(WorkspaceItemEntity(
                                type = "APP",
                                container = WorkspaceContainer.DOCK,
                                pageIndex = 0,
                                cellX = 0,
                                cellY = 0,
                                componentKey = appInfo.key
                            )) },
                            onMoveHomeItem = { item, homePageIdx, cx, cy ->
                                lifecycleScope.launch {
                                    // Moving from Dock to Home or relocating within Home
                                    app.database.workspaceDao().upsert(
                                        item.copy(
                                            container = WorkspaceContainer.HOME,
                                            pageIndex = homePageIdx,
                                            cellX = cx,
                                            cellY = cy
                                        )
                                    )
                                }
                            },
                            onMoveItemToDock = ::placeInDock,
                            onReorderDock = ::reorderDock,
                            onGroupDockApps = ::groupDockApps,
                            onUngroupDockApp = ::ungroupDockApp,
                            onRemoveHomeItem = { item ->
                                lifecycleScope.launch {
                                    app.database.workspaceDao().deleteById(item.id)
                                }
                            },
                            onAddHomePage = {
                                lifecycleScope.launch {
                                    app.preferences.updateSettings { it.copy(homePageCount = (it.homePageCount + 1).coerceAtMost(9)) }
                                }
                            },
                            onRemoveLastHomePage = {
                                lifecycleScope.launch {
                                    val dao = app.database.workspaceDao()
                                    val lastPage = (settings.homePageCount - 1).coerceAtLeast(1)
                                    dao.listByContainer(WorkspaceContainer.FAVORITES)
                                        .firstOrNull { it.type == "FOLDER" && it.pageIndex >= lastPage }
                                        ?.let { dao.moveItem(it.id, pageIndex = -1, cellX = 0, cellY = 0) }
                                    app.preferences.updateSettings { it.copy(homePageCount = (it.homePageCount - 1).coerceAtLeast(1)) }
                                }
                            },
                            onGestureAction = { action, scrollToPage -> handleGestureAction(action, scrollToPage) },
                            onRequestAddWidget = ::requestBindWidget,
                            onRemoveWidget = { item ->
                                lifecycleScope.launch {
                                    item.appWidgetId?.let { app.widgetController.deleteWidget(it) }
                                    app.database.workspaceDao().deleteById(item.id)
                                }
                            },
                            onMoveWidget = { item, page, position, iconMoves ->
                                lifecycleScope.launch {
                                    val database = app.database
                                    val dao = database.workspaceDao()
                                    database.withTransaction {
                                        if (dao.moveWidget(item.id, page, position.x, position.y) != 0) {
                                            iconMoves.forEach { move ->
                                                dao.moveItem(move.id, move.page, move.position.x, move.position.y)
                                            }
                                        }
                                    }
                                }
                            },
                            onResizeWidget = { item, widthPercent, heightDp ->
                                lifecycleScope.launch {
                                    app.database.workspaceDao().resizeWidget(item.id, widthPercent, heightDp)
                                }
                            },
                            onRequestUsagePermission = {
                                app.permissions.intentFor("usage_stats")?.let { roleAndSettingsLauncher.launch(it) }
                            },
                            onRefreshHwState = { hwState = app.hardwareBridge.readState() },
                            onCycleColorPlate = {
                                val palette = listOf(0xFF2EE59D, 0xFF22D3EE, 0xFF3B82F6, 0xFFFF9F1C, 0xFFA78BFA, 0xFFFB7185)
                                val next = palette[(palette.indexOf(settings.seedColorArgb) + 1) % palette.size]
                                lifecycleScope.launch { app.preferences.updateSettings { it.copy(seedColorArgb = next) } }
                            },
                            onOpenControlCenter = {
                                hwState = app.hardwareBridge.readState()
                                controlCenterVisible = true
                            },
                            onDismissControlCenter = { controlCenterVisible = false },
                            onDismissSearch = { searchVisible = false },
                            onOpenAppDrawer = {
                                drawerVisible = true
                                lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    val fresh = app.recentAppsProvider.loadRecentApps()
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                        recentApps = fresh
                                    }
                                }
                            },
                            onDismissAppDrawer = { drawerVisible = false },
                            onVolumeHudChange = { fraction ->
                                changeLinkedVolume(fraction)
                                wakeVolumeHud()
                            },
                            onVolumeHudDragChange = { dragging ->
                                volumeHudDragging = dragging
                                if (!dragging) wakeVolumeHud() else volumeDismissJob?.cancel()
                            },
                            onToggleMute = {
                                toggleAllMute()
                                wakeVolumeHud()
                            },
                            onToggleVibrate = {
                                app.hardwareBridge.toggleVibrate()
                                hwState = app.hardwareBridge.readState()
                                wakeVolumeHud()
                            },
                            onOpenMultiCenter = ::openMultiCenter,
                            onDismissRecentApp = { pkg ->
                                app.recentAppsProvider.closeApp(pkg)
                                recentApps = recentApps.filterNot { it.packageName == pkg }
                            },
                            onClearRecentApps = {
                                val visiblePkgs = recentApps.map { it.packageName }
                                recentApps = emptyList()
                                multiCenterVisible = false
                                lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                    app.recentAppsProvider.closeAll(visiblePkgs)
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                        android.widget.Toast.makeText(
                                            this@LauncherActivity,
                                            "Closed all background apps",
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            onCloseMultiCenter = { multiCenterVisible = false },
                            onOpenSettings = { openVolumeTab = false; showSettings = true },
                            onOpenVolumeSettings = { openVolumeTab = true; showSettings = true },
                            onCleanRam = { cleanRamNow() },
                            ramRefreshTick = ramRefreshTick
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_OPEN_CONTROL_CENTER) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            } else {
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
            showSettings = false
            searchVisible = false
            drawerVisible = false
            multiCenterVisible = false
            hubVisible = false
            hwState = app.hardwareBridge.readState()
            controlCenterVisible = true
            return
        }
        if (intent.action == ACTION_OPEN_HUB) {
            showSettings = false
            showPermissionsWizard = false
            volumeHudVisible = false
            openHub()
            return
        }
        if (intent.action == LauncherAccessibilityService.ACTION_OPEN_MULTI_CENTER) {
            showSettings = false
            showPermissionsWizard = false
            controlCenterVisible = false
            hubVisible = false
            searchVisible = false
            drawerVisible = false
            volumeHudVisible = false
            openMultiCenter()
            return
        }
        // Pressing the phone's Home button dismisses all overlays and returns to the primary Home page
        showSettings = false
        controlCenterVisible = false
        hubVisible = false
        searchVisible = false
        drawerVisible = false
        multiCenterVisible = false
        homePressTick++
    }

    override fun onStart() {
        super.onStart()
        app.widgetController.startListening()
        app.hardwareBridge.onLinkedVolumeChanged = { hwState = app.hardwareBridge.readState() }
        androidx.core.content.ContextCompat.registerReceiver(this, soundModeReceiver,
            IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() {
        super.onResume()
        launcherResumed = true
        soundBarsAllowed = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        enableHighRefreshRate()
        refreshPermissions()
        hwState = app.hardwareBridge.readState()
        monthlyUsage = app.dataCycleMonitor.queryMonthlyCycle()
    }

    override fun onPause() {
        launcherResumed = false
        super.onPause()
    }

    private fun changeLinkedVolume(fraction: Float) {
        app.hardwareBridge.setLinkedVolume(fraction)
        hwState = app.hardwareBridge.readState()
    }

    private fun toggleAllMute() {
        app.hardwareBridge.togglePopupMute()
        hwState = app.hardwareBridge.readState()
    }

    /**
     * Request up to 90 FPS (or highest supported >=90Hz mode) and hardware acceleration
     * for silky-smooth page transitions.
     */
    private fun enableHighRefreshRate() {
        window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return
        val currentMode = activeDisplay.mode
        val supported = activeDisplay.supportedModes
            .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
        // Prefer 90Hz mode if available, otherwise highest mode up to 90-120Hz
        val preferred = supported
            .filter { it.refreshRate in 88f..92f }
            .maxByOrNull { it.refreshRate }
            ?: supported.maxByOrNull { it.refreshRate }
        val attrs = window.attributes
        if (preferred != null) {
            attrs.preferredDisplayModeId = preferred.modeId
            attrs.preferredRefreshRate = preferred.refreshRate
        } else {
            attrs.preferredRefreshRate = 90f
        }
        window.attributes = attrs
    }

    override fun onStop() {
        app.widgetController.stopListening()
        app.hardwareBridge.onLinkedVolumeChanged = null
        unregisterReceiver(soundModeReceiver)
        super.onStop()
    }

    /**
     * Intercept physical Volume Up / Volume Down buttons to float the Nour Sketch Volume Knob HUD
     * for 2.0 seconds (suppressing stock Android volume slider inside the launcher).
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (app.hardwareBridge.handleVolumeKey(event)) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                hwState = app.hardwareBridge.readState()
                wakeVolumeHud()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (::app.isInitialized) app.hardwareBridge.launcherHasFocus = hasFocus
    }

    private fun wakeVolumeHud() {
        volumeHudVisible = true
        volumeDismissJob?.cancel()
        if (!volumeHudDragging) {
            volumeDismissJob = lifecycleScope.launch {
                delay(2000L)
                volumeHudVisible = false
            }
        }
    }

    private fun placeInDock(item: WorkspaceItemEntity) {
        val key = item.componentKey ?: return
        if (item.id != 0L && item.container == WorkspaceContainer.DOCK) return
        lifecycleScope.launch {
            val dock = WorkspaceContainer.DOCK
            val saved = app.database.withTransaction {
                val dao = app.database.workspaceDao()
                if (dao.containsApp(dock, key, item.id)) {
                    false
                } else {
                    val position = (dao.lastPosition(dock) ?: -1) + 1
                    dao.upsert(item.copy(container = dock, pageIndex = position, cellX = position, cellY = 0))
                    true
                }
            }
            if (!saved) Toast.makeText(this@LauncherActivity, "Already in Dock", Toast.LENGTH_SHORT).show()
        }
    }

    private fun reorderDock(sourceId: Long, targetId: Long) {
        lifecycleScope.launch {
            app.database.withTransaction {
                val dao = app.database.workspaceDao()
                val entries = dao.listByContainer(WorkspaceContainer.DOCK)
                    .filter { it.dockGroupId == null }.toMutableList()
                val fromIndex = entries.indexOfFirst { it.id == sourceId }
                val toIndex = entries.indexOfFirst { it.id == targetId }
                if (fromIndex == -1 || toIndex == -1 || fromIndex == toIndex) return@withTransaction
                entries.add(toIndex, entries.removeAt(fromIndex))
                entries.forEachIndexed { index, item ->
                    dao.moveItem(item.id, index, index, 0)
                }
            }
        }
    }

    private fun groupDockApps(sourceId: Long, targetId: Long) {
        lifecycleScope.launch {
            app.database.withTransaction {
                val dao = app.database.workspaceDao()
                val entries = dao.listByContainer(WorkspaceContainer.DOCK)
                val source = entries.firstOrNull { it.id == sourceId && it.dockGroupId == null && it.type == "APP" }
                    ?: return@withTransaction
                val target = entries.firstOrNull { it.id == targetId && it.dockGroupId == null && it.id != sourceId }
                    ?: return@withTransaction
                val groupId = when (target.type) {
                    DOCK_GROUP_ITEM -> target.id
                    "APP" -> {
                        val newGroup = dao.upsert(target.copy(id = 0, type = DOCK_GROUP_ITEM, componentKey = null))
                        dao.upsert(target.copy(dockGroupId = newGroup, pageIndex = 0, cellX = 0))
                        newGroup
                    }
                    else -> return@withTransaction
                }
                val position = if (target.type == "APP") 1 else
                    (entries.filter { it.dockGroupId == groupId }.maxOfOrNull { it.pageIndex } ?: -1) + 1
                dao.upsert(source.copy(dockGroupId = groupId, pageIndex = position, cellX = position))
            }
        }
    }

    private fun ungroupDockApp(item: WorkspaceItemEntity) {
        lifecycleScope.launch {
            app.database.withTransaction {
                val dao = app.database.workspaceDao()
                val entries = dao.listByContainer(WorkspaceContainer.DOCK)
                val member = entries.firstOrNull { it.id == item.id } ?: return@withTransaction
                val groupId = member.dockGroupId ?: return@withTransaction
                val remaining = entries.filter { it.dockGroupId == groupId && it.id != item.id }
                val group = entries.firstOrNull { it.id == groupId } ?: return@withTransaction
                val position = (entries.filter { it.dockGroupId == null }.maxOfOrNull { it.pageIndex } ?: -1) + 1
                dao.upsert(member.copy(dockGroupId = null, pageIndex = position, cellX = position))
                if (remaining.size <= 1) {
                    remaining.firstOrNull()?.let {
                        dao.upsert(it.copy(dockGroupId = null, pageIndex = group.pageIndex, cellX = group.cellX))
                    }
                    dao.deleteById(groupId)
                }
            }
        }
    }

    private fun cleanRamNow() {
        clearIconBitmapCache()
        MultiCenterPreviewService.clearPreviews()
        ramRefreshTick++

        // The OEM Memory screen has system privileges to offer Boost.
        val memoryScreen = ComponentName(
            "com.hmdglobal.memorycleaner",
            "com.hmdglobal.memorycleaner.SettingsActivity"
        )
        val activity = runCatching { packageManager.getActivityInfo(memoryScreen, 0) }.getOrNull()
        if (activity != null && activity.exported && activity.enabled &&
            (activity.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        ) {
            if (runCatching { startActivity(Intent().setComponent(memoryScreen)) }.isSuccess) return
        }

        if (!LauncherAccessibilityService.openSystemRecents()) {
            startActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))
        }
    }

    private fun openHub() {
        controlCenterVisible = false
        searchVisible = false
        drawerVisible = false
        multiCenterVisible = false
        hubVisible = true
    }

    private fun openMultiCenter() {
        recentApps = app.recentAppsProvider.loadRecentApps()
        multiCenterVisible = true
    }

    private fun handleGestureAction(action: GestureAction, scrollToPage: suspend (Int) -> Unit) {
        when (action) {
            GestureAction.NONE -> Unit
            GestureAction.OPEN_SEARCH -> {
                controlCenterVisible = false
                searchVisible = true
            }
            GestureAction.OPEN_CONTROL_CENTER -> {
                searchVisible = false
                hwState = app.hardwareBridge.readState()
                controlCenterVisible = true
            }
            GestureAction.OPEN_END_PAGE -> lifecycleScope.launch { scrollToPage(2) }
            GestureAction.OPEN_PRE_HOME -> lifecycleScope.launch { scrollToPage(0) }
            GestureAction.OPEN_MULTI_CENTER -> openMultiCenter()
            GestureAction.OPEN_HUB -> openHub()
            GestureAction.OPEN_SETTINGS -> {
                openVolumeTab = false
                showSettings = true
            }
            GestureAction.TAKE_SCREENSHOT -> LauncherAccessibilityService.takeScreenshot()
            GestureAction.LOCK_SCREEN -> LauncherAccessibilityService.lockScreen()
            GestureAction.EXPAND_NOTIFICATIONS -> LauncherAccessibilityService.expandNotifications(this)
            GestureAction.TOGGLE_FLASHLIGHT -> {
                app.hardwareBridge.toggleFlashlight()
                hwState = app.hardwareBridge.readState()
            }
        }
    }

    private fun refreshPermissions() {
        canSearchContacts = checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        permissionItems = app.permissions.evaluateAll()
    }

    private fun requestPermissionItem(item: PermissionChecklistItem) {
        if (item.id == "runtime") {
            runtimePermLauncher.launch(app.permissions.requiredRuntimePermissions())
            return
        }
        app.permissions.intentFor(item.id)?.let { roleAndSettingsLauncher.launch(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pending_uninstall_key", pendingUninstallKey)
        outState.putInt("pending_widget_id", pendingWidgetId)
        outState.putInt("pending_widget_home_page", pendingWidgetHomePage ?: -1)
        pendingWidgetPosition?.let {
            outState.putIntArray("pending_widget_position", intArrayOf(it.point.x, it.point.y, it.widthPercent))
        }
    }

    private fun requestBindWidget(info: AppWidgetProviderInfo?, homePage: Int?, position: NewWidgetPosition?) {
        if (info == null) {
            saveBoundWidget(null, homePage, position)
            return
        }
        if (pendingWidgetId != -1) return
        val widgetId = app.widgetController.appWidgetHost.allocateAppWidgetId()
        try {
            val allowed = app.widgetController.appWidgetManager.bindAppWidgetIdIfAllowed(widgetId, info.provider)
            if (allowed) {
                saveBoundWidget(widgetId, homePage, position)
            } else {
                pendingWidgetId = widgetId
                pendingWidgetHomePage = homePage
                pendingWidgetPosition = position
                bindWidgetLauncher.launch(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                })
            }
        } catch (_: ActivityNotFoundException) {
            pendingWidgetId = -1
            pendingWidgetHomePage = null
            pendingWidgetPosition = null
            app.widgetController.deleteWidget(widgetId)
            Toast.makeText(this, "Android couldn't open widget setup", Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun seedRamWidget() {
        val state = getSharedPreferences("ram_widget_setup", MODE_PRIVATE)
        if (state.getBoolean("added", false)) return
        app.database.withTransaction {
            val dao = app.database.workspaceDao()
            if (dao.listByContainer(WorkspaceContainer.PRE_HOME_00).none { it.componentKey == RAM_WIDGET_KEY }) {
                val order = (dao.lastPosition(WorkspaceContainer.PRE_HOME_00) ?: 0) + 1
                dao.upsert(WorkspaceItemEntity(type = "WIDGET", container = WorkspaceContainer.PRE_HOME_00,
                    pageIndex = order, cellX = 0, cellY = order, componentKey = RAM_WIDGET_KEY, heightDp = 166))
            }
        }
        state.edit().putBoolean("added", true).apply()
    }

    private fun saveBoundWidget(widgetId: Int?, homePage: Int?, position: NewWidgetPosition?) {
        lifecycleScope.launch {
            val dao = app.database.workspaceDao()
            val order = if (homePage == null) dao.countInContainer(WorkspaceContainer.PRE_HOME_00) + 1 else 0
            dao.upsert(
                WorkspaceItemEntity(
                    type = "WIDGET",
                    container = if (homePage == null) WorkspaceContainer.PRE_HOME_00 else WorkspaceContainer.HOME_WIDGET,
                    pageIndex = homePage ?: order,
                    cellX = position?.point?.x ?: 0,
                    cellY = position?.point?.y ?: order,
                    spanX = position?.widthPercent ?: 1,
                    appWidgetId = widgetId,
                    componentKey = if (widgetId == null) RAM_WIDGET_KEY else null,
                    heightDp = 180
                )
            )
        }
    }

    private fun addFavorite(appInfo: AppInfo) {
        lifecycleScope.launch {
            val database = app.database
            val dao = database.workspaceDao()
            val favorites = WorkspaceContainer.FAVORITES
            database.withTransaction {
                val entries = dao.listByContainer(favorites).filter { it.type == "APP" }
                if (entries.size < MAX_FAVORITES && entries.none { it.componentKey == appInfo.key }) {
                    val position = (dao.lastPosition(favorites) ?: -1) + 1
                    dao.upsert(favoriteEntry(appInfo.key, position))
                }
            }
        }
    }

    private suspend fun seedFavorites() {
        val database = app.database
        val dao = database.workspaceDao()
        val installedKeys = app.appRepository.apps.value.map { it.key }.toSet()
        if (installedKeys.isEmpty()) return

        database.withTransaction {
            if (dao.countInContainer(WorkspaceContainer.FAVORITES) != 0) return@withTransaction

            val shortcuts = dao.listByContainer(WorkspaceContainer.DOCK) +
                dao.listByContainer(WorkspaceContainer.HOME).filter { it.pageIndex == 0 }
            val keys = shortcuts.mapNotNull { it.componentKey }.filter { it in installedKeys }.distinct().take(6)
            val folderMarker = WorkspaceItemEntity(
                type = "FOLDER", container = WorkspaceContainer.FAVORITES, pageIndex = -1, cellX = 0, cellY = 0
            )
            dao.insertAll(listOf(folderMarker) + keys.mapIndexed { index, key -> favoriteEntry(key, index) })
        }
    }

    private fun favoriteEntry(key: String, position: Int) = WorkspaceItemEntity(
        type = "APP", container = WorkspaceContainer.FAVORITES, pageIndex = position,
        cellX = 0, cellY = 0, componentKey = key
    )

    private suspend fun seedInitialHomeItemsIfEmpty() {
        val dao = app.database.workspaceDao()
        val installed = app.appRepository.apps.value
        if (dao.countInContainer(WorkspaceContainer.HOME) == 0) {
            installed.take(12).forEachIndexed { idx, info ->
                dao.upsert(
                    WorkspaceItemEntity(
                        type = "APP",
                        container = WorkspaceContainer.HOME,
                        pageIndex = 0,
                        cellX = idx % 4,
                        cellY = idx / 4,
                        componentKey = info.key
                    )
                )
            }
        }
        if (dao.countInContainer(WorkspaceContainer.DOCK) == 0) {
            installed.take(5).forEachIndexed { idx, info ->
                dao.upsert(
                    WorkspaceItemEntity(
                        type = "APP",
                        container = WorkspaceContainer.DOCK,
                        pageIndex = idx,
                        cellX = idx,
                        cellY = 0,
                        componentKey = info.key
                    )
                )
            }
        }
    }

    companion object {
        const val ACTION_OPEN_CONTROL_CENTER = "com.nour.launcher.ACTION_OPEN_CONTROL_CENTER"
        const val ACTION_OPEN_HUB = "com.nour.launcher.ACTION_OPEN_HUB"
    }
}
