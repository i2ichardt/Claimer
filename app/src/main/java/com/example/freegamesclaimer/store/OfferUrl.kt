package com.example.freegamesclaimer.store

import java.net.HttpURLConnection
import java.net.URL

/** GamerPower "open" links only redirect. Claims need the store or key-site page. */
fun resolveClaimUrl(start: String): String {
    if (!start.contains("gamerpower.com/open", ignoreCase = true)) return start
    return try {
        val conn = URL(start).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = false
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", USER_AGENT)
        conn.connectTimeout = 12000
        conn.readTimeout = 12000
        val location = conn.getHeaderField("Location")
        conn.disconnect()
        location?.takeIf { it.startsWith("http") } ?: start
    } catch (_: Exception) {
        start
    }
}

fun hostOf(url: String): String = try {
    URL(url).host.lowercase()
} catch (_: Exception) {
    ""
}
