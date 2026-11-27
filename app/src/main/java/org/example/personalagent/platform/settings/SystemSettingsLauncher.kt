package org.example.personalagent.platform.settings

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

data class AutoStartGuide(
    val manufacturerLabel: String
)

object SystemSettingsLauncher {

    fun areNotificationsEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun openNotificationSettings(context: Context) {
        startOrFallback(
            context,
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        )
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimizations(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        if (startIntent(context, direct)) return
        if (startIntent(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) return
        openAppDetails(context)
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    fun requestExactAlarms(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            if (startIntent(context, intent)) return
        }
        openAppDetails(context)
    }

    fun autoStartGuide(): AutoStartGuide? {
        val target = findAutoStartTarget() ?: return null
        return AutoStartGuide(target.label)
    }

    fun openAutoStartSettings(context: Context) {
        val target = findAutoStartTarget()
        if (target != null) {
            target.components.forEach { component ->
                val intent = Intent().apply {
                    this.component = component
                }
                if (startIntent(context, intent)) return
            }
        }
        openAppDetails(context)
    }

    fun openAppDetails(context: Context) {
        startIntent(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        )
    }

    private fun startOrFallback(context: Context, intent: Intent) {
        if (!startIntent(context, intent)) openAppDetails(context)
    }

    private fun startIntent(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private data class AutoStartTarget(
        val label: String,
        val components: List<ComponentName>
    )

    private fun findAutoStartTarget(): AutoStartTarget? {
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
        val brand = Build.BRAND.orEmpty().lowercase()
        return when {
            manufacturer.contains("xiaomi") ||
                brand.contains("xiaomi") ||
                brand.contains("redmi") ||
                brand.contains("poco") ->
                AutoStartTarget(
                    "小米 / Redmi",
                    listOf(
                        ComponentName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"
                        )
                    )
                )
            manufacturer.contains("honor") || brand.contains("honor") ->
                AutoStartTarget(
                    "荣耀",
                    listOf(
                        ComponentName(
                            "com.hihonor.systemmanager",
                            "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                        ),
                        ComponentName(
                            "com.hihonor.systemmanager",
                            "com.hihonor.systemmanager.optimize.process.ProtectActivity"
                        )
                    )
                )
            manufacturer.contains("huawei") ->
                AutoStartTarget(
                    "华为",
                    listOf(
                        ComponentName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                        ),
                        ComponentName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.optimize.process.ProtectActivity"
                        )
                    )
                )
            manufacturer.contains("oppo") ||
                manufacturer.contains("oneplus") ||
                brand.contains("realme") ||
                brand.contains("oneplus") ->
                AutoStartTarget(
                    "OPPO / realme / 一加",
                    listOf(
                        ComponentName(
                            "com.coloros.safecenter",
                            "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                        ),
                        ComponentName(
                            "com.coloros.safecenter",
                            "com.coloros.safecenter.startupapp.StartupAppListActivity"
                        ),
                        ComponentName(
                            "com.oplus.safecenter",
                            "com.oplus.safecenter.startupapp.StartupAppListActivity"
                        )
                    )
                )
            manufacturer.contains("vivo") || brand.contains("iqoo") ->
                AutoStartTarget(
                    "vivo / iQOO",
                    listOf(
                        ComponentName(
                            "com.vivo.permissionmanager",
                            "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                        ),
                        ComponentName(
                            "com.iqoo.secure",
                            "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                        )
                    )
                )
            manufacturer.contains("meizu") ->
                AutoStartTarget(
                    "魅族",
                    listOf(
                        ComponentName(
                            "com.meizu.safe",
                            "com.meizu.safe.permission.SmartBGActivity"
                        ),
                        ComponentName(
                            "com.meizu.safe",
                            "com.meizu.safe.security.SHOW_APPSEC"
                        )
                    )
                )
            manufacturer.contains("samsung") ->
                AutoStartTarget(
                    "三星",
                    listOf(
                        ComponentName(
                            "com.samsung.android.lool",
                            "com.samsung.android.sm.ui.battery.BatteryActivity"
                        ),
                        ComponentName(
                            "com.samsung.android.sm",
                            "com.samsung.android.sm.ui.battery.BatteryActivity"
                        )
                    )
                )
            else -> null
        }
    }
}