package com.islandx.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.islandx.app.R
import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.BluetoothPayload
import com.islandx.app.engine.CallPayload
import com.islandx.app.engine.CallState
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.CutoutHelper
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.engine.MediaPayload
import com.islandx.app.engine.NotificationPayload
import com.islandx.app.feature.calls.QuickCallContact
import com.islandx.app.feature.calls.QuickCallMode
import com.islandx.app.feature.common.AppLaunchHelper
import com.islandx.app.feature.common.LocalCrashLogger
import com.islandx.app.feature.switcher.AppSwitcherHelper
import com.islandx.app.feature.upi.PhonePeScannerHelper
import com.islandx.app.feature.upi.QrScannerAppOption
import com.islandx.app.feature.utilities.BuiltInUtilitiesManager
import com.islandx.app.state.CutoutAnchorMode
import com.islandx.app.state.IslandAppearanceSettings
import com.islandx.app.state.IslandConfig
import com.islandx.app.state.IslandDimensions
import com.islandx.app.state.IslandGestureAction
import com.islandx.app.state.IslandIdleSwipeAction
import com.islandx.app.state.IslandTheme
import com.islandx.app.state.MediaAmbientMode
import com.islandx.app.state.PillAccentColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class StudioRoute {
    OVERVIEW,
    DESIGN_STAGE,
    CUTOUT_RADAR,
    CALLS_DOCK,
    ACCESS_BACKUP
}

private val LightCanvasBg = Color(0xFFFFFFFF)
private val LightCardBg = Color(0xFFF6F7F8)
private val LightBorderCol = Color(0xFFE7E8EC)
private val LightInk = Color(0xFF111215)
private val LightMuted = Color(0xFF737680)

private val DarkInk = Color(0xFFF8FAFC)
private val DarkMuted = Color(0xFF8B909B)

@Composable
fun StudioFlowShell(
    config: IslandConfig,
    controller: IslandController,
    dimensions: IslandDimensions,
    appearance: IslandAppearanceSettings,
    quickCallContacts: List<QuickCallContact>,
    quickCallAvatars: Map<Long, Bitmap>,
    hostCutoutBounds: CutoutBounds,
    isServiceRunning: Boolean,
    isWhatsAppInstalled: Boolean,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    hasBatteryOptimizationIgnored: Boolean,
    hasPostNotificationPermission: Boolean,
    hasContactsPermission: Boolean,
    hasCallPhonePermission: Boolean,
    hasBluetoothPermission: Boolean,
    hasUsageAccess: Boolean,
    coroutineScope: CoroutineScope,
    previewStageProvider: @Composable (transparent: Boolean) -> Unit,
    onToggleService: (Boolean) -> Unit,
    onTriggerCalibrationPreview: (forceIdle: Boolean) -> Unit,
    onOpenContactPicker: () -> Unit,
    onOpenArcAppPicker: () -> Unit,
    onOpenCustomDoubleTapPicker: () -> Unit,
    onOpenCustomQrPicker: () -> Unit,
    onOpenBlockedAppsPicker: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestPostNotification: () -> Unit,
    onRequestContactsAndCall: () -> Unit,
    onRequestCallPhone: () -> Unit,
    onRequestBluetooth: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var activeRoute by remember { mutableStateOf(StudioRoute.OVERVIEW) }
    var selectedRadarTab by remember { mutableIntStateOf(0) }
    var showDeveloperLab by remember { mutableStateOf(false) }

    val isDarkRoute = activeRoute == StudioRoute.DESIGN_STAGE || activeRoute == StudioRoute.CUTOUT_RADAR
    SideEffect {
        val window = (context as? android.app.Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDarkRoute
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDarkRoute
        }
    }

    BackHandler(enabled = activeRoute != StudioRoute.OVERVIEW) {
        activeRoute = StudioRoute.OVERVIEW
    }

    AnimatedContent(
        targetState = activeRoute,
        transitionSpec = {
            val forward = targetState != StudioRoute.OVERVIEW
            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { w ->
                    if (forward) (w * 0.16f).toInt() else -(w * 0.14f).toInt()
                }) togetherWith
                (fadeOut(tween(150, easing = FastOutLinearInEasing)) +
                    slideOutHorizontally(tween(200, easing = FastOutLinearInEasing)) { w ->
                        if (forward) -(w * 0.10f).toInt() else (w * 0.14f).toInt()
                    }) using SizeTransform(clip = false)
        },
        label = "studioRouteTransition"
    ) { route ->
        when (route) {
            StudioRoute.OVERVIEW -> OverviewScreen(
                config = config,
                controller = controller,
                dimensions = dimensions,
                appearance = appearance,
                quickCallContacts = quickCallContacts,
                hostCutoutBounds = hostCutoutBounds,
                isServiceRunning = isServiceRunning,
                isWhatsAppInstalled = isWhatsAppInstalled,
                hasOverlay = hasOverlayPermission,
                hasNotifications = hasNotificationPermission,
                hasBattery = hasBatteryOptimizationIgnored,
                hasAccessibility = hasAccessibilityPermission,
                onToggleService = onToggleService,
                onNavigate = { next, radarFocusTab ->
                    if (radarFocusTab != null) selectedRadarTab = radarFocusTab
                    activeRoute = next
                },
                onRequestOverlay = onRequestOverlay,
                onRequestNotifications = onRequestNotifications,
                onRequestBattery = onRequestBattery,
                onRequestAccessibility = onRequestAccessibility,
                onPickCustomAppForDoubleTap = onOpenCustomDoubleTapPicker,
                onPickCustomQrApp = onOpenCustomQrPicker
            )

            StudioRoute.DESIGN_STAGE -> DesignStageScreen(
                config = config,
                dimensions = dimensions,
                appearance = appearance,
                previewStageProvider = previewStageProvider,
                onBack = { activeRoute = StudioRoute.OVERVIEW },
                onQuickJumpRadar = {
                    selectedRadarTab = 1
                    activeRoute = StudioRoute.CUTOUT_RADAR
                }
            )

            StudioRoute.CUTOUT_RADAR -> CutoutRadarScreen(
                config = config,
                dimensions = dimensions,
                appearance = appearance,
                hostCutoutBounds = hostCutoutBounds,
                isServiceRunning = isServiceRunning,
                selectedTab = selectedRadarTab,
                onSelectTab = { selectedRadarTab = it },
                onBack = { activeRoute = StudioRoute.OVERVIEW },
                onOpenAccessBackup = { activeRoute = StudioRoute.ACCESS_BACKUP },
                onTriggerCalibrationPreview = onTriggerCalibrationPreview,
                onOpenCustomDoubleTapPicker = onOpenCustomDoubleTapPicker,
                onOpenCustomQrPicker = onOpenCustomQrPicker,
                onOpenBlockedAppsPicker = onOpenBlockedAppsPicker,
                onOpenArcAppPicker = onOpenArcAppPicker,
                hasUsageAccess = hasUsageAccess
            )

            StudioRoute.CALLS_DOCK -> CallsDockScreen(
                config = config,
                controller = controller,
                appearance = appearance,
                quickCallContacts = quickCallContacts,
                quickCallAvatars = quickCallAvatars,
                isWhatsAppInstalled = isWhatsAppInstalled,
                hasContactsPermission = hasContactsPermission,
                hasCallPhonePermission = hasCallPhonePermission,
                onBack = { activeRoute = StudioRoute.OVERVIEW },
                onOpenContactPicker = onOpenContactPicker,
                onRequestContactsAndCall = onRequestContactsAndCall,
                onRequestCallPhone = onRequestCallPhone
            )

            StudioRoute.ACCESS_BACKUP -> AccessBackupScreen(
                config = config,
                controller = controller,
                appearance = appearance,
                hostCutoutBounds = hostCutoutBounds,
                isWhatsAppInstalled = isWhatsAppInstalled,
                hasOverlayPermission = hasOverlayPermission,
                hasNotificationPermission = hasNotificationPermission,
                hasAccessibilityPermission = hasAccessibilityPermission,
                hasBatteryOptimizationIgnored = hasBatteryOptimizationIgnored,
                hasPostNotificationPermission = hasPostNotificationPermission,
                hasContactsPermission = hasContactsPermission,
                hasCallPhonePermission = hasCallPhonePermission,
                hasBluetoothPermission = hasBluetoothPermission,
                showDeveloperLab = showDeveloperLab,
                coroutineScope = coroutineScope,
                onToggleDeveloperLab = { showDeveloperLab = it },
                onBack = { activeRoute = StudioRoute.OVERVIEW },
                onToggleService = onToggleService,
                onOpenCustomAppForDoubleTap = onOpenCustomDoubleTapPicker,
                onOpenCustomQrPicker = onOpenCustomQrPicker,
                onRequestOverlay = onRequestOverlay,
                onRequestNotifications = onRequestNotifications,
                onRequestAccessibility = onRequestAccessibility,
                onRequestBattery = onRequestBattery,
                onRequestPostNotification = onRequestPostNotification,
                onRequestContactsAndCall = onRequestContactsAndCall,
                onRequestCallPhone = onRequestCallPhone,
                onRequestBluetooth = onRequestBluetooth
            )
        }
    }
}

