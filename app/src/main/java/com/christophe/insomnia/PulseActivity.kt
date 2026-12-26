package com.christophe.insomnia

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager

class PulseActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val durationMs = intent.getLongExtra(EXTRA_DURATION_MS, 650L)
            .coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        handler.postDelayed({
            finishAndRemoveTask()
        }, durationMs)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_DURATION_MS = "duration_ms"
        private const val MIN_DURATION_MS = 300L
        private const val MAX_DURATION_MS = 10_000L

        fun createIntent(context: Context, durationMs: Long): Intent =
            Intent(context, PulseActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
                .putExtra(EXTRA_DURATION_MS, durationMs)
    }
}
