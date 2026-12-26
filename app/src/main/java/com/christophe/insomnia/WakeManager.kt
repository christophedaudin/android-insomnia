package com.christophe.insomnia

import android.content.Context
import android.content.Intent
import android.os.PowerManager

enum class SetupIssue {
    BATTERY_OPTIMIZATION,
    DEVICE_ADMIN
}

object WakeManager {
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun setupIssues(context: Context, settings: AppSettings): List<SetupIssue> {
        val issues = mutableListOf<SetupIssue>()
        if (!isIgnoringBatteryOptimizations(context)) {
            issues.add(SetupIssue.BATTERY_OPTIMIZATION)
        }
        if (settings.mode == WakeMode.SCREEN && !AdminReceiver.isActive(context)) {
            issues.add(SetupIssue.DEVICE_ADMIN)
        }
        return issues
    }

    fun enable(context: Context): Boolean {
        val appContext = context.applicationContext
        val settings = SettingsStore.get(appContext)
        if (setupIssues(appContext, settings).isNotEmpty()) {
            return false
        }

        SettingsStore.setEnabled(appContext, true)
        return try {
            WakeNotifier.startService(appContext, WakeService.startIntent(appContext))
            WakeNotifier.notifyChanged(appContext)
            true
        } catch (_: Exception) {
            SettingsStore.setEnabled(appContext, false)
            false
        }
    }

    fun disable(context: Context) {
        val appContext = context.applicationContext
        SettingsStore.setEnabled(appContext, false)
        WakeScheduler.cancelNext(appContext)
        WakeScheduler.cancelTest(appContext)
        appContext.stopService(Intent(appContext, WakeService::class.java))
        WakeNotifier.notifyChanged(appContext)
    }

    fun reschedule(context: Context) {
        val appContext = context.applicationContext
        val settings = SettingsStore.get(appContext)
        if (!settings.enabled) return

        try {
            WakeNotifier.startService(appContext, WakeService.refreshIntent(appContext))
        } catch (_: Exception) {
            WakeScheduler.scheduleNext(appContext, settings.intervalMinutes)
        }
        WakeNotifier.notifyChanged(appContext)
    }

    fun restoreAfterBoot(context: Context) {
        val appContext = context.applicationContext
        val settings = SettingsStore.get(appContext)
        if (!settings.enabled) return

        try {
            WakeNotifier.startService(appContext, WakeService.startIntent(appContext))
        } catch (_: Exception) {
            WakeScheduler.scheduleNext(appContext, settings.intervalMinutes)
        }
        WakeNotifier.notifyChanged(appContext)
    }
}
