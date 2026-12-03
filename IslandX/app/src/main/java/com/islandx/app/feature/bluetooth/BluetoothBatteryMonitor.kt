package com.islandx.app.feature.bluetooth

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.BluetoothPayload
import com.islandx.app.engine.IdleStatusRepository
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.state.IslandConfig

/**
 * Emits transient Apple-style accessory capsules when Bluetooth earbuds / headphones connect
 * or report battery level updates, gracefully degrading if BLUETOOTH_CONNECT isn't granted.
 */
class BluetoothBatteryMonitor(
    private val context: Context,
    private val controller: IslandController = IslandController.getDefault()
) {
    private var receiver: BroadcastReceiver? = null
    private var audioCallback: AudioDeviceCallback? = null
    private var lastPostedDeviceName: String = ""
    private var lastPostedBattery: Int? = null
    private var lastPostedAtMs: Long = 0L
    private var lastConnectPopupDeviceName: String = ""

    private val mainHandler by lazy(LazyThreadSafetyMode.NONE) { Handler(Looper.getMainLooper()) }

    fun start() {
        if (receiver != null || audioCallback != null) return
        registerBluetoothReceiver()
        registerAudioDeviceCallback()
        checkCurrentlyConnectedHeadphones()
    }

    private fun checkCurrentlyConnectedHeadphones() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val connected = outputs.firstOrNull { isSupportedAudioAccessoryType(it.type) } ?: return
            val label = connected.productName?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: "Headphones"
            publishBluetoothEvent(name = label, batteryPercent = null)
        } catch (_: Throwable) {
        }
    }

    fun stop() {
        receiver?.let {
            try {
                context.unregisterReceiver(it)
            } catch (_: Exception) {
            }
            receiver = null
        }
        audioCallback?.let { cb ->
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            try {
                am?.unregisterAudioDeviceCallback(cb)
            } catch (_: Exception) {
            }
            audioCallback = null
        }
    }

    private fun registerBluetoothReceiver() {
        val rec = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent == null) return
                when (intent.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED,
                    ACTION_BATTERY_LEVEL_CHANGED -> {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        val rawBattery = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
                        val battery = if (rawBattery in 0..100) rawBattery else null
                        val name = safeDeviceName(device)
                        if (intent.action == ACTION_BATTERY_LEVEL_CHANGED && battery == null) return
                        publishBluetoothEvent(name = name, batteryPercent = battery)
                    }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                        val stillConnected = try {
                            am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                                ?.any { isSupportedAudioAccessoryType(it.type) } == true
                        } catch (_: Throwable) {
                            false
                        }
                        if (!stillConnected) {
                            lastPostedDeviceName = ""
                            lastPostedBattery = null
                            lastConnectPopupDeviceName = ""
                            IdleStatusRepository.updateBluetoothAudio(connected = false)
                            controller.dismissActivity("system_bluetooth")
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(rec, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(rec, filter)
            }
            receiver = rec
        } catch (_: Throwable) {
        }
    }

    private fun registerAudioDeviceCallback() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                val accessory = addedDevices?.firstOrNull { info ->
                    info.isSink && isSupportedAudioAccessoryType(info.type)
                } ?: return
                val productName = accessory.productName?.toString()?.trim().takeIf { !it.isNullOrBlank() }
                    ?: "Headphones"
                publishBluetoothEvent(name = productName, batteryPercent = null)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                val hadAccessory = removedDevices?.any { isSupportedAudioAccessoryType(it.type) } == true
                if (!hadAccessory) return
                val stillConnected = try {
                    am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                        .any { isSupportedAudioAccessoryType(it.type) }
                } catch (_: Throwable) {
                    false
                }
                if (!stillConnected) {
                    lastPostedDeviceName = ""
                    lastPostedBattery = null
                    lastConnectPopupDeviceName = ""
                    IdleStatusRepository.updateBluetoothAudio(connected = false)
                    controller.dismissActivity("system_bluetooth")
                }
            }
        }
        try {
            am.registerAudioDeviceCallback(cb, mainHandler)
            audioCallback = cb
        } catch (_: Throwable) {
        }
    }

    private fun isSupportedAudioAccessoryType(type: Int): Boolean {
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
    }

    private fun safeDeviceName(device: BluetoothDevice?): String {
        if (device == null) return "Earbuds"
        return try {
            device.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Earbuds"
        } catch (_: SecurityException) {
            "Earbuds"
        }
    }

    private fun publishBluetoothEvent(name: String, batteryPercent: Int?) {
        val now = System.currentTimeMillis()
        // Dedupe back-to-back ACL + AudioDeviceCallback events unless richer battery info arrives
        if (name == lastPostedDeviceName &&
            now - lastPostedAtMs < 3500L &&
            (batteryPercent == null || batteryPercent == lastPostedBattery)
        ) {
            return
        }
        val prevPostedAtMs = lastPostedAtMs
        val effectiveBat = resolveEffectiveBattery(
            name = name,
            batteryPercent = batteryPercent,
            nowMs = now,
            lastPostedDeviceName = lastPostedDeviceName,
            lastPostedAtMs = prevPostedAtMs,
            lastPostedBattery = lastPostedBattery
        )
        val sameRecentDevice = name == lastPostedDeviceName && (now - prevPostedAtMs) < BATTERY_CARRYOVER_WINDOW_MS
        lastPostedDeviceName = name
        if (batteryPercent != null) {
            lastPostedBattery = batteryPercent
        } else if (!sameRecentDevice) {
            lastPostedBattery = null
        }
        lastPostedAtMs = now
        IdleStatusRepository.updateBluetoothAudio(
            connected = true,
            deviceName = name,
            batteryPercent = effectiveBat
        )
        if (!IslandConfig.getInstance(context).appearanceFlow.value.enableBluetoothAlerts) return
        val shouldShowConnectBanner = name != lastConnectPopupDeviceName || (now - prevPostedAtMs) >= 3500L
        if (!shouldShowConnectBanner) return
        lastConnectPopupDeviceName = name
        controller.postActivity(
            IslandActivity(
                id = "system_bluetooth",
                kind = ActivityKind.SYSTEM_EVENT,
                persistent = false,
                durationMs = 3000L,
                content = ActivityContent(
                    title = name,
                    subtitle = effectiveBat?.let { "$it%" } ?: "Connected",
                    percentage = effectiveBat,
                    accentColorArgb = 0xFF30D158.toInt(),
                    bluetoothPayload = BluetoothPayload(
                        deviceName = name,
                        batteryPercent = effectiveBat,
                        isConnected = true
                    )
                )
            )
        )
    }

    companion object {
        private const val ACTION_BATTERY_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
        private const val BATTERY_CARRYOVER_WINDOW_MS = 8000L

        internal fun resolveEffectiveBattery(
            name: String,
            batteryPercent: Int?,
            nowMs: Long,
            lastPostedDeviceName: String,
            lastPostedAtMs: Long,
            lastPostedBattery: Int?
        ): Int? {
            if (batteryPercent != null) return batteryPercent
            val sameRecentDevice = name == lastPostedDeviceName && (nowMs - lastPostedAtMs) in 0L until BATTERY_CARRYOVER_WINDOW_MS
            return if (sameRecentDevice) lastPostedBattery else null
        }
    }
}
