package com.example.freegamesclaimer.update

import android.content.Context
import android.os.Build
import com.example.freegamesclaimer.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ClaimReport {
    fun append(context: Context, title: String, url: String, result: String) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val block = """
            |---
            |time: $stamp
            |app: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})
            |android: ${Build.VERSION.RELEASE} sdk ${Build.VERSION.SDK_INT}
            |title: $title
            |url: $url
            |result: $result
            |
        """.trimMargin()
        file(context).appendText(block)
    }

    fun read(context: Context): String = file(context).takeIf { it.exists() }?.readText().orEmpty()
        .ifBlank { "No claim errors yet." }

    fun clear(context: Context) {
        file(context).writeText("")
    }

    private fun file(context: Context) = File(context.filesDir, "claim-report.txt")
}
