package com.islandx.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.islandx.app.feature.utilities.BuiltInUtilitiesManager
import com.islandx.app.state.IslandConfig
import com.islandx.app.service.IslandOverlayService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action
        if ((action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) && context != null) {
            val config = IslandConfig.getInstance(context)
            if (config.isUserEnabled && Settings.canDrawOverlays(context) && BuiltInUtilitiesManager.isScreenOnFlow.value) {
                val serviceIntent = Intent(context, IslandOverlayService::class.java)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }
                } catch (e: Exception) {
                    Log.w("BootReceiver", "Unable to auto-start overlay service: ${e.message}")
                }
            }
        }
    }
}
