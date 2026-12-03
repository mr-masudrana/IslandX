package com.islandx.app.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.location.LocationManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.islandx.app.R
import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.ArcSwitcherState
import com.islandx.app.engine.CallState
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.CutoutHelper
import com.islandx.app.engine.DropShelfState
import com.islandx.app.engine.EdgeScrubberSide
import com.islandx.app.engine.EdgeScrubberState
import com.islandx.app.engine.IdlePeekState
import com.islandx.app.engine.IdleStatusRepository
import com.islandx.app.engine.IdleStatusSnapshot
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.engine.MediaActionBridge
import com.islandx.app.engine.QuickDialState
import com.islandx.app.engine.RingerModeStatus
import com.islandx.app.engine.TorchControlState
import com.islandx.app.engine.UiMode
import com.islandx.app.feature.bluetooth.BluetoothBatteryMonitor
import com.islandx.app.feature.calls.CallAudioHelper
import com.islandx.app.feature.calls.WhatsAppQuickCallHelper
import com.islandx.app.feature.common.LocalCrashLogger
import com.islandx.app.feature.motion.GyroMotionTracker
import com.islandx.app.feature.shelf.DropShelfManager
import com.islandx.app.feature.switcher.AppSwitcherHelper
import com.islandx.app.feature.switcher.SwitchAppInfo
import com.islandx.app.feature.upi.PhonePeScannerHelper
import com.islandx.app.feature.utilities.BuiltInUtilitiesManager
import com.islandx.app.feature.utilities.EdgeControlHelper
import com.islandx.app.state.IslandAppearanceSettings
import com.islandx.app.state.IslandConfig
import com.islandx.app.state.IslandGestureAction
import com.islandx.app.state.IslandIdleSwipeAction
import com.islandx.app.ui.DynamicIslandEngineView
import com.islandx.app.ui.components.IslandHaptics
import com.islandx.app.ui.computeCompactPillWidthDp
import java.lang.ref.WeakReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

class IslandOverlayService : Service() {

    private val TAG = "IslandOverlay"

    private var activeWindowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null
    private var composeView: ComposeView? = null
    private var compactHitboxView: View? = null
    private val lifecycleOwner = OverlayLifecycleOwner()
    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private var batteryReceiver: BroadcastReceiver? = null
    private var usbReceiver: BroadcastReceiver? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var ringerReceiver: BroadcastReceiver? = null
    private var environmentReceiver: BroadcastReceiver? = null
    private var bluetoothMonitor: BluetoothBatteryMonitor? = null
    private val controller = IslandController.getDefault()

    private data class DisplayMetricsSnapshot(
        val density: Float,
        val widthPx: Int,
        val screenWidthDp: Int,
        val screenHeightDp: Int
    )

    private val _cutoutBoundsFlow = MutableStateFlow(CutoutBounds())
    private val _displayMetricsFlow = MutableStateFlow(DisplayMetricsSnapshot(2.75f, 1080, 392, 872))
    private var lastPortraitMetrics: DisplayMetricsSnapshot? = null
    private val _animatorScaleFlow = MutableStateFlow(1f)
    private val _isLandscapeFlow = MutableStateFlow(false)
    private val _isScreenOnFlow = MutableStateFlow(true)
    private val _wakeRevealReadyFlow = MutableStateFlow(true)
    private val _wakeEpochFlow = MutableStateFlow(0)
    private val _isDeviceLockedFlow = MutableStateFlow(false)
    private val _targetVisibleFlow = MutableStateFlow(true)
    private val _isCompactPressedFlow = MutableStateFlow(false)
    private val _compactTouchNormFlow = MutableStateFlow<androidx.compose.ui.geometry.Offset?>(null)
    private val _compactDragFlow = MutableStateFlow(CompactDragState())
    private val _isHoldTrackingFlow = MutableStateFlow(false)

    private data class CompactDragState(
        val dxDp: Float = 0f,
        val dyDp: Float = 0f,
        val isDragging: Boolean = false
    )

    private var currentVisualFlags = 0
    private var currentHitboxVisible = false
    private var currentHitboxWidthPx = 0
    private var currentHitboxHeightPx = 0
    private var currentHitboxXPx = 0
    private var currentHitboxYPx = 0
    private var currentHitboxFlags = 0
    private var latestWindowSpecs: OverlayWindowSpecs? = null
    private var latestVisibilityOutcome: VisibilityOutcome? = null
    @Volatile
    private var serviceDestroyed = false
    private var hideDelayJob: Job? = null
    private var holdJob: Job? = null
    private var singleTapPeekJob: Job? = null
    private var keyguardSyncJob: Job? = null
    private var wakeRevealJob: Job? = null
    private var adbSettingsObserver: ContentObserver? = null
    private var lastChargingPct: Int = -1
    private var lastChargingPlugged: Boolean = false
    private var lastUsbConnectedState: Boolean = false
    private var lastUsbDebugActive: Boolean = false
    private var cachedAdbWifiEnabled: Boolean = false
    private var cachedAdbWiredEnabled: Boolean = false
    private var lastKnownHotspotActive: Boolean = false
    private var lastRingerModeRuntime: Int? = null
    @Volatile
    private var cachedArcApps: List<SwitchAppInfo> = emptyList()
    @Volatile
    private var lastArcRefreshMs: Long = 0L

    private fun refreshArcAppsAsync(force: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        if (!force && cachedArcApps.isNotEmpty() && (now - lastArcRefreshMs) < 2500L) return
        lastArcRefreshMs = now
        serviceScope.launch(Dispatchers.IO) {
            val pinned = IslandConfig.getInstance(this@IslandOverlayService).appearanceFlow.value.pinnedArcApps
            val loaded = AppSwitcherHelper.getArcApps(this@IslandOverlayService, pinned)
            if (loaded.isNotEmpty()) {
                cachedArcApps = loaded
            }
        }
    }

