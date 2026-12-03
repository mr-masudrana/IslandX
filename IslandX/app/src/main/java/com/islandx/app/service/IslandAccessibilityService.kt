package com.islandx.app.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object FullscreenWindowDetector {
    data class WindowInfoSnapshot(
        val type: Int,
        val top: Int,
        val bottom: Int,
        val left: Int,
        val right: Int,
        val displayId: Int = 0,
        val titleLower: String = ""
    ) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    private val FULLSCREEN_VIEWER_CLASS_KEYWORDS = listOf(
        "mediaview",
        "photoview",
        "imageviewer",
        "photopage",
        "photopager",
        "mediapage",
        "mediapager",
        "imagepage",
        "pictureview",
        "fullscreen",
        "videoplayer",
        "videoplay",
        "movieplayer",
        "movieview",
        "cameraview",
        "playeractivity",
        "storyviewer",
        "reelviewer",
        "lightbox",
        "gallerydetail",
        "videodetail",
        "albumdetail"
    )

    fun isKnownMediaViewerClass(clsLower: String): Boolean {
        if (clsLower.isBlank()) return false
        return FULLSCREEN_VIEWER_CLASS_KEYWORDS.any { clsLower.contains(it) }
    }

    fun evaluateFullscreen(
        windows: List<WindowInfoSnapshot>,
        screenWidth: Int,
        screenHeight: Int,
        isKeyguardLocked: Boolean,
        isShadeOpen: Boolean,
        foregroundPkg: String,
        foregroundClsLower: String
    ): Boolean {
        if (isKeyguardLocked || isShadeOpen) return false
        if (screenWidth <= 0 || screenHeight <= 0) return false
        val pkgLower = foregroundPkg.lowercase()
        if (pkgLower == "com.islandx.app" ||
            pkgLower.contains("launcher") ||
            pkgLower.contains("recents") ||
            pkgLower == "com.android.systemui"
        ) {
            return false
        }
        val mainWindows = windows.filter { it.displayId == 0 }
        if (mainWindows.isEmpty()) return false

        val hasFullscreenAppWindow = mainWindows.any { w ->
            w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                w.top <= 16 &&
                w.height >= (screenHeight * 0.82f).toInt() &&
                w.width >= (screenWidth * 0.85f).toInt()
        }
        if (!hasFullscreenAppWindow) return false

        val hasVisibleTopStatusBar = mainWindows.any { w ->
            w.type == AccessibilityWindowInfo.TYPE_SYSTEM &&
                !w.titleLower.contains("decor") &&
                !w.titleLower.contains("nav") &&
                w.top <= 12 &&
                w.bottom > 16 &&
                w.height in 16..(screenHeight / 6) &&
                w.width >= (screenWidth * 0.65f).toInt()
        }
        if (!hasVisibleTopStatusBar) return true

        return isKnownMediaViewerClass(foregroundClsLower)
    }
}

class IslandAccessibilityService : AccessibilityService() {

