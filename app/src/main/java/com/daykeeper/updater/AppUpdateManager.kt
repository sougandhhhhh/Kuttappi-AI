package com.daykeeper.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.daykeeper.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkFileName: String
)

object AppUpdateManager {
    private const val REPO_OWNER = "sougandhhhhh"
    private const val REPO_NAME = "Kuttappi-AI"
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Checks GitHub Releases for a newer APK than [BuildConfig.VERSION_NAME].
     * Returns null if already up to date, no release exists yet, or offline.
     */
    suspend fun checkForUpdate(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Kuttappi-AI-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val root = json.parseToJsonElement(body).jsonObject

                val tagName = root["tag_name"]?.jsonPrimitive?.content ?: return@withContext null
                val releaseName = root["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: tagName
                val releaseNotes = root["body"]?.jsonPrimitive?.content.orEmpty().trim()
                val assets = root["assets"]?.jsonArray ?: return@withContext null

                val apkAsset = assets
                    .mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                    .firstOrNull { asset ->
                        val name = asset["name"]?.jsonPrimitive?.content.orEmpty()
                        name.endsWith(".apk", ignoreCase = true)
                    } ?: return@withContext null

                val downloadUrl = apkAsset["browser_download_url"]?.jsonPrimitive?.content
                    ?: return@withContext null
                val fileName = apkAsset["name"]?.jsonPrimitive?.content ?: "Kuttappi-AI-update.apk"

                if (isNewerVersion(remote = tagName, current = BuildConfig.VERSION_NAME)) {
                    AppUpdateInfo(
                        versionName = tagName.trimStart('v', 'V'),
                        title = releaseName,
                        releaseNotes = releaseNotes,
                        apkUrl = downloadUrl,
                        apkFileName = fileName
                    )
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    /**
     * Compares two semantic version strings (ignoring leading 'v' and suffixes like '-debug').
     */
    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = parseVersionParts(remote)
        val cParts = parseVersionParts(current)
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore(' ')
        return cleaned.split('.').map { it.toIntOrNull() ?: 0 }
    }

    /**
     * Downloads the APK to app-specific external Downloads folder and reports progress (0..1f).
     */
    suspend fun downloadApk(
        context: Context,
        update: AppUpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.cacheDir, "updates")
            if (!dir.exists()) dir.mkdirs()

            // Remove stale APK downloads
            dir.listFiles()?.filter { it.name.endsWith(".apk", ignoreCase = true) }?.forEach {
                runCatching { it.delete() }
            }

            val outFile = File(dir, update.apkFileName)
            val request = Request.Builder()
                .url(update.apkUrl)
                .header("User-Agent", "Kuttappi-AI-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: error("Empty download response")
                val totalBytes = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                withContext(Dispatchers.Main) {
                                    onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, 1f))
                                }
                            }
                        }
                        output.flush()
                    }
                }
            }
            outFile
        }.onFailure { err ->
            if (err is CancellationException) {
                runCatching {
                    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                        ?: File(context.cacheDir, "updates")
                    File(dir, update.apkFileName).delete()
                }
                throw err
            }
        }
    }

    /**
     * Launches Android's package installer for [apkFile], or opens the permission screen
     * if "Install unknown apps" is not yet enabled for Kuttappi AI.
     * Returns true if the installer was launched, false if permission settings were opened.
     */
    fun installApk(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}
