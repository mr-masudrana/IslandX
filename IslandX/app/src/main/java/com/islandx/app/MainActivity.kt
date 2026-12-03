package com.islandx.app

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.BluetoothPayload
import com.islandx.app.engine.CallPayload
import com.islandx.app.engine.CallState
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.CutoutHelper
import com.islandx.app.engine.EdgeScrubberSide
import com.islandx.app.engine.IdleStatusRepository
import com.islandx.app.engine.IdleStatusSnapshot
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.engine.LiveActivityPayload
import com.islandx.app.engine.MediaPayload
import com.islandx.app.engine.NotificationPayload
import com.islandx.app.engine.RingerModeStatus
import com.islandx.app.engine.UiMode
import com.islandx.app.feature.calls.QuickCallContact
import com.islandx.app.feature.calls.QuickCallMode
import com.islandx.app.feature.calls.WhatsAppQuickCallHelper
import com.islandx.app.feature.common.AppLaunchHelper
import com.islandx.app.feature.common.ImageUtils
import com.islandx.app.feature.common.LocalCrashLogger
import com.islandx.app.feature.shelf.DropShelfManager
import com.islandx.app.feature.switcher.AppSwitcherHelper
import com.islandx.app.feature.switcher.SwitchAppInfo
import com.islandx.app.feature.upi.PhonePeScannerHelper
import com.islandx.app.feature.upi.QrScannerAppOption
import com.islandx.app.feature.utilities.EdgeControlHelper
import com.islandx.app.service.IslandAccessibilityService
import com.islandx.app.service.IslandOverlayService
import com.islandx.app.state.CutoutAnchorMode
import com.islandx.app.state.IslandAppearanceSettings
import com.islandx.app.state.IslandConfig
import com.islandx.app.state.IslandDimensions
import com.islandx.app.state.IslandGestureAction
import com.islandx.app.state.IslandIdleSwipeAction
import com.islandx.app.state.IslandTheme
import com.islandx.app.state.MediaAmbientMode
import com.islandx.app.state.PillAccentColor
import com.islandx.app.ui.DiagnosticsAndBackupCard
import com.islandx.app.ui.DynamicIslandEngineView
import com.islandx.app.ui.InstalledAppPickerDialog
import com.islandx.app.ui.MinimalSwitch
import com.islandx.app.ui.StudioFlowShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BgAlabaster = Color(0xFFFFFFFF)
private val SurfaceCard = Color(0xFFFFFFFF)
private val SubSurface = Color(0xFFF3F1EC)
private val HairlineBorder = Color(0xFFE7E4DC)
private val InkPrimary = Color(0xFF17171A)
private val MutedText = Color(0xFF7B7B84)
private val SubtleZinc = Color(0xFF5A5A62)
private val CoralAccent = Color(0xFFE56A45)
private val EmeraldDot = Color(0xFF22C55E)
private val AmberDot = Color(0xFFF59E0B)
private val BentoSand = Color(0xFFF7E9D6)
private val BentoSage = Color(0xFFDFEDE3)
private val BentoLavender = Color(0xFFEBE5F6)
private val BentoStone = Color(0xFFEEEEEC)

private enum class StudioNavFilter(val label: String) {
    ALL("All"),
    DESIGN("Design"),
    CALLS("Calls"),
    CALIBRATE("Calibrate"),
    GESTURES("Controls"),
    LAB("Sandbox"),
    ACCESS("Access")
}

private enum class PreviewDemoMode(val label: String) {
    IDLE("Idle"),
    MUSIC("Music"),
    WHATSAPP("Message"),
    CALL("Call")
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        LocalCrashLogger.install(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    background = BgAlabaster,
                    surface = SurfaceCard,
                    primary = InkPrimary,
                    onPrimary = Color.White,
                    onSurface = InkPrimary
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BgAlabaster
                ) {
                    IslandStudioScreen()
                }
            }
        }
    }
}

