package com.christophe.insomnia

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object WakeScheduler {
    const val ACTION_ALARM = "com.christophe.insomnia.action.ALARM"
    const val ACTION_TEST_ALARM = "com.christophe.insomnia.action.TEST_ALARM"

    private const val REQUEST_ALARM = 100
    private const val REQUEST_TEST_ALARM = 101
    private const val REQUEST_SHOW_APP = 102
    private const val TEST_DELAY_MILLIS = 5_000L

    fun scheduleNext(
        context: Context,
        intervalMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val triggerAt = ConfigRules.nextTriggerAt(nowMillis, intervalMinutes)
        val operation = alarmPendingIntent(context, REQUEST_ALARM, ACTION_ALARM)
        alarmManager(context).setAlarmClock(
            AlarmManager.AlarmClockInfo(triggerAt, showAppPendingIntent(context)),
            operation
        )
        SettingsStore.setNextTrigger(context, triggerAt)
        return triggerAt
    }

    fun cancelNext(context: Context) {
        alarmManager(context).cancel(alarmPendingIntent(context, REQUEST_ALARM, ACTION_ALARM))
        SettingsStore.setNextTrigger(context, 0L)
    }

    fun scheduleTest(context: Context) {
        val triggerAt = System.currentTimeMillis() + TEST_DELAY_MILLIS
        val operation = alarmPendingIntent(context, REQUEST_TEST_ALARM, ACTION_TEST_ALARM)
        alarmManager(context).setAlarmClock(
            AlarmManager.AlarmClockInfo(triggerAt, showAppPendingIntent(context)),
            operation
        )
    }

    fun cancelTest(context: Context) {
        alarmManager(context).cancel(alarmPendingIntent(context, REQUEST_TEST_ALARM, ACTION_TEST_ALARM))
    }

    private fun alarmManager(context: Context) =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun alarmPendingIntent(context: Context, requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, WakeAlarmReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            REQUEST_SHOW_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
