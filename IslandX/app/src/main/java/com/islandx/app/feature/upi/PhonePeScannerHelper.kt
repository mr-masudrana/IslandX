package com.islandx.app.feature.upi

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.util.Log
import com.islandx.app.feature.common.AppLaunchHelper
import org.xmlpull.v1.XmlPullParser

data class ScannerLaunchResult(
    val launched: Boolean,
    val usedDirectShortcut: Boolean,
    val appLabel: String
)

data class QrScannerAppOption(
    val packageName: String,
    val label: String,
    val supportsDirectShortcut: Boolean
)

object PhonePeScannerHelper {
    private const val TAG = "PhonePeScannerHelper"
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val META_SHORTCUTS = "android.app.shortcuts"

    const val PHONEPE_PACKAGE = "com.phonepe.app"
    const val PHONEPE_DIRECT_SCAN_URI = "phonepe://native?id=scanQR"
    private const val PHONEPE_SCAN_URI = "phonepe://scan"
    private const val GPAY_PACKAGE = "com.google.android.apps.nbu.paisa.user"
    private const val GPAY_SCAN_URI = "tez://upi/scan"
    private const val PAYTM_PACKAGE = "net.one97.paytm"
    private const val PAYTM_SCAN_URI = "paytmmp://scan_pay"
    private const val PAYTM_SCANNER_FALLBACK_URI = "paytmmp://cash_wallet?featuretype=scanner"
    private const val BHIM_PACKAGE = "in.org.npci.upiapp"
    private const val CRED_PACKAGE = "com.dreamplug.androidapp"
    private const val AMAZON_PACKAGE = "in.amazon.mShop.android.shopping"
    private const val NAVI_PACKAGE = "com.naviapp"
    private const val FAMPAY_PACKAGE = "com.fampay.in"
    private const val SUPERMONEY_PACKAGE = "money.super.payments"

    private val KNOWN_PAYMENT_APPS = listOf(
        Triple(PHONEPE_PACKAGE, "PhonePe", listOf(PHONEPE_DIRECT_SCAN_URI, PHONEPE_SCAN_URI)),
        Triple(GPAY_PACKAGE, "Google Pay", listOf(GPAY_SCAN_URI)),
        Triple(PAYTM_PACKAGE, "Paytm", listOf(PAYTM_SCAN_URI, PAYTM_SCANNER_FALLBACK_URI)),
        Triple(BHIM_PACKAGE, "BHIM", emptyList()),
        Triple(CRED_PACKAGE, "CRED", emptyList()),
        Triple(AMAZON_PACKAGE, "Amazon", emptyList()),
        Triple(NAVI_PACKAGE, "Navi", emptyList()),
        Triple(FAMPAY_PACKAGE, "FamPay", emptyList()),
        Triple(SUPERMONEY_PACKAGE, "super.money", emptyList())
    )

    private val EXCLUDED_KEYWORDS = listOf(
        "my qr", "my_qr", "myqr", "receive", "show_qr", "history", "balance", "recharge"
    )
    private val SCAN_KEYWORDS = listOf(
        "qrscan", "scan_and_pay", "scan&pay", "scanpay", "scanner", "scan qr", "scan any", "scan", "qr"
    )

    fun isPhonePeInstalled(context: Context): Boolean = isPackageInstalled(context, PHONEPE_PACKAGE)

    fun isPackageInstalled(context: Context, pkg: String): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Pure matcher scoring exported app shortcuts to locate the QR scanner entry while
     * rejecting "My QR" / "Receive money" shortcuts.
     */
    fun scoreScannerShortcut(
        shortcutId: String,
        label: String,
        targetClass: String,
        dataUri: String
    ): Int {
        val combined = "$shortcutId $label $targetClass $dataUri".lowercase().trim()
        if (combined.isEmpty()) return -1
        if (EXCLUDED_KEYWORDS.any { combined.contains(it) }) return -1

        var score = 0
        if (combined.contains("scan") && combined.contains("qr")) score += 6
        if (SCAN_KEYWORDS.any { combined.contains(it) }) score += 4
        if (shortcutId.contains("scan", ignoreCase = true)) score += 3
        if (label.contains("scan", ignoreCase = true)) score += 3
        if (dataUri.contains("scan", ignoreCase = true) || dataUri.contains("qr", ignoreCase = true)) score += 2
        return if (score > 0) score else -1
    }

    data class ResolvedScannerIntent(
        val intent: Intent,
        val usedDirectShortcut: Boolean,
        val appLabel: String
    )

