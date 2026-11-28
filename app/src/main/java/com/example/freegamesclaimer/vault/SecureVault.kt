package com.example.freegamesclaimer.vault

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import org.json.JSONObject

/**
 * Cookie-only vault. Passwords are never stored.
 * Sessions stay in EncryptedSharedPreferences backed by the Android Keystore.
 */
class SecureVault(context: Context) {
    private val prefs: SharedPreferences

    init {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        prefs = EncryptedSharedPreferences.create(
            "claimer_sessions",
            masterKeyAlias,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveCookies(storeId: String, cookies: Map<String, String>) {
        val json = JSONObject()
        cookies.forEach { (k, v) -> json.put(k, v) }
        prefs.edit()
            .putString("cookies_$storeId", json.toString())
            .putLong("saved_$storeId", System.currentTimeMillis())
            .apply()
    }

    fun loadCookies(storeId: String): Map<String, String> {
        val raw = prefs.getString("cookies_$storeId", null) ?: return emptyMap()
        return try {
            val json = JSONObject(raw)
            json.keys().asSequence().associateWith { json.optString(it) }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun hasSession(storeId: String): Boolean = loadCookies(storeId).isNotEmpty()

    fun clear(storeId: String) {
        prefs.edit().remove("cookies_$storeId").remove("saved_$storeId").apply()
    }
}
