package com.christophe.insomnia

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WakeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WakeScheduler.ACTION_ALARM -> {
                val settings = SettingsStore.get(context)
                if (!settings.enabled) return

                WakeScheduler.scheduleNext(context, settings.intervalMinutes)
                WakeNotifier.startService(context, WakeService.pulseIntent(context, false))
                WakeNotifier.notifyChanged(context)
            }

            WakeScheduler.ACTION_TEST_ALARM -> {
                WakeNotifier.startService(context, WakeService.pulseIntent(context, true))
            }
        }
    }
}
