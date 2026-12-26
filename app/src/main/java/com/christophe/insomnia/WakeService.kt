package com.christophe.insomnia

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat

class WakeService : Service() {
    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val settings = SettingsStore.get(this)

        if (action == ACTION_PULSE) {
            val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
            if (!settings.enabled && !isTest) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            startForeground(NOTIFICATION_ID, buildNotification(settings, isTest))
            performPulse(settings, isTest)
            return if (settings.enabled) START_STICKY else START_NOT_STICKY
        }

        if (!settings.enabled) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification(settings, false))
        WakeScheduler.scheduleNext(this, settings.intervalMinutes)
        updateNotification()
        WakeNotifier.notifyChanged(this)
        return START_STICKY
    }

    override fun onDestroy() {
        WakeEngine.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun performPulse(settings: AppSettings, isTest: Boolean) {
        WakeEngine.pulse(this, settings) { result ->
            val resultText = describeResult(result)
            SettingsStore.recordPulse(this, System.currentTimeMillis(), resultText)

            val current = SettingsStore.get(this)
            if (current.enabled) {
                updateNotification()
            } else {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            WakeNotifier.notifyChanged(this)
        }
    }

    private fun describeResult(result: PulseResult): String = when (result) {
        is PulseResult.ScreenLocked -> getString(R.string.result_screen_locked, result.seconds)
        is PulseResult.ScreenLeftOn -> getString(R.string.result_screen_left_on, result.seconds)
        is PulseResult.ScreenLeftUnlocked -> getString(R.string.result_screen_left_unlocked, result.seconds)
        is PulseResult.ScreenAlreadyOff -> getString(R.string.result_screen_already_off, result.seconds)
        is PulseResult.CpuWake -> getString(R.string.result_cpu, result.seconds)
        PulseResult.SkippedBusy -> getString(R.string.result_skipped_busy)
        PulseResult.SkippedScreenOn -> getString(R.string.result_skipped_screen_on)
        PulseResult.SkippedNotLocked -> getString(R.string.result_skipped_not_locked)
        PulseResult.SkippedInCall -> getString(R.string.result_skipped_in_call)
        PulseResult.FailedAdminInactive -> getString(R.string.result_failed_admin)
        PulseResult.FailedScreenDidNotWake -> getString(R.string.result_failed_screen)
        PulseResult.FailedWakeLock -> getString(R.string.result_failed_wakelock)
    }

    private fun updateNotification() {
        val settings = SettingsStore.get(this)
        if (!settings.enabled) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(settings, false))
    }

    private fun buildNotification(settings: AppSettings, isTest: Boolean): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title: String
        val text: String
        if (isTest) {
            title = getString(R.string.notification_title_test)
            text = getString(R.string.notification_text_test)
        } else {
            title = getString(R.string.notification_title_on)
            val next = if (settings.nextTriggerAt > 0L) {
                TimeText.time(this, settings.nextTriggerAt)
            } else {
                getString(R.string.notification_next_unknown)
            }
            text = if (settings.mode == WakeMode.SCREEN) {
                getString(R.string.notification_text_screen, next, settings.intervalMinutes)
            } else {
                getString(R.string.notification_text_cpu, next, settings.intervalMinutes)
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.christophe.insomnia.action.START"
        const val ACTION_REFRESH = "com.christophe.insomnia.action.REFRESH"
        const val ACTION_PULSE = "com.christophe.insomnia.action.PULSE"
        private const val EXTRA_IS_TEST = "is_test"
        private const val CHANNEL_ID = "insomnia_status"
        private const val NOTIFICATION_ID = 1001

        fun startIntent(context: Context): Intent =
            Intent(context, WakeService::class.java).setAction(ACTION_START)

        fun refreshIntent(context: Context): Intent =
            Intent(context, WakeService::class.java).setAction(ACTION_REFRESH)

        fun pulseIntent(context: Context, isTest: Boolean): Intent =
            Intent(context, WakeService::class.java)
                .setAction(ACTION_PULSE)
                .putExtra(EXTRA_IS_TEST, isTest)
    }
}
