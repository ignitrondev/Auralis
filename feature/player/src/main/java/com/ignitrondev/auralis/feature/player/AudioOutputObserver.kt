package com.ignitrondev.auralis.feature.player

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

enum class AudioOutputKind {
    Speaker,
    WiredHeadphones,
    Bluetooth,
    Usb,
}

data class AudioOutputRoute(
    val name: String?,
    val kind: AudioOutputKind,
)

@Composable
internal fun rememberAudioOutputRoute(): AudioOutputRoute {
    val context = LocalContext.current
    var route by remember(context) { mutableStateOf(resolveAudioOutputRoute(context)) }

    DisposableEffect(context) {
        val audioManager = context.getSystemService(AudioManager::class.java)
        if (audioManager == null) {
            return@DisposableEffect onDispose {}
        }
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                route = resolveAudioOutputRoute(context)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                route = resolveAudioOutputRoute(context)
            }
        }
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        route = resolveAudioOutputRoute(context)
        onDispose {
            audioManager.unregisterAudioDeviceCallback(callback)
        }
    }

    return route
}

internal fun resolveAudioOutputRoute(context: Context): AudioOutputRoute {
    val audioManager = context.getSystemService(AudioManager::class.java)
        ?: return AudioOutputRoute(name = null, kind = AudioOutputKind.Speaker)
    val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

    val bluetooth = devices.firstOrNull { device ->
        device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && device.type == AudioDeviceInfo.TYPE_BLE_HEADSET) ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }
    if (bluetooth != null) {
        val label = bluetooth.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        return AudioOutputRoute(name = label, kind = AudioOutputKind.Bluetooth)
    }

    val usb = devices.firstOrNull { device ->
        device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            device.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
    }
    if (usb != null) {
        val label = usb.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        return AudioOutputRoute(name = label, kind = AudioOutputKind.Usb)
    }

    val wired = devices.firstOrNull { device ->
        device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            device.type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            device.type == AudioDeviceInfo.TYPE_LINE_DIGITAL
    }
    if (wired != null) {
        return AudioOutputRoute(name = null, kind = AudioOutputKind.WiredHeadphones)
    }

    return AudioOutputRoute(name = null, kind = AudioOutputKind.Speaker)
}

internal fun openAudioOutputSettings(context: Context) {
    val systemOutputIntent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
        setPackage("com.android.systemui")
        putExtra("package_name", context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(systemOutputIntent)
    } catch (_: Throwable) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
        }
    }
}