    fun discoverAvailableQrApps(context: Context): List<QrScannerAppOption> {
        val pm = context.packageManager
        val discovered = LinkedHashMap<String, QrScannerAppOption>()

        for ((pkg, defaultLabel, uris) in KNOWN_PAYMENT_APPS) {
            if (!isPackageInstalled(context, pkg)) continue
            val label = resolveAppLabel(pm, pkg, defaultLabel)
            val hasDirect = findExportedScannerShortcutIntent(context, pkg) != null ||
                uris.any { resolveDeepLinkIntent(pm, pkg, it) != null }
            discovered[pkg] = QrScannerAppOption(pkg, label, supportsDirectShortcut = hasDirect)
        }

        // Also discover any other installed UPI handler apps (e.g. bank apps or regional wallets)
        val upiProbe = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=probe@upi"))
        val upiHandlers = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(upiProbe, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(upiProbe, PackageManager.MATCH_DEFAULT_ONLY)
            }
        } catch (_: Exception) {
            emptyList()
        }
        for (ri in upiHandlers) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || discovered.containsKey(pkg)) continue
            val hasDirect = findExportedScannerShortcutIntent(context, pkg) != null
            val hasLauncher = pm.getLaunchIntentForPackage(pkg) != null
            if (!hasDirect && !hasLauncher) continue
            val label = resolveAppLabel(pm, pkg, pkg)
            discovered[pkg] = QrScannerAppOption(pkg, label, supportsDirectShortcut = hasDirect)
        }

        return discovered.values.toList()
    }

    private fun resolveAppLabel(pm: PackageManager, pkg: String, fallback: String): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(pkg, 0)
            }
            pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun resolveForPackage(
        context: Context,
        pkg: String,
        fallbackLabel: String,
        deepLinkUris: List<String>
    ): ResolvedScannerIntent? {
        if (!isPackageInstalled(context, pkg)) return null
        val pm = context.packageManager
        val label = resolveAppLabel(pm, pkg, fallbackLabel)
        findExportedScannerShortcutIntent(context, pkg)?.let { direct ->
            return ResolvedScannerIntent(direct, usedDirectShortcut = true, appLabel = label)
        }
        for (uri in deepLinkUris) {
            resolveDeepLinkIntent(pm, pkg, uri)?.let { deepLink ->
                return ResolvedScannerIntent(deepLink, usedDirectShortcut = true, appLabel = label)
            }
        }
        pm.getLaunchIntentForPackage(pkg)?.let { launcherIntent ->
            launcherIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            return ResolvedScannerIntent(launcherIntent, usedDirectShortcut = false, appLabel = label)
        }
        return null
    }

    fun resolveScannerIntent(
        context: Context,
        preferredPackage: String = ""
    ): ResolvedScannerIntent? {
        val cleanPreferred = preferredPackage.trim()
        if (cleanPreferred.isNotEmpty()) {
            val knownMatch = KNOWN_PAYMENT_APPS.firstOrNull { it.first == cleanPreferred }
            resolveForPackage(
                context = context,
                pkg = cleanPreferred,
                fallbackLabel = knownMatch?.second ?: cleanPreferred,
                deepLinkUris = knownMatch?.third.orEmpty()
            )?.let { return it }
        }

        for ((pkg, defaultLabel, uris) in KNOWN_PAYMENT_APPS) {
            resolveForPackage(context, pkg, defaultLabel, uris)?.let { return it }
        }

        // Fall back to any installed UPI app on the user's phone
        val upiFallback = discoverAvailableQrApps(context).firstOrNull()
        if (upiFallback != null) {
            resolveForPackage(context, upiFallback.packageName, upiFallback.label, emptyList())?.let { return it }
        }
        return null
    }

    private fun resolveDeepLinkIntent(pm: PackageManager, pkg: String, uriString: String): Intent? {
        val parsed = Uri.parse(uriString)
        val withBrowsable = Intent(Intent.ACTION_VIEW, parsed).apply {
            setPackage(pkg)
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (isExportedResolvable(pm, withBrowsable)) return withBrowsable

        val viewOnly = Intent(Intent.ACTION_VIEW, parsed).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return if (isExportedResolvable(pm, viewOnly)) viewOnly else null
    }

    fun launchResolvedScanner(context: Context, resolved: ResolvedScannerIntent?): ScannerLaunchResult {
        if (resolved == null) {
            return ScannerLaunchResult(launched = false, usedDirectShortcut = false, appLabel = "QR Scanner")
        }
        val launched = AppLaunchHelper.launchIntent(context, resolved.intent)
        if (launched) {
            Log.d(TAG, "Launched ${resolved.appLabel} scanner (direct=${resolved.usedDirectShortcut})")
        }
        return ScannerLaunchResult(
            launched = launched,
            usedDirectShortcut = resolved.usedDirectShortcut,
            appLabel = resolved.appLabel
        )
    }

    fun launchPhonePeScanner(
        context: Context,
        preferredPackage: String = ""
    ): ScannerLaunchResult {
        return launchResolvedScanner(context, resolveScannerIntent(context, preferredPackage))
    }

    private fun findExportedScannerShortcutIntent(context: Context, pkg: String): Intent? {
        val pm = context.packageManager
        val mainQuery = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(pkg)
        }
        val launcherActivities = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    mainQuery,
                    PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainQuery, PackageManager.GET_META_DATA)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val peerRes = try {
            pm.getResourcesForApplication(pkg)
        } catch (_: Exception) {
            null
        }

        var bestScore = -1
        var bestIntent: Intent? = null

        for (ri in launcherActivities) {
            val activityInfo = ri.activityInfo ?: continue
            val shortcutsResId = activityInfo.metaData?.getInt(META_SHORTCUTS, 0) ?: 0
            if (shortcutsResId == 0) continue

            val parser = try {
                pm.getXml(pkg, shortcutsResId, activityInfo.applicationInfo)
            } catch (_: Exception) {
                null
            } ?: continue

            try {
                var currentShortcutId = ""
                var currentShortcutLabel = ""
                var currentIntent: Intent? = null
                var currentTargetCls = ""
                var currentDataUri = ""

                var eventType = parser.eventType
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            when (parser.name) {
                                "shortcut" -> {
                                    currentShortcutId = parser.getAttributeValue(ANDROID_NS, "shortcutId").orEmpty()
                                    val shortAttr = parser.getAttributeValue(ANDROID_NS, "shortcutShortLabel").orEmpty()
                                    val longAttr = parser.getAttributeValue(ANDROID_NS, "shortcutLongLabel").orEmpty()
                                    currentShortcutLabel = resolveLabelText(peerRes, shortAttr.ifBlank { longAttr })
                                }
                                "intent" -> {
                                    val action = parser.getAttributeValue(ANDROID_NS, "action") ?: Intent.ACTION_VIEW
                                    val targetPkg = parser.getAttributeValue(ANDROID_NS, "targetPackage") ?: pkg
                                    val rawTargetCls = parser.getAttributeValue(ANDROID_NS, "targetClass").orEmpty()
                                    currentTargetCls = if (rawTargetCls.startsWith(".") && targetPkg.isNotBlank()) {
                                        "$targetPkg$rawTargetCls"
                                    } else {
                                        rawTargetCls
                                    }
                                    currentDataUri = parser.getAttributeValue(ANDROID_NS, "data").orEmpty()
                                    currentIntent = Intent(action).apply {
                                        if (currentDataUri.isNotBlank()) {
                                            data = Uri.parse(currentDataUri)
                                        }
                                        if (targetPkg.isNotBlank() && currentTargetCls.isNotBlank()) {
                                            component = ComponentName(targetPkg, currentTargetCls)
                                        } else if (targetPkg.isNotBlank()) {
                                            setPackage(targetPkg)
                                        }
                                        addFlags(
                                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                                        )
                                    }
                                }
                                "extra" -> {
                                    val name = parser.getAttributeValue(ANDROID_NS, "name")
                                    val value = parser.getAttributeValue(ANDROID_NS, "value")
                                    if (!name.isNullOrBlank() && value != null) {
                                        currentIntent?.putExtra(name, resolveLabelText(peerRes, value))
                                    }
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            val builtIntent = currentIntent
                            if (parser.name == "intent" && builtIntent != null) {
                                val score = scoreScannerShortcut(
                                    shortcutId = currentShortcutId,
                                    label = currentShortcutLabel,
                                    targetClass = currentTargetCls,
                                    dataUri = currentDataUri
                                )
                                if (score > bestScore && isExportedResolvable(pm, builtIntent)) {
                                    bestScore = score
                                    bestIntent = builtIntent
                                }
                                currentIntent = null
                            } else if (parser.name == "shortcut") {
                                currentShortcutId = ""
                                currentShortcutLabel = ""
                            }
                        }
                    }
                    eventType = parser.next()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed parsing shortcuts XML for $pkg: ${e.message}")
            } finally {
                try {
                    parser.close()
                } catch (_: Exception) {
                }
            }
        }
        return bestIntent
    }

    private fun resolveLabelText(resources: Resources?, rawValue: String): String {
        if (rawValue.startsWith("@") && resources != null) {
            val resId = rawValue.removePrefix("@").toIntOrNull()
            if (resId != null && resId != 0) {
                return try {
                    resources.getString(resId)
                } catch (_: Exception) {
                    rawValue
                }
            }
        }
        return rawValue
    }

    private fun isExportedResolvable(pm: PackageManager, intent: Intent): Boolean {
        return try {
            val matchFlag = if (intent.component != null) 0 else PackageManager.MATCH_DEFAULT_ONLY
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(matchFlag.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, matchFlag)
            }
            resolved?.activityInfo?.exported == true
        } catch (_: Exception) {
            false
        }
    }
}
