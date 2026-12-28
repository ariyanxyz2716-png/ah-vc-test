package com.ah.vcam.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AppSettings(
    val theme: String = "SYSTEM",
    val speed: Float = 1f,
    val volume: Float = 1f,
    val loop: Boolean = false,
    val previewMode: String = "FIT",
)

private val Context.store by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    private val theme = stringPreferencesKey("theme")
    private val speed = floatPreferencesKey("speed")
    private val volume = floatPreferencesKey("volume")
    private val loop = booleanPreferencesKey("loop")
    private val preview = stringPreferencesKey("preview")

    val settings: Flow<AppSettings> = context.store.data.map {
        AppSettings(it[theme] ?: "SYSTEM", it[speed] ?: 1f, it[volume] ?: 1f, it[loop] ?: false, it[preview] ?: "FIT")
    }

    suspend fun save(s: AppSettings) {
        context.store.edit {
            it[theme] = s.theme; it[speed] = s.speed; it[volume] = s.volume; it[loop] = s.loop; it[preview] = s.previewMode
        }
    }
}
