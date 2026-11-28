package com.example.freegamesclaimer.store

internal const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

internal fun Map<String, String>.toHeader(): String =
    entries.joinToString("; ") { (name, value) -> "$name=$value" }
