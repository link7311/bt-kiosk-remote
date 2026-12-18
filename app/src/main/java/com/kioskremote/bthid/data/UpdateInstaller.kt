package com.kioskremote.bthid.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 下載新版 APK 並開啟系統安裝畫面。簽章不符時由 Android 拒絕安裝。 */
class UpdateInstaller(private val context: Context) {

    /** @param onProgress 0–100，在背景執行緒呼叫 */
    suspend fun downloadAndInstall(update: UpdateStatus.Available, onProgress: (Int) -> Unit) {
        val apk = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
            val file = File(dir, "update.apk")
            val connection = URL(update.url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
                val total = connection.contentLengthLong
                var done = 0L
                connection.inputStream.use { source ->
                    file.outputStream().use { sink ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val n = source.read(buffer)
                            if (n < 0) break
                            sink.write(buffer, 0, n)
                            done += n
                            if (total > 0) onProgress((done * 100 / total).toInt())
                        }
                    }
                }
                if (total > 0 && done != total) throw IOException("incomplete download")
            } finally {
                connection.disconnect()
            }
            file
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private companion object {
        const val TIMEOUT_MS = 15_000
    }
}
