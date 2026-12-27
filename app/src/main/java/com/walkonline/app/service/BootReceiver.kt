package com.walkonline.app.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.walkonline.app.WalkOnlineApp

/**
 * Supports background auto-start on:
 * - Device boot / quick boot (when auto-start is enabled in Settings)
 * - In-place APK upgrade (MY_PACKAGE_REPLACED)
 * - Watchdog restart after app task swipe-away (ACTION_RESTART_TRACKING)
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? WalkOnlineApp ?: return
        val settings = app.settingsStore.settings.value
        val wasActive = app.settingsStore.wasTrackingActive()

        val shouldStart = when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            ACTION_QUICKBOOT_POWERON,
            ACTION_HTC_QUICKBOOT_POWERON,
            Intent.ACTION_REBOOT -> settings.autoResumeOnBoot || wasActive

            Intent.ACTION_MY_PACKAGE_REPLACED -> wasActive || settings.autoResumeOnBoot

            ACTION_RESTART_TRACKING -> wasActive

            else -> false
        }

        if (!shouldStart) {
            Log.d(TAG, "Ignoring $action (autoStart=${settings.autoResumeOnBoot}, wasActive=$wasActive)")
            return
        }

        val hasForegroundLocation =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        val hasBackgroundLocation = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

        if (!hasForegroundLocation || !hasBackgroundLocation) {
            Log.w(
                TAG,
                "Skipping background auto-start on $action: missing location permission " +
                    "(fg=$hasForegroundLocation, bg=$hasBackgroundLocation)"
            )
            return
        }

        try {
            Log.i(TAG, "Auto-starting LocationTrackingService on $action")
            LocationTrackingService.sendCommand(context, LocationTrackingService.ACTION_START)
        } catch (e: Exception) {
            // On Android 14+, starting location FGS from background requires ACCESS_BACKGROUND_LOCATION.
            Log.w(TAG, "Unable to auto-start tracking service on $action", e)
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
        const val ACTION_RESTART_TRACKING = "com.walkonline.app.action.RESTART_TRACKING"
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        private const val ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON"
    }
}
