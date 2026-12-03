package com.islandx.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.islandx.app.BuildConfig
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.CutoutHelper
import com.islandx.app.feature.calls.QuickCallMode
import com.islandx.app.feature.common.AppLaunchHelper
import com.islandx.app.feature.common.ImageUtils
import com.islandx.app.feature.common.LocalCrashLogger
import com.islandx.app.feature.switcher.AppSwitcherHelper
import com.islandx.app.feature.switcher.SwitchAppInfo
import com.islandx.app.feature.upi.PhonePeScannerHelper
import com.islandx.app.feature.upi.QrScannerAppOption
import com.islandx.app.state.CutoutAnchorMode
import com.islandx.app.state.IslandAppearanceSettings
import com.islandx.app.state.IslandConfig
import com.islandx.app.state.IslandGestureAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val WizBg = Color(0xFFFFFFFF)
private val WizSub = Color(0xFFF3F3F0)
private val WizBorder = Color(0xFFE7E7E2)
private val WizInk = Color(0xFF141413)
private val WizMuted = Color(0xFF6B6B68)
private val WizAccent = Color(0xFFE86C4A)
private val WizGreen = Color(0xFF15803D)
private val WizGreenBg = Color(0xFFE5F6EC)

fun oemBatteryTipForCurrentDevice(): String {
    val brand = Build.MANUFACTURER.orEmpty().lowercase()
    return when {
        brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") ->
            "MIUI / HyperOS: Enable Autostart and set Battery Saver to \"No restrictions\" in App Info."
        brand.contains("vivo") || brand.contains("iqoo") ->
            "OriginOS / FuntouchOS: Set Battery Usage to \"Unrestricted\" and allow Background Power Consumption."
        brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") ->
            "ColorOS / OxygenOS: Enable \"Allow background activity\" and \"Allow auto-launch\" in Battery settings."
        brand.contains("samsung") ->
            "OneUI: Battery -> Unrestricted, and exclude IslandX from Sleeping / Deep Sleeping apps."
        else ->
            "Set Battery Optimization to \"Unrestricted\" so Android keeps the live Island responsive."
    }
}

