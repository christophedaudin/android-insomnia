package com.christophe.insomnia

import android.content.Context

object TimeText {
    fun time(context: Context, millis: Long): String =
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(millis))

    fun dateTime(context: Context, millis: Long): String =
        java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.MEDIUM,
            java.text.DateFormat.SHORT,
            java.util.Locale.getDefault()
        ).format(java.util.Date(millis))
}
