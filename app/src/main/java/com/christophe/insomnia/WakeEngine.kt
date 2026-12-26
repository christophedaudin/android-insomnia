package com.christophe.insomnia

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings

sealed interface PulseResult {
    data class ScreenLocked(val seconds: Int) : PulseResult
    data class ScreenLeftOn(val seconds: Int) : PulseResult
    data class ScreenLeftUnlocked(val seconds: Int) : PulseResult
    data class ScreenAlreadyOff(val seconds: Int) : PulseResult
    data class CpuWake(val seconds: Int) : PulseResult
    data object SkippedBusy : PulseResult
    data object SkippedScreenOn : PulseResult
    data object SkippedNotLocked : PulseResult
    data object SkippedInCall : PulseResult
    data object FailedAdminInactive : PulseResult
    data object FailedScreenDidNotWake : PulseResult
    data object FailedWakeLock : PulseResult
}

object WakeEngine {
    private const val WAKE_CHECK_DELAY_MS = 350L
    private const val LOCK_DELAY_AFTER_PULSE_MS = 400L
    private const val WAKE_LOCK_SAFETY_MS = 10_000L
    private const val MIN_ACTIVITY_PULSE_MS = 300L

    private val handler = Handler(Looper.getMainLooper())
    private var activeSession: PulseSession? = null

    private class PulseSession(
        val partialWakeLock: PowerManager.WakeLock,
        val screenWakeLock: PowerManager.WakeLock?
    ) {
        var wokeScreen = false
    }

    fun pulse(context: Context, settings: AppSettings, onFinished: (PulseResult) -> Unit) {
        if (activeSession != null) {
            onFinished(PulseResult.SkippedBusy)
            return
        }

        val appContext = context.applicationContext
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        val keyguardManager = appContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        if (powerManager.isInteractive) {
            onFinished(PulseResult.SkippedScreenOn)
            return
        }
        if (audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
        ) {
            onFinished(PulseResult.SkippedInCall)
            return
        }

        val durationMs = settings.pulseSeconds * 1000L
        val seconds = settings.pulseSeconds

        if (settings.mode == WakeMode.CPU) {
            startCpuPulse(powerManager, durationMs, seconds, onFinished)
            return
        }

        if (!keyguardManager.isKeyguardLocked) {
            onFinished(PulseResult.SkippedNotLocked)
            return
        }
        if (!AdminReceiver.isActive(appContext)) {
            onFinished(PulseResult.FailedAdminInactive)
            return
        }

        startScreenPulse(
            appContext,
            powerManager,
            keyguardManager,
            durationMs,
            seconds,
            onFinished
        )
    }

    private fun startCpuPulse(
        powerManager: PowerManager,
        durationMs: Long,
        seconds: Int,
        onFinished: (PulseResult) -> Unit
    ) {
        val partialWakeLock = acquirePartialWakeLock(powerManager, durationMs + WAKE_LOCK_SAFETY_MS)
        if (partialWakeLock == null) {
            onFinished(PulseResult.FailedWakeLock)
            return
        }

        val session = PulseSession(partialWakeLock, null)
        activeSession = session
        handler.postDelayed({
            if (activeSession !== session) return@postDelayed
            release(partialWakeLock)
            activeSession = null
            onFinished(PulseResult.CpuWake(seconds))
        }, durationMs)
    }

    private fun startScreenPulse(
        appContext: Context,
        powerManager: PowerManager,
        keyguardManager: KeyguardManager,
        durationMs: Long,
        seconds: Int,
        onFinished: (PulseResult) -> Unit
    ) {
        val partialWakeLock = acquirePartialWakeLock(powerManager, durationMs + WAKE_LOCK_SAFETY_MS)
        if (partialWakeLock == null) {
            onFinished(PulseResult.FailedWakeLock)
            return
        }
        val screenWakeLock = acquireScreenWakeLock(powerManager, durationMs + WAKE_LOCK_SAFETY_MS)
        val session = PulseSession(partialWakeLock, screenWakeLock)
        activeSession = session

        handler.postDelayed({
            if (activeSession !== session) return@postDelayed
            if (powerManager.isInteractive) {
                session.wokeScreen = true
                return@postDelayed
            }
            if (Settings.canDrawOverlays(appContext)) {
                val remaining = (durationMs - WAKE_CHECK_DELAY_MS)
                    .coerceAtLeast(MIN_ACTIVITY_PULSE_MS)
                try {
                    appContext.startActivity(PulseActivity.createIntent(appContext, remaining))
                } catch (_: Exception) {
                }
            }
        }, WAKE_CHECK_DELAY_MS)

        handler.postDelayed({
            if (activeSession !== session) return@postDelayed
            if (powerManager.isInteractive) {
                session.wokeScreen = true
            }
            release(screenWakeLock)

            handler.postDelayed({
                if (activeSession !== session) return@postDelayed
                val result = finishScreenPulse(
                    appContext,
                    powerManager,
                    keyguardManager,
                    session,
                    seconds
                )
                release(partialWakeLock)
                activeSession = null
                onFinished(result)
            }, LOCK_DELAY_AFTER_PULSE_MS)
        }, durationMs)
    }

    private fun finishScreenPulse(
        context: Context,
        powerManager: PowerManager,
        keyguardManager: KeyguardManager,
        session: PulseSession,
        seconds: Int
    ): PulseResult {
        if (powerManager.isInteractive) {
            session.wokeScreen = true
        }
        if (!session.wokeScreen) {
            return PulseResult.FailedScreenDidNotWake
        }
        if (!powerManager.isInteractive) {
            return PulseResult.ScreenAlreadyOff(seconds)
        }
        if (!keyguardManager.isKeyguardLocked) {
            return PulseResult.ScreenLeftUnlocked(seconds)
        }
        if (!AdminReceiver.isActive(context)) {
            return PulseResult.ScreenLeftOn(seconds)
        }

        return try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.lockNow()
            PulseResult.ScreenLocked(seconds)
        } catch (_: Exception) {
            PulseResult.ScreenLeftOn(seconds)
        }
    }

    fun cancel() {
        handler.removeCallbacksAndMessages(null)
        activeSession?.let { session ->
            release(session.screenWakeLock)
            release(session.partialWakeLock)
        }
        activeSession = null
    }

    private fun acquirePartialWakeLock(powerManager: PowerManager, timeoutMs: Long): PowerManager.WakeLock? =
        try {
            powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Insomnia:cpu").apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        } catch (_: Exception) {
            null
        }

    @Suppress("DEPRECATION")
    private fun acquireScreenWakeLock(powerManager: PowerManager, timeoutMs: Long): PowerManager.WakeLock? =
        try {
            powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "Insomnia:screen"
            ).apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        } catch (_: Exception) {
            null
        }

    private fun release(wakeLock: PowerManager.WakeLock?) {
        if (wakeLock == null) return
        runCatching {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }
}
