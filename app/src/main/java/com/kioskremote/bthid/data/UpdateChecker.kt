package com.kioskremote.bthid.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateStatus {
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    /** 沒有網路、尚未發布任何版本，或儲存庫不是公開的。 */
    data object Unavailable : UpdateStatus
    data class Available(val version: String, val url: String) : UpdateStatus
}

@Serializable
private data class Release(
    @SerialName("tag_name") val tag: String,
    val assets: List<Asset> = emptyList(),
)

@Serializable
private data class Asset(
    val name: String,
    @SerialName("browser_download_url") val url: String,
)

/** 到 GitHub Releases 查最新版本。只在開啟設定時查詢，不帶任何個人資料。 */
object UpdateChecker {
    private const val REPO = "link7311/bt-kiosk-remote"
    private const val TIMEOUT_MS = 8_000
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(current: String): UpdateStatus = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching UpdateStatus.Unavailable
                evaluate(connection.inputStream.bufferedReader().use { it.readText() }, current)
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(UpdateStatus.Unavailable)
    }

    internal fun evaluate(body: String, current: String): UpdateStatus {
        val release = runCatching { json.decodeFromString<Release>(body) }.getOrNull() ?: return UpdateStatus.Unavailable
        val latest = parse(release.tag) ?: return UpdateStatus.Unavailable
        val installed = parse(current) ?: return UpdateStatus.Unavailable
        if (!isNewer(latest, installed)) return UpdateStatus.UpToDate
        // 只接受本專案自己的 APK 下載網址
        val apk = release.assets.firstOrNull {
            it.name.endsWith(".apk") && it.url.startsWith("https://github.com/$REPO/releases/download/")
        } ?: return UpdateStatus.Unavailable
        return UpdateStatus.Available(latest.joinToString("."), apk.url)
    }

    private fun parse(version: String): List<Int>? =
        version.trim().removePrefix("v").removePrefix("V").split(".")
            .map { it.toIntOrNull() ?: return null }

    private fun isNewer(a: List<Int>, b: List<Int>): Boolean {
        for (i in 0 until maxOf(a.size, b.size)) {
            val diff = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (diff != 0) return diff > 0
        }
        return false
    }
}
