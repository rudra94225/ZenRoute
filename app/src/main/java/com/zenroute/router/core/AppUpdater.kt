package com.zenroute.router.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val notes: String,
    val apkName: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

data class DownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
}

object AppUpdater {

    suspend fun checkForUpdate(repoSlug: String, currentVersion: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            val cleanRepo = repoSlug.trim().trim('/')
            if (!cleanRepo.contains('/')) {
                return@withContext UpdateCheckResult.Error("Enter GitHub repo as owner/repo (e.g. rudra94225/ZenRoute)")
            }

            val endpoint = "https://api.github.com/repos/$cleanRepo/releases/latest"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ZenRoute-Android-Updater")
            }

            try {
                val code = conn.responseCode
                if (code == 404) {
                    return@withContext UpdateCheckResult.Error(
                        "No GitHub Release found for '$cleanRepo'. Create a release tag (e.g. v1.2.0) first."
                    )
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("GitHub API returned HTTP $code")
                }

                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = JSONObject(raw)
                val tag = root.optString("tag_name", "").trim()
                val latestVer = tag.removePrefix("v").removePrefix("V").trim()
                val title = root.optString("name", tag).ifBlank { tag }
                val notes = root.optString("body", "").trim()

                val assets = root.optJSONArray("assets")
                var chosenName = ""
                var chosenUrl = ""
                var chosenSize = 0L

                if (assets != null) {
                    // Priority 1: *release*signed*.apk, Priority 2: any non-debug *.apk, Priority 3: any *.apk
                    for (pass in 0..2) {
                        for (i in 0 until assets.length()) {
                            val a = assets.getJSONObject(i)
                            val name = a.optString("name", "")
                            val low = name.lowercase()
                            if (!low.endsWith(".apk")) continue
                            val matched = when (pass) {
                                0 -> low.contains("release") && low.contains("signed")
                                1 -> !low.contains("debug")
                                else -> true
                            }
                            if (matched) {
                                chosenName = name
                                chosenUrl = a.optString("browser_download_url", "")
                                chosenSize = a.optLong("size", 0L)
                                break
                            }
                        }
                        if (chosenUrl.isNotBlank()) break
                    }
                }

                if (chosenUrl.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Release $tag has no .apk asset attached.")
                }

                if (isNewerVersion(latestVer, currentVersion)) {
                    UpdateCheckResult.UpdateAvailable(
                        ReleaseInfo(
                            tagName = tag,
                            versionName = latestVer,
                            title = title,
                            notes = notes.ifBlank { "Bug fixes and improvements." },
                            apkName = chosenName,
                            downloadUrl = chosenUrl,
                            sizeBytes = chosenSize
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.message ?: "Update check failed")
            } finally {
                conn.disconnect()
            }
        }

    /**
     * High-speed 64KB-buffered streaming downloader supporting redirects, live speed, and cancellation.
     */
    suspend fun downloadApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean previous cached APKs
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }

            val targetFile = File(updatesDir, "ZenRoute-${release.versionName}.apk")
            val conn = openFollowingRedirects(release.downloadUrl)

            try {
                val code = conn.responseCode
                if (code !in 200..299) error("Download failed with HTTP $code")
                val total = if (conn.contentLengthLong > 0L) conn.contentLengthLong else release.sizeBytes

                val buffer = ByteArray(64 * 1024)
                var downloaded = 0L
                val startTime = System.currentTimeMillis()
                var lastReportMs = 0L

                BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 120L || (total > 0 && downloaded >= total)) {
                                val elapsedSec = ((now - startTime).coerceAtLeast(100L)) / 1000.0
                                val speed = (downloaded / elapsedSec).toLong()
                                onProgress(DownloadProgress(downloaded, total, speed))
                                lastReportMs = now
                            }
                        }
                        output.flush()
                    }
                }
                if (targetFile.length() == 0L) error("Downloaded APK file is empty")
                targetFile
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "ZenRoute-Android-Updater")
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) error("Redirect missing Location header")
                currentUrl = next
            } else {
                return conn
            }
        }
        error("Too many redirects while downloading APK")
    }

    /**
     * Launches Android's native Package Installer using FileProvider.
     * Returns false if user must first enable "Install unknown apps" permission (opens that exact Settings screen).
     */
    fun installApk(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }

    fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val cParts = current.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val len = maxOf(rParts.size, cParts.size)
        for (i in 0 until len) {
            val rv = rParts.getOrElse(i) { 0 }
            val cv = cParts.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }
}