@Composable
private fun OverviewScreen(
    config: IslandConfig,
    controller: IslandController,
    dimensions: IslandDimensions,
    appearance: IslandAppearanceSettings,
    quickCallContacts: List<QuickCallContact>,
    hostCutoutBounds: CutoutBounds,
    isServiceRunning: Boolean,
    isWhatsAppInstalled: Boolean,
    hasOverlay: Boolean,
    hasNotifications: Boolean,
    hasBattery: Boolean,
    hasAccessibility: Boolean,
    onToggleService: (Boolean) -> Unit,
    onNavigate: (StudioRoute, Int?) -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onPickCustomAppForDoubleTap: () -> Unit,
    onPickCustomQrApp: () -> Unit
) {
    val context = LocalContext.current
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val corePermsGranted = listOf(hasOverlay, hasNotifications, hasBattery).count { it }
    val hasCrashLog = remember { !LocalCrashLogger.readCrashReport(context).isNullOrBlank() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightCanvasBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Screen 1 Top Brand Bar + Bell + Search + Live Power Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IslandBrandMark(tint = LightInk)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Dynamic",
                        color = LightMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 13.sp
                    )
                    Text(
                        text = "Island",
                        color = LightInk,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 18.sp
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleNavButton(
                    icon = Icons.Rounded.Notifications,
                    contentDescription = "System Health & Notifications Access",
                    darkTheme = false,
                    badgeDot = corePermsGranted < 3 || hasCrashLog
                ) { onNavigate(StudioRoute.ACCESS_BACKUP, null) }

                CircleNavButton(
                    icon = if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = "Quick Search",
                    darkTheme = false
                ) {
                    searchOpen = !searchOpen
                    if (!searchOpen) searchQuery = ""
                }

                // Master Power Capsule (1-tap toggle ON/OFF)
                val pillBg by animateColorAsState(
                    targetValue = if (isServiceRunning) StudioObsidian else Color(0xFFF3F4F6),
                    animationSpec = tween(220),
                    label = "powerPill"
                )
                Row(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(0.75.dp, if (isServiceRunning) StudioObsidian else LightBorderCol, CircleShape)
                        .clickable { onToggleService(!isServiceRunning) }
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isServiceRunning) StudioEmerald else Color(0xFFF59E0B))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isServiceRunning) "Live" else "Off",
                        color = if (isServiceRunning) Color.White else LightInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Expandable quick search jump bar
        AnimatedVisibility(visible = searchOpen) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(LightCardBg)
                        .border(0.75.dp, LightBorderCol, RoundedCornerShape(22.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = LightMuted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = LightInk, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(StudioEmerald),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) {
                                Text("Jump to QR, calls, theme, cutout, OTP...", color = LightMuted, fontSize = 12.5.sp)
                            }
                            inner()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                val q = searchQuery.trim().lowercase()
                if (q.isNotEmpty()) {
                    val targets = listOf(
                        Triple("Design Studio, Theme, Glow & Scale", "design theme classic glass aurora stealth border glow scale bevel gyro", StudioRoute.DESIGN_STAGE to null),
                        Triple("Double-Tap & QR / Payment App Picker", "double tap qr payment gpay paytm phonepe bhim scanner flashlight torch", StudioRoute.CUTOUT_RADAR to 0),
                        Triple("Cutout Alignment & Calibration", "cutout punch hole calibrate offset width height radius auto fit left center right", StudioRoute.CUTOUT_RADAR to 1),
                        Triple("Swipe Left / Right & Long-Press Gestures", "swipe hold flick shelf arc scrub", StudioRoute.CUTOUT_RADAR to 2),
                        Triple("Notifications, OTP Mask, Media & Clipboard", "notification otp media paused block clipboard battery ringer bluetooth adb", StudioRoute.CUTOUT_RADAR to 3),
                        Triple("Quick Calls & Phone / WhatsApp Contacts", "quick calls phone whatsapp voice video contacts", StudioRoute.CALLS_DOCK to null),
                        Triple("Permissions, Setup Wizard & JSON Backup", "permissions overlay battery restricted sideload backup json export import crash lab", StudioRoute.ACCESS_BACKUP to null)
                    ).filter { it.second.contains(q) }
                    Spacer(Modifier.height(8.dp))
                    targets.forEach { (label, _, dest) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(LightCardBg)
                                .clickable { onNavigate(dest.first, dest.second) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = LightInk, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            Icon(Icons.Rounded.NorthEast, null, tint = LightMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Screen 1 Headline Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Island\nOverview",
                color = LightInk,
                fontSize = 31.sp,
                lineHeight = 35.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = (-0.8).sp
            )
            CircleNavButton(
                icon = Icons.Rounded.GridView,
                contentDescription = "Setup, Backup & Lab",
                darkTheme = false
            ) { onNavigate(StudioRoute.ACCESS_BACKUP, null) }
        }

        // First-run Setup Wizard (shows cleanly inline until completed or skipped)
        AnimatedVisibility(visible = !appearance.onboardingCompleted) {
            Column(modifier = Modifier.padding(top = 16.dp)) {
                SetupWizardCard(
                    config = config,
                    appearance = appearance,
                    cutoutBounds = hostCutoutBounds,
                    hasOverlay = hasOverlay,
                    hasNotifications = hasNotifications,
                    hasBattery = hasBattery,
                    hasAccessibility = hasAccessibility,
                    isWhatsAppInstalled = isWhatsAppInstalled,
                    onRequestOverlay = onRequestOverlay,
                    onRequestNotifications = onRequestNotifications,
                    onRequestBattery = onRequestBattery,
                    onRequestAccessibility = onRequestAccessibility,
                    onPickCustomAppForDoubleTap = onPickCustomAppForDoubleTap,
                    onPickCustomQrApp = onPickCustomQrApp,
                    onCompleteWizard = {
                        config.onboardingCompleted = true
                        onToggleService(true)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Editorial 2x2 KPI Grid matching Screen 1 exactly
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            OverviewMetricCell(
                label = "Readiness",
                value = "$corePermsGranted/3",
                caption = if (corePermsGranted == 3) "All systems ready" else "Grant access to start",
                captionColor = if (corePermsGranted == 3) StudioEmerald else Color(0xFFD97706),
                modifier = Modifier.weight(1f),
                onClick = { onNavigate(StudioRoute.ACCESS_BACKUP, null) }
            )
            OverviewMetricCell(
                label = "Double-Tap",
                value = when (appearance.doubleTapAction) {
                    IslandGestureAction.UPI_QR_SCANNER -> "UPI QR"
                    IslandGestureAction.TOGGLE_TORCH -> "Torch"
                    IslandGestureAction.MEDIA_PLAY_PAUSE -> "Media"
                    IslandGestureAction.FOCUS_TIMER_25 -> "${appearance.focusTimerMinutes}m"
                    IslandGestureAction.OPEN_EDGE_SCRUBBER -> "Sliders"
                    IslandGestureAction.OPEN_QUICK_CALLS -> "Calls"
                    IslandGestureAction.OPEN_DROP_SHELF -> "Shelf"
                    IslandGestureAction.OPEN_APP_ARC -> "Arc"
                    IslandGestureAction.LAUNCH_CUSTOM_APP -> "Custom"
                    IslandGestureAction.NONE -> "Off"
                },
                caption = appearance.doubleTapAction.label,
                captionColor = LightMuted,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate(StudioRoute.CUTOUT_RADAR, 0) }
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            OverviewMetricCell(
                label = "Quick Calls",
                value = "${quickCallContacts.size}/5",
                caption = appearance.defaultQuickCallMode.label,
                captionColor = LightMuted,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate(StudioRoute.CALLS_DOCK, null) }
            )
            OverviewMetricCell(
                label = "Cutout Fit",
                value = "${dimensions.idleWidth}×${dimensions.idleHeight}",
                caption = "X:${dimensions.xOffset} · Y:${dimensions.yOffset}dp",
                captionColor = LightMuted,
                modifier = Modifier.weight(1f),
                onClick = { onNavigate(StudioRoute.CUTOUT_RADAR, 1) }
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        // Bottom Signature Overlapping Stacked Cards (Dark Design Target + Frosted Cutout Radar)
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card A: Dark Obsidian Card with Emerald Spectrum Wave Chart
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF141619))
                    .clickable { onNavigate(StudioRoute.DESIGN_STAGE, null) }
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 30.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Design & Live Stage",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${appearance.theme.label} · Glow ${appearance.flowIntensityPercent}% · Scale ${appearance.scalePercent}%",
                            color = Color(0xFF8E939E),
                            fontSize = 11.5.sp
                        )
                    }
                    CircleNavButton(
                        icon = Icons.Rounded.NorthEast,
                        contentDescription = "Open Design Studio",
                        darkTheme = true,
                        highlighted = true,
                        sizeDp = 46.dp
                    ) { onNavigate(StudioRoute.DESIGN_STAGE, null) }
                }

                Spacer(Modifier.height(14.dp))

                OverviewAuroraMiniChart(
                    flowStrength = appearance.flowIntensityPercent / 100f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(62.dp)
                )
            }

            // Card B: Overlapping Frosted Glass Sheet for Cutout Radar & Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-18).dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xF0E6E8EC))
                    .border(1.dp, Color.White.copy(alpha = 0.78f), RoundedCornerShape(28.dp))
                    .clickable { onNavigate(StudioRoute.CUTOUT_RADAR, 0) }
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cutout Radar & Gestures",
                        color = LightInk,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${appearance.cutoutAnchorMode.label} · ${appearance.swipeRightAction.label}",
                        color = Color(0xFF5A5E66),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverviewMiniRadarGraphic(
                        isServiceRunning = isServiceRunning,
                        modifier = Modifier.size(46.dp)
                    )
                    CircleNavButton(
                        icon = Icons.Rounded.NorthEast,
                        contentDescription = "Open Cutout Radar",
                        darkTheme = false,
                        highlighted = true,
                        sizeDp = 46.dp
                    ) { onNavigate(StudioRoute.CUTOUT_RADAR, 0) }
                }
            }
        }
    }
}

