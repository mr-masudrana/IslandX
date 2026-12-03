package com.islandx.app.feature.switcher

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.compose.runtime.Immutable
import com.islandx.app.feature.common.AppLaunchHelper
import com.islandx.app.feature.common.ImageUtils
import kotlin.math.abs

@Immutable
data class SwitchAppInfo(
    val packageName: String,
    val label: String,
    val icon: Bitmap? = null,
    val accentColorArgb: Int = 0xFF6366F1.toInt()
)

/**
 * Helper for the 0.2s Notch Flick Arc App Switcher:
 * blends live recent apps (when Usage Access is granted) with customizable pinned apps cleanly.
 */
object AppSwitcherHelper {

    const val MAX_ARC_APPS = 5

    private val DEFAULT_FALLBACK_PACKAGES = listOf(
        "com.whatsapp",
        "com.instagram.android",
        "com.google.android.youtube",
        "com.android.chrome",
        "com.spotify.music",
        "com.phonepe.app"
    )

    private val EXCLUDED_PACKAGES = setOf(
        "com.android.systemui",
        "com.android.settings",
        "com.vivo.launcher",
        "com.bbk.launcher2",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher"
    )

    fun hasUsageAccess(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Throwable) {
            false
        }
    }

    fun openUsageAccessSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            AppLaunchHelper.launchIntent(context, intent)
        } catch (_: Throwable) {
            false
        }
    }

    fun loadInstalledLaunchableApps(context: Context): List<SwitchAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(mainIntent, 0)
        } catch (_: Throwable) {
            emptyList()
        }
        val ownPkg = context.packageName
        val seen = HashSet<String>()
        val result = ArrayList<SwitchAppInfo>(resolved.size)
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == ownPkg || pkg in EXCLUDED_PACKAGES || !seen.add(pkg)) continue
            val label = try {
                ri.loadLabel(pm).toString().trim().ifBlank { pkg }
            } catch (_: Throwable) {
                pkg
            }
            result.add(SwitchAppInfo(packageName = pkg, label = label))
        }
        return result.sortedBy { it.label.lowercase() }
    }

    fun getArcApps(
        context: Context,
        pinnedPackages: List<String> = emptyList(),
        maxCount: Int = MAX_ARC_APPS
    ): List<SwitchAppInfo> {
        val pm = context.packageManager
        val ownPkg = context.packageName
        val candidates = LinkedHashSet<String>()

        // 1. Live UsageStats recents first if Usage Access is enabled
        if (hasUsageAccess(context)) {
            try {
                val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                val end = System.currentTimeMillis()
                val start = end - 3 * 60 * 60 * 1000L
                val stats = usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end).orEmpty()
                stats.asSequence()
                    .filter { it.lastTimeUsed > 0L }
                    .sortedByDescending { it.lastTimeUsed }
                    .map { it.packageName }
                    .filter { it != ownPkg && it !in EXCLUDED_PACKAGES && pm.getLaunchIntentForPackage(it) != null }
                    .take(maxCount)
                    .forEach { candidates.add(it) }
            } catch (_: Throwable) {
            }
        }

        // 2. User-pinned favorites fill remaining slots
        pinnedPackages
            .asSequence()
            .filter { it != ownPkg && pm.getLaunchIntentForPackage(it) != null }
            .forEach { if (candidates.size < maxCount) candidates.add(it) }

        // 3. Popular installed launchables fill any leftover slots cleanly
        DEFAULT_FALLBACK_PACKAGES
            .asSequence()
            .filter { it != ownPkg && pm.getLaunchIntentForPackage(it) != null }
            .forEach { if (candidates.size < maxCount) candidates.add(it) }

        if (candidates.size < maxCount) {
            loadInstalledLaunchableApps(context)
                .asSequence()
                .map { it.packageName }
                .forEach { if (candidates.size < maxCount) candidates.add(it) }
        }

        return candidates.take(maxCount).mapNotNull { pkg ->
            try {
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(appInfo).toString().trim().ifBlank { pkg }
                val bmp = ImageUtils.getAppIconBitmap(context, pkg, sizePx = 112)
                val accent = ImageUtils.extractVividAccentArgb(bmp) ?: 0xFF6366F1.toInt()
                SwitchAppInfo(
                    packageName = pkg,
                    label = label,
                    icon = bmp,
                    accentColorArgb = accent
                )
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            } ?: return false
            AppLaunchHelper.launchIntent(context, launchIntent)
        } catch (_: Throwable) {
            false
        }
    }

    fun computeArcWidthDp(appCount: Int): Int {
        val count = appCount.coerceIn(1, MAX_ARC_APPS)
        return when {
            count <= 3 -> 276
            count == 4 -> 322
            else -> 352
        }
    }

    /**
     * Pure JVM-testable curved arc vertical dip (center drops lower, outer edges curve subtly upward).
     */
    fun computeArcYOffsetDp(index: Int, count: Int): Float {
        if (count <= 1) return 0f
        val norm = (index.toFloat() / (count - 1).toFloat()) * 2f - 1f // -1f .. +1f
        return (1f - norm * norm) * 10f
    }

    /**
     * Pure JVM-testable radial hover mapping from notch pointer delta onto Arc Switcher slots.
     * Supports both Hold + sideways/downward slide (`allowHorizontalSlide = true`) and
     * Idle Slide-Down (`allowHorizontalSlide = false`).
     */
    fun computeArcHoverIndex(
        dxDp: Float,
        dyDp: Float,
        cardWidthDp: Int,
        appCount: Int,
        allowHorizontalSlide: Boolean = false
    ): Int? {
        if (appCount <= 0) return null
        if (dyDp > 148f) return null
        if (allowHorizontalSlide) {
            if (dyDp < -10f) return null
            if (dyDp < 12f && abs(dxDp) < 22f) return null
        } else {
            // Slide-down flicks (`dyDp` 10..37dp) open & pin Quick Apps cleanly instead of
            // auto-launching the center slot; hovering activates once the finger reaches the icon arc.
            if (dyDp < 38f) return null
        }
        val contentHalfW = (cardWidthDp - 24f).coerceAtLeast(120f) / 2f
        if (abs(dxDp) > contentHalfW + 30f) return null
        val normX = ((dxDp + contentHalfW) / (2f * contentHalfW)).coerceIn(0f, 0.9999f)
        return (normX * appCount).toInt().coerceIn(0, appCount - 1)
    }
}
