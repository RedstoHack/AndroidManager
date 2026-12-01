package com.androidmanager.data

import android.content.Context
import android.text.format.Formatter
import androidx.core.os.ConfigurationCompat
import com.androidmanager.R
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object Fmt {
    fun bytes(context: Context, bytes: Long): String =
        Formatter.formatFileSize(context, bytes.coerceAtLeast(0))

    fun locale(context: Context): Locale =
        ConfigurationCompat.getLocales(context.resources.configuration)[0] ?: Locale.getDefault()

    fun date(context: Context, millis: Long): String =
        if (millis <= 0) "—"
        else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale(context))
            .format(Date(millis))

    fun duration(context: Context, ms: Long): String {
        val totalMin = ms / 60_000
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 -> context.getString(R.string.fmt_hm, h, m)
            totalMin > 0 -> context.getString(R.string.fmt_m, m)
            else -> context.getString(R.string.fmt_s, (ms / 1000).coerceAtLeast(0))
        }
    }

    fun ago(context: Context, ts: Long): String {
        if (ts <= 0) return context.getString(R.string.never)
        val diff = System.currentTimeMillis() - ts
        val min = diff / 60_000
        return when {
            min < 1 -> context.getString(R.string.just_now)
            min < 60 -> context.getString(R.string.fmt_ago_min, min)
            min < 60 * 24 -> context.getString(R.string.fmt_ago_h, min / 60)
            else -> context.getString(R.string.fmt_ago_d, min / (60 * 24))
        }
    }

    fun percent(f: Float): String = "${(f * 100).toInt().coerceIn(0, 100)}%"

    fun freq(khz: Long): String =
        if (khz <= 0) "—" else if (khz >= 1_000_000) String.format(Locale.US, "%.2f GHz", khz / 1_000_000f)
        else "${khz / 1000} MHz"
}