@Composable
private fun OverviewMetricCell(
    label: String,
    value: String,
    caption: String,
    captionColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = LightInk,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )
            Icon(
                imageVector = Icons.Rounded.NorthEast,
                contentDescription = null,
                tint = LightInk,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            color = LightInk,
            fontSize = 28.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = (-0.8).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = caption,
            color = captionColor,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DesignStageScreen(
    config: IslandConfig,
    dimensions: IslandDimensions,
    appearance: IslandAppearanceSettings,
    previewStageProvider: @Composable (transparent: Boolean) -> Unit,
    onBack: () -> Unit,
    onQuickJumpRadar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Screen 2 Top Navigation Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleNavButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                darkTheme = true
            ) { onBack() }

            Text(
                text = "Design\nStudio",
                color = DarkInk,
                fontSize = 21.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Normal
            )

            CircleNavButton(
                icon = Icons.Rounded.GridView,
                contentDescription = "Cutout Calibration",
                darkTheme = true
            ) { onQuickJumpRadar() }
        }

        Spacer(Modifier.height(20.dp))

        // 3-Column Dark Telemetry Strip (matching middle reference top stats)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            DarkStatColumn(title = appearance.theme.label, caption = "Active Theme", modifier = Modifier.weight(1f))
            DarkStatColumn(title = "${appearance.scalePercent}%", caption = "Compact Scale", modifier = Modifier.weight(1f))
            DarkStatColumn(title = "${appearance.borderWidthTenths / 10f}dp", caption = "Hairline Width", modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(16.dp))

        // Theme Quick Pills (matching middle reference pill cluster)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IslandTheme.entries.forEach { t ->
                val selected = appearance.theme == t
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) Color.White else StudioCharcoalCard)
                        .border(0.75.dp, if (selected) Color.White else StudioCharcoalBorder, CircleShape)
                        .clickable { config.theme = t }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = t.label,
                        color = if (selected) Color(0xFF111215) else DarkInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Procedural Emerald + Peach Wave Graphic wrapping Live Interactive Preview
        EmeraldAuroraWaveStage(
            appearance = appearance,
            scalePercent = appearance.scalePercent,
            onScaleDelta = { delta -> config.scalePercent = (appearance.scalePercent + delta).coerceIn(75, 130) },
            previewContent = { previewStageProvider(true) }
        )

        Spacer(Modifier.height(18.dp))

        // Dark Appearance Tuning Controls
        StudioCard(darkTheme = true) {
            Text("Accent Color", color = DarkInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PillAccentColor.entries.forEach { swatch ->
                    val selected = appearance.accentColorMode == swatch
                    val dotCol = swatch.colorHex?.let { Color(it) } ?: StudioEmerald
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color(0xFF202228))
                            .border(0.75.dp, if (selected) Color.White else StudioCharcoalBorder, CircleShape)
                            .clickable { config.accentColorMode = swatch }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotCol))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = swatch.label,
                            color = if (selected) Color(0xFF111215) else DarkInk,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            StudioDivider(darkTheme = true)

            PrecisionControlRow(
                title = "Border Boldness",
                value = appearance.borderWidthTenths,
                minValue = 0,
                maxValue = 24,
                unit = "",
                hapticsEnabled = appearance.hapticsEnabled,
                onPreviewValue = { config.borderWidthTenths = it },
                onCommitValue = { config.borderWidthTenths = it },
                darkTheme = true
            )

            StudioDivider(darkTheme = true)

            PrecisionControlRow(
                title = "Border Opacity",
                value = appearance.borderOpacityPercent,
                minValue = 0,
                maxValue = 100,
                unit = "%",
                hapticsEnabled = appearance.hapticsEnabled,
                onPreviewValue = { config.borderOpacityPercent = it },
                onCommitValue = { config.borderOpacityPercent = it },
                darkTheme = true
            )

            StudioDivider(darkTheme = true)

            StudioToggleRow(
                title = "Liquid Flow & Glow",
                subtitle = "Real-time emerald & album-art refraction around edges",
                checked = appearance.adaptiveGlow,
                darkTheme = true,
                onCheckedChange = { config.adaptiveGlow = it }
            )

            AnimatedVisibility(visible = appearance.adaptiveGlow) {
                Column {
                    StudioDivider(darkTheme = true)
                    PrecisionControlRow(
                        title = "Flow Strength",
                        value = appearance.flowIntensityPercent,
                        minValue = 0,
                        maxValue = 100,
                        unit = "%",
                        hapticsEnabled = appearance.hapticsEnabled,
                        onPreviewValue = { config.flowIntensityPercent = it },
                        onCommitValue = { config.flowIntensityPercent = it },
                        darkTheme = true
                    )
                }
            }

            StudioDivider(darkTheme = true)

            StudioToggleRow("Top Glass Bevel", "Crisp specular highlight on upper capsule rim", appearance.topBevelEnabled, true) {
                config.topBevelEnabled = it
            }
            StudioDivider(darkTheme = true)
            StudioToggleRow("Gyroscope Depth", "Shifts light refraction when tilting device", appearance.gyroDepthEnabled, true) {
                config.gyroDepthEnabled = it
            }
            StudioDivider(darkTheme = true)
            StudioToggleRow("Bounce Physics", "Fluid overshoot spring on expand & collapse", appearance.bounceEnabled, true) {
                config.bounceEnabled = it
            }
            StudioDivider(darkTheme = true)

            Text(stringResource(R.string.ambient_mode_label), color = DarkInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    MediaAmbientMode.BLUR_GLOW to "Blur Glow",
                    MediaAmbientMode.GRADIENT to "Gradient",
                    MediaAmbientMode.OFF to "OLED"
                ).forEach { (mode, lbl) ->
                    val selected = appearance.mediaAmbientMode == mode
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color(0xFF202228))
                            .border(0.75.dp, if (selected) Color.White else StudioCharcoalBorder, CircleShape)
                            .clickable { config.mediaAmbientMode = mode }
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Text(lbl, color = if (selected) Color(0xFF111215) else DarkInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CutoutRadarScreen(
    config: IslandConfig,
    dimensions: IslandDimensions,
    appearance: IslandAppearanceSettings,
    hostCutoutBounds: CutoutBounds,
    isServiceRunning: Boolean,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onBack: () -> Unit,
    onOpenAccessBackup: () -> Unit,
    onTriggerCalibrationPreview: (forceIdle: Boolean) -> Unit,
    onOpenCustomDoubleTapPicker: () -> Unit,
    onOpenCustomQrPicker: () -> Unit,
    onOpenBlockedAppsPicker: () -> Unit,
    onOpenArcAppPicker: () -> Unit,
    hasUsageAccess: Boolean
) {
    val context = LocalContext.current
    val qrApps by produceState<List<QrScannerAppOption>>(
        initialValue = emptyList(),
        key1 = appearance.doubleTapAction
    ) {
        value = withContext(Dispatchers.IO) { PhonePeScannerHelper.discoverAvailableQrApps(context) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        // Screen 3 Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleNavButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                darkTheme = true
            ) { onBack() }

            Text(
                text = "Cutout &\nControls",
                color = DarkInk,
                fontSize = 21.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Normal
            )

            CircleNavButton(
                icon = Icons.Rounded.Share,
                contentDescription = "Backup & Diagnostics",
                darkTheme = true
            ) { onOpenAccessBackup() }
        }

        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            DarkStatColumn(title = appearance.cutoutAnchorMode.name, caption = "Cutout Anchor", modifier = Modifier.weight(1f))
            DarkStatColumn(title = "${dimensions.idleWidth}×${dimensions.idleHeight}", caption = "Pill Size", modifier = Modifier.weight(1f))
            DarkStatColumn(title = "${appearance.focusTimerMinutes}m", caption = "Focus Timer", modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(16.dp))

        // Orbital Radar Cutout Visualization
        CutoutOrbitalRadarCard(
            cutoutBounds = hostCutoutBounds,
            dimensions = dimensions,
            appearance = appearance,
            isServiceRunning = isServiceRunning
        )

        Spacer(Modifier.height(16.dp))

        // Screen 3 2x2 High-Contrast Bento Tiles (1 crisp white active + 3 charcoal dark)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadarModuleTile(
                metric = when (appearance.doubleTapAction) {
                    IslandGestureAction.UPI_QR_SCANNER -> "QR"
                    IslandGestureAction.TOGGLE_TORCH -> "Torch"
                    IslandGestureAction.MEDIA_PLAY_PAUSE -> "Media"
                    IslandGestureAction.FOCUS_TIMER_25 -> "${appearance.focusTimerMinutes}m"
                    else -> "Tap"
                },
                label = "Double-Tap & QR",
                selected = selectedTab == 0,
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(0) }
            )
            RadarModuleTile(
                metric = "${dimensions.xOffset},${dimensions.yOffset}",
                label = "Cutout Fit (dp)",
                selected = selectedTab == 1,
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(1) }
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadarModuleTile(
                metric = "${appearance.holdDelayMs}ms",
                label = "Swipe & Hold",
                selected = selectedTab == 2,
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(2) }
            )
            RadarModuleTile(
                metric = "${listOf(appearance.enableCalls, appearance.enableMedia, appearance.enableNotifications, appearance.enableOtpDetection, appearance.enableLiveActivities).count { it }}/5",
                label = "Modules & Privacy",
                selected = selectedTab == 3,
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(3) }
            )
        }

        Spacer(Modifier.height(16.dp))

        // Active Module Detail Card
        StudioCard(darkTheme = true) {
            when (selectedTab) {
                0 -> {
                    Text("Idle Double-Tap Action", color = DarkInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Double-tap your pill anytime to trigger an instant shortcut.", color = DarkMuted, fontSize = 11.5.sp)
                    Spacer(Modifier.height(10.dp))
                    DarkChipFlowRow(
                        items = IslandGestureAction.entries,
                        selected = appearance.doubleTapAction,
                        labelOf = { it.label },
                        onSelect = { config.doubleTapAction = it }
                    )

                    AnimatedVisibility(visible = appearance.doubleTapAction == IslandGestureAction.UPI_QR_SCANNER) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            Text("Choose Payment / QR App", color = DarkInk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            DarkQrAppRow(
                                qrApps = qrApps,
                                selectedPkg = appearance.preferredQrAppPackage,
                                onSelectPkg = { config.preferredQrAppPackage = it },
                                onPickOther = onOpenCustomQrPicker
                            )
                        }
                    }

                    AnimatedVisibility(visible = appearance.doubleTapAction == IslandGestureAction.LAUNCH_CUSTOM_APP) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            StudioActionRow(
                                title = "Custom Launch App",
                                subtitle = appearance.doubleTapCustomAppPackage.ifBlank { "Tap Choose App to pick any installed app" },
                                actionLabel = "Choose App",
                                darkTheme = true,
                                onClick = onOpenCustomDoubleTapPicker
                            )
                        }
                    }
                }

                1 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Camera Cutout Alignment", color = DarkInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(StudioEmerald.copy(alpha = 0.2f))
                                .border(0.75.dp, StudioEmerald.copy(alpha = 0.55f), CircleShape)
                                .clickable {
                                    onTriggerCalibrationPreview(true)
                                    val dm = context.resources.displayMetrics
                                    val swDp = dm.widthPixels / dm.density.coerceAtLeast(1f)
                                    config.saveDimensions(
                                        CutoutHelper.computeAutoDimensions(hostCutoutBounds, swDp, appearance.cutoutAnchorMode),
                                        markManualCalibration = true
                                    )
                                }
                                .padding(horizontal = 11.dp, vertical = 5.dp)
                        ) {
                            Text("Auto-Fit", color = StudioEmeraldBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    DarkChipFlowRow(
                        items = CutoutAnchorMode.entries,
                        selected = appearance.cutoutAnchorMode,
                        labelOf = { it.label },
                        onSelect = { mode ->
                            config.cutoutAnchorMode = mode
                            val dm = context.resources.displayMetrics
                            val swDp = dm.widthPixels / dm.density.coerceAtLeast(1f)
                            config.saveDimensions(
                                CutoutHelper.computeAutoDimensions(hostCutoutBounds, swDp, mode),
                                markManualCalibration = true
                            )
                            onTriggerCalibrationPreview(true)
                        }
                    )
                    StudioDivider(darkTheme = true)
                    PrecisionControlRow("Top Gap (Y)", dimensions.yOffset, 0, 24, "dp", appearance.hapticsEnabled, {
                        onTriggerCalibrationPreview(false); config.updateDimensionsAtomic { d -> d.copy(yOffset = it) }
                    }, { config.commitDimensionsAtomic(true) { d -> d.copy(yOffset = it) } }, darkTheme = true)
                    StudioDivider(darkTheme = true)
                    PrecisionControlRow("Horizontal Shift (X)", dimensions.xOffset, -180, 180, "dp", appearance.hapticsEnabled, {
                        onTriggerCalibrationPreview(false); config.updateDimensionsAtomic { d -> d.copy(xOffset = it) }
                    }, { config.commitDimensionsAtomic(true) { d -> d.copy(xOffset = it) } }, darkTheme = true)
                    StudioDivider(darkTheme = true)
                    PrecisionControlRow("Idle Width", dimensions.idleWidth, 34, 200, "dp", appearance.hapticsEnabled, {
                        onTriggerCalibrationPreview(true); config.updateDimensionsAtomic { d -> d.copy(idleWidth = it) }
                    }, { onTriggerCalibrationPreview(true); config.commitDimensionsAtomic(true) { d -> d.copy(idleWidth = it) } }, darkTheme = true)
                    StudioDivider(darkTheme = true)
                    PrecisionControlRow("Idle Height", dimensions.idleHeight, 22, 40, "dp", appearance.hapticsEnabled, {
                        onTriggerCalibrationPreview(true); config.updateDimensionsAtomic { d -> d.copy(idleHeight = it) }
                    }, { onTriggerCalibrationPreview(true); config.commitDimensionsAtomic(true) { d -> d.copy(idleHeight = it) } }, darkTheme = true)
                    StudioDivider(darkTheme = true)
                    PrecisionControlRow("Corner Radius", dimensions.cornerRadius, 6, 20, "dp", appearance.hapticsEnabled, {
                        onTriggerCalibrationPreview(true); config.updateDimensionsAtomic { d -> d.copy(cornerRadius = it) }
                    }, { onTriggerCalibrationPreview(true); config.commitDimensionsAtomic(true) { d -> d.copy(cornerRadius = it) } }, darkTheme = true)
                }

                2 -> {
                    Text("Swipe Right Action", color = DarkInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    DarkChipFlowRow(IslandIdleSwipeAction.entries, appearance.swipeRightAction, { it.label }) {
                        config.swipeRightAction = it
                    }
                    StudioDivider(darkTheme = true)
                    Text("Swipe Left Action", color = DarkInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    DarkChipFlowRow(IslandIdleSwipeAction.entries, appearance.swipeLeftAction, { it.label }) {
                        config.swipeLeftAction = it
                    }
                    StudioDivider(darkTheme = true)
                    Text("Long-Press (Hold) Action", color = DarkInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    DarkChipFlowRow(IslandGestureAction.entries, appearance.holdAction, { it.label }) {
                        config.holdAction = it
                    }
                    StudioDivider(darkTheme = true)
                    PrecisionControlRow("Hold Delay", appearance.holdDelayMs, 300, 1200, "ms", appearance.hapticsEnabled, {
                        config.holdDelayMs = it
                    }, { config.holdDelayMs = it }, darkTheme = true)
                    StudioDivider(darkTheme = true)
                    StudioActionRow(
                        title = "Pinned Arc Switcher Apps",
                        subtitle = if (appearance.pinnedArcApps.isEmpty()) "Auto recents (${if (hasUsageAccess) "Usage Access active" else "Grant Usage Access for recents"})" else "${appearance.pinnedArcApps.size}/5 pinned apps",
                        actionLabel = "Select",
                        darkTheme = true,
                        onClick = onOpenArcAppPicker
                    )
                    if (!hasUsageAccess) {
                        Spacer(Modifier.height(8.dp))
                        StudioActionRow(
                            title = "Usage Access Permission",
                            subtitle = "Lets App Arc prioritize recent apps automatically",
                            actionLabel = "Allow",
                            darkTheme = true,
                            onClick = { AppSwitcherHelper.openUsageAccessSettings(context) }
                        )
                    }
                }

                else -> {
                    StudioToggleRow("Idle Ambient Status", "Ringer, Torch, unread icons around cutout", appearance.showIdleAmbientStatus, true) {
                        config.showIdleAmbientStatus = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Calls in Island", "Incoming & ongoing Cellular/WhatsApp calls", appearance.enableCalls, true) {
                        config.enableCalls = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Media Player Capsule", "Live album art & waveform controls", appearance.enableMedia, true) {
                        config.enableMedia = it
                    }
                    AnimatedVisibility(visible = appearance.enableMedia) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            Text("Paused Media Auto-Hide", color = DarkInk, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                            DarkChipFlowRow(listOf(0, 5, 10, 30), appearance.pausedMediaTimeoutMin, { if (it == 0) "Never" else "${it}m" }) {
                                config.pausedMediaTimeoutMin = it
                            }
                        }
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Notification Banners", "Interactive message & notification cards", appearance.enableNotifications, true) {
                        config.enableNotifications = it
                    }
                    AnimatedVisibility(visible = appearance.enableNotifications) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            StudioToggleRow("Inline Quick Reply", "Reply input + preset chips on notifications", appearance.notificationQuickReply, true) {
                                config.notificationQuickReply = it
                            }
                            Spacer(Modifier.height(8.dp))
                            StudioActionRow(
                                title = "Blocked Notification Apps",
                                subtitle = if (appearance.blockedNotifPackages.isEmpty()) "None silenced" else "${appearance.blockedNotifPackages.size} silenced app(s)",
                                actionLabel = "Manage",
                                darkTheme = true,
                                onClick = onOpenBlockedAppsPicker
                            )
                        }
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("OTP Detection", "One-tap copy verification codes", appearance.enableOtpDetection, true) {
                        config.enableOtpDetection = it
                    }
                    AnimatedVisibility(visible = appearance.enableOtpDetection) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            StudioToggleRow("Mask OTP in Compact Pill", "Show •••• until you expand notification", appearance.maskOtpInCompact, true) {
                                config.maskOtpInCompact = it
                            }
                        }
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Live Activities", "Navigation, deliveries, uploads & timers", appearance.enableLiveActivities, true) {
                        config.enableLiveActivities = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Charging Alerts", "Show wattage & percentage when plugged in", appearance.enableChargingAlerts, true) {
                        config.enableChargingAlerts = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Ringer & DND Alerts", "Ring / Vibrate / Silent toast pill", appearance.enableRingerAlerts, true) {
                        config.enableRingerAlerts = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Bluetooth Battery Popups", "Headphone / earbuds battery indicator", appearance.enableBluetoothAlerts, true) {
                        config.enableBluetoothAlerts = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Show on Lock Screen", "Render Island cards on lock screen", appearance.showOnLockScreen, true) {
                        config.showOnLockScreen = it
                    }
                    AnimatedVisibility(visible = appearance.showOnLockScreen) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            StudioToggleRow("Lock Screen Privacy", "Hide message text, OTPs & live info while locked", appearance.hideSensitiveOnLockScreen, true) {
                                config.hideSensitiveOnLockScreen = it
                            }
                        }
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Hide on Shade Pull", "Auto-hide over Quick Settings drawer", appearance.hideInShade, true) {
                        config.hideInShade = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Hide in Landscape", "Auto-hide during fullscreen videos & games", appearance.hideInLandscape, true) {
                        config.hideInLandscape = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Camera & QR Shield", "Tuck Island when Camera or payment scanners open", appearance.hideInCamera, true) {
                        config.hideInCamera = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Auto-Capture Clipboard", "Save copied and notification links automatically (opt-in)", appearance.autoCaptureClipboard, true) {
                        config.autoCaptureClipboard = it
                    }
                    StudioDivider(darkTheme = true)
                    Text("Focus Timer Duration", color = DarkInk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    DarkChipFlowRow(listOf(15, 25, 45, 60), appearance.focusTimerMinutes, { "${it}m" }) {
                        config.focusTimerMinutes = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Timer Completion Sound", "Chime & vibrate when focus session finishes", appearance.timerSoundEnabled, true) {
                        config.timerSoundEnabled = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Developer ADB Badges", "Show Wireless / USB Debugging badges in idle pill", appearance.enableDeveloperAdbBadges, true) {
                        config.enableDeveloperAdbBadges = it
                    }
                    StudioDivider(darkTheme = true)
                    StudioToggleRow("Tactile Haptics", "Mechanical spring feedback on touch", appearance.hapticsEnabled, true) {
                        config.hapticsEnabled = it
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CallsDockScreen(
    config: IslandConfig,
    controller: IslandController,
    appearance: IslandAppearanceSettings,
    quickCallContacts: List<QuickCallContact>,
    quickCallAvatars: Map<Long, Bitmap>,
    isWhatsAppInstalled: Boolean,
    hasContactsPermission: Boolean,
    hasCallPhonePermission: Boolean,
    onBack: () -> Unit,
    onOpenContactPicker: () -> Unit,
    onRequestContactsAndCall: () -> Unit,
    onRequestCallPhone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightCanvasBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleNavButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", darkTheme = false) { onBack() }
            Text("Quick\nCalls", color = LightInk, fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)
            Box(modifier = Modifier.size(42.dp))
        }

        Spacer(Modifier.height(20.dp))

        StudioCard(darkTheme = false) {
            StudioToggleRow(
                title = stringResource(R.string.setting_quick_calls),
                subtitle = stringResource(R.string.setting_quick_calls_desc),
                checked = appearance.quickCallsEnabled,
                darkTheme = false,
                onCheckedChange = { config.quickCallsEnabled = it }
            )

            StudioDivider(darkTheme = false)

            Text("Default Call Provider", color = LightInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(3.dp))
            Text(
                text = if (isWhatsAppInstalled) {
                    "Pick Phone Call or WhatsApp Voice / Video (tap any contact pill below to switch per-person)"
                } else {
                    "WhatsApp not detected — regular Phone Call will be used"
                },
                color = LightMuted,
                fontSize = 11.5.sp
            )
            Spacer(Modifier.height(10.dp))
            val availableModes = if (isWhatsAppInstalled) QuickCallMode.entries else listOf(QuickCallMode.PHONE)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                availableModes.forEach { mode ->
                    val selected = appearance.defaultQuickCallMode == mode
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) LightInk else Color(0xFFECEEF1))
                            .clickable { config.defaultQuickCallMode = mode }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) Color.White else LightInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            StudioDivider(darkTheme = false)

            if (quickCallContacts.isEmpty()) {
                Text(stringResource(R.string.quick_calls_empty), color = LightMuted, fontSize = 12.sp)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickCallContacts.forEach { contact ->
                        val avatarBmp = quickCallAvatars[contact.contactId]
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(LightCardBg)
                                .border(0.75.dp, LightBorderCol, RoundedCornerShape(16.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (avatarBmp != null && !avatarBmp.isRecycled) {
                                Image(
                                    bitmap = avatarBmp.asImageBitmap(),
                                    contentDescription = contact.shortName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(30.dp).clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(0xFFE5F6EC)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(contact.initials, color = Color(0xFF15803D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(contact.shortName, color = LightInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                val tint = if (contact.preferredMode == QuickCallMode.PHONE) Color(0xFF0284C7) else Color(0xFF16A34A)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { config.toggleQuickCallMode(contact.contactId) }
                                ) {
                                    Icon(
                                        imageVector = when (contact.preferredMode) {
                                            QuickCallMode.PHONE -> Icons.Rounded.Phone
                                            QuickCallMode.VOICE -> Icons.Rounded.Call
                                            QuickCallMode.VIDEO -> Icons.Rounded.Videocam
                                        },
                                        contentDescription = null,
                                        tint = tint,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = when (contact.preferredMode) {
                                            QuickCallMode.PHONE -> "Phone"
                                            QuickCallMode.VOICE -> "WA Voice"
                                            QuickCallMode.VIDEO -> "WA Video"
                                        },
                                        color = tint,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove",
                                tint = LightMuted,
                                modifier = Modifier.size(16.dp).clickable { config.removeQuickCallContact(contact.contactId) }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(LightInk)
                        .clickable {
                            if (hasContactsPermission) onOpenContactPicker() else onRequestContactsAndCall()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (hasContactsPermission) stringResource(R.string.btn_manage_contacts) else stringResource(R.string.btn_grant_contacts),
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (quickCallContacts.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(StudioEmerald)
                            .clickable {
                                controller.openQuickDialDrag()
                                controller.pinQuickDial()
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.quick_calls_preview), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (hasContactsPermission && !hasCallPhonePermission) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFEF3C7))
                        .clickable { onRequestCallPhone() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.btn_grant_call), color = Color(0xFFB45309), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AccessBackupScreen(
    config: IslandConfig,
    controller: IslandController,
    appearance: IslandAppearanceSettings,
    hostCutoutBounds: CutoutBounds,
    isWhatsAppInstalled: Boolean,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasAccessibilityPermission: Boolean,
    hasBatteryOptimizationIgnored: Boolean,
    hasPostNotificationPermission: Boolean,
    hasContactsPermission: Boolean,
    hasCallPhonePermission: Boolean,
    hasBluetoothPermission: Boolean,
    showDeveloperLab: Boolean,
    coroutineScope: CoroutineScope,
    onToggleDeveloperLab: (Boolean) -> Unit,
    onBack: () -> Unit,
    onToggleService: (Boolean) -> Unit,
    onOpenCustomAppForDoubleTap: () -> Unit,
    onOpenCustomQrPicker: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestPostNotification: () -> Unit,
    onRequestContactsAndCall: () -> Unit,
    onRequestCallPhone: () -> Unit,
    onRequestBluetooth: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightCanvasBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleNavButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", darkTheme = false) { onBack() }
            Text("System &\nBackup", color = LightInk, fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)
            Box(modifier = Modifier.size(42.dp))
        }

        Spacer(Modifier.height(18.dp))

        if (!appearance.onboardingCompleted) {
            SetupWizardCard(
                config = config,
                appearance = appearance,
                cutoutBounds = hostCutoutBounds,
                hasOverlay = hasOverlayPermission,
                hasNotifications = hasNotificationPermission,
                hasBattery = hasBatteryOptimizationIgnored,
                hasAccessibility = hasAccessibilityPermission,
                isWhatsAppInstalled = isWhatsAppInstalled,
                onRequestOverlay = onRequestOverlay,
                onRequestNotifications = onRequestNotifications,
                onRequestBattery = onRequestBattery,
                onRequestAccessibility = onRequestAccessibility,
                onPickCustomAppForDoubleTap = onOpenCustomAppForDoubleTap,
                onPickCustomQrApp = onOpenCustomQrPicker,
                onCompleteWizard = {
                    config.onboardingCompleted = true
                    onToggleService(true)
                }
            )
            Spacer(Modifier.height(14.dp))
        }

        StudioCard(darkTheme = false) {
            Text("Permissions & OEM Stability", color = LightInk, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(oemBatteryTipForCurrentDevice(), color = LightMuted, fontSize = 11.5.sp)
            StudioDivider(darkTheme = false)

            PermissionChipRow(stringResource(R.string.perm_overlay_title), stringResource(R.string.perm_overlay_desc), hasOverlayPermission, onRequestOverlay)
            StudioDivider(darkTheme = false)
            PermissionChipRow(stringResource(R.string.perm_notif_title), stringResource(R.string.perm_notif_desc), hasNotificationPermission, onRequestNotifications)
            StudioDivider(darkTheme = false)
            PermissionChipRow(stringResource(R.string.perm_battery_title), stringResource(R.string.perm_battery_desc), hasBatteryOptimizationIgnored, onRequestBattery)
            StudioDivider(darkTheme = false)
            PermissionChipRow(stringResource(R.string.perm_accessibility_title), stringResource(R.string.perm_accessibility_desc), hasAccessibilityPermission, onRequestAccessibility)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                StudioDivider(darkTheme = false)
                PermissionChipRow(stringResource(R.string.perm_post_notif_title), stringResource(R.string.perm_post_notif_desc), hasPostNotificationPermission, onRequestPostNotification)
            }
            StudioDivider(darkTheme = false)
            PermissionChipRow(stringResource(R.string.perm_contacts_title), stringResource(R.string.perm_contacts_desc), hasContactsPermission, onRequestContactsAndCall)
            StudioDivider(darkTheme = false)
            PermissionChipRow(stringResource(R.string.perm_call_title), stringResource(R.string.perm_call_desc), hasCallPhonePermission, onRequestCallPhone)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                StudioDivider(darkTheme = false)
                PermissionChipRow(stringResource(R.string.perm_bluetooth_title), stringResource(R.string.perm_bluetooth_desc), hasBluetoothPermission, onRequestBluetooth)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                StudioDivider(darkTheme = false)
                StudioActionRow(
                    title = stringResource(R.string.perm_whatsapp_fullscreen_title),
                    subtitle = stringResource(R.string.perm_whatsapp_fullscreen_desc),
                    actionLabel = stringResource(R.string.btn_open_settings),
                    darkTheme = false
                ) {
                    val fullIntent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                        data = Uri.parse("package:com.whatsapp")
                    }
                    if (!AppLaunchHelper.safeStartActivity(context, fullIntent)) {
                        AppLaunchHelper.safeStartActivity(
                            context,
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, "com.whatsapp")
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        DiagnosticsAndBackupCard(
            config = config,
            showDeveloperLab = showDeveloperLab,
            onToggleDeveloperLab = onToggleDeveloperLab,
            onRerunSetupWizard = { config.onboardingCompleted = false }
        )

        AnimatedVisibility(visible = showDeveloperLab) {
            Column(modifier = Modifier.padding(top = 14.dp)) {
                StudioCard(darkTheme = false) {
                    Text("Developer Sandbox Lab", color = LightInk, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    val trackTitle = stringResource(R.string.test_track_title)
                    val trackArtist = stringResource(R.string.test_track_artist)
                    val senderName = stringResource(R.string.test_sender_name)
                    val msgBody = stringResource(R.string.test_message_content)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabChip("Music", Modifier.weight(1f)) {
                            controller.postActivity(
                                IslandActivity(
                                    id = "media_sim",
                                    kind = ActivityKind.MEDIA,
                                    persistent = true,
                                    content = ActivityContent(
                                        title = trackTitle,
                                        subtitle = trackArtist,
                                        isPlaying = true,
                                        appName = "Spotify",
                                        mediaPayload = MediaPayload(trackTitle, trackArtist, "", "com.spotify.music", "Spotify", isPlaying = true, positionMs = 74000L, durationMs = 215000L, canSeek = true)
                                    )
                                )
                            )
                        }
                        LabChip("Notif", Modifier.weight(1f)) {
                            controller.postActivity(
                                IslandActivity(
                                    id = "notif_sim",
                                    kind = ActivityKind.NOTIFICATION,
                                    persistent = false,
                                    durationMs = 4500L,
                                    content = ActivityContent(appName = "WhatsApp", title = senderName, subtitle = msgBody, accentColorArgb = 0xFF25D366.toInt())
                                )
                            )
                        }
                        LabChip("Call", Modifier.weight(1f)) {
                            controller.postActivity(
                                IslandActivity(
                                    id = "call_debug",
                                    kind = ActivityKind.CALL,
                                    persistent = true,
                                    content = ActivityContent(
                                        appName = "WhatsApp",
                                        title = "Alex",
                                        subtitle = "WhatsApp",
                                        packageName = "com.whatsapp",
                                        accentColorArgb = 0xFF30D158.toInt(),
                                        callPayload = CallPayload(
                                            sbnKey = "call_debug",
                                            packageName = "com.whatsapp",
                                            appName = "WhatsApp",
                                            callerName = "Alex",
                                            callLabel = "WhatsApp",
                                            callState = CallState.INCOMING
                                        )
                                    )
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabChip("OTP", Modifier.weight(1f)) {
                            controller.postActivity(
                                IslandActivity(
                                    id = "otp_sim",
                                    kind = ActivityKind.NOTIFICATION,
                                    persistent = false,
                                    durationMs = 15000L,
                                    content = ActivityContent(
                                        appName = "Messages",
                                        title = "Bank OTP",
                                        subtitle = "482910 is your OTP.",
                                        accentColorArgb = 0xFF30D158.toInt(),
                                        notificationPayload = NotificationPayload(
                                            sbnKey = "otp_sim",
                                            packageName = "com.google.android.apps.messaging",
                                            appName = "Messages",
                                            senderName = "Bank",
                                            latestMessage = "482910 is your OTP.",
                                            otpCode = "482910",
                                            otpProvider = "Bank"
                                        )
                                    )
                                )
                            )
                        }
                        LabChip("Timer", Modifier.weight(1f)) {
                            BuiltInUtilitiesManager.startFocusTimer(appearance.focusTimerMinutes, "Focus", controller)
                        }
                        LabChip("Clear", Modifier.weight(1f)) {
                            BuiltInUtilitiesManager.stopFocusTimer(controller)
                            controller.clearAll()
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DarkStatColumn(
    title: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(title, color = DarkInk, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(caption, color = DarkMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RadarModuleTile(
    metric: String,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) Color.White else StudioCharcoalCard
    val fg = if (selected) Color(0xFF111215) else DarkInk
    val sub = if (selected) Color(0xFF5A5E66) else DarkMuted
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .border(0.75.dp, if (selected) Color.White else StudioCharcoalBorder, RoundedCornerShape(22.dp))
            .clickable { onClick() }
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(metric, color = fg, fontSize = 23.sp, fontWeight = FontWeight.Normal, maxLines = 1)
            Icon(Icons.Rounded.NorthEast, null, tint = fg, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = sub, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun <T> DarkChipFlowRow(
    items: Iterable<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        items.forEach { item ->
            val isSel = item == selected
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isSel) Color.White else Color(0xFF22252C))
                    .border(0.75.dp, if (isSel) Color.White else StudioCharcoalBorder, CircleShape)
                    .clickable { onSelect(item) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = labelOf(item),
                    color = if (isSel) Color(0xFF111215) else DarkInk,
                    fontSize = 11.5.sp,
                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DarkQrAppRow(
    qrApps: List<QrScannerAppOption>,
    selectedPkg: String,
    onSelectPkg: (String) -> Unit,
    onPickOther: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        val autoSel = selectedPkg.isBlank()
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (autoSel) Color.White else Color(0xFF22252C))
                .border(0.75.dp, if (autoSel) Color.White else StudioCharcoalBorder, CircleShape)
                .clickable { onSelectPkg("") }
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text("Auto Best", color = if (autoSel) Color(0xFF111215) else DarkInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
        qrApps.forEach { app ->
            val sel = selectedPkg == app.packageName
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (sel) Color.White else Color(0xFF22252C))
                    .border(0.75.dp, if (sel) Color.White else StudioCharcoalBorder, CircleShape)
                    .clickable { onSelectPkg(app.packageName) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(app.label, color = if (sel) Color(0xFF111215) else DarkInk, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
        }
        val isCustom = selectedPkg.isNotBlank() && qrApps.none { it.packageName == selectedPkg }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (isCustom) Color.White else Color(0xFF22252C))
                .border(0.75.dp, if (isCustom) Color.White else StudioCharcoalBorder, CircleShape)
                .clickable { onPickOther() }
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = if (isCustom) "Other: ${selectedPkg.substringAfterLast('.')}" else "Other App...",
                color = if (isCustom) Color(0xFF111215) else DarkInk,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun StudioCard(
    darkTheme: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f))
            .clip(RoundedCornerShape(24.dp))
            .background(if (darkTheme) StudioCharcoalCard else LightCardBg)
            .border(0.75.dp, if (darkTheme) StudioCharcoalBorder else LightBorderCol, RoundedCornerShape(24.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun StudioDivider(darkTheme: Boolean) {
    HorizontalDivider(
        color = if (darkTheme) Color(0xFF262930) else LightBorderCol,
        thickness = 0.75.dp,
        modifier = Modifier.padding(vertical = 10.dp)
    )
}

@Composable
private fun StudioToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    darkTheme: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = if (darkTheme) DarkInk else LightInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = if (darkTheme) DarkMuted else LightMuted, fontSize = 11.5.sp)
        }
        MinimalSwitch(checked = checked, onCheckedChange = onCheckedChange, darkTheme = darkTheme)
    }
}

@Composable
private fun StudioActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    darkTheme: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = if (darkTheme) DarkInk else LightInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = if (darkTheme) DarkMuted else LightMuted, fontSize = 11.5.sp)
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (darkTheme) Color.White else LightInk)
                .clickable { onClick() }
                .padding(horizontal = 13.dp, vertical = 6.dp)
        ) {
            Text(actionLabel, color = if (darkTheme) Color(0xFF111215) else Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PermissionChipRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = LightInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = LightMuted, fontSize = 11.5.sp)
        }
        if (granted) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFFE5F6EC))
                    .clickable { onGrant() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Check, null, tint = Color(0xFF15803D), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.status_granted), color = Color(0xFF15803D), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(LightInk)
                    .clickable { onGrant() }
                    .padding(horizontal = 13.dp, vertical = 6.dp)
            ) {
                Text(stringResource(R.string.btn_grant), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LabChip(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(Color(0xFFECEEF1))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = LightInk, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
