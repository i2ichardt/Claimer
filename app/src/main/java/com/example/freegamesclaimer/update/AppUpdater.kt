package com.example.freegamesclaimer.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateOffer(val version: String, val downloadUrl: String)

object AppUpdater {
    fun findNewer(current: String): UpdateOffer? {
        val conn = URL("https://api.github.com/repos/i2ichardt/Claimer/releases?per_page=10").openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "FreeGamesClaimer")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("GitHub release lookup failed (HTTP ${conn.responseCode})")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val releases = JSONArray(text)
            for (i in 0 until releases.length()) {
                val release = releases.optJSONObject(i) ?: continue
                if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
                val tag = release.optString("tag_name").removePrefix("v")
                if (!isNewer(tag, current)) continue
                val assets = release.optJSONArray("assets") ?: continue
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", true) && url.startsWith("https://github.com/")) {
                        return UpdateOffer(tag, url)
                    }
                }
            }
            return null
        } finally { conn.disconnect() }
    }

    fun download(context: Context, url: String): File {
        val parsed = URL(url)
        require(parsed.protocol == "https" && parsed.host.equals("github.com", true)) { "Update must come from GitHub Releases" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "claimer-update.apk")
        val temp = File(dir, "claimer-update.apk.part")
        val conn = parsed.openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", "FreeGamesClaimer")
        conn.setRequestProperty("Accept", "application/octet-stream")
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("APK download failed (HTTP ${conn.responseCode})")
            val finalHost = conn.url.host.lowercase()
            require(finalHost == "github.com" || finalHost.endsWith(".githubusercontent.com")) { "Unexpected APK download host" }
            conn.inputStream.use { input -> temp.outputStream().use { output -> input.copyTo(output) } }
            require(temp.length() > 1024L) { "Downloaded APK is empty or incomplete" }
            if (file.exists()) file.delete()
            check(temp.renameTo(file)) { "Could not finalize downloaded APK" }
            return file
        } catch (e: Exception) {
            temp.delete()
            throw e
        } finally { conn.disconnect() }
    }

    fun install(context: Context, file: File) {
        verifySigningCertificate(context, file)
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settings)
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val install = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(install)
    }

    @Suppress("DEPRECATION")
    private fun verifySigningCertificate(context: Context, file: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName, flags)
        val candidate = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw IllegalStateException("Downloaded file is not a valid Android package")
        require(candidate.packageName == context.packageName) { "Downloaded APK belongs to a different app" }
        val installedSigners = signerBytes(installed)
        val candidateSigners = signerBytes(candidate)
        require(installedSigners.isNotEmpty() && installedSigners == candidateSigners) {
            "Update signing certificate does not match the installed app"
        }
    }

    @Suppress("DEPRECATION")
    private fun signerBytes(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return emptySet()
        return signatures.map { signature ->
            java.security.MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun isNewer(remote: String, current: String): Boolean {
        val a = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val b = current.split(".").map { it.toIntOrNull() ?: 0 }
        val count = maxOf(a.size, b.size)
        for (i in 0 until count) {
            val left = a.getOrElse(i) { 0 }
            val right = b.getOrElse(i) { 0 }
            if (left != right) return left > right
        }
        return false
    }
}