    private val TAG = "IslandAccessibility"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var keyguardManager: KeyguardManager? = null
    private val tempRect = Rect()
    private val windowSnapshots = ArrayList<FullscreenWindowDetector.WindowInfoSnapshot>(8)
    private var lastAppPackage = ""
    private var lastAppClassLower = ""
    private var pendingFullscreenRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo?.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        Log.d(TAG, "IslandAccessibilityService connected (flags=${serviceInfo?.flags}, windows=${windows.size})")
        keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        pendingDestroyRefresh?.let { mainHandler.removeCallbacks(it) }
        pendingDestroyRefresh = null
        instance = this
        _isNotificationShadeOpen.value = false
        _isFullscreenImmersive.value = false
        IslandOverlayService.refreshOverlayWindowMode()
        evaluateFullscreenStateNow()
    }

    fun recheckShadeState() {
        val km = keyguardManager ?: (getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.also {
            keyguardManager = it
        }
        if (km?.isKeyguardLocked == true) {
            _isNotificationShadeOpen.value = false
            pendingFullscreenRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingFullscreenRunnable = null
            _isFullscreenImmersive.value = false
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventType = event.eventType
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val km = keyguardManager ?: (getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.also {
                keyguardManager = it
            }
            val isKeyguardLocked = km?.isKeyguardLocked == true
            val cls = event.className?.toString()?.lowercase() ?: ""
            val pkg = event.packageName?.toString() ?: ""

            if (pkg.isNotBlank() &&
                pkg != "com.android.systemui" &&
                !pkg.contains("inputmethod") &&
                !pkg.contains("vivo.upslide") &&
                !pkg.contains("islandx.app") &&
                !cls.contains("toast") &&
                !cls.contains("dialog") &&
                !cls.contains("volume") &&
                !cls.contains("popup")
            ) {
                if (_foregroundPackageFlow.value != pkg) {
                    _foregroundPackageFlow.value = pkg
                }
                if (pkg != lastAppPackage || !cls.startsWith("android.widget")) {
                    lastAppPackage = pkg
                    lastAppClassLower = cls
                }
            }

            val isIgnorableSystemOverlay = cls.contains("volume") ||
                cls.contains("privacy") ||
                cls.contains("camera") ||
                cls.contains("toast") ||
                cls.contains("pip") ||
                cls.contains("dialog")

            // Never match generic "statusbar" / privacy dots / volume or Lock Screen Keyguard as shade!
            val eventIndicatesShade = if (isIgnorableSystemOverlay) {
                false
            } else if (isKeyguardLocked) {
                pkg == "com.android.systemui" &&
                    (cls.contains("quicksettings") ||
                        cls.contains("controlcenter") ||
                        cls.contains("qs_panel"))
            } else {
                pkg == "com.android.systemui" &&
                    (cls.contains("notificationpanel") ||
                        cls.contains("notificationshade") ||
                        cls.contains("quicksettings") ||
                        cls.contains("controlcenter") ||
                        cls.contains("qs_panel"))
            }

            val open = when {
                eventIndicatesShade -> true
                pkg != "com.android.systemui" &&
                    !pkg.contains("inputmethod") &&
                    !pkg.contains("vivo.upslide") &&
                    !pkg.contains("islandx.app") -> false
                else -> _isNotificationShadeOpen.value
            }

            if (_isNotificationShadeOpen.value != open) {
                Log.d(TAG, "Notification shade state changed: open=$open (pkg=$pkg cls=$cls)")
                _isNotificationShadeOpen.value = open
            }
            evaluateFullscreenStateNow()
        } else if (eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            if (_isNotificationShadeOpen.value) {
                reconcileShadeClosedOnWindowChange()
            }
            evaluateFullscreenStateNow()
        }
    }

    private fun reconcileShadeClosedOnWindowChange() {
        val currentWindows = try {
            windows
        } catch (_: Exception) {
            null
        } ?: return
        val dm = resources.displayMetrics
        val minShadeHeight = (dm.heightPixels * 0.28f).toInt()
        var hasAppWindow = false
        var hasLargeSystemPanel = false
        for (i in currentWindows.indices) {
            val w = currentWindows[i]
            w.getBoundsInScreen(tempRect)
            val h = tempRect.height()
            if (w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION && h >= minShadeHeight) {
                hasAppWindow = true
            } else if (w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM) {
                val titleLower = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    w.title?.toString()?.lowercase().orEmpty()
                } else {
                    ""
                }
                val isShadeTitle = titleLower.contains("notification") ||
                    titleLower.contains("shade") ||
                    titleLower.contains("quick") ||
                    titleLower.contains("control")
                if (h >= minShadeHeight || isShadeTitle) {
                    hasLargeSystemPanel = true
                }
            }
        }
        if (hasAppWindow && !hasLargeSystemPanel && _isNotificationShadeOpen.value) {
            _isNotificationShadeOpen.value = false
        }
    }

    private fun evaluateFullscreenStateNow() {
        val currentWindows = try {
            windows
        } catch (_: Exception) {
            null
        } ?: return

        val dm = resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val km = keyguardManager ?: (getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.also {
            keyguardManager = it
        }
        val locked = km?.isKeyguardLocked == true
        val shadeOpen = _isNotificationShadeOpen.value

        windowSnapshots.clear()
        for (i in currentWindows.indices) {
            val w = currentWindows[i]
            val dispId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) w.displayId else 0
            val titleLower = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                w.title?.toString()?.lowercase().orEmpty()
            } else {
                ""
            }
            w.getBoundsInScreen(tempRect)
            windowSnapshots.add(
                FullscreenWindowDetector.WindowInfoSnapshot(
                    type = w.type,
                    top = tempRect.top,
                    bottom = tempRect.bottom,
                    left = tempRect.left,
                    right = tempRect.right,
                    displayId = dispId,
                    titleLower = titleLower
                )
            )
        }

        val fullscreenNow = FullscreenWindowDetector.evaluateFullscreen(
            windows = windowSnapshots,
            screenWidth = screenW,
            screenHeight = screenH,
            isKeyguardLocked = locked,
            isShadeOpen = shadeOpen,
            foregroundPkg = _foregroundPackageFlow.value,
            foregroundClsLower = lastAppClassLower
        )

        pendingFullscreenRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingFullscreenRunnable = null

        if (fullscreenNow == _isFullscreenImmersive.value) return

        val runnable = Runnable {
            pendingFullscreenRunnable = null
            if (_isFullscreenImmersive.value != fullscreenNow) {
                Log.d(TAG, "Fullscreen immersive state changed: $fullscreenNow (pkg=${_foregroundPackageFlow.value} cls=$lastAppClassLower)")
                _isFullscreenImmersive.value = fullscreenNow
            }
        }
        pendingFullscreenRunnable = runnable
        mainHandler.postDelayed(runnable, if (fullscreenNow) 105L else 75L)
    }

    override fun onInterrupt() {
        Log.d(TAG, "IslandAccessibilityService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "IslandAccessibilityService destroyed")
        instance = null
        _isNotificationShadeOpen.value = false
        _isFullscreenImmersive.value = false
        pendingFullscreenRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingFullscreenRunnable = null
        // Debounce fallback to TYPE_APPLICATION_OVERLAY so brief accessibility rebinds don't tear down type=2032
        val fallbackRunnable = Runnable {
            if (instance == null) {
                IslandOverlayService.refreshOverlayWindowMode()
            }
        }
        pendingDestroyRefresh?.let { mainHandler.removeCallbacks(it) }
        pendingDestroyRefresh = fallbackRunnable
        mainHandler.postDelayed(fallbackRunnable, 1200L)
    }

    companion object {
        @Volatile
        var instance: IslandAccessibilityService? = null
            private set

        @Volatile
        private var pendingDestroyRefresh: Runnable? = null

        private val _isNotificationShadeOpen = MutableStateFlow(false)
        val isNotificationShadeOpen = _isNotificationShadeOpen.asStateFlow()

        private val _isFullscreenImmersive = MutableStateFlow(false)
        val isFullscreenImmersive = _isFullscreenImmersive.asStateFlow()

        private val _foregroundPackageFlow = MutableStateFlow("")
        val foregroundPackageFlow = _foregroundPackageFlow.asStateFlow()

        fun isCameraAppPackage(pkg: String): Boolean {
            if (pkg.isBlank()) return false
            val lower = pkg.lowercase()
            return lower == "com.android.camera" ||
                lower == "com.android.camera2" ||
                lower == "com.vivo.camera" ||
                lower == "com.sec.android.app.camera" ||
                lower == "com.oneplus.camera" ||
                lower == "com.oplus.camera" ||
                lower == "com.google.android.googlecamera" ||
                lower == "net.sourceforge.opencamera" ||
                lower.contains(".camera") ||
                lower.contains("camera2") ||
                lower.contains("camera3") ||
                lower.contains("opencamera") ||
                lower.contains("snapcam")
        }

        fun forceClearShade() {
            _isNotificationShadeOpen.value = false
        }

        val isRunning: Boolean
            get() = instance != null
    }
}