    private fun isKeyguardLockedNow(): Boolean {
        return try {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.isKeyguardLocked == true
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveLaunchContext(): Context = IslandAccessibilityService.instance ?: this

    private fun tryHaptic(view: View, enabled: Boolean, constant: Int) {
        IslandHaptics.trigger(
            context = this,
            view = view,
            enabled = enabled,
            style = IslandHaptics.styleFromAndroidConstant(constant)
        )
    }

    private fun tryTickHaptic(view: View, enabled: Boolean) {
        IslandHaptics.trigger(
            context = this,
            view = view,
            enabled = enabled,
            style = IslandHaptics.Style.TICK
        )
    }

    private fun readSystemAnimatorScale(): Float {
        return try {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
                .coerceIn(0f, 5f)
        } catch (_: Throwable) {
            1f
        }
    }

    private fun readDisplayMetricsSnapshot(): DisplayMetricsSnapshot {
        val dm = resources.displayMetrics
        val density = dm.density.coerceAtLeast(1f)
        val widthPx = dm.widthPixels.coerceAtLeast(1)
        val widthDp = (widthPx / density).roundToInt().coerceAtLeast(360)
        val heightDp = (dm.heightPixels.coerceAtLeast(1) / density).roundToInt().coerceAtLeast(360)
        return DisplayMetricsSnapshot(
            density = density,
            widthPx = widthPx,
            screenWidthDp = widthDp,
            screenHeightDp = heightDp
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        LocalCrashLogger.install(this)
        serviceDestroyed = false
        activeInstanceRef = WeakReference(this)
        startForegroundServiceNotification()

        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val screenOnNow = pm?.isInteractive ?: true
        _isScreenOnFlow.value = screenOnNow
        _wakeRevealReadyFlow.value = screenOnNow
        _isDeviceLockedFlow.value = isKeyguardLockedNow()
        val isLandscapeNow = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        _isLandscapeFlow.value = isLandscapeNow
        val initialDm = readDisplayMetricsSnapshot()
        _displayMetricsFlow.value = initialDm
        if (!isLandscapeNow) {
            lastPortraitMetrics = initialDm
        }
        _animatorScaleFlow.value = readSystemAnimatorScale()
        BuiltInUtilitiesManager.onScreenStateChanged(screenOnNow)

        lifecycleOwner.onCreate()
        if (screenOnNow) {
            lifecycleOwner.onStart()
        }

        val config = IslandConfig.getInstance(this)
        DropShelfManager.init(this)
        DropShelfManager.setAutoCaptureEnabled(this, config.appearanceFlow.value.autoCaptureClipboard)
        BuiltInUtilitiesManager.restorePersistedTimer(this, controller)
        refreshArcAppsAsync(force = true)
        config.appearanceFlow
            .map { it.pinnedArcApps }
            .distinctUntilChanged()
            .onEach { refreshArcAppsAsync(force = true) }
            .launchIn(serviceScope)
        config.appearanceFlow
            .map { it.autoCaptureClipboard }
            .distinctUntilChanged()
            .onEach { DropShelfManager.setAutoCaptureEnabled(this@IslandOverlayService, it) }
            .launchIn(serviceScope)
        config.appearanceFlow
            .map { it.enableDeveloperAdbBadges }
            .distinctUntilChanged()
            .onEach { updateUsbDebugState(lastUsbConnectedState) }
            .launchIn(serviceScope)
        config.appearanceFlow
            .map { it.enableChargingAlerts }
            .distinctUntilChanged()
            .onEach { enabled ->
                if (!enabled) controller.dismissActivity("system_charging")
            }
            .launchIn(serviceScope)
        initOverlayView()
        CallAudioHelper.clearOwnedRouteSafely(this)
        registerAdbSettingsObserver()
        registerBatteryReceiver()
        registerScreenStateReceiver()
        registerRingerAndDndReceiver()
        registerEnvironmentReceiver()
        BuiltInUtilitiesManager.registerTorchListener(this)
        bluetoothMonitor = BluetoothBatteryMonitor(this, controller).also { it.start() }
        observeVisibilityGates()
        observeWindowSpecUpdates()

        config.isServiceRunningRuntime = true
    }

    private fun startForegroundServiceNotification() {
        val channelId = "dynamic_island_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = getString(R.string.channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_desc))
            .setSmallIcon(R.drawable.ic_stat_island)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }

    private fun buildFlags(
        focusable: Boolean,
        touchable: Boolean,
        watchOutside: Boolean,
        showOnLockScreen: Boolean = true
    ): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (showOnLockScreen) {
            @Suppress("DEPRECATION")
            flags = flags or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
        }
        if (focusable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (watchOutside) flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        return flags
    }

    private fun refreshCutoutBounds(wm: WindowManager?, density: Float, fallbackWidthPx: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            try {
                val metrics = wm.maximumWindowMetrics
                val fullW = metrics.bounds.width().takeIf { it > 0 } ?: fallbackWidthPx
                val detected = CutoutHelper.extractFromDisplayCutout(
                    cutout = metrics.windowInsets.displayCutout,
                    density = density,
                    displayWidthPx = fullW,
                    windowLeftPx = 0
                )
                if (detected.hasCutout) {
                    _cutoutBoundsFlow.value = detected
                    return
                }
            } catch (_: Exception) {
            }
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && wm != null) {
            try {
                @Suppress("DEPRECATION")
                val cutout = wm.defaultDisplay?.cutout
                val detected = CutoutHelper.extractFromDisplayCutout(
                    cutout = cutout,
                    density = density,
                    displayWidthPx = fallbackWidthPx,
                    windowLeftPx = 0
                )
                if (detected.hasCutout) {
                    _cutoutBoundsFlow.value = detected
                    return
                }
            } catch (_: Exception) {
            }
        }
    }

    @Volatile
    private var lastIdleTapOpenedPanelAtMs = 0L

    private fun openEdgeScrubberPanel() {
        val canWrite = EdgeControlHelper.canWriteSystemSettings(this)
        val bFrac = EdgeControlHelper.readBrightnessFraction(this)
        val vFrac = EdgeControlHelper.readVolumeFraction(this)
        controller.openEdgeScrubber(
            brightnessFraction = bFrac,
            volumeFraction = vFrac,
            canWriteSettings = canWrite,
            activeSide = EdgeScrubberSide.NONE,
            isDragging = false
        )
    }

    private fun executeIdleGestureAction(
        action: IslandGestureAction,
        hapticView: View?,
        appearance: IslandAppearanceSettings,
        hapticsEnabled: Boolean
    ) {
        if (action == IslandGestureAction.NONE) return
        hapticView?.let {
            tryHaptic(it, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
            it.performClick()
        }
        when (action) {
            IslandGestureAction.UPI_QR_SCANNER -> {
                IslandAccessibilityService.forceClearShade()
                controller.postActivity(
                    IslandActivity(
                        id = "system_scanner",
                        kind = ActivityKind.SYSTEM_EVENT,
                        persistent = false,
                        durationMs = 550L,
                        content = ActivityContent(
                            title = "UPI Scan",
                            subtitle = "SCAN",
                            accentColorArgb = 0xFF8B5CF6.toInt()
                        )
                    )
                )
                serviceScope.launch {
                    val resolved = withContext(Dispatchers.IO) {
                        PhonePeScannerHelper.resolveScannerIntent(
                            context = this@IslandOverlayService,
                            preferredPackage = appearance.preferredQrAppPackage
                        )
                    }
                    val outcome = PhonePeScannerHelper.launchResolvedScanner(
                        context = resolveLaunchContext(),
                        resolved = resolved
                    )
                    if (!outcome.launched) {
                        controller.postActivity(
                            IslandActivity(
                                id = "system_scanner",
                                kind = ActivityKind.SYSTEM_EVENT,
                                persistent = false,
                                durationMs = 1100L,
                                content = ActivityContent(
                                    title = "No UPI App",
                                    subtitle = "SCANNER",
                                    accentColorArgb = 0xFFFF453A.toInt()
                                )
                            )
                        )
                    }
                }
            }
            IslandGestureAction.TOGGLE_TORCH -> {
                BuiltInUtilitiesManager.toggleTorch(
                    context = resolveLaunchContext(),
                    controller = controller,
                    postStatusPill = true
                )
            }
            IslandGestureAction.MEDIA_PLAY_PAUSE -> {
                MediaActionBridge.togglePlayPause()
            }
            IslandGestureAction.FOCUS_TIMER_25 -> {
                BuiltInUtilitiesManager.startFocusTimer(
                    minutes = appearance.focusTimerMinutes,
                    label = "Focus",
                    controller = controller
                )
            }
            IslandGestureAction.OPEN_EDGE_SCRUBBER -> openEdgeScrubberPanel()
            IslandGestureAction.OPEN_QUICK_CALLS -> {
                if (appearance.quickCallsEnabled && IslandConfig.getInstance(this).quickCallContactsFlow.value.isNotEmpty()) {
                    controller.openQuickDialDrag(0f, 0f, null)
                    controller.pinQuickDial()
                }
            }
            IslandGestureAction.OPEN_DROP_SHELF -> controller.openDropShelf()
            IslandGestureAction.OPEN_APP_ARC -> {
                serviceScope.launch {
                    val apps = cachedArcApps.ifEmpty {
                        withContext(Dispatchers.IO) {
                            AppSwitcherHelper.getArcApps(this@IslandOverlayService, appearance.pinnedArcApps)
                        }.also { if (it.isNotEmpty()) cachedArcApps = it }
                    }
                    if (apps.isNotEmpty()) {
                        controller.openArcSwitcherDrag(apps)
                        controller.pinArcSwitcher()
                    }
                }
            }
            IslandGestureAction.LAUNCH_CUSTOM_APP -> {
                val targetPkg = appearance.doubleTapCustomAppPackage
                if (targetPkg.isNotBlank()) {
                    IslandAccessibilityService.forceClearShade()
                    AppSwitcherHelper.launchApp(resolveLaunchContext(), targetPkg)
                }
            }
            IslandGestureAction.NONE -> Unit
        }
    }

    private fun executeIdleDoubleTapAction(
        hapticView: View?,
        appearance: IslandAppearanceSettings,
        hapticsEnabled: Boolean
    ) {
        executeIdleGestureAction(appearance.doubleTapAction, hapticView, appearance, hapticsEnabled)
    }

    @Synchronized
    fun initOverlayView() {
        if (serviceDestroyed) return
        val dmSnapshot = readDisplayMetricsSnapshot()
        _displayMetricsFlow.value = dmSnapshot
        val density = dmSnapshot.density
        val displayWidthPx = dmSnapshot.widthPx
        val screenWidthDp = dmSnapshot.screenWidthDp
        val config = IslandConfig.getInstance(this)
        val initialAppearance = config.appearanceFlow.value

        removeOverlayViewInternal()

        val accessibilityService = IslandAccessibilityService.instance
        val useAccessibility = accessibilityService != null
        if (!useAccessibility && !Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Missing SYSTEM_ALERT_WINDOW and Accessibility overlay; skipping attach")
            stopSelf()
            return
        }
        val windowType = if (useAccessibility) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        val wm = if (useAccessibility) {
            accessibilityService?.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                ?: (getSystemService(Context.WINDOW_SERVICE) as WindowManager)
        } else {
            getSystemService(Context.WINDOW_SERVICE) as WindowManager
        }
        activeWindowManager = wm
        refreshCutoutBounds(wm, density, displayWidthPx)
        if (!initialAppearance.hasManualCalibration) {
            val autoDims = CutoutHelper.computeAutoDimensions(
                bounds = _cutoutBoundsFlow.value,
                screenWidthDp = screenWidthDp.toFloat(),
                anchorMode = initialAppearance.cutoutAnchorMode
            )
            config.saveDimensions(autoDims, markManualCalibration = false)
        }
        val initialDims = config.loadDimensions()
        val initialScale = (initialAppearance.scalePercent / 100f).coerceIn(0.75f, 1.30f)

        // Visual window stays STATIC at (0, 0) with 384x480dp bounds so Android WM NEVER attaches
        // a 400ms LocalAnimationAdapter resize/move leash and tall expanded/peek cards never clip corners.
        val visualWidthPx = (minOf(screenWidthDp, 384) * density).roundToInt()
        val visualHeightPx = (minOf(dmSnapshot.screenHeightDp, 480) * density).roundToInt()
        val initialShowLock = config.appearanceFlow.value.showOnLockScreen
        currentVisualFlags = buildFlags(
            focusable = false,
            touchable = false,
            watchOutside = false,
            showOnLockScreen = initialShowLock
        )

        val visualLp = WindowManager.LayoutParams(
            visualWidthPx,
            visualHeightPx,
            windowType,
            currentVisualFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val hostContext = if (useAccessibility) accessibilityService ?: this else this

        val container = object : FrameLayout(hostContext) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    if (controller.anyPanelOpen()) {
                        controller.closeAllPanels()
                        return true
                    } else if (controller.isInputFocused.value) {
                        controller.setInputFocused(false)
                        return true
                    } else if (controller.uiMode.value == UiMode.EXPANDED) {
                        controller.setUiMode(UiMode.COLLAPSED)
                        return true
                    }
                }
                return super.dispatchKeyEvent(event)
            }

            override fun onTouchEvent(event: MotionEvent?): Boolean {
                if (event?.action == MotionEvent.ACTION_OUTSIDE) {
                    if (controller.anyPanelOpen()) {
                        controller.closeAllPanels()
                    } else if (controller.isInputFocused.value) {
                        controller.setInputFocused(false)
                    } else if (controller.uiMode.value == UiMode.EXPANDED) {
                        controller.setUiMode(UiMode.COLLAPSED)
                    }
                }
                return super.onTouchEvent(event)
            }
        }.apply {
            isFocusable = true
            isFocusableInTouchMode = true
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        }

        var lastBarBrightnessStep = -1
        var lastBarVolumeStep = -1

        val cv = ComposeView(hostContext).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)

            setOnApplyWindowInsetsListener { v, insets ->
                if (!_cutoutBoundsFlow.value.hasCutout && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val loc = IntArray(2)
                    v.getLocationOnScreen(loc)
                    val windowLeft = if (v.width > 0) loc[0] else 0
                    val detected = CutoutHelper.extractFromDisplayCutout(
                        cutout = insets.displayCutout,
                        density = density,
                        displayWidthPx = displayWidthPx,
                        windowLeftPx = windowLeft
                    )
                    if (detected.hasCutout && v.width >= displayWidthPx / 2) {
                        _cutoutBoundsFlow.value = detected
                    }
                }
                insets
            }

            setContent {
                val visibleActivities by controller.visibleActivities.collectAsState()
                val uiMode by controller.uiMode.collectAsState()
                val isInputFocused by controller.isInputFocused.collectAsState()
                val dimensions by config.dimensionsFlow.collectAsState()
                val appearance by config.appearanceFlow.collectAsState()
                val cutoutBounds by _cutoutBoundsFlow.collectAsState()
                val isCalibrating by config.calibrationPreviewFlow.collectAsState()
                val forceIdlePreview by config.forceIdlePreviewFlow.collectAsState()
                val targetVisible by _targetVisibleFlow.collectAsState()
                val isScreenOn by _isScreenOnFlow.collectAsState()
                val animatorScale by _animatorScaleFlow.collectAsState()
                val wakeEpoch by _wakeEpochFlow.collectAsState()
                val idleStatus by IdleStatusRepository.statusFlow.collectAsState()
                val isDeviceLocked by _isDeviceLockedFlow.collectAsState()
                val isCompactPressed by _isCompactPressedFlow.collectAsState()
                val compactTouchNorm by _compactTouchNormFlow.collectAsState()
                val compactDrag by _compactDragFlow.collectAsState()
                val isHoldTracking by _isHoldTrackingFlow.collectAsState()
                val quickDialState by controller.quickDialState.collectAsState()
                val arcSwitcherState by controller.arcSwitcherState.collectAsState()
                val dropShelfState by controller.dropShelfState.collectAsState()
                val shelfItems by DropShelfManager.itemsFlow.collectAsState()
                val edgeScrubberState by controller.edgeScrubberState.collectAsState()
                val idlePeekState by controller.idlePeekState.collectAsState()
                val torchControlState by controller.torchControlState.collectAsState()
                val queueSize by controller.queueSize.collectAsState()
                val activeQueueIndex by controller.activeQueueIndex.collectAsState()
                val quickCallContacts by config.quickCallContactsFlow.collectAsState()
                val quickCallAvatars by config.quickCallAvatarsFlow.collectAsState()

                androidx.compose.runtime.LaunchedEffect(idlePeekState.isOpen, idleStatus.totalUnreadCount) {
                    if (idlePeekState.isOpen && idleStatus.totalUnreadCount == 0 && idleStatus.unreadItems.isEmpty()) {
                        controller.closeIdlePeek()
                    }
                }
                androidx.compose.runtime.LaunchedEffect(torchControlState.isOpen, idleStatus.isTorchOn) {
                    if (torchControlState.isOpen && !idleStatus.isTorchOn) {
                        controller.closeTorchControl()
                    }
                }

                val effectivePrimary = if (forceIdlePreview) null else visibleActivities.firstOrNull()
                val effectiveSecondary = if (forceIdlePreview) null else visibleActivities.getOrNull(1)
                val effectiveUiMode = if (forceIdlePreview) UiMode.COLLAPSED else uiMode
                val effectiveQuickDial = if (forceIdlePreview) QuickDialState() else quickDialState
                val effectiveArcState = if (forceIdlePreview) ArcSwitcherState() else arcSwitcherState
                val effectiveShelfState = if (forceIdlePreview) DropShelfState() else dropShelfState
                val effectiveScrubberState = if (forceIdlePreview) EdgeScrubberState() else edgeScrubberState
                val effectiveIdlePeek = if (forceIdlePreview) IdlePeekState() else idlePeekState
                val effectiveTorchControl = if (forceIdlePreview) TorchControlState() else torchControlState
                val isInteractiveSheetOpen = effectiveQuickDial.isPinned ||
                    effectiveArcState.isPinned ||
                    effectiveShelfState.isOpen ||
                    effectiveIdlePeek.isOpen ||
                    effectiveTorchControl.isOpen ||
                    (effectiveScrubberState.isOpen && !effectiveScrubberState.isDragging) ||
                    (effectiveUiMode == UiMode.EXPANDED && effectivePrimary != null)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isInteractiveSheetOpen) {
                                Modifier.pointerInput(
                                    effectiveQuickDial.isPinned,
                                    effectiveArcState.isPinned,
                                    effectiveShelfState.isOpen,
                                    effectiveIdlePeek.isOpen,
                                    effectiveTorchControl.isOpen,
                                    effectiveScrubberState.isOpen,
                                    effectiveScrubberState.isDragging,
                                    effectiveUiMode
                                ) {
                                    detectTapGestures {
                                        val nowMs = SystemClock.uptimeMillis()
                                        val isQuickDoubleTap = (controller.idlePeekState.value.isOpen || controller.torchControlState.value.isOpen) &&
                                            lastIdleTapOpenedPanelAtMs > 0L &&
                                            (nowMs - lastIdleTapOpenedPanelAtMs) <= 350L &&
                                            appearance.doubleTapAction != com.islandx.app.state.IslandGestureAction.NONE
                                        if (isQuickDoubleTap) {
                                            lastIdleTapOpenedPanelAtMs = 0L
                                            controller.closeAllPanels()
                                            executeIdleDoubleTapAction(container, appearance, appearance.hapticsEnabled)
                                        } else if (controller.anyPanelOpen()) {
                                            lastIdleTapOpenedPanelAtMs = 0L
                                            controller.closeAllPanels()
                                        } else {
                                            controller.setUiMode(UiMode.COLLAPSED)
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.TopCenter
                ) {
                    DynamicIslandEngineView(
                        primaryActivity = effectivePrimary,
                        secondaryActivity = effectiveSecondary,
                        uiMode = effectiveUiMode,
                        dimensions = dimensions,
                        appearance = appearance,
                        cutoutBounds = cutoutBounds,
                        isCalibrating = isCalibrating,
                        targetVisible = targetVisible,
                        isScreenOn = isScreenOn && targetVisible,
                        isHardwareScreenOn = isScreenOn,
                        wakeEpoch = wakeEpoch,
                        idleStatus = idleStatus,
                        isDeviceLocked = isDeviceLocked,
                        isInputFocused = isInputFocused,
                        animatorScale = animatorScale,
                        externalPressed = isCompactPressed,
                        externalTouchNorm = compactTouchNorm,
                        externalDragXDp = compactDrag.dxDp,
                        externalDragYDp = compactDrag.dyDp,
                        isExternalDragging = compactDrag.isDragging,
                        isHoldTracking = isHoldTracking,
                        quickDialState = effectiveQuickDial,
                        quickCallContacts = quickCallContacts,
                        quickCallAvatars = quickCallAvatars,
                        arcSwitcherState = effectiveArcState,
                        dropShelfState = effectiveShelfState,
                        shelfItems = shelfItems,
                        edgeScrubberState = effectiveScrubberState,
                        idlePeekState = effectiveIdlePeek,
                        torchControlState = effectiveTorchControl,
                        queueSize = if (forceIdlePreview) 1 else queueSize,
                        activeQueueIndex = if (forceIdlePreview) 0 else activeQueueIndex,
                        onCallContact = { contact, mode ->
                            controller.closeQuickDial()
                            val callCtx = resolveLaunchContext()
                            serviceScope.launch(Dispatchers.IO) {
                                WhatsAppQuickCallHelper.placeWhatsAppCall(callCtx, contact, mode)
                            }
                        },
                        onToggleQuickDialMode = { controller.toggleQuickDialModeOverride() },
                        onCloseQuickDial = { controller.closeQuickDial() },
                        onLaunchArcApp = { app ->
                            controller.closeArcSwitcher()
                            AppSwitcherHelper.launchApp(resolveLaunchContext(), app.packageName)
                        },
                        onCloseArc = { controller.closeArcSwitcher() },
                        onCloseShelf = { controller.closeDropShelf() },
                        onSetBrightness = { frac ->
                            val canWrite = EdgeControlHelper.canWriteSystemSettings(this@IslandOverlayService)
                            EdgeControlHelper.writeBrightnessFraction(this@IslandOverlayService, frac)
                            val step = (frac.coerceIn(0f, 1f) * 20f).roundToInt()
                            if (step != lastBarBrightnessStep) {
                                lastBarBrightnessStep = step
                                tryTickHaptic(container, appearance.hapticsEnabled)
                            }
                            controller.updateEdgeScrubber(
                                activeSide = EdgeScrubberSide.BRIGHTNESS,
                                brightnessFraction = frac,
                                volumeFraction = controller.edgeScrubberState.value.volumeFraction,
                                canWriteSettings = canWrite,
                                isDragging = false
                            )
                        },
                        onSetVolume = { frac ->
                            EdgeControlHelper.writeVolumeFraction(this@IslandOverlayService, frac)
                            val step = (frac.coerceIn(0f, 1f) * 16f).roundToInt()
                            if (step != lastBarVolumeStep) {
                                lastBarVolumeStep = step
                                tryTickHaptic(container, appearance.hapticsEnabled)
                            }
                            controller.updateEdgeScrubber(
                                activeSide = EdgeScrubberSide.VOLUME,
                                brightnessFraction = controller.edgeScrubberState.value.brightnessFraction,
                                volumeFraction = frac,
                                canWriteSettings = EdgeControlHelper.canWriteSystemSettings(this@IslandOverlayService),
                                isDragging = false
                            )
                        },
                        onRequestBrightnessPermission = {
                            controller.closeEdgeScrubber()
                            EdgeControlHelper.openWriteSettingsScreen(resolveLaunchContext())
                        },
                        onCloseScrubber = { controller.closeEdgeScrubber() },
                        onOpenIdleNotifItem = { controller.closeIdlePeek() },
                        onToggleIdlePeekItem = { itemKey -> controller.toggleIdlePeekExpanded(itemKey) },
                        onDismissIdleNotifItem = { item -> IslandNotificationListener.dismissByKey(item.key) },
                        onCloseIdlePeek = {
                            val nowMs = SystemClock.uptimeMillis()
                            val isQuickDoubleTap = lastIdleTapOpenedPanelAtMs > 0L &&
                                (nowMs - lastIdleTapOpenedPanelAtMs) <= 350L &&
                                appearance.doubleTapAction != com.islandx.app.state.IslandGestureAction.NONE
                            lastIdleTapOpenedPanelAtMs = 0L
                            controller.closeIdlePeek()
                            if (isQuickDoubleTap) {
                                executeIdleDoubleTapAction(container, appearance, appearance.hapticsEnabled)
                            }
                        },
                        onTurnOffTorch = {
                            if (BuiltInUtilitiesManager.isTorchOnFlow.value) {
                                BuiltInUtilitiesManager.toggleTorch(
                                    context = resolveLaunchContext(),
                                    controller = controller,
                                    postStatusPill = false
                                )
                            }
                            controller.closeTorchControl()
                        },
                        onCloseTorchControl = { controller.closeTorchControl() },
                        onToggleExpand = { controller.toggleUiMode() },
                        onRequestInputFocus = { focused -> controller.setInputFocused(focused) },
                        onDismissActivity = { id -> controller.dismissActivity(id) },
                        onCycleActivity = { delta -> controller.cycleActiveActivity(delta) },
                        onSelectQueueIndex = { idx -> controller.selectQueueIndex(idx) }
                    )
                }
            }
        }

        container.addView(
            cv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        container.visibility = if (_targetVisibleFlow.value) View.VISIBLE else View.GONE

        try {
            wm.addView(container, visualLp)
            rootContainer = container
            composeView = cv
        } catch (e: Exception) {
            Log.e(TAG, "Failed addView(visual): ${e.message}", e)
        }

        // Transparent compact hitbox proxy strictly sized to compact pill (never blocks IG search bar or status icons)
        currentHitboxVisible = false
        currentHitboxWidthPx = ((computeCompactPillWidthDp(ActivityKind.MEDIA, initialScale) + 2f) * density).roundToInt()
        currentHitboxHeightPx = (35f * density).roundToInt()
        currentHitboxXPx = (initialDims.xOffset * density).roundToInt()
        currentHitboxYPx = (initialDims.yOffset.coerceIn(0, 24) * density).roundToInt()
        currentHitboxFlags = buildFlags(
            focusable = false,
            touchable = false,
            watchOutside = false,
            showOnLockScreen = config.appearanceFlow.value.showOnLockScreen
        )

        val hitboxLp = WindowManager.LayoutParams(
            currentHitboxWidthPx,
            currentHitboxHeightPx,
            windowType,
            currentHitboxFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = currentHitboxXPx
            y = currentHitboxYPx
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val hitbox = object : View(hostContext) {
            override fun performClick(): Boolean = super.performClick()
        }.apply {
            setWillNotDraw(true)
            visibility = View.GONE
            val viewConfig = ViewConfiguration.get(hostContext)
            val touchSlopDp = (viewConfig.scaledTouchSlop / density).coerceAtLeast(4f)
            val doubleTapTimeoutMs = ViewConfiguration.getDoubleTapTimeout().toLong().coerceIn(280L, 350L)
            val doubleTapSlopPx = viewConfig.scaledDoubleTapSlop.toFloat().coerceAtLeast(48f * density)
            var downRawX = 0f
            var downRawY = 0f
            // -1 = ignore swipe, 0 = none, 1 = active vertical, 2 = active horiz,
            // 10 = idle QuickDial (right), 11 = idle DropShelf (left), 12 = idle Quick Apps (down)
            var dragAxis = 0
            var detentFired = false
            var expandedTriggered = false
            var holdTriggered = false
            var lastArcHoverIndex: Int? = null
            var arcAppsSnapshot: List<SwitchAppInfo> = emptyList()
            var lastIdleTapUpAtMs = 0L
            var lastIdleTapUpX = 0f
            var lastIdleTapUpY = 0f
            var isSecondTapCandidate = false

            fun handleIdleHorizontalSwipe(
                action: IslandIdleSwipeAction,
                v: View,
                hapticsEnabled: Boolean,
                appearance: IslandAppearanceSettings,
                dxDp: Float,
                dyDp: Float
            ): Int {
                return when (action) {
                    IslandIdleSwipeAction.QUICK_CALLS -> {
                        if (appearance.quickCallsEnabled && config.quickCallContactsFlow.value.isNotEmpty()) {
                            _isCompactPressedFlow.value = false
                            _compactDragFlow.value = CompactDragState()
                            tryTickHaptic(v, hapticsEnabled)
                            controller.openQuickDialDrag(dxDp, dyDp, hoveredIndex = null)
                            10
                        } else {
                            -1
                        }
                    }
                    IslandIdleSwipeAction.DROP_SHELF -> {
                        _isCompactPressedFlow.value = false
                        _compactDragFlow.value = CompactDragState()
                        tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                        controller.openDropShelf()
                        11
                    }
                    IslandIdleSwipeAction.APP_ARC -> {
                        val apps = cachedArcApps.ifEmpty {
                            AppSwitcherHelper.getArcApps(this@IslandOverlayService, appearance.pinnedArcApps)
                                .also { cachedArcApps = it }
                        }
                        arcAppsSnapshot = apps
                        _isCompactPressedFlow.value = false
                        _compactDragFlow.value = CompactDragState()
                        if (apps.isNotEmpty()) {
                            tryTickHaptic(v, hapticsEnabled)
                            controller.openArcSwitcherDrag(apps, dxDp, dyDp, null)
                            12
                        } else {
                            -1
                        }
                    }
                    IslandIdleSwipeAction.EDGE_SCRUBBER -> {
                        _isCompactPressedFlow.value = false
                        _compactDragFlow.value = CompactDragState()
                        tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                        openEdgeScrubberPanel()
                        -1
                    }
                    IslandIdleSwipeAction.MEDIA_NEXT -> {
                        _isCompactPressedFlow.value = false
                        _compactDragFlow.value = CompactDragState()
                        tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                        MediaActionBridge.skipToNext()
                        -1
                    }
                    IslandIdleSwipeAction.MEDIA_PREV -> {
                        _isCompactPressedFlow.value = false
                        _compactDragFlow.value = CompactDragState()
                        tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                        MediaActionBridge.skipToPrevious()
                        -1
                    }
                    IslandIdleSwipeAction.NONE -> -1
                }
            }

            fun tryExpandPrimaryPill(
                v: View,
                primary: IslandActivity?,
                isDeviceLocked: Boolean,
                appearance: IslandAppearanceSettings,
                performClickOnExpand: Boolean = false
            ) {
                if (primary == null) return
                val blockLockedNotif = isDeviceLocked &&
                    appearance.hideSensitiveOnLockScreen &&
                    primary.kind == ActivityKind.NOTIFICATION
                val isEndedCall = primary.kind == ActivityKind.CALL &&
                    primary.content.callPayload?.callState == com.islandx.app.engine.CallState.ENDED
                when {
                    blockLockedNotif -> tryHaptic(v, appearance.hapticsEnabled, HapticFeedbackConstants.REJECT)
                    primary.kind != ActivityKind.CHARGING &&
                        primary.kind != ActivityKind.SYSTEM_EVENT &&
                        !isEndedCall -> {
                        tryHaptic(v, appearance.hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                        if (performClickOnExpand) v.performClick()
                        controller.setUiMode(UiMode.EXPANDED)
                    }
                    isEndedCall -> tryHaptic(v, appearance.hapticsEnabled, HapticFeedbackConstants.REJECT)
                }
            }

            fun handleArcSwitcherRelease(v: View, dyDp: Float, hapticsEnabled: Boolean) {
                val chosen = lastArcHoverIndex?.let { arcAppsSnapshot.getOrNull(it) }
                if (chosen != null) {
                    tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                    controller.closeArcSwitcher()
                    AppSwitcherHelper.launchApp(resolveLaunchContext(), chosen.packageName)
                } else if (dyDp < -14f) {
                    controller.closeArcSwitcher()
                } else {
                    controller.pinArcSwitcher()
                }
            }

            setOnTouchListener { v, event ->
                val appearance = config.appearanceFlow.value
                val hapticsEnabled = appearance.hapticsEnabled
                val isDeviceLocked = _isDeviceLockedFlow.value
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        dragAxis = 0
                        detentFired = false
                        expandedTriggered = false
                        holdTriggered = false
                        lastArcHoverIndex = null
                        val hasPrimary = controller.visibleActivities.value.isNotEmpty()
                        if (!isDeviceLocked) {
                            refreshArcAppsAsync()
                        }
                        val nearPrevTap = hypot(downRawX - lastIdleTapUpX, downRawY - lastIdleTapUpY) <= doubleTapSlopPx
                        isSecondTapCandidate = !hasPrimary &&
                            !isDeviceLocked &&
                            appearance.doubleTapScannerEnabled &&
                            lastIdleTapUpAtMs > 0L &&
                            (SystemClock.uptimeMillis() - lastIdleTapUpAtMs) <= doubleTapTimeoutMs &&
                            nearPrevTap
                        if (isSecondTapCandidate) {
                            singleTapPeekJob?.cancel()
                            singleTapPeekJob = null
                        }

                        val canHoldGesture = !isDeviceLocked &&
                            (hasPrimary || appearance.holdAction != IslandGestureAction.NONE)
                        _isHoldTrackingFlow.value = canHoldGesture && !isSecondTapCandidate
                        _isCompactPressedFlow.value = hasPrimary || !isDeviceLocked
                        _compactTouchNormFlow.value = if (v.width > 0 && v.height > 0) {
                            androidx.compose.ui.geometry.Offset(
                                x = (event.x / v.width.toFloat()).coerceIn(0.04f, 0.96f),
                                y = (event.y / v.height.toFloat()).coerceIn(0.12f, 0.92f)
                            )
                        } else null
                        _compactDragFlow.value = CompactDragState()

                        holdJob?.cancel()
                        if (!isSecondTapCandidate && canHoldGesture) {
                            val holdWaitMs = if (hasPrimary) 250L else appearance.holdDelayMs.toLong()
                            holdJob = serviceScope.launch {
                                delay(holdWaitMs)
                                if (dragAxis != 0 || expandedTriggered) return@launch
                                if (!hasPrimary && appearance.holdAction != IslandGestureAction.OPEN_APP_ARC) {
                                    singleTapPeekJob?.cancel()
                                    singleTapPeekJob = null
                                    lastIdleTapUpAtMs = 0L
                                    _isHoldTrackingFlow.value = false
                                    _isCompactPressedFlow.value = false
                                    _compactDragFlow.value = CompactDragState()
                                    dragAxis = -1
                                    executeIdleGestureAction(appearance.holdAction, v, appearance, hapticsEnabled)
                                    return@launch
                                }
                                val apps = cachedArcApps.ifEmpty {
                                    withContext(Dispatchers.IO) {
                                        AppSwitcherHelper.getArcApps(this@IslandOverlayService, appearance.pinnedArcApps)
                                    }.also { if (it.isNotEmpty()) cachedArcApps = it }
                                }
                                if (dragAxis == 0 && !expandedTriggered && apps.isNotEmpty()) {
                                    singleTapPeekJob?.cancel()
                                    singleTapPeekJob = null
                                    arcAppsSnapshot = apps
                                    holdTriggered = true
                                    lastIdleTapUpAtMs = 0L
                                    _isCompactPressedFlow.value = false
                                    _compactDragFlow.value = CompactDragState()
                                    tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.LONG_PRESS)
                                    controller.openArcSwitcherDrag(apps)
                                }
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dxDp = (event.rawX - downRawX) / density
                        val dyDp = (event.rawY - downRawY) / density
                        if (v.width > 0 && v.height > 0) {
                            _compactTouchNormFlow.value = androidx.compose.ui.geometry.Offset(
                                x = (event.x / v.width.toFloat()).coerceIn(0.04f, 0.96f),
                                y = (event.y / v.height.toFloat()).coerceIn(0.12f, 0.92f)
                            )
                        }
                        if (holdTriggered) {
                            val apps = arcAppsSnapshot
                            val cardW = AppSwitcherHelper.computeArcWidthDp(apps.size)
                            val hover = AppSwitcherHelper.computeArcHoverIndex(
                                dxDp = dxDp,
                                dyDp = dyDp,
                                cardWidthDp = cardW,
                                appCount = apps.size,
                                allowHorizontalSlide = true
                            )
                            if (hover != lastArcHoverIndex) {
                                lastArcHoverIndex = hover
                                if (hover != null) tryTickHaptic(v, hapticsEnabled)
                            }
                            controller.updateArcSwitcherPointer(dxDp, dyDp, hover)
                            return@setOnTouchListener true
                        }

                        if (dragAxis == 12) {
                            val apps = arcAppsSnapshot
                            val cardW = AppSwitcherHelper.computeArcWidthDp(apps.size)
                            val hover = AppSwitcherHelper.computeArcHoverIndex(
                                dxDp = dxDp,
                                dyDp = dyDp,
                                cardWidthDp = cardW,
                                appCount = apps.size,
                                allowHorizontalSlide = false
                            )
                            if (hover != lastArcHoverIndex) {
                                lastArcHoverIndex = hover
                                if (hover != null) tryTickHaptic(v, hapticsEnabled)
                            }
                            controller.updateArcSwitcherPointer(dxDp, dyDp, hover)
                            return@setOnTouchListener true
                        }

                        if (dragAxis == 10) {
                            val shadeActive = appearance.hideInShade && IslandAccessibilityService.isNotificationShadeOpen.value
                            if (shadeActive || isDeviceLocked) {
                                controller.closeQuickDial()
                                dragAxis = -1
                                return@setOnTouchListener true
                            }
                            controller.updateQuickDialPointer(dxDp, dyDp, hoveredIndex = null)
                            return@setOnTouchListener true
                        }

                        val isShadeOpenNow = appearance.hideInShade && IslandAccessibilityService.isNotificationShadeOpen.value
                        val currentPrimary = controller.visibleActivities.value.firstOrNull()
                        val moveCancelThresholdDp = if (currentPrimary == null) {
                            touchSlopDp.coerceIn(5.5f, 7f)
                        } else {
                            touchSlopDp * 0.65f
                        }
                        val isIdlePullDown = currentPrimary == null &&
                            dyDp > moveCancelThresholdDp &&
                            abs(dxDp) <= dyDp * 1.18f
                        val isIdleHorizontal = currentPrimary == null &&
                            abs(dxDp) > moveCancelThresholdDp &&
                            abs(dxDp) > abs(dyDp) * 1.22f &&
                            dyDp < 14f
                        val isIdleClearUpward = currentPrimary == null &&
                            dyDp < -12f &&
                            abs(dxDp) <= moveCancelThresholdDp
                        val shouldResolveAxis = if (currentPrimary != null) {
                            abs(dxDp) > moveCancelThresholdDp || abs(dyDp) > moveCancelThresholdDp
                        } else {
                            isIdlePullDown || isIdleHorizontal || isIdleClearUpward
                        }
                        if (dragAxis == 0 && shouldResolveAxis) {
                            holdJob?.cancel()
                            singleTapPeekJob?.cancel()
                            singleTapPeekJob = null
                            _isHoldTrackingFlow.value = false
                            lastIdleTapUpAtMs = 0L
                            when {
                                currentPrimary != null -> {
                                    dragAxis = if (dyDp > abs(dxDp) && dyDp > 0f) 1 else 2
                                }
                                isShadeOpenNow -> dragAxis = -1
                                // Flick RIGHT -> User-configured swipeRightAction
                                !isDeviceLocked && isIdleHorizontal && dxDp > 0f -> {
                                    dragAxis = handleIdleHorizontalSwipe(
                                        action = appearance.swipeRightAction,
                                        v = v,
                                        hapticsEnabled = hapticsEnabled,
                                        appearance = appearance,
                                        dxDp = dxDp,
                                        dyDp = dyDp
                                    )
                                }
                                // Flick LEFT -> User-configured swipeLeftAction
                                !isDeviceLocked && isIdleHorizontal && dxDp < 0f -> {
                                    dragAxis = handleIdleHorizontalSwipe(
                                        action = appearance.swipeLeftAction,
                                        v = v,
                                        hapticsEnabled = hapticsEnabled,
                                        appearance = appearance,
                                        dxDp = dxDp,
                                        dyDp = dyDp
                                    )
                                }
                                !isDeviceLocked && (isIdlePullDown || (dyDp > moveCancelThresholdDp * 0.85f && abs(dxDp) <= dyDp * 1.4f)) -> {
                                    val apps = cachedArcApps.ifEmpty {
                                        AppSwitcherHelper.getArcApps(this@IslandOverlayService, appearance.pinnedArcApps)
                                            .also { cachedArcApps = it }
                                    }
                                    arcAppsSnapshot = apps
                                    _isCompactPressedFlow.value = false
                                    _compactDragFlow.value = CompactDragState()
                                    if (apps.isNotEmpty()) {
                                        dragAxis = 12
                                        tryTickHaptic(v, hapticsEnabled)
                                        val cardW = AppSwitcherHelper.computeArcWidthDp(apps.size)
                                        val hover = AppSwitcherHelper.computeArcHoverIndex(
                                            dxDp = dxDp,
                                            dyDp = dyDp,
                                            cardWidthDp = cardW,
                                            appCount = apps.size,
                                            allowHorizontalSlide = false
                                        )
                                        lastArcHoverIndex = hover
                                        controller.openArcSwitcherDrag(apps, dxDp, dyDp, hover)
                                    } else {
                                        dragAxis = -1
                                    }
                                }
                                else -> dragAxis = -1
                            }
                        }
                        when (dragAxis) {
                            1 -> {
                                if (!expandedTriggered) {
                                    val clampedPull = dyDp.coerceAtLeast(0f)
                                    _compactDragFlow.value = CompactDragState(0f, clampedPull, isDragging = true)
                                    if (clampedPull >= 22f) {
                                        expandedTriggered = true
                                        _isCompactPressedFlow.value = false
                                        _compactDragFlow.value = CompactDragState()
                                        tryExpandPrimaryPill(v, currentPrimary, isDeviceLocked, appearance)
                                    }
                                }
                            }
                            2 -> {
                                _compactDragFlow.value = CompactDragState(dxDp, 0f, isDragging = true)
                                if (currentPrimary != null && !detentFired) {
                                    val triggerThreshold = if (currentPrimary.kind == ActivityKind.MEDIA) 36f else 44f
                                    if ((!currentPrimary.persistent || currentPrimary.kind == ActivityKind.MEDIA) && abs(dxDp) >= triggerThreshold) {
                                        detentFired = true
                                        tryTickHaptic(v, hapticsEnabled)
                                    }
                                }
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        holdJob?.cancel()
                        val dxDp = (event.rawX - downRawX) / density
                        val dyDp = (event.rawY - downRawY) / density
                        _isHoldTrackingFlow.value = false
                        _isCompactPressedFlow.value = false
                        _compactTouchNormFlow.value = null
                        _compactDragFlow.value = CompactDragState()

                        if (holdTriggered) {
                            handleArcSwitcherRelease(v, dyDp, hapticsEnabled)
                            isSecondTapCandidate = false
                            return@setOnTouchListener true
                        }

                        if (dragAxis == 10) {
                            val shadeOpenNow = appearance.hideInShade && IslandAccessibilityService.isNotificationShadeOpen.value
                            if (shadeOpenNow || isDeviceLocked || dyDp < -14f) {
                                tryTickHaptic(v, hapticsEnabled)
                                controller.closeQuickDial()
                            } else {
                                controller.pinQuickDial()
                            }
                            isSecondTapCandidate = false
                            return@setOnTouchListener true
                        }
                        if (dragAxis == 11) {
                            if (dyDp < -14f || (appearance.hideInShade && IslandAccessibilityService.isNotificationShadeOpen.value)) {
                                controller.closeDropShelf()
                            }
                            isSecondTapCandidate = false
                            return@setOnTouchListener true
                        }
                        if (dragAxis == 12) {
                            handleArcSwitcherRelease(v, dyDp, hapticsEnabled)
                            isSecondTapCandidate = false
                            return@setOnTouchListener true
                        }

                        val currentPrimary = controller.visibleActivities.value.firstOrNull()
                        val isBluetoothPopup = currentPrimary?.id == "system_bluetooth"
                        if (dragAxis == 1 && !expandedTriggered && currentPrimary != null && dyDp >= 14f) {
                            lastIdleTapUpAtMs = 0L
                            tryExpandPrimaryPill(v, currentPrimary, isDeviceLocked, appearance)
                        } else if (dragAxis == 2 && currentPrimary != null) {
                            lastIdleTapUpAtMs = 0L
                            if (currentPrimary.kind == ActivityKind.MEDIA && abs(dxDp) >= 36f) {
                                tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                if (dxDp < 0f) MediaActionBridge.skipToNext() else MediaActionBridge.skipToPrevious()
                            } else if (controller.queueSize.value > 1 && currentPrimary.persistent && abs(dxDp) >= 28f) {
                                tryTickHaptic(v, hapticsEnabled)
                                controller.cycleActiveActivity(if (dxDp < 0f) 1 else -1)
                            } else if (!currentPrimary.persistent && abs(dxDp) >= 44f) {
                                tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                controller.dismissActivity(currentPrimary.id)
                            }
                        } else if (dragAxis == 0 && !expandedTriggered && currentPrimary != null && !isBluetoothPopup) {
                            lastIdleTapUpAtMs = 0L
                            val hasSecondary = controller.visibleActivities.value.size > 1
                            val scaleNow = (appearance.scalePercent / 100f).coerceIn(0.75f, 1.30f)
                            val pillHalfW = (computeCompactPillWidthDp(
                                kind = currentPrimary.kind,
                                scale = scaleNow,
                                minIdleWidthDp = config.dimensionsFlow.value.idleWidth,
                                activityId = currentPrimary.id,
                                activity = currentPrimary,
                                isRedacted = isDeviceLocked && appearance.hideSensitiveOnLockScreen,
                                cutoutClearDp = _cutoutBoundsFlow.value.clearZoneDp
                            ) * 0.5f) * density
                            val tappedDetachedBubble = hasSecondary &&
                                v.width > 0 &&
                                event.x > (v.width * 0.5f) + pillHalfW + (2f * density)
                            if (tappedDetachedBubble) {
                                tryTickHaptic(v, hapticsEnabled)
                                v.performClick()
                                controller.cycleActiveActivity(1)
                                return@setOnTouchListener true
                            }
                            tryExpandPrimaryPill(
                                v = v,
                                primary = currentPrimary,
                                isDeviceLocked = isDeviceLocked,
                                appearance = appearance,
                                performClickOnExpand = true
                            )
                        } else if (!isDeviceLocked && dragAxis == 0 && !expandedTriggered && (currentPrimary == null || isBluetoothPopup)) {
                            if (isBluetoothPopup) {
                                controller.dismissActivity("system_bluetooth")
                            }
                            val doubleTapEnabled = appearance.doubleTapAction != com.islandx.app.state.IslandGestureAction.NONE
                            if (isSecondTapCandidate && doubleTapEnabled) {
                                singleTapPeekJob?.cancel()
                                singleTapPeekJob = null
                                lastIdleTapUpAtMs = 0L
                                lastIdleTapOpenedPanelAtMs = 0L
                                isSecondTapCandidate = false
                                executeIdleDoubleTapAction(v, appearance, hapticsEnabled)
                            } else {
                                val torchOnNow = BuiltInUtilitiesManager.isTorchOnFlow.value
                                val hasUnreadForPeek = IdleStatusRepository.statusFlow.value.totalUnreadCount > 0 ||
                                    IdleStatusRepository.statusFlow.value.unreadItems.isNotEmpty()
                                val tapNowMs = SystemClock.uptimeMillis()
                                singleTapPeekJob?.cancel()
                                singleTapPeekJob = null
                                if (doubleTapEnabled) {
                                    lastIdleTapUpAtMs = tapNowMs
                                    lastIdleTapUpX = event.rawX
                                    lastIdleTapUpY = event.rawY
                                } else {
                                    lastIdleTapUpAtMs = 0L
                                }
                                when {
                                    torchOnNow -> {
                                        lastIdleTapOpenedPanelAtMs = if (doubleTapEnabled) tapNowMs else 0L
                                        tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                        v.performClick()
                                        controller.openTorchControl()
                                    }
                                    hasUnreadForPeek -> {
                                        lastIdleTapOpenedPanelAtMs = if (doubleTapEnabled) tapNowMs else 0L
                                        tryHaptic(v, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                        v.performClick()
                                        controller.openIdlePeek()
                                    }
                                    else -> {
                                        lastIdleTapOpenedPanelAtMs = 0L
                                        tryTickHaptic(v, hapticsEnabled)
                                    }
                                }
                            }
                        } else {
                            lastIdleTapUpAtMs = 0L
                        }
                        isSecondTapCandidate = false
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        holdJob?.cancel()
                        singleTapPeekJob?.cancel()
                        singleTapPeekJob = null
                        isSecondTapCandidate = false
                        _isHoldTrackingFlow.value = false
                        _isCompactPressedFlow.value = false
                        _compactTouchNormFlow.value = null
                        _compactDragFlow.value = CompactDragState()
                        if (holdTriggered || dragAxis == 12) {
                            controller.closeArcSwitcher()
                        }
                        if (dragAxis == 10) {
                            controller.closeQuickDial()
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        try {
            wm.addView(hitbox, hitboxLp)
            compactHitboxView = hitbox
        } catch (e: Exception) {
            Log.e(TAG, "Failed addView(hitbox): ${e.message}", e)
        }

        // Re-apply latest visibility and hitbox/visual flags after overlay window recreation (e.g., Accessibility toggle)
        latestVisibilityOutcome?.let { outcome ->
            if (!outcome.visible && !outcome.canShow) {
                container.visibility = if (!outcome.isScreenOn) View.GONE else View.INVISIBLE
            }
        }
        latestWindowSpecs?.let { spec ->
            currentVisualFlags = -1
            currentHitboxVisible = !spec.hitboxVisible
            applyWindowSpecs(spec)
        }
    }

    private fun removeOverlayViewInternal() {
        holdJob?.cancel()
        _isHoldTrackingFlow.value = false
        val wm = activeWindowManager
        compactHitboxView?.let { hitbox ->
            hitbox.setOnTouchListener(null)
            if (wm != null) {
                try {
                    wm.removeView(hitbox)
                } catch (e: Exception) {
                    Log.e(TAG, "removeView(hitbox) error: ${e.message}")
                }
            }
        }
        compactHitboxView = null
        _isCompactPressedFlow.value = false
        _compactDragFlow.value = CompactDragState()

        val root = rootContainer
        if (root != null && wm != null) {
            try {
                wm.removeView(root)
            } catch (e: Exception) {
                Log.e(TAG, "removeView(visual) error: ${e.message}")
            }
        }
        rootContainer = null
        composeView = null
    }

    /**
     * Smooth Punch-Hole Collapse & Pop-Out Choreography:
     * When shade/landscape opens, pill sucks horizontally right back into the camera punch-hole FIRST (~260ms)
     * while touches pass through immediately, then hides with View.GONE once inside the hardware ring.
     */
    private fun observeVisibilityGates() {
        val config = IslandConfig.getInstance(this)
        val deviceGatesFlow = combine(
            _isLandscapeFlow,
            IslandAccessibilityService.isNotificationShadeOpen,
            IslandAccessibilityService.isFullscreenImmersive,
            _isScreenOnFlow,
            _wakeRevealReadyFlow,
            _isDeviceLockedFlow
        ) { arr ->
            DeviceGateSnapshot(
                isLandscape = arr[0],
                isShadeOpen = arr[1],
                isFullscreen = arr[2],
                isScreenOn = arr[3],
                wakeReady = arr[4],
                isLocked = arr[5]
            )
        }
        val cameraGatesFlow = combine(
            BuiltInUtilitiesManager.isExternalCameraInUseFlow,
            IslandAccessibilityService.foregroundPackageFlow,
            controller.visibleActivities,
            controller.uiMode,
            controller.idlePeekState,
            controller.quickDialState,
            controller.arcSwitcherState,
            controller.dropShelfState,
            controller.edgeScrubberState,
            controller.torchControlState
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            val activities = arr[2] as List<IslandActivity>
            val uiMode = arr[3] as UiMode
            val idlePeekOpen = (arr[4] as IdlePeekState).isOpen
            val quickDialOpen = (arr[5] as QuickDialState).isOpen
            val arcOpen = (arr[6] as ArcSwitcherState).isOpen
            val shelfOpen = (arr[7] as DropShelfState).isOpen
            val scrubberOpen = (arr[8] as EdgeScrubberState).isOpen
            val torchOpen = (arr[9] as TorchControlState).isOpen
            val anyPanelOpen = idlePeekOpen || quickDialOpen || arcOpen || shelfOpen || scrubberOpen || torchOpen
            val hasFullscreenTransientAlert = anyPanelOpen || activities.any {
                (!it.persistent && it.kind != ActivityKind.MEDIA) ||
                    (it.kind == ActivityKind.CALL && it.content.callPayload?.callState != CallState.ENDED)
            }
            CameraActivitySnapshot(
                externalCameraInUse = arr[0] as Boolean,
                foregroundPkg = arr[1] as String,
                hasActiveCall = activities.any { it.kind == ActivityKind.CALL },
                hasScannerToast = activities.any { it.id == "system_scanner" },
                hasFullscreenTransientAlert = hasFullscreenTransientAlert,
                shouldPollGyro = anyPanelOpen || (activities.isNotEmpty() && uiMode == UiMode.EXPANDED)
            )
        }

        combine(
            deviceGatesFlow,
            cameraGatesFlow,
            config.appearanceFlow
        ) { dev, cam, appearance ->
            val hiddenByLandscape = appearance.hideInLandscape && dev.isLandscape
            val hiddenByFullscreen = dev.isFullscreen && !dev.isLocked && !cam.hasFullscreenTransientAlert
            val hiddenByShade = appearance.hideInShade && dev.isShadeOpen
            val hiddenByLockPref = dev.isLocked && !appearance.showOnLockScreen
            val isCameraForeground = IslandAccessibilityService.isCameraAppPackage(cam.foregroundPkg)
            val cameraActive = !cam.hasActiveCall && !cam.hasScannerToast && (
                isCameraForeground || (cam.externalCameraInUse && !dev.isLocked)
                )
            val hiddenByCamera = appearance.hideInCamera && cameraActive
            val canShow = dev.isScreenOn && !hiddenByLandscape && !hiddenByFullscreen && !hiddenByShade && !hiddenByLockPref && !hiddenByCamera
            val targetVisible = canShow && dev.wakeReady
            VisibilityOutcome(
                visible = targetVisible,
                isScreenOn = dev.isScreenOn,
                canShow = canShow,
                runGyro = targetVisible && appearance.gyroDepthEnabled && cam.shouldPollGyro
            )
        }.distinctUntilChanged().onEach { outcome ->
            latestVisibilityOutcome = outcome
            val visible = outcome.visible
            val isScreenOn = outcome.isScreenOn
            val canShow = outcome.canShow
            _targetVisibleFlow.value = visible
            if (outcome.runGyro) {
                GyroMotionTracker.start(this)
            } else {
                GyroMotionTracker.stop()
            }
            val root = rootContainer ?: return@onEach

            hideDelayJob?.cancel()

            if (visible || canShow) {
                // Resume Compose frame clock before next VSYNC when becoming visible
                if (!serviceDestroyed) {
                    lifecycleOwner.onStart()
                }
                // Keep VISIBLE during wake stagger (canShow && !visible) so surface prepares inside punch-hole
                if (root.visibility != View.VISIBLE) {
                    root.visibility = View.VISIBLE
                }
            } else {
                holdJob?.cancel()
                singleTapPeekJob?.cancel()
                singleTapPeekJob = null
                _isHoldTrackingFlow.value = false
                _isCompactPressedFlow.value = false
                _compactTouchNormFlow.value = null
                _compactDragFlow.value = CompactDragState()
                compactHitboxView?.visibility = View.GONE
                controller.closeAllPanels()
                if (controller.isInputFocused.value) {
                    controller.setInputFocused(false)
                }
                if (controller.uiMode.value == UiMode.EXPANDED) {
                    controller.setUiMode(UiMode.COLLAPSED)
                }
                if (!isScreenOn) {
                    root.visibility = View.GONE
                    lifecycleOwner.onStop()
                } else {
                    hideDelayJob = serviceScope.launch {
                        delay(380)
                        if (!_targetVisibleFlow.value && _isScreenOnFlow.value) {
                            // Keep RenderNode warm (INVISIBLE vs GONE) and pause Compose frame clock while hidden
                            rootContainer?.visibility = View.INVISIBLE
                            lifecycleOwner.onStop()
                        }
                    }
                }
            }
        }.launchIn(serviceScope)
    }

    private data class DeviceGateSnapshot(
        val isLandscape: Boolean,
        val isShadeOpen: Boolean,
        val isFullscreen: Boolean,
        val isScreenOn: Boolean,
        val wakeReady: Boolean,
        val isLocked: Boolean
    )

    private data class CameraActivitySnapshot(
        val externalCameraInUse: Boolean,
        val foregroundPkg: String,
        val hasActiveCall: Boolean,
        val hasScannerToast: Boolean,
        val hasFullscreenTransientAlert: Boolean,
        val shouldPollGyro: Boolean
    )

    private data class VisibilityOutcome(
        val visible: Boolean,
        val isScreenOn: Boolean,
        val canShow: Boolean,
        val runGyro: Boolean
    )

    private data class OverlayWindowSpecs(
        val visualFlags: Int,
        val hitboxVisible: Boolean,
        val hitboxWidthPx: Int,
        val hitboxHeightPx: Int,
        val hitboxXPx: Int,
        val hitboxYPx: Int,
        val hitboxFlags: Int
    )

    private fun observeWindowSpecUpdates() {
        val config = IslandConfig.getInstance(this)

        combine(
            controller.visibleActivities,
            controller.uiMode,
            controller.isInputFocused,
            config.dimensionsFlow,
            config.appearanceFlow,
            config.calibrationPreviewFlow,
            config.forceIdlePreviewFlow,
            _targetVisibleFlow,
            controller.quickDialState,
            _isHoldTrackingFlow,
            _isDeviceLockedFlow,
            controller.arcSwitcherState,
            controller.dropShelfState,
            controller.edgeScrubberState,
            controller.idlePeekState,
            controller.torchControlState,
            IdleStatusRepository.statusFlow,
            _displayMetricsFlow
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            val activities = arr[0] as List<IslandActivity>
            val uiMode = arr[1] as UiMode
            val inputFocused = arr[2] as Boolean
            val dims = arr[3] as com.islandx.app.state.IslandDimensions
            val appearance = arr[4] as IslandAppearanceSettings
            val isCalibrating = arr[5] as Boolean
            val forceIdle = arr[6] as Boolean
            val targetVisible = arr[7] as Boolean
            val quickDial = arr[8] as QuickDialState
            val holdTracking = arr[9] as Boolean
            val isDeviceLocked = arr[10] as Boolean
            val arc = arr[11] as ArcSwitcherState
            val shelf = arr[12] as DropShelfState
            val scrubber = arr[13] as EdgeScrubberState
            val idlePeek = arr[14] as IdlePeekState
            val torchControl = arr[15] as TorchControlState
            val idleStatus = arr[16] as IdleStatusSnapshot
            val dmSnapshot = arr[17] as DisplayMetricsSnapshot
            val density = dmSnapshot.density
            val screenWidthDp = dmSnapshot.screenWidthDp

            val primary = if (forceIdle) null else activities.firstOrNull()
            val secondary = if (forceIdle) null else activities.getOrNull(1)
            val mode = if (forceIdle) UiMode.COLLAPSED else uiMode
            val canIdleInteract = !isDeviceLocked && primary == null
            val anySpecialOpen = quickDial.isOpen || arc.isOpen || shelf.isOpen || scrubber.isOpen || idlePeek.isOpen || torchControl.isOpen

            val yGapDp = dims.yOffset.coerceIn(0, 24)
            val scale = (appearance.scalePercent / 100f).coerceIn(0.75f, 1.30f)

            val showOnLock = appearance.showOnLockScreen
            val visualTouchable = targetVisible && !isCalibrating && (
                quickDial.isPinned ||
                    arc.isPinned ||
                    shelf.isOpen ||
                    idlePeek.isOpen ||
                    torchControl.isOpen ||
                    (scrubber.isOpen && !scrubber.isDragging) ||
                    (primary != null && mode == UiMode.EXPANDED && !anySpecialOpen)
                )
            val visualFlags = if (visualTouchable) {
                buildFlags(
                    focusable = inputFocused && !quickDial.isPinned && !arc.isPinned && !scrubber.isOpen,
                    touchable = true,
                    watchOutside = true,
                    showOnLockScreen = showOnLock
                )
            } else {
                // Idle, Compact, Hold-Drag, Calibrating, & Vanishing -> visual window stays pass-through
                buildFlags(
                    focusable = false,
                    touchable = false,
                    watchOutside = false,
                    showOnLockScreen = showOnLock
                )
            }

            val activeHitboxDrag = holdTracking || quickDial.isDragging || arc.isDragging || scrubber.isDragging
            val compactActive = targetVisible && !isCalibrating && (
                activeHitboxDrag ||
                    (!anySpecialOpen && mode == UiMode.COLLAPSED && (primary != null || canIdleInteract))
                )
            val hitboxWidthDp = when {
                primary != null -> {
                    val pillW = computeCompactPillWidthDp(
                        kind = primary.kind,
                        scale = scale,
                        minIdleWidthDp = dims.idleWidth,
                        activityId = primary.id,
                        activity = primary,
                        isRedacted = _isDeviceLockedFlow.value && appearance.hideSensitiveOnLockScreen,
                        cutoutClearDp = _cutoutBoundsFlow.value.clearZoneDp
                    )
                    val dualSpace = if (secondary != null) 78f else 2f
                    (pillW + dualSpace).coerceAtMost(screenWidthDp - 4f)
                }
                else -> {
                    val idleW = IdleStatusRepository.computeIdlePillWidthDp(
                        baseIdleWidthDp = dims.idleWidth,
                        showIdleAmbientStatus = appearance.showIdleAmbientStatus,
                        status = idleStatus,
                        isCalibrating = isCalibrating
                    )
                    maxOf(idleW + 10f, 88f).coerceAtMost(176f)
                }
            }
            val hitboxHeightDp = if (primary == null) {
                (yGapDp + dims.idleHeight + 10).coerceIn(42, 48).toFloat()
            } else {
                (yGapDp + 34).coerceIn(36, 44).toFloat()
            }
            val hitboxTopDp = if (yGapDp >= 5) 2 else 0

            OverlayWindowSpecs(
                visualFlags = visualFlags,
                hitboxVisible = compactActive,
                hitboxWidthPx = (hitboxWidthDp * density).roundToInt(),
                hitboxHeightPx = (hitboxHeightDp * density).roundToInt(),
                hitboxXPx = (dims.xOffset * density).roundToInt(),
                hitboxYPx = (hitboxTopDp * density).roundToInt(),
                hitboxFlags = buildFlags(
                    focusable = false,
                    touchable = compactActive,
                    watchOutside = false,
                    showOnLockScreen = showOnLock
                )
            )
        }.distinctUntilChanged().onEach { spec ->
            latestWindowSpecs = spec
            applyWindowSpecs(spec)
        }.launchIn(serviceScope)
    }

    private fun applyWindowSpecs(spec: OverlayWindowSpecs) {
        val wm = activeWindowManager ?: return

        val root = rootContainer
        val visualLp = root?.layoutParams as? WindowManager.LayoutParams
        if (root != null && visualLp != null && currentVisualFlags != spec.visualFlags) {
            currentVisualFlags = spec.visualFlags
            visualLp.flags = spec.visualFlags
            val focusableNow = (spec.visualFlags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
            if (focusableNow) {
                visualLp.softInputMode = if (controller.isInputFocused.value) {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                } else {
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                }
            }
            try {
                wm.updateViewLayout(root, visualLp)
                if (focusableNow && controller.isInputFocused.value) {
                    root.post { root.requestFocus() }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed updateViewLayout(visual): ${e.message}")
            }
        }

        val hitbox = compactHitboxView
        val hitboxLp = hitbox?.layoutParams as? WindowManager.LayoutParams
        if (hitbox != null && hitboxLp != null) {
            if (!spec.hitboxVisible) {
                _isCompactPressedFlow.value = false
                _compactDragFlow.value = CompactDragState()
            }
            val desiredVis = if (spec.hitboxVisible) View.VISIBLE else View.GONE
            if (hitbox.visibility != desiredVis) {
                hitbox.visibility = desiredVis
            }
            if (currentHitboxVisible != spec.hitboxVisible ||
                currentHitboxWidthPx != spec.hitboxWidthPx ||
                currentHitboxHeightPx != spec.hitboxHeightPx ||
                currentHitboxXPx != spec.hitboxXPx ||
                currentHitboxYPx != spec.hitboxYPx ||
                currentHitboxFlags != spec.hitboxFlags
            ) {
                currentHitboxVisible = spec.hitboxVisible
                currentHitboxWidthPx = spec.hitboxWidthPx
                currentHitboxHeightPx = spec.hitboxHeightPx
                currentHitboxXPx = spec.hitboxXPx
                currentHitboxYPx = spec.hitboxYPx
                currentHitboxFlags = spec.hitboxFlags

                hitboxLp.width = spec.hitboxWidthPx
                hitboxLp.height = spec.hitboxHeightPx
                hitboxLp.x = spec.hitboxXPx
                hitboxLp.y = spec.hitboxYPx
                hitboxLp.flags = spec.hitboxFlags
                try {
                    wm.updateViewLayout(hitbox, hitboxLp)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed updateViewLayout(hitbox): ${e.message}")
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val landscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        _isLandscapeFlow.value = landscape
        val nextDm = readDisplayMetricsSnapshot()
        _displayMetricsFlow.value = nextDm
        val prevPortrait = lastPortraitMetrics
        if (!landscape) {
            lastPortraitMetrics = nextDm
        }
        if (!landscape && prevPortrait != null && (prevPortrait.density != nextDm.density || prevPortrait.widthPx != nextDm.widthPx)) {
            initOverlayView()
        } else {
            refreshCutoutBounds(
                wm = activeWindowManager,
                density = nextDm.density,
                fallbackWidthPx = nextDm.widthPx
            )
        }
    }

    private fun updateUsbDebugState(usbConnected: Boolean) {
        lastUsbConnectedState = usbConnected
        val showAdb = IslandConfig.getInstance(this).appearanceFlow.value.enableDeveloperAdbBadges
        val usbDebugNow = showAdb && usbConnected && cachedAdbWiredEnabled
        if (usbDebugNow && !lastUsbDebugActive) {
            lastUsbDebugActive = true
            controller.postActivity(
                IslandActivity(
                    id = "system_usb_debug",
                    kind = ActivityKind.SYSTEM_EVENT,
                    persistent = true,
                    content = ActivityContent(
                        title = "USB Debug",
                        subtitle = "ADB",
                        accentColorArgb = 0xFF38BDF8.toInt()
                    )
                )
            )
        } else if (!usbDebugNow && lastUsbDebugActive) {
            lastUsbDebugActive = false
            controller.dismissActivity("system_usb_debug")
        }
        IdleStatusRepository.updateDebuggingState(
            wirelessDebugging = showAdb && cachedAdbWifiEnabled,
            usbDebugging = showAdb && lastUsbDebugActive && cachedAdbWiredEnabled
        )
    }

    private fun syncBatteryAndUsbState(batteryIntentArg: Intent? = null, usbIntentArg: Intent? = null) {
        val batteryIntent = batteryIntentArg ?: registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: 50
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: 100
        val pct = if (scale > 0 && level >= 0) (level * 100) / scale else 50
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isPlugged = plugged != 0
        val isUsbPlugged = (plugged and BatteryManager.BATTERY_PLUGGED_USB) != 0
        IdleStatusRepository.updateBattery(pct, isPlugged)

        // Fast-path: when unplugged on battery ticks with no USB state change, avoid BatteryManager & Settings IPCs
        if (!isPlugged && !lastChargingPlugged && usbIntentArg == null && !lastUsbConnectedState && !lastUsbDebugActive) {
            return
        }

        val showChargingAlerts = IslandConfig.getInstance(this).appearanceFlow.value.enableChargingAlerts
        if (isPlugged && showChargingAlerts) {
            if (!lastChargingPlugged || lastChargingPct != pct) {
                val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
                val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val rawCurrent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
                val absCur = kotlin.math.abs(rawCurrent.toLong())
                // Normalize OEMs that report milliamps (e.g. 4500) vs microamps (e.g. 4_500_000)
                val currentUa = if (absCur in 1L..25_000L) absCur * 1000L else absCur
                val watts = if (voltageMv > 0 && currentUa > 0L) {
                    ((voltageMv / 1000f) * (currentUa / 1_000_000f)).toInt()
                } else {
                    0
                }
                val etaMins = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && bm != null) {
                    val remMs = bm.computeChargeTimeRemaining()
                    if (remMs > 0L) (remMs / 60_000L).toInt().coerceAtLeast(1) else 0
                } else {
                    0
                }
                val surgeMeta = buildList {
                    if (watts >= 3) add("${watts}W")
                    if (etaMins > 0) add("${etaMins}m left")
                }.joinToString(" · ")

                lastChargingPlugged = true
                lastChargingPct = pct
                controller.postActivity(
                    IslandActivity(
                        id = "system_charging",
                        kind = ActivityKind.CHARGING,
                        persistent = true,
                        content = ActivityContent(
                            percentage = pct,
                            isFastCharging = watts >= 18,
                            extraText = surgeMeta
                        )
                    )
                )
            }
        } else if (lastChargingPlugged) {
            lastChargingPlugged = false
            lastChargingPct = -1
            controller.dismissActivity("system_charging")
        }

        val usbConnected = usbIntentArg?.getBooleanExtra("connected", false) ?: isUsbPlugged
        if (usbIntentArg != null || usbConnected != lastUsbConnectedState) {
            updateUsbDebugState(usbConnected)
        }
    }

    private fun syncDebuggingState() {
        cachedAdbWifiEnabled = try {
            Settings.Global.getInt(contentResolver, "adb_wifi_enabled", 0) == 1
        } catch (_: Throwable) {
            false
        }
        cachedAdbWiredEnabled = try {
            Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Throwable) {
            false
        }
        updateUsbDebugState(lastUsbConnectedState)
    }

    private fun registerAdbSettingsObserver() {
        syncDebuggingState()
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                syncDebuggingState()
                syncEnvironmentState()
                _animatorScaleFlow.value = readSystemAnimatorScale()
            }
        }
        try {
            Settings.Global.getUriFor("adb_wifi_enabled")?.let { uri ->
                contentResolver.registerContentObserver(uri, false, observer)
            }
            Settings.Global.getUriFor(Settings.Global.ADB_ENABLED)?.let { uri ->
                contentResolver.registerContentObserver(uri, false, observer)
            }
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)?.let { uri ->
                contentResolver.registerContentObserver(uri, false, observer)
            }
            @Suppress("DEPRECATION")
            Settings.Secure.getUriFor(Settings.Secure.LOCATION_MODE)?.let { uri ->
                contentResolver.registerContentObserver(uri, false, observer)
            }
            adbSettingsObserver = observer
        } catch (t: Throwable) {
            Log.w(TAG, "ADB observer registration skipped: ${t.message}")
        }
    }

    private fun registerBatteryReceiver() {
        batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_BATTERY_CHANGED -> syncBatteryAndUsbState(batteryIntentArg = intent)
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        lastChargingPlugged = false
                        lastChargingPct = -1
                        controller.dismissActivity("system_charging")
                        syncBatteryAndUsbState()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        registerReceiver(batteryReceiver, filter)

        usbReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                syncBatteryAndUsbState(usbIntentArg = intent)
            }
        }
        val usbFilter = IntentFilter("android.hardware.usb.action.USB_STATE")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(usbReceiver, usbFilter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(usbReceiver, usbFilter)
        }

        // Immediately surface already-plugged charger / active USB debugging on service start
        val stickyUsb = registerReceiver(null, usbFilter)
        syncBatteryAndUsbState(usbIntentArg = stickyUsb)
    }

    private fun registerScreenStateReceiver() {
        screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        keyguardSyncJob?.cancel()
                        wakeRevealJob?.cancel()
                        hideDelayJob?.cancel()
                        _wakeRevealReadyFlow.value = false
                        _isScreenOnFlow.value = false
                        _isDeviceLockedFlow.value = true
                        BuiltInUtilitiesManager.onScreenStateChanged(false)
                        GyroMotionTracker.stop()
                        controller.closeAllPanels()
                        if (controller.isInputFocused.value) {
                            controller.setInputFocused(false)
                        }
                        if (controller.uiMode.value == UiMode.EXPANDED) {
                            controller.setUiMode(UiMode.COLLAPSED)
                        }
                        rootContainer?.visibility = View.GONE
                        compactHitboxView?.visibility = View.GONE
                        lifecycleOwner.onStop()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        _animatorScaleFlow.value = readSystemAnimatorScale()
                        _isDeviceLockedFlow.value = isKeyguardLockedNow()
                        IslandAccessibilityService.instance?.recheckShadeState()
                        syncDebuggingState()
                        syncEnvironmentState()
                        syncRingerAndDndState(postEventOnChange = false)
                        BuiltInUtilitiesManager.onScreenStateChanged(true)
                        if (!serviceDestroyed) {
                            lifecycleOwner.onStart()
                        }
                        // Allocate overlay surface tucked inside punch-hole first, then bloom out visibly on lockscreen
                        _wakeRevealReadyFlow.value = false
                        _wakeEpochFlow.value = _wakeEpochFlow.value + 1
                        _isScreenOnFlow.value = true
                        refreshArcAppsAsync()
                        wakeRevealJob?.cancel()
                        wakeRevealJob = serviceScope.launch {
                            delay(105L)
                            _wakeRevealReadyFlow.value = true
                        }
                        keyguardSyncJob?.cancel()
                        keyguardSyncJob = serviceScope.launch {
                            delay(160L)
                            _isDeviceLockedFlow.value = isKeyguardLockedNow()
                            IslandAccessibilityService.instance?.recheckShadeState()
                            delay(240L)
                            _isDeviceLockedFlow.value = isKeyguardLockedNow()
                        }
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        keyguardSyncJob?.cancel()
                        wakeRevealJob?.cancel()
                        _wakeRevealReadyFlow.value = true
                        _isDeviceLockedFlow.value = false
                        IslandAccessibilityService.instance?.recheckShadeState()
                        refreshArcAppsAsync(force = true)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
    }

    private fun syncRingerAndDndState(postEventOnChange: Boolean) {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val ringerInt = am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val ringerStatus = when (ringerInt) {
            AudioManager.RINGER_MODE_SILENT -> RingerModeStatus.SILENT
            AudioManager.RINGER_MODE_VIBRATE -> RingerModeStatus.VIBRATE
            else -> RingerModeStatus.NORMAL
        }
        val dndActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null) {
            val filter = nm.currentInterruptionFilter
            filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        } else {
            false
        }
        IdleStatusRepository.updateRingerAndDnd(ringerStatus, dndActive)

        val prev = lastRingerModeRuntime
        lastRingerModeRuntime = ringerInt
        if (postEventOnChange &&
            prev != null &&
            prev != ringerInt &&
            IslandConfig.getInstance(this).appearanceFlow.value.enableRingerAlerts
        ) {
            val (title, subtitle, accentArgb) = when (ringerStatus) {
                RingerModeStatus.SILENT -> Triple("Silent", "Silent", 0xFFFF453A.toInt())
                RingerModeStatus.VIBRATE -> Triple("Vibrate", "Vibrate", 0xFFFF9F0A.toInt())
                RingerModeStatus.NORMAL -> Triple("Sound", "Sound", 0xFF30D158.toInt())
            }
            controller.postActivity(
                IslandActivity(
                    id = "system_ringer",
                    kind = ActivityKind.SYSTEM_EVENT,
                    persistent = false,
                    durationMs = 1800L,
                    content = ActivityContent(
                        title = title,
                        subtitle = subtitle,
                        accentColorArgb = accentArgb
                    )
                )
            )
        }
    }

    private fun registerRingerAndDndReceiver() {
        syncRingerAndDndState(postEventOnChange = false)
        ringerReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                syncRingerAndDndState(postEventOnChange = intent?.action == AudioManager.RINGER_MODE_CHANGED_ACTION)
            }
        }
        val filter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            }
        }
        registerReceiver(ringerReceiver, filter)
    }

    private fun isLocationActiveNow(): Boolean {
        return try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && lm != null) {
                lm.isLocationEnabled
            } else {
                @Suppress("DEPRECATION")
                Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE, 0) !=
                    Settings.Secure.LOCATION_MODE_OFF
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun syncEnvironmentState(hotspotOverride: Boolean? = null) {
        if (hotspotOverride != null) {
            lastKnownHotspotActive = hotspotOverride
        }
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val powerSave = pm?.isPowerSaveMode == true
        val locationOn = isLocationActiveNow()
        IdleStatusRepository.updateEnvironmentFlags(
            hotspotEnabled = lastKnownHotspotActive,
            locationEnabled = locationOn,
            powerSaveMode = powerSave
        )
    }

    private fun registerEnvironmentReceiver() {
        val stickyAp = try {
            registerReceiver(null, IntentFilter("android.net.wifi.WIFI_AP_STATE_CHANGED"))
        } catch (_: Throwable) {
            null
        }
        val stickyState = stickyAp?.getIntExtra("wifi_state", -1) ?: -1
        if (stickyState == 13 || stickyState == 12) {
            lastKnownHotspotActive = true
        }
        syncEnvironmentState()
        environmentReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    "android.net.wifi.WIFI_AP_STATE_CHANGED" -> {
                        val state = intent.getIntExtra("wifi_state", -1)
                        val active = state == 13 || state == 12
                        syncEnvironmentState(hotspotOverride = active)
                    }
                    else -> syncEnvironmentState()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction("android.net.wifi.WIFI_AP_STATE_CHANGED")
            addAction(LocationManager.MODE_CHANGED_ACTION)
            @Suppress("DEPRECATION")
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(environmentReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(environmentReceiver, filter)
        }
    }

    override fun onDestroy() {
        serviceDestroyed = true
        super.onDestroy()
        activeInstanceRef = null
        EdgeControlHelper.restoreAutoBrightnessIfNeeded(this)
        com.islandx.app.feature.calls.CallAudioHelper.restoreMicIfMutedByUs(this)
        hideDelayJob?.cancel()
        hideDelayJob = null
        keyguardSyncJob?.cancel()
        keyguardSyncJob = null
        wakeRevealJob?.cancel()
        wakeRevealJob = null
        BuiltInUtilitiesManager.onScreenStateChanged(true)
        batteryReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
            batteryReceiver = null
        }
        usbReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
            usbReceiver = null
        }
        screenReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
            screenReceiver = null
        }
        ringerReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
            ringerReceiver = null
        }
        environmentReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
            environmentReceiver = null
        }
        adbSettingsObserver?.let {
            try { contentResolver.unregisterContentObserver(it) } catch (_: Exception) {}
            adbSettingsObserver = null
        }
        singleTapPeekJob?.cancel()
        singleTapPeekJob = null
        bluetoothMonitor?.stop()
        bluetoothMonitor = null
        GyroMotionTracker.stop()
        DropShelfManager.shutdown()
        BuiltInUtilitiesManager.unregisterTorchListener()
        CallAudioHelper.clearOwnedRouteSafely(this)
        removeOverlayViewInternal()
        lifecycleOwner.onDestroy()
        serviceScope.cancel()
        IslandConfig.getInstance(this).isServiceRunningRuntime = false
    }

    companion object {
        @Volatile
        private var activeInstanceRef: WeakReference<IslandOverlayService>? = null

        val activeInstance: IslandOverlayService?
            get() = activeInstanceRef?.get()

        fun refreshOverlayWindowMode() {
            activeInstance?.let { service ->
                service.serviceScope.launch(Dispatchers.Main) {
                    service.initOverlayView()
                }
            }
        }
    }
}
