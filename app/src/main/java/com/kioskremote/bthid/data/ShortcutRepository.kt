package com.kioskremote.bthid.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kioskremote.bthid.data.model.ShortcutData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.shortcutStore by preferencesDataStore(name = "shortcuts")

/** 快捷按鈕設定，以 JSON 存在手機本機。 */
class ShortcutRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val data: Flow<ShortcutData> = context.shortcutStore.data
        .map { decode(it[DATA]) ?: ShortcutData.default() }
        .distinctUntilChanged()

    suspend fun update(change: (ShortcutData) -> ShortcutData) {
        context.shortcutStore.edit { p ->
            val raw = p[DATA]
            val current = decode(raw)
            // 讀不懂舊資料時先留一份備份，避免直接被預設值蓋掉
            if (raw != null && current == null) p[BACKUP] = raw
            p[DATA] = json.encodeToString(ShortcutData.serializer(), change(current ?: ShortcutData.default()))
        }
    }

    private fun decode(raw: String?): ShortcutData? {
        if (raw == null) return null
        return runCatching { json.decodeFromString(ShortcutData.serializer(), raw) }
            .onFailure { Log.w("ShortcutRepository", "無法讀取快捷設定", it) }
            .getOrNull()
            ?.takeIf { it.profiles.isNotEmpty() }
    }

    private companion object {
        val DATA = stringPreferencesKey("data")
        val BACKUP = stringPreferencesKey("data_backup")
    }
}
