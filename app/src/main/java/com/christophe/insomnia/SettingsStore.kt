package com.christophe.insomnia

import android.content.Context

object SettingsStore {
    private const val PREFS_NAME = "insomnia_settings"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_MODE = "mode"
    private const val KEY_INTERVAL = "interval_minutes"
    private const val KEY_PULSE = "pulse_seconds"
    private const val KEY_NEXT_TRIGGER = "next_trigger_at"
    private const val KEY_LAST_PULSE = "last_pulse_at"
    private const val KEY_LAST_RESULT = "last_result"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(context: Context): AppSettings {
        val preferences = prefs(context)
        val mode = runCatching {
            WakeMode.valueOf(preferences.getString(KEY_MODE, WakeMode.SCREEN.name)!!)
        }.getOrDefault(WakeMode.SCREEN)

        return AppSettings(
            enabled = preferences.getBoolean(KEY_ENABLED, false),
            mode = mode,
            intervalMinutes = preferences.getInt(KEY_INTERVAL, ConfigRules.DEFAULT_INTERVAL_MINUTES)
                .coerceIn(ConfigRules.MIN_INTERVAL_MINUTES, ConfigRules.MAX_INTERVAL_MINUTES),
            pulseSeconds = preferences.getInt(KEY_PULSE, ConfigRules.DEFAULT_PULSE_SECONDS)
                .coerceIn(ConfigRules.MIN_PULSE_SECONDS, ConfigRules.MAX_PULSE_SECONDS),
            nextTriggerAt = preferences.getLong(KEY_NEXT_TRIGGER, 0L),
            lastPulseAt = preferences.getLong(KEY_LAST_PULSE, 0L),
            lastResult = preferences.getString(KEY_LAST_RESULT, "").orEmpty()
        )
    }

    fun saveConfig(context: Context, mode: WakeMode, intervalMinutes: Int, pulseSeconds: Int) {
        prefs(context).edit()
            .putString(KEY_MODE, mode.name)
            .putInt(KEY_INTERVAL, intervalMinutes)
            .putInt(KEY_PULSE, pulseSeconds)
            .apply()
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun setNextTrigger(context: Context, triggerAt: Long) {
        prefs(context).edit().putLong(KEY_NEXT_TRIGGER, triggerAt).apply()
    }

    fun recordPulse(context: Context, pulseAt: Long, result: String) {
        prefs(context).edit()
            .putLong(KEY_LAST_PULSE, pulseAt)
            .putString(KEY_LAST_RESULT, result)
            .apply()
    }
}
