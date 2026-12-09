package com.example.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.domain.DetectedRemoteApp
import com.example.domain.DeviceContextSnapshot

object DeviceContextHelper {
    private val KNOWN_REMOTE_ACCESS_APPS = listOf(
        "com.anydesk.anydeskandroid" to "AnyDesk",
        "com.teamviewer.teamviewer.market.mobile" to "TeamViewer",
        "com.teamviewer.quicksupport.market" to "TeamViewer QuickSupport",
        "com.carriez.flutter_hbb" to "RustDesk"
    )

    fun captureSnapshot(context: Context): DeviceContextSnapshot {
        val notifGranted = isNotificationListenerEnabled(context)
        val phonePermGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val audioMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        val isVoipCall = audioMode == AudioManager.MODE_IN_COMMUNICATION
        var isCellularCall = audioMode == AudioManager.MODE_IN_CALL

        if (phonePermGranted) {
            try {
                val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                @Suppress("DEPRECATION")
                val callState = telephonyManager?.callState ?: TelephonyManager.CALL_STATE_IDLE
                if (callState == TelephonyManager.CALL_STATE_OFFHOOK ||
                    callState == TelephonyManager.CALL_STATE_RINGING
                ) {
                    isCellularCall = true
                }
            } catch (_: SecurityException) {
                // Fallback safely to AudioManager detection
            }
        }

        val remoteApps = detectInstalledRemoteAccessApps(context)

        return DeviceContextSnapshot(
            isNotificationAccessGranted = notifGranted,
            isPhoneStatePermissionGranted = phonePermGranted,
            isOnCellularCall = isCellularCall,
            isOnVoipCall = isVoipCall,
            detectedRemoteApps = remoteApps,
            lastCheckedAt = System.currentTimeMillis()
        )
    }

    fun detectInstalledRemoteAccessApps(context: Context): List<DetectedRemoteApp> {
        val pm = context.packageManager
        val detected = mutableListOf<DetectedRemoteApp>()
        for ((pkg, label) in KNOWN_REMOTE_ACCESS_APPS) {
            val installed = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
            if (installed) {
                detected.add(DetectedRemoteApp(packageName = pkg, displayName = label))
            }
        }
        return detected
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val targetComponent = ComponentName(context, BankNotificationListener::class.java).flattenToString()
        return enabledListeners.split(":").any {
            it.equals(targetComponent, ignoreCase = true) ||
                it.contains(context.packageName, ignoreCase = true)
        }
    }

    fun createNotificationAccessIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
