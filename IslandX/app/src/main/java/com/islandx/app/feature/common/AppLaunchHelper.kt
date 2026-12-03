package com.islandx.app.feature.common

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.islandx.app.service.IslandAccessibilityService

object AppLaunchHelper {
    private const val TAG = "AppLaunchHelper"

    fun launchApp(
        context: Context,
        pendingIntent: PendingIntent? = null,
        packageName: String? = null
    ): Boolean {
        val launchContext = IslandAccessibilityService.instance ?: context

        if (pendingIntent != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val options = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                        .toBundle()
                    pendingIntent.send(launchContext, 0, null, null, null, null, options)
                } else {
                    pendingIntent.send()
                }
                return true
            } catch (e: Exception) {
                Log.w(TAG, "PendingIntent launch failed, trying package fallback: ${e.message}")
            }
        }

        if (!packageName.isNullOrBlank()) {
            try {
                val launchIntent = launchContext.packageManager.getLaunchIntentForPackage(packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                    )
                    launchContext.startActivity(launchIntent)
                    return true
                }
            } catch (e: Exception) {
                Log.e(TAG, "Package launch failed for $packageName", e)
            }
        }
        return false
    }

    /**
     * Fires an action PendingIntent (Answer, Decline, Hangup, Mute, Speaker, Reply, Notification chip)
     * WITHOUT falling back to launching the target app's main screen if the action expired.
     */
    fun sendActionPendingIntent(context: Context, pendingIntent: PendingIntent?): Boolean {
        if (pendingIntent == null) return false
        val launchContext = IslandAccessibilityService.instance ?: context.applicationContext ?: context
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                pendingIntent.send(launchContext, 0, null, null, null, null, options)
            } else {
                pendingIntent.send()
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Action PendingIntent send failed: ${e.message}")
            false
        }
    }

    /**
     * Safely opens an Activity / Settings screen with fallback to App Details or System Settings
     * so OEM ROMs missing specialized Settings actions never crash with ActivityNotFoundException.
     */
    fun safeStartActivity(
        context: Context,
        intent: Intent,
        fallbackIntent: Intent? = null,
        failureMessage: String? = null
    ): Boolean {
        val candidates = buildList {
            add(intent)
            if (fallbackIntent != null) add(fallbackIntent)
            add(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
        for (candidate in candidates) {
            try {
                val prepared = Intent(candidate).apply {
                    if (context !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(prepared)
                return true
            } catch (_: Throwable) {
            }
        }
        if (!failureMessage.isNullOrBlank()) {
            try {
                Toast.makeText(context.applicationContext, failureMessage, Toast.LENGTH_SHORT).show()
            } catch (_: Throwable) {
            }
        }
        return false
    }

    /**
     * Starts an explicit or action Intent using AccessibilityService context when active
     * so Android 14/15 Background Activity Launch restrictions don't drop quick-call or scanner actions,
     * with PendingIntent BAL fallback on Android 14+.
     */
    fun launchIntent(context: Context, intent: Intent): Boolean {
        val accInstance = IslandAccessibilityService.instance
        val launchContext = accInstance ?: context.applicationContext ?: context
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && accInstance == null) {
            try {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                val reqCode = ((intent.component?.className?.hashCode() ?: 0) * 31) xor
                    ((intent.dataString?.hashCode() ?: 0) * 17) xor
                    (intent.type?.hashCode() ?: 1)
                val pi = PendingIntent.getActivity(
                    launchContext,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                pi.send(launchContext, 0, null, null, null, null, options)
                return true
            } catch (e: Exception) {
                Log.w(TAG, "PendingIntent BAL launch failed, trying direct startActivity: ${e.message}")
            }
        }

        try {
            launchContext.startActivity(intent)
            return true
        } catch (e: Exception) {
            Log.w(TAG, "Direct startActivity failed (${intent.action}/${intent.type}): ${e.message}")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                val reqCode = ((intent.dataString?.hashCode() ?: 0) * 31) xor (intent.type?.hashCode() ?: 1)
                val pi = PendingIntent.getActivity(
                    launchContext,
                    reqCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                pi.send(launchContext, 0, null, null, null, null, options)
                return true
            } catch (e: Exception) {
                Log.e(TAG, "PendingIntent BAL fallback failed: ${intent.action} / ${intent.type}", e)
            }
        }
        return false
    }
}