@Composable
fun SetupWizardCard(
    config: IslandConfig,
    appearance: IslandAppearanceSettings,
    cutoutBounds: CutoutBounds,
    hasOverlay: Boolean,
    hasNotifications: Boolean,
    hasBattery: Boolean,
    hasAccessibility: Boolean,
    isWhatsAppInstalled: Boolean,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onPickCustomAppForDoubleTap: () -> Unit,
    onPickCustomQrApp: () -> Unit,
    onCompleteWizard: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    val qrApps by produceState<List<QrScannerAppOption>>(initialValue = emptyList(), key1 = step) {
        value = withContext(Dispatchers.IO) { PhonePeScannerHelper.discoverAvailableQrApps(context) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(WizBg)
            .border(0.75.dp, WizBorder, RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(WizAccent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = WizAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Quick Setup (${step + 1}/4)",
                        color = WizInk,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when (step) {
                            0 -> "Permissions & Android 13+ sideload guide"
                            1 -> "Camera cutout alignment"
                            2 -> "Double-tap & Quick Call preferences"
                            else -> "Gesture cheat sheet & launch"
                        },
                        color = WizMuted,
                        fontSize = 11.5.sp
                    )
                }
            }
            Text(
                text = "Skip",
                color = WizMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { config.onboardingCompleted = true }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        // Progress bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(4) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (idx <= step) WizAccent else WizSub)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        when (step) {
            0 -> {
                WizardPermTile("1. Overlay Window (Required)", "Draw capsule around camera cutout", hasOverlay, onRequestOverlay)
                Spacer(Modifier.height(8.dp))
                WizardPermTile("2. Notification & Media (Required)", "Live music, calls, messages & OTPs", hasNotifications, onRequestNotifications)
                Spacer(Modifier.height(8.dp))
                WizardPermTile("3. Battery Unrestricted", oemBatteryTipForCurrentDevice(), hasBattery, onRequestBattery)
                Spacer(Modifier.height(8.dp))
                WizardPermTile("4. Upfront Overlay (Optional)", "Draw above status bar & auto-hide on shade", hasAccessibility, onRequestAccessibility)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (!hasNotifications || !hasAccessibility)) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFFEF3C7))
                            .border(0.75.dp, Color(0xFFFDE68A), RoundedCornerShape(14.dp))
                            .padding(11.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, null, tint = Color(0xFFB45309), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Android 13+ \"Restricted Setting\" greyed out?",
                                color = Color(0xFF92400E),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Open App Info -> tap 3-dots (top right) -> \"Allow restricted settings\", then return here.",
                            color = Color(0xFF78350F),
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Open App Info ->",
                            color = Color(0xFFB45309),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                AppLaunchHelper.safeStartActivity(
                                    context,
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        )
                    }
                }
            }
            1 -> {
                Text(
                    text = "Where is your front camera cutout?",
                    color = WizInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CutoutAnchorMode.entries.forEach { mode ->
                        val selected = appearance.cutoutAnchorMode == mode
                        WizardChip(
                            label = mode.label,
                            selected = selected,
                            onClick = {
                                config.cutoutAnchorMode = mode
                                val dm = context.resources.displayMetrics
                                val swDp = dm.widthPixels / dm.density.coerceAtLeast(1f)
                                val fitted = CutoutHelper.computeAutoDimensions(cutoutBounds, swDp, mode)
                                config.saveDimensions(fitted, markManualCalibration = false)
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (cutoutBounds.hasCutout) {
                        "Detected cutout: ${cutoutBounds.widthDp.toInt()}×${cutoutBounds.heightDp.toInt()}dp (shift ${cutoutBounds.centerOffsetDp.toInt()}dp). You can fine-tune 1dp sliders later in Calibrate."
                    } else {
                        "Using centered cutout fallback. Enable Overlay permission or open Calibrate anytime for 1dp fine-tuning."
                    },
                    color = WizMuted,
                    fontSize = 11.5.sp
                )
            }
            2 -> {
                Text(
                    text = "Double-Tap Shortcut on Idle Pill",
                    color = WizInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IslandGestureAction.entries.forEach { action ->
                        WizardChip(
                            label = action.label,
                            selected = appearance.doubleTapAction == action,
                            onClick = { config.doubleTapAction = action }
                        )
                    }
                }
                AnimatedVisibility(visible = appearance.doubleTapAction == IslandGestureAction.UPI_QR_SCANNER) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Text(
                            text = "Choose Payment / QR App",
                            color = WizInk,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        QrAppSelectorRow(
                            qrApps = qrApps,
                            selectedPackage = appearance.preferredQrAppPackage,
                            onSelectPackage = { config.preferredQrAppPackage = it },
                            onPickOtherApp = onPickCustomQrApp
                        )
                    }
                }
                AnimatedVisibility(visible = appearance.doubleTapAction == IslandGestureAction.LAUNCH_CUSTOM_APP) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        WizardChip(
                            label = if (appearance.doubleTapCustomAppPackage.isBlank()) "Choose App..." else "Change App (${appearance.doubleTapCustomAppPackage.substringAfterLast('.')})",
                            selected = appearance.doubleTapCustomAppPackage.isNotBlank(),
                            onClick = onPickCustomAppForDoubleTap
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Quick Calls Preferred Method",
                    color = WizInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val modes = if (isWhatsAppInstalled) {
                        QuickCallMode.entries
                    } else {
                        listOf(QuickCallMode.PHONE)
                    }
                    modes.forEach { mode ->
                        WizardChip(
                            label = mode.label,
                            selected = appearance.defaultQuickCallMode == mode,
                            onClick = { config.defaultQuickCallMode = mode }
                        )
                    }
                }
            }
            else -> {
                val tips = listOf(
                    "Tap Pill" to "Open unread notifications (when idle) or expand active media/call card",
                    "Double-Tap" to "Launches: ${appearance.doubleTapAction.label}",
                    "Swipe Right ->" to "Action: ${appearance.swipeRightAction.label}",
                    "Swipe Left <-" to "Action: ${appearance.swipeLeftAction.label}",
                    "Long-Press / Drag Down" to "Action: ${appearance.holdAction.label}"
                )
                tips.forEach { (gesture, desc) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(gesture, color = WizInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(12.dp))
                        Text(desc, color = WizMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (step > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(WizSub)
                        .clickable { step-- }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("Back", color = WizInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(WizAccent)
                    .clickable {
                        if (step < 3) {
                            step++
                        } else {
                            onCompleteWizard()
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = if (step < 3) "Next Step ->" else "Finish & Start Island",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun QrAppSelectorRow(
    qrApps: List<QrScannerAppOption>,
    selectedPackage: String,
    onSelectPackage: (String) -> Unit,
    onPickOtherApp: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        WizardChip(
            label = "Auto Best",
            selected = selectedPackage.isBlank(),
            onClick = { onSelectPackage("") }
        )
        qrApps.forEach { app ->
            WizardChip(
                label = app.label,
                selected = selectedPackage == app.packageName,
                onClick = { onSelectPackage(app.packageName) }
            )
        }
        val isCustomOther = selectedPackage.isNotBlank() && qrApps.none { it.packageName == selectedPackage }
        WizardChip(
            label = if (isCustomOther) "Other: ${selectedPackage.substringAfterLast('.')}" else "Other App...",
            selected = isCustomOther,
            onClick = onPickOtherApp
        )
    }
}

@Composable
private fun WizardPermTile(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (granted) WizGreenBg.copy(alpha = 0.65f) else WizSub)
            .border(0.75.dp, if (granted) Color(0xFFBBF7D0) else WizBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = WizInk, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = WizMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (granted) "READY" else "GRANT",
            color = if (granted) WizGreen else WizAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun WizardChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) WizAccent else WizSub)
            .border(0.75.dp, if (selected) WizAccent else WizBorder, CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else WizInk,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun DiagnosticsAndBackupCard(
    config: IslandConfig,
    showDeveloperLab: Boolean,
    onToggleDeveloperLab: (Boolean) -> Unit,
    onRerunSetupWizard: () -> Unit
) {
    val context = LocalContext.current
    var crashText by remember { mutableStateOf(LocalCrashLogger.readCrashReport(context)) }
    var showImportDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(WizBg)
            .border(0.75.dp, WizBorder, RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        Text(
            text = "Backup, Diagnostics & Info",
            color = WizInk,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "IslandX v${BuildConfig.VERSION_NAME} · MIT Open Source · Offline (Zero Internet)",
            color = WizMuted,
            fontSize = 11.5.sp
        )

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WizardChip(
                label = "Run Setup Wizard",
                selected = false,
                onClick = onRerunSetupWizard
            )
            WizardChip(
                label = "Export Settings JSON",
                selected = false,
                onClick = {
                    val json = config.exportSettingsJson()
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("IslandX Settings", json))
                    Toast.makeText(context, "Settings JSON copied to clipboard", Toast.LENGTH_SHORT).show()
                }
            )
            WizardChip(
                label = "Import JSON",
                selected = false,
                onClick = { showImportDialog = true }
            )
            WizardChip(
                label = "Reset All Defaults",
                selected = false,
                onClick = {
                    config.resetAllDefaults()
                    Toast.makeText(context, "All settings reset to defaults", Toast.LENGTH_SHORT).show()
                }
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(WizSub)
                .clickable { onToggleDeveloperLab(!showDeveloperLab) }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Developer Sandbox Lab", color = WizInk, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                Text("Show test pills for simulating calls, music, delivery & OTPs", color = WizMuted, fontSize = 11.sp)
            }
            Text(
                text = if (showDeveloperLab) "VISIBLE" else "HIDDEN",
                color = if (showDeveloperLab) WizAccent else WizMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (!crashText.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFEE2E2))
                    .border(0.75.dp, Color(0xFFFCA5A5), RoundedCornerShape(12.dp))
                    .padding(11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.BugReport, null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text("Last Local Crash Log Saved", color = Color(0xFF991B1B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Stored only on your device", color = Color(0xFFB91C1C), fontSize = 10.5.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Share",
                        color = Color(0xFF991B1B),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { LocalCrashLogger.shareCrashReport(context) }
                    )
                    Text(
                        text = "Clear",
                        color = WizMuted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.clickable {
                            LocalCrashLogger.clearCrashReport(context)
                            crashText = null
                        }
                    )
                }
            }
        }
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showImportDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(WizBg)
                    .border(0.75.dp, WizBorder, RoundedCornerShape(22.dp))
                    .padding(16.dp)
            ) {
                Text("Import Settings JSON", color = WizInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    textStyle = TextStyle(color = WizInk, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(WizAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(WizSub)
                        .padding(10.dp),
                    decorationBox = { inner ->
                        if (jsonInput.isEmpty()) {
                            Text("Paste exported JSON here...", color = WizMuted, fontSize = 11.5.sp)
                        }
                        inner()
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    WizardChip(label = "Cancel", selected = false, onClick = { showImportDialog = false })
                    Spacer(Modifier.width(8.dp))
                    WizardChip(
                        label = "Import",
                        selected = true,
                        onClick = {
                            val ok = config.importSettingsJson(jsonInput)
                            Toast.makeText(
                                context,
                                if (ok) "Settings imported" else "Invalid settings JSON",
                                Toast.LENGTH_SHORT
                            ).show()
                            if (ok) showImportDialog = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun InstalledAppPickerDialog(
    title: String,
    subtitle: String,
    multiSelect: Boolean,
    initialSelection: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val context = LocalContext.current
    var allApps by remember { mutableStateOf<List<SwitchAppInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    val selectedPackages = remember {
        mutableStateListOf<String>().apply { addAll(initialSelection) }
    }

    LaunchedEffect(Unit) {
        isLoading = true
        allApps = withContext(Dispatchers.IO) {
            AppSwitcherHelper.loadInstalledLaunchableApps(context)
        }
        isLoading = false
    }

    val filtered = remember(allApps, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) allApps
        else allApps.filter {
            it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(WizBg)
                .border(0.75.dp, WizBorder, RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = WizInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, color = WizMuted, fontSize = 11.5.sp)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, "Close", tint = WizMuted, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(WizSub)
                    .border(0.75.dp, WizBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = WizMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = WizInk, fontSize = 13.sp),
                    cursorBrush = SolidColor(WizAccent),
                    decorationBox = { inner ->
                        if (searchQuery.isEmpty()) {
                            Text("Search installed apps...", color = WizMuted, fontSize = 12.5.sp)
                        }
                        inner()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = WizAccent, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val isSelected = selectedPackages.contains(app.packageName)
                        val iconBitmap by produceState<android.graphics.Bitmap?>(null, app.packageName) {
                            value = withContext(Dispatchers.IO) {
                                ImageUtils.getAppIconBitmap(context, app.packageName, sizePx = 84)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) Color(0xFFFFF4EE) else WizSub)
                                .border(0.75.dp, if (isSelected) WizAccent.copy(alpha = 0.5f) else WizBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    if (!multiSelect) {
                                        onConfirm(setOf(app.packageName))
                                    } else if (isSelected) {
                                        selectedPackages.remove(app.packageName)
                                    } else {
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
                                    Text(app.label.take(1).uppercase(), color = WizInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, color = WizInk, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, color = WizMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (isSelected) {
                                Icon(Icons.Rounded.Check, "Selected", tint = WizAccent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (multiSelect) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(WizAccent)
                        .clickable { onConfirm(selectedPackages.toSet()) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Save (${selectedPackages.size})", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
