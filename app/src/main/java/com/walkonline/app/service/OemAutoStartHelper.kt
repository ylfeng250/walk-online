package com.walkonline.app.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Opens OEM-specific "Auto-Start / App Launch Management" settings on Chinese & global
 * Android ROMs (MIUI/HyperOS, HarmonyOS/EMUI, ColorOS, OriginOS, OneUI, Flyme), falling
 * back cleanly to the standard App Details settings screen.
 */
object OemAutoStartHelper {

    private val oemIntents = listOf(
        // Xiaomi / Redmi / POCO (MIUI / HyperOS)
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        // Huawei / Honor (EMUI / HarmonyOS / MagicOS)
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
        ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        // OPPO / Realme / OnePlus (ColorOS)
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        // vivo / iQOO (OriginOS / FuntouchOS)
        ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        // Samsung (OneUI)
        ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"),
        // Meizu (Flyme)
        ComponentName("com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity")
    )

    fun openAutoStartSettings(context: Context): Boolean {
        val pm = context.packageManager
        for (component in oemIntents) {
            val intent = Intent().apply {
                this.component = component
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (pm.resolveActivity(intent, 0) != null) {
                runCatching {
                    context.startActivity(intent)
                    return true
                }
            }
        }
        // Fallback to standard App Details page
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(fallback)
        return false
    }
}
