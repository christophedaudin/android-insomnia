package com.christophe.insomnia

enum class WakeMode {
    SCREEN,
    CPU
}

data class AppSettings(
    val enabled: Boolean = false,
    val mode: WakeMode = WakeMode.SCREEN,
    val intervalMinutes: Int = ConfigRules.DEFAULT_INTERVAL_MINUTES,
    val pulseSeconds: Int = ConfigRules.DEFAULT_PULSE_SECONDS,
    val nextTriggerAt: Long = 0L,
    val lastPulseAt: Long = 0L,
    val lastResult: String = ""
)

object ConfigRules {
    const val MIN_INTERVAL_MINUTES = 1
    const val MAX_INTERVAL_MINUTES = 1440
    const val DEFAULT_INTERVAL_MINUTES = 10
    const val MIN_PULSE_SECONDS = 1
    const val MAX_PULSE_SECONDS = 5
    const val DEFAULT_PULSE_SECONDS = 2

    fun parseInterval(raw: String): Int? =
        raw.trim().toIntOrNull()?.takeIf { it in MIN_INTERVAL_MINUTES..MAX_INTERVAL_MINUTES }

    fun parsePulseSeconds(raw: String): Int? =
        raw.trim().toIntOrNull()?.takeIf { it in MIN_PULSE_SECONDS..MAX_PULSE_SECONDS }

    fun intervalMillis(intervalMinutes: Int): Long = intervalMinutes * 60_000L

    fun nextTriggerAt(nowMillis: Long, intervalMinutes: Int): Long =
        nowMillis + intervalMillis(intervalMinutes)
}
