package com.kioskremote.bthid.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

data class AppSettings(
    /** 觸控板靈敏度倍率。 */
    val sensitivity: Float = DEFAULT_SENSITIVITY,
    /** true = 傳統捲動方向（手指往上 → 畫面往上捲）。預設為手機式自然捲動。 */
    val reverseScroll: Boolean = false,
    /** 上次成功連線的電腦藍牙位址，用於自動重連。 */
    val lastHostAddress: String? = null,
) {
    companion object {
        const val DEFAULT_SENSITIVITY = 1.5f
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val SENSITIVITY = floatPreferencesKey("sensitivity")
        val REVERSE_SCROLL = booleanPreferencesKey("reverse_scroll")
        val LAST_HOST = stringPreferencesKey("last_host")
    }

    val settings: Flow<AppSettings> = context.settingsStore.data.map { p ->
        AppSettings(
            sensitivity = p[Keys.SENSITIVITY] ?: AppSettings.DEFAULT_SENSITIVITY,
            reverseScroll = p[Keys.REVERSE_SCROLL] ?: false,
            lastHostAddress = p[Keys.LAST_HOST],
        )
    }

    suspend fun lastHostAddress(): String? = settings.first().lastHostAddress

    suspend fun setSensitivity(value: Float) {
        context.settingsStore.edit { it[Keys.SENSITIVITY] = value }
    }

    suspend fun setReverseScroll(value: Boolean) {
        context.settingsStore.edit { it[Keys.REVERSE_SCROLL] = value }
    }

    suspend fun setLastHost(address: String) {
        context.settingsStore.edit { it[Keys.LAST_HOST] = address }
    }
}
