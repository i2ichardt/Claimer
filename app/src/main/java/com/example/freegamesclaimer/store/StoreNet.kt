package com.example.freegamesclaimer.store

import java.net.HttpURLConnection
import java.net.URL

internal const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

internal fun Map<String, String>.toHeader(): String =
    entries.joinToString("; ") { (name, value) -> "$name=$value" }

data class StoreResponse(val code: Int, val body: String)

/** Small seam so claim logic can be tested without the network. */
fun interface StoreHttp {
    fun send(method: String, url: String, headers: Map<String, String>, body: String?): StoreResponse
}

internal fun StoreHttp.send(method: String, url: String, headers: Map<String, String> = emptyMap()): StoreResponse =
    send(method, url, headers, null)

object UrlConnectionHttp : StoreHttp {
    override fun send(method: String, url: String, headers: Map<String, String>, body: String?): StoreResponse {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json,text/html,*/*")
            headers.forEach { (name, value) -> conn.setRequestProperty(name, value) }
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            return StoreResponse(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            conn.disconnect()
        }
    }
}
