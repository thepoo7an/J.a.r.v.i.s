package com.jarvis.assistant.platform.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.jarvis.assistant.core.datastore.JarvisPreferences
import com.jarvis.assistant.core.domain.SemVerComparator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** A GitHub release that carries an installable APK asset. */
data class ReleaseInfo(
    val tag: String,
    val name: String,
    val publishedAt: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
)

sealed class UpdateCheckResult {
    /** Local version is equal or newer (or no newer public release exists). */
    object UpToDate : UpdateCheckResult()
    data class Available(val release: ReleaseInfo) : UpdateCheckResult()
    /** Network/API/parse failure — NEVER reported as up to date. */
    data class Unavailable(val reason: String) : UpdateCheckResult()
}

/**
 * In-app update check against the project's PUBLIC GitHub Releases.
 * Read-only, anonymous (no token, no device identifiers, no telemetry):
 *   GET api.github.com/repos/thepoo7an/J.a.r.v.i.s/releases/latest
 * Downloading an APK never installs it silently — the system package installer
 * always asks the user. No data leaves the device beyond this single GET.
 */
@Singleton
class AppUpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: JarvisPreferences,
) {

    fun currentVersionName(): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            ?: "0.0.0"

    suspend fun checkLatest(): UpdateCheckResult {
        val connection = openGet(RELEASES_LATEST_URL, extraHeaders = mapOf("Accept" to "application/vnd.github+json"))
        return try {
            val code = connection.responseCode
            val body = readBody(connection)
            if (code != 200) {
                return UpdateCheckResult.Unavailable("HTTP $code from GitHub Releases: ${body.take(140)}")
            }
            val root = runCatching { JSONObject(body) }.getOrElse {
                return UpdateCheckResult.Unavailable("Invalid JSON from GitHub Releases")
            }
            val tag = root.optString("tag_name").trim()
            if (tag.isEmpty()) return UpdateCheckResult.Unavailable("Release has no tag_name")
            val assets = root.optJSONArray("assets")
            var apkUrl = ""
            var apkSize = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }
            if (apkUrl.isEmpty()) return UpdateCheckResult.Unavailable("Latest release has no APK asset")
            val info = ReleaseInfo(
                tag = tag,
                name = root.optString("name").ifBlank { tag },
                publishedAt = root.optString("published_at"),
                apkUrl = apkUrl,
                apkSizeBytes = apkSize,
            )
            if (SemVerComparator.isNewer(tag, currentVersionName())) {
                UpdateCheckResult.Available(info)
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (e: SocketTimeoutException) {
            UpdateCheckResult.Unavailable("GitHub timed out")
        } catch (e: IOException) {
            UpdateCheckResult.Unavailable("Network error: ${e.message}")
        } finally {
            connection.disconnect()
        }
    }

    /** Streams the release APK into cacheDir/updates/. Reports progress as 0f..1f, or null when length unknown. */
    suspend fun downloadUpdate(info: ReleaseInfo, onProgress: suspend (Float?) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeTag = info.tag.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = File(dir, "JarvisAndroid-$safeTag-debug.apk")

        var url = info.apkUrl
        var connection: HttpURLConnection? = null
        repeat(MAX_REDIRECTS) { _ ->
            connection = openGet(url)
            val code = try {
                connection.responseCode
            } catch (e: IOException) {
                connection.disconnect()
                throw IOException("Download failed: ${e.message}", e)
            }
            if (code in 301..303 || code == 307 || code == 308) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) throw IOException("Redirect without Location header")
                url = location
                return@repeat
            }
            if (code != 200) {
                val body = readBody(connection)
                connection.disconnect()
                throw IOException("HTTP $code while downloading: ${body.take(140)}")
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) {
                            val percent = ((written * 100) / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent / 100f)
                            }
                        } else {
                            onProgress(null)
                        }
                        if (written > MAX_APK_BYTES) {
                            runCatching { dest.delete() }
                            throw IOException("APK exceeds ${MAX_APK_BYTES / 1_048_576} MB safety cap")
                        }
                    }
                }
            }
            connection.disconnect()
            return dest
        }
        throw IOException("Too many redirects (>$MAX_REDIRECTS) while downloading")
    }

    fun installIntent(apk: File): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk),
                "application/vnd.android.package-archive",
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    private fun openGet(url: String, extraHeaders: Map<String, String> = emptyMap()): HttpURLConnection {
        val connection = (URL(url).openConnection() as HttpURLConnection)
        connection.requestMethod = "GET"
        connection.instanceFollowRedirects = false // handled manually so the asset→objects redirect is explicit
        connection.connectTimeout = 10_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "JarvisAndroid/update-check")
        connection.setRequestProperty("Accept", "*/*")
        for ((k, v) in extraHeaders) connection.setRequestProperty(k, v)
        return connection
    }

    private fun readBody(connection: HttpURLConnection): String {
        val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    }

    private companion object {
        const val RELEASES_LATEST_URL = "https://api.github.com/repos/thepoo7an/J.a.r.v.i.s/releases/latest"
        const val MAX_REDIRECTS = 5
        const val MAX_APK_BYTES = 250L * 1_048_576L
    }
}
