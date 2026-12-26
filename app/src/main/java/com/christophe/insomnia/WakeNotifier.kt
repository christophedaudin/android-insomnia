package com.christophe.insomnia

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object WakeNotifier {
    const val ACTION_STATE_CHANGED = "com.christophe.insomnia.action.STATE_CHANGED"

    fun notifyChanged(context: Context) {
        val appContext = context.applicationContext
        appContext.sendBroadcast(Intent(ACTION_STATE_CHANGED).setPackage(appContext.packageName))
        WakeTileService.requestUpdate(appContext)
    }

    fun startService(context: Context, intent: Intent) {
        ContextCompat.startForegroundService(context.applicationContext, intent)
    }
}
