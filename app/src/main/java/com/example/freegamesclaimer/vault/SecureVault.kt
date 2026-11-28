package com.example.freegamesclaimer.vault

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import org.json.JSONObject

/**
 * Cookie-only vault. Passwords are never stored.
 * Cookie values are encrypted and kept separate by store and cookie origin host.
 */
class SecureVault(context: Context) {
    private val prefs: SharedPreferences

    init {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        prefs = EncryptedSharedPreferences.create(
            "claimer_sessions", masterKeyAlias, context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveCookies(storeId: String, cookies: Map<String, String>) {
        val isLegacyUnscopedCapture = cookies.keys.none { it.contains("::") }
        val json = if (isLegacyUnscopedCapture) JSONObject() else runCatching {
            JSONObject(prefs.getString("cookies_$storeId", null) ?: "{}")
        }.getOrElse { JSONObject() }
        cookies.forEach { (key, value) -> json.put(key, value) }
        prefs.edit().putString("cookies_$storeId", json.toString())
            .putLong("saved_$storeId", System.currentTimeMillis()).apply()
    }

    fun loadCookies(storeId: String, host: String? = null): Map<String, String> {
        val raw = prefs.getString("cookies_$storeId", null) ?: return emptyMap()
        return try {
            val json = JSONObject(raw)
            val all = json.keys().asSequence().associateWith { json.optString(it) }
            if (host.isNullOrBlank()) return all.filterKeys { !it.contains("::") }
            val normalizedHost = host.lowercase()
            val scoped = all.filterKeys { key ->
                val separator = key.indexOf("::")
                separator > 0 && key.substring(0, separator).equals(normalizedHost, true)
            }.mapKeys { it.key.substringAfter("::") }
            if (scoped.isNotEmpty()) scoped else all.filterKeys { !it.contains("::") }
        } catch (_: Exception) { emptyMap() }
    }

    fun hasSession(storeId: String): Boolean {
        val raw = prefs.getString("cookies_$storeId", null) ?: return false
        return runCatching { JSONObject(raw).length() > 0 }.getOrDefault(false)
    }

    fun clear(storeId: String) {
        prefs.edit().remove("cookies_$storeId").remove("saved_$storeId").apply()
    }
}