@Composable
fun IslandStudioScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val config = remember { IslandConfig.getInstance(context) }
    val controller = remember { IslandController.getDefault() }

    val dimensions by config.dimensionsFlow.collectAsState()
    val appearance by config.appearanceFlow.collectAsState()
    val quickCallContacts by config.quickCallContactsFlow.collectAsState()
    val quickCallAvatars by config.quickCallAvatarsFlow.collectAsState()

    var isServiceRunning by remember { mutableStateOf(isServiceRunning(context)) }
    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasNotificationPermission by remember {
        mutableStateOf(NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName))
    }
    var hasAccessibilityPermission by remember {
        mutableStateOf(isAccessibilityEnabled(context))
    }
    var hasBatteryOptimizationIgnored by remember {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false)
    }
    var hasPostNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    var hasContactsPermission by remember {
        mutableStateOf(WhatsAppQuickCallHelper.hasContactsPermission(context))
    }
    var hasCallPhonePermission by remember {
        mutableStateOf(WhatsAppQuickCallHelper.hasCallPhonePermission(context))
    }
    var hasBluetoothPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var showContactPicker by remember { mutableStateOf(false) }
    var hasUsageAccess by remember { mutableStateOf(AppSwitcherHelper.hasUsageAccess(context)) }
    var showArcAppPicker by remember { mutableStateOf(false) }
    var showCustomDoubleTapPicker by remember { mutableStateOf(false) }
    var showCustomQrPicker by remember { mutableStateOf(false) }
    var showBlockedAppsPicker by remember { mutableStateOf(false) }
    var showDeveloperLab by remember { mutableStateOf(false) }
    val isWhatsAppInstalled = remember { WhatsAppQuickCallHelper.isWhatsAppInstalled(context) }
    val hostView = androidx.compose.ui.platform.LocalView.current
    val hostCutoutBounds = remember(hostView) {
        val dm = context.resources.displayMetrics
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            CutoutHelper.extractCutoutBounds(hostView.rootWindowInsets, dm.density.coerceAtLeast(1f), dm.widthPixels)
        } else {
            CutoutBounds()
        }
    }

    var wasWaitingForOverlayPermission by remember { mutableStateOf(false) }
    var idlePreviewResetJob by remember { mutableStateOf<Job?>(null) }

    fun triggerIdleCalibrationPreview() {
        idlePreviewResetJob?.cancel()
        config.setCalibrationPreview(active = true, forceIdle = true)
        idlePreviewResetJob = coroutineScope.launch {
            delay(1800L)
            config.setCalibrationPreview(active = false, forceIdle = false)
        }
    }

    val postNotificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPostNotificationPermission = granted
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasBluetoothPermission = granted
    }

    val quickCallPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val contactsOk = grants[Manifest.permission.READ_CONTACTS]
            ?: WhatsAppQuickCallHelper.hasContactsPermission(context)
        val callOk = grants[Manifest.permission.CALL_PHONE]
            ?: WhatsAppQuickCallHelper.hasCallPhonePermission(context)
        val openedFromSetup = !hasContactsPermission
        hasContactsPermission = contactsOk
        hasCallPhonePermission = callOk
        if (contactsOk) {
            config.refreshQuickCallAvatars()
            if (openedFromSetup) {
                showContactPicker = true
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val overlayGranted = Settings.canDrawOverlays(context)
                val notifGranted = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
                val a11yGranted = isAccessibilityEnabled(context)
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val batteryIgnored = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
                val postNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
                val contactsGranted = WhatsAppQuickCallHelper.hasContactsPermission(context)
                val callGranted = WhatsAppQuickCallHelper.hasCallPhonePermission(context)
                val btGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED

                hasOverlayPermission = overlayGranted
                hasNotificationPermission = notifGranted
                hasAccessibilityPermission = a11yGranted
                hasBatteryOptimizationIgnored = batteryIgnored
                hasPostNotificationPermission = postNotifGranted
                hasContactsPermission = contactsGranted
                hasCallPhonePermission = callGranted
                hasBluetoothPermission = btGranted
                hasUsageAccess = AppSwitcherHelper.hasUsageAccess(context)
                if (contactsGranted) {
                    config.refreshQuickCallAvatars()
                }

                if (wasWaitingForOverlayPermission && overlayGranted && config.isUserEnabled) {
                    wasWaitingForOverlayPermission = false
                    startIslandService(context)
                }

                isServiceRunning = isServiceRunning(context)
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                config.setCalibrationPreview(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            config.setCalibrationPreview(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val previewStage: @Composable (Boolean) -> Unit = { transparent ->
        LiveIslandPreviewStage(
            appearance = appearance,
            dimensions = dimensions,
            transparentContainer = transparent
        )
    }

    StudioFlowShell(
        config = config,
        controller = controller,
        dimensions = dimensions,
        appearance = appearance,
        quickCallContacts = quickCallContacts,
        quickCallAvatars = quickCallAvatars,
        hostCutoutBounds = hostCutoutBounds,
        isServiceRunning = isServiceRunning,
        isWhatsAppInstalled = isWhatsAppInstalled,
        hasOverlayPermission = hasOverlayPermission,
        hasNotificationPermission = hasNotificationPermission,
        hasAccessibilityPermission = hasAccessibilityPermission,
        hasBatteryOptimizationIgnored = hasBatteryOptimizationIgnored,
        hasPostNotificationPermission = hasPostNotificationPermission,
        hasContactsPermission = hasContactsPermission,
        hasCallPhonePermission = hasCallPhonePermission,
        hasBluetoothPermission = hasBluetoothPermission,
        hasUsageAccess = hasUsageAccess,
        coroutineScope = coroutineScope,
        previewStageProvider = previewStage,
        onToggleService = { start ->
            if (start) {
                config.isUserEnabled = true
                if (!Settings.canDrawOverlays(context)) {
                    wasWaitingForOverlayPermission = true
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    AppLaunchHelper.safeStartActivity(context, intent)
                } else {
                    startIslandService(context)
                    isServiceRunning = true
                }
            } else {
                config.isUserEnabled = false
                wasWaitingForOverlayPermission = false
                stopIslandService(context)
                isServiceRunning = false
            }
        },
        onTriggerCalibrationPreview = { forceIdle ->
            if (forceIdle) {
                triggerIdleCalibrationPreview()
            } else {
                config.setCalibrationPreview(active = true, forceIdle = false)
            }
        },
        onOpenContactPicker = {
            if (hasContactsPermission) {
                if (!hasCallPhonePermission) {
                    quickCallPermissionsLauncher.launch(
                        arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
                    )
                }
                showContactPicker = true
            } else {
                quickCallPermissionsLauncher.launch(
                    arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
                )
            }
        },
        onOpenArcAppPicker = { showArcAppPicker = true },
        onOpenCustomDoubleTapPicker = { showCustomDoubleTapPicker = true },
        onOpenCustomQrPicker = { showCustomQrPicker = true },
        onOpenBlockedAppsPicker = { showBlockedAppsPicker = true },
        onRequestOverlay = {
            wasWaitingForOverlayPermission = true
            AppLaunchHelper.safeStartActivity(
                context,
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            )
        },
        onRequestNotifications = {
            AppLaunchHelper.safeStartActivity(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        },
        onRequestAccessibility = {
            AppLaunchHelper.safeStartActivity(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        },
        onRequestBattery = {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            if (!AppLaunchHelper.safeStartActivity(context, intent)) {
                AppLaunchHelper.safeStartActivity(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        },
        onRequestPostNotification = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                postNotificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onRequestContactsAndCall = {
            quickCallPermissionsLauncher.launch(
                arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
            )
        },
        onRequestCallPhone = {
            quickCallPermissionsLauncher.launch(arrayOf(Manifest.permission.CALL_PHONE))
        },
        onRequestBluetooth = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
    )

    if (showContactPicker) {
        WhatsAppContactPickerDialog(
            initialSelection = quickCallContacts,
            defaultCallMode = appearance.defaultQuickCallMode,
            onDismiss = { showContactPicker = false },
            onConfirm = { chosen ->
                config.setQuickCallContacts(chosen)
                showContactPicker = false
            }
        )
    }

    if (showArcAppPicker) {
        ArcAppPickerDialog(
            initialSelection = appearance.pinnedArcApps,
            onDismiss = { showArcAppPicker = false },
            onConfirm = { chosen ->
                config.setPinnedArcApps(chosen)
                showArcAppPicker = false
            }
        )
    }

    if (showCustomDoubleTapPicker) {
        InstalledAppPickerDialog(
            title = "Double-Tap Target App",
            subtitle = "Pick any installed app to launch on idle double-tap",
            multiSelect = false,
            initialSelection = appearance.doubleTapCustomAppPackage.takeIf { it.isNotBlank() }?.let { setOf(it) } ?: emptySet(),
            onDismiss = { showCustomDoubleTapPicker = false },
            onConfirm = { chosen ->
                config.doubleTapCustomAppPackage = chosen.firstOrNull().orEmpty()
                showCustomDoubleTapPicker = false
            }
        )
    }

    if (showCustomQrPicker) {
        InstalledAppPickerDialog(
            title = "Choose Payment / QR App",
            subtitle = "Pick any QR scanner, bank, or payment app on your phone",
            multiSelect = false,
            initialSelection = appearance.preferredQrAppPackage.takeIf { it.isNotBlank() }?.let { setOf(it) } ?: emptySet(),
            onDismiss = { showCustomQrPicker = false },
            onConfirm = { chosen ->
                config.preferredQrAppPackage = chosen.firstOrNull().orEmpty()
                showCustomQrPicker = false
            }
        )
    }

    if (showBlockedAppsPicker) {
        InstalledAppPickerDialog(
            title = "Blocked Notification Apps",
            subtitle = "Selected apps will never appear in IslandX banners or unread peek",
            multiSelect = true,
            initialSelection = appearance.blockedNotifPackages,
            onDismiss = { showBlockedAppsPicker = false },
            onConfirm = { chosen ->
                config.setBlockedNotifPackages(chosen)
                showBlockedAppsPicker = false
            }
        )
    }
}

@Composable
private fun LiveIslandPreviewStage(
    appearance: IslandAppearanceSettings,
    dimensions: IslandDimensions,
    transparentContainer: Boolean = false
) {
    var previewMode by remember { mutableStateOf(PreviewDemoMode.MUSIC) }
    var previewExpanded by remember { mutableStateOf(false) }

    val stageHeight by animateDpAsState(
        targetValue = if (previewExpanded && previewMode != PreviewDemoMode.IDLE) 204.dp else 72.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "previewStageHeight"
    )

    val sampleIdleStatus = remember {
        IdleStatusSnapshot(
            ringerMode = RingerModeStatus.NORMAL,
            whatsappUnreadCount = 2,
            instagramUnreadCount = 1,
            missedCallCount = 0
        )
    }

    val sampleActivity = remember(previewMode) {
        when (previewMode) {
            PreviewDemoMode.IDLE -> null
            PreviewDemoMode.MUSIC -> IslandActivity(
                id = "preview_music",
                kind = ActivityKind.MEDIA,
                persistent = true,
                content = ActivityContent(
                    appName = "Spotify",
                    packageName = "com.spotify.music",
                    title = "Midnight City",
                    subtitle = "M83",
                    isPlaying = true,
                    accentColorArgb = 0xFF6366F1.toInt(),
                    mediaPayload = MediaPayload(
                        title = "Midnight City",
                        artist = "M83",
                        album = "Hurry Up, We're Dreaming",
                        packageName = "com.spotify.music",
                        appName = "Spotify",
                        isPlaying = true,
                        durationMs = 243_000L,
                        positionMs = 92_000L,
                        secondaryAccentArgb = 0xFFEC4899.toInt()
                    )
                )
            )
            PreviewDemoMode.WHATSAPP -> IslandActivity(
                id = "preview_wa",
                kind = ActivityKind.NOTIFICATION,
                persistent = false,
                content = ActivityContent(
                    appName = "WhatsApp",
                    packageName = "com.whatsapp",
                    title = "Mom",
                    subtitle = "Heading home soon?",
                    accentColorArgb = 0xFF25D366.toInt(),
                    notificationPayload = NotificationPayload(
                        sbnKey = "preview_wa",
                        packageName = "com.whatsapp",
                        appName = "WhatsApp",
                        senderName = "Mom",
                        latestMessage = "Heading home soon?"
                    )
                )
            )
            PreviewDemoMode.CALL -> IslandActivity(
                id = "preview_call",
                kind = ActivityKind.CALL,
                persistent = true,
                content = ActivityContent(
                    appName = "WhatsApp",
                    packageName = "com.whatsapp",
                    title = "Alex",
                    subtitle = "WhatsApp",
                    accentColorArgb = 0xFF30D158.toInt(),
                    callPayload = CallPayload(
                        sbnKey = "preview_call",
                        packageName = "com.whatsapp",
                        appName = "WhatsApp",
                        callerName = "Alex",
                        callLabel = "WhatsApp",
                        callState = CallState.ONGOING,
                        startedAtMs = System.currentTimeMillis() - 84_000L
                    )
                )
            )
        }
    }

    Column(
        modifier = if (transparentContainer) {
            Modifier.fillMaxWidth()
        } else {
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF171820), Color(0xFF101116), Color(0xFF0C0D12))
                    )
                )
                .border(0.75.dp, Color(0xFF23242E), RoundedCornerShape(24.dp))
                .padding(14.dp)
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Live Preview",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0x1AFFFFFF))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (previewMode == PreviewDemoMode.IDLE) "Idle pill" else "Tap pill to expand",
                    color = Color(0xFFD4D4DC),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(stageHeight)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF1D2234), Color(0xFF0A0B0F))
                    )
                )
                .border(0.75.dp, Color(0xFF262834), RoundedCornerShape(18.dp))
                .clickable(enabled = previewMode != PreviewDemoMode.IDLE) {
                    previewExpanded = !previewExpanded
                },
            contentAlignment = Alignment.TopCenter
        ) {
            DynamicIslandEngineView(
                primaryActivity = sampleActivity,
                secondaryActivity = null,
                uiMode = if (previewMode != PreviewDemoMode.IDLE && previewExpanded) UiMode.EXPANDED else UiMode.COLLAPSED,
                dimensions = dimensions.copy(xOffset = 0, yOffset = 14),
                appearance = appearance,
                cutoutBounds = CutoutBounds(hasCutout = true, topDp = 12f, bottomDp = 34f, widthDp = 24f, centerOffsetDp = 0f),
                isCalibrating = false,
                targetVisible = true,
                isScreenOn = true,
                wakeEpoch = 0,
                idleStatus = sampleIdleStatus,
                isDeviceLocked = false,
                isInputFocused = false,
                animatorScale = 1f,
                onToggleExpand = {
                    if (previewMode != PreviewDemoMode.IDLE) {
                        previewExpanded = !previewExpanded
                    }
                },
                onRequestInputFocus = {},
                onDismissActivity = { previewExpanded = false },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreviewDemoMode.entries.forEach { mode ->
                val selected = previewMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color(0xFF22C55E) else Color(0x1AFFFFFF))
                        .clickable {
                            previewMode = mode
                            if (mode == PreviewDemoMode.IDLE) previewExpanded = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        color = if (selected) Color.White else Color(0xFFB8B8C2),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun Modifier.bentoPressScale(onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 460f),
        label = "bentoScale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

@Composable
private fun BentoCategoryCard(
    title: String,
    subtitle: String,
    badgeText: String,
    backgroundColor: Color,
    borderColor: Color,
    subtitleColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .bentoPressScale(onClick = onClick)
            .width(148.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(backgroundColor)
            .border(0.75.dp, borderColor, RoundedCornerShape(22.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = InkPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(InkPrimary)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badgeText,
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = InkPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(
            text = subtitle,
            color = subtitleColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = InkPrimary,
        fontSize = 15.5.sp,
        letterSpacing = (-0.2).sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun MinimalCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f)
            )
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceCard)
            .border(0.75.dp, HairlineBorder, RoundedCornerShape(22.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun ThinDivider() {
    HorizontalDivider(
        color = Color(0xFFEFECE8),
        thickness = 0.75.dp,
        modifier = Modifier.padding(vertical = 10.dp)
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkPrimary)
            Text(text = subtitle, fontSize = 11.5.sp, color = MutedText)
        }
        MinimalSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    onGrantClick: () -> Unit
) {
    SettingsChipRow(
        title = title,
        subtitle = subtitle,
        actionLabel = stringResource(R.string.btn_grant),
        showGrantedBadge = isGranted,
        onClick = onGrantClick
    )
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    onClick: () -> Unit
) {
    SettingsChipRow(
        title = title,
        subtitle = subtitle,
        actionLabel = actionLabel,
        showGrantedBadge = false,
        onClick = onClick
    )
}

@Composable
private fun SettingsChipRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    showGrantedBadge: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(SubSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = InkPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = InkPrimary)
            Text(text = subtitle, fontSize = 11.5.sp, color = MutedText)
        }
        if (showGrantedBadge) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFFDCFCE7))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(EmeraldDot)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.status_granted),
                    color = Color(0xFF15803D),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(InkPrimary)
                    .clickable { onClick() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SandboxPillButton(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .bentoPressScale(onClick = onClick)
            .height(38.dp)
            .clip(CircleShape)
            .background(SubSurface)
            .border(0.75.dp, HairlineBorder, CircleShape)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = InkPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun <T> MinimalSelectorRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Text(
        text = title,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Medium,
        color = InkPrimary
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { (option, label) ->
            val isSelected = selected == option
            val pillBg by animateColorAsState(
                targetValue = if (isSelected) CoralAccent else SubSurface,
                animationSpec = tween(170),
                label = "selectorBg"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) Color.White else SubtleZinc,
                animationSpec = tween(170),
                label = "selectorText"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .bentoPressScale { onSelect(option) }
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(
                        width = 0.75.dp,
                        color = if (isSelected) CoralAccent else HairlineBorder,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = textColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun startIslandService(context: Context) {
    val intent = Intent(context, IslandOverlayService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
    } else {
        context.startService(intent)
    }
}

private fun stopIslandService(context: Context) {
    val intent = Intent(context, IslandOverlayService::class.java)
    context.stopService(intent)
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
    val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    for (enabled in enabledServices) {
        val serviceInfo = enabled.resolveInfo.serviceInfo
        if (serviceInfo.packageName == context.packageName && serviceInfo.name == IslandAccessibilityService::class.java.name) {
            return true
        }
    }
    return false
}

@Composable
private fun CategoriesSlotCountText(controller: IslandController) {
    val visibleActivities by controller.visibleActivities.collectAsState()
    Text(
        text = "${visibleActivities.size} live slot(s)",
        color = MutedText,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium
    )
}

@Composable
private fun SystemHealthWadbBadge() {
    val idleStatus by IdleStatusRepository.statusFlow.collectAsState()
    if (idleStatus.isWirelessDebuggingEnabled) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xFFE0F2FE))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Wifi,
                contentDescription = null,
                tint = Color(0xFF0284C7),
                modifier = Modifier.size(11.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = "W-ADB",
                color = Color(0xFF0369A1),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SystemHealthSubtitle(
    corePermsGranted: Int,
    hideInCamera: Boolean
) {
    val idleStatus by IdleStatusRepository.statusFlow.collectAsState()
    Text(
        text = when {
            corePermsGranted < 3 -> "Tap to grant remaining permissions"
            hideInCamera -> "Camera glitch shield active · Unread ${idleStatus.totalUnreadCount}"
            else -> "Overlay calibrated · Unread ${idleStatus.totalUnreadCount}"
        },
        color = MutedText,
        fontSize = 11.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun LiveEngineQueueSummary(controller: IslandController) {
    val visibleActivities by controller.visibleActivities.collectAsState()
    val uiMode by controller.uiMode.collectAsState()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Mode: $uiMode",
            color = SubtleZinc,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = "${visibleActivities.size} slot(s)",
            color = MutedText,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
    Spacer(modifier = Modifier.height(6.dp))

    if (visibleActivities.isEmpty()) {
        Text(
            text = stringResource(R.string.queue_status_empty),
            color = MutedText,
            fontSize = 12.sp
        )
    } else {
        visibleActivities.forEachIndexed { index, act ->
            val slot = if (index == 0) "PRI" else "SEC"
            Text(
                text = "[$slot] ${act.kind.name} · ${act.content.title.ifBlank { act.id }}",
                color = InkPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun isServiceRunning(context: Context): Boolean {
    return IslandOverlayService.activeInstance != null ||
        IslandConfig.getInstance(context).isServiceRunningRuntime
}

@Composable
private fun WhatsAppContactPickerDialog(
    initialSelection: List<QuickCallContact>,
    defaultCallMode: QuickCallMode = QuickCallMode.PHONE,
    onDismiss: () -> Unit,
    onConfirm: (List<QuickCallContact>) -> Unit
) {
    val context = LocalContext.current
    var allContacts by remember { mutableStateOf<List<QuickCallContact>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedList = remember {
        mutableStateListOf<QuickCallContact>().apply { addAll(initialSelection) }
    }

    LaunchedEffect(refreshNonce) {
        isLoading = true
        allContacts = withContext(Dispatchers.IO) {
            WhatsAppQuickCallHelper.loadWhatsAppContacts(context)
        }
        isLoading = false
    }

    val filtered = remember(allContacts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            allContacts
        } else {
            allContacts.filter {
                it.displayName.contains(q, ignoreCase = true) ||
                    (it.phoneNumber?.contains(q, ignoreCase = true) == true)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(SurfaceCard)
                .border(0.75.dp, HairlineBorder, RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WhatsApp Contacts",
                        color = InkPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Selected ${selectedList.size} / ${WhatsAppQuickCallHelper.MAX_QUICK_CALL_CONTACTS}",
                        color = CoralAccent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { if (!isLoading) refreshNonce++ },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh contacts",
                            tint = if (isLoading) CoralAccent else MutedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MutedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SubSurface)
                    .border(0.75.dp, HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MutedText,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = InkPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(CoralAccent),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text("Search name or number...", color = MutedText, fontSize = 12.5.sp)
                        }
                        inner()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = CoralAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                filtered.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (allContacts.isEmpty()) {
                                "No phonebook contacts found"
                            } else {
                                "No matching contact"
                            },
                            color = MutedText,
                            fontSize = 12.5.sp
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.contactId }) { contact ->
                            val existingIdx = selectedList.indexOfFirst { it.contactId == contact.contactId }
                            val isSelected = existingIdx >= 0
                            val canAdd = selectedList.size < WhatsAppQuickCallHelper.MAX_QUICK_CALL_CONTACTS
                            val thumbBitmap by produceState<android.graphics.Bitmap?>(
                                initialValue = null,
                                key1 = contact.photoUri
                            ) {
                                value = withContext(Dispatchers.IO) {
                                    WhatsAppQuickCallHelper.loadContactAvatarBitmap(context, contact.photoUri, sizePx = 96)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) Color(0xFFFFF4EE) else SubSurface)
                                    .border(
                                        width = 0.75.dp,
                                        color = if (isSelected) CoralAccent.copy(alpha = 0.5f) else HairlineBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            selectedList.removeAt(existingIdx)
                                        } else if (canAdd) {
                                            val chosenMode = when (defaultCallMode) {
                                                QuickCallMode.VIDEO -> if (contact.videoDataId != null) QuickCallMode.VIDEO else QuickCallMode.VOICE
                                                QuickCallMode.VOICE -> QuickCallMode.VOICE
                                                QuickCallMode.PHONE -> if (contact.hasPhoneNumber()) QuickCallMode.PHONE else QuickCallMode.VOICE
                                            }
                                            selectedList.add(contact.copy(preferredMode = chosenMode))
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val readyThumb = thumbBitmap?.takeIf { !it.isRecycled }
                                if (readyThumb != null) {
                                    Image(
                                        bitmap = readyThumb.asImageBitmap(),
                                        contentDescription = contact.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFE7E7E2)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = contact.initials,
                                            color = InkPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Spacer(Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.displayName,
                                        color = InkPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val tags = buildString {
                                        if (!contact.phoneNumber.isNullOrBlank()) {
                                            append(contact.phoneNumber)
                                            append(" · ")
                                        }
                                        val modeTag = buildString {
                                            if (contact.voiceDataId != null) append("Voice")
                                            if (contact.videoDataId != null) {
                                                if (isNotEmpty()) append(" · ")
                                                append("Video")
                                            }
                                        }
                                        if (modeTag.isNotEmpty()) {
                                            append(modeTag)
                                        } else {
                                            append("Phone fallback")
                                        }
                                    }
                                    Text(
                                        text = tags,
                                        color = if (contact.hasWhatsAppVoipRow) MutedText else Color(0xFFB45309),
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) CoralAccent else Color(0xFFE2E2DC)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(CoralAccent)
                    .clickable { onConfirm(selectedList.toList()) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Save Contacts (${selectedList.size})",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ArcAppPickerDialog(
    initialSelection: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var allApps by remember { mutableStateOf<List<SwitchAppInfo>>(emptyList()) }
    val selectedPackages = remember { mutableStateListOf<String>().apply { addAll(initialSelection) } }

    LaunchedEffect(Unit) {
        allApps = withContext(Dispatchers.IO) {
            AppSwitcherHelper.loadInstalledLaunchableApps(context)
        }
        isLoading = false
    }

    val filtered = remember(allApps, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) allApps else allApps.filter {
            it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(SurfaceCard)
                .border(0.75.dp, HairlineBorder, RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Pinned Arc Switcher Apps",
                        color = InkPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Selected ${selectedPackages.size} / ${AppSwitcherHelper.MAX_ARC_APPS}",
                        color = CoralAccent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MutedText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SubSurface)
                    .border(0.75.dp, HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MutedText,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = InkPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(CoralAccent),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text("Search WhatsApp, Spotify, Instagram...", color = MutedText, fontSize = 12.5.sp)
                        }
                        inner()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = CoralAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                filtered.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching apps found",
                            color = MutedText,
                            fontSize = 12.5.sp
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            val existingIdx = selectedPackages.indexOf(app.packageName)
                            val isSelected = existingIdx >= 0
                            val canAdd = selectedPackages.size < AppSwitcherHelper.MAX_ARC_APPS
                            val iconBitmap by produceState<android.graphics.Bitmap?>(
                                initialValue = null,
                                key1 = app.packageName
                            ) {
                                value = withContext(Dispatchers.IO) {
                                    ImageUtils.getAppIconBitmap(context, app.packageName, sizePx = 84)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) Color(0xFFFFF4EE) else SubSurface)
                                    .border(
                                        width = 0.75.dp,
                                        color = if (isSelected) CoralAccent.copy(alpha = 0.5f) else HairlineBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            selectedPackages.removeAt(existingIdx)
                                        } else if (canAdd) {
                                            selectedPackages.add(app.packageName)
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val readyIcon = iconBitmap?.takeIf { !it.isRecycled }
                                if (readyIcon != null) {
                                    Image(
                                        bitmap = readyIcon.asImageBitmap(),
                                        contentDescription = app.label,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFE7E7E2)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = app.label.take(1).uppercase(),
                                            color = InkPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Spacer(Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        color = InkPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        color = MutedText,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) CoralAccent else Color(0xFFE2E2DC)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(CoralAccent)
                    .clickable { onConfirm(selectedPackages.toList()) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Save Pinned Apps (${selectedPackages.size})",
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
