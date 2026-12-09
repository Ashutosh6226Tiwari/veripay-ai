package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AppLanguage
import com.example.domain.ShieldMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.veriPayDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "veripay_preferences"
)

data class UserPreferences(
    val language: AppLanguage = AppLanguage.HINDI,
    val shieldMode: ShieldMode = ShieldMode.MERCHANT,
    val autoSpeakAlerts: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val SHIELD_MODE = stringPreferencesKey("shield_mode")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_alerts")
    }

    val preferencesFlow: Flow<UserPreferences> = context.veriPayDataStore.data.map { prefs ->
        val language = when (prefs[Keys.LANGUAGE]) {
            AppLanguage.ENGLISH.name -> AppLanguage.ENGLISH
            else -> AppLanguage.HINDI
        }
        val mode = when (prefs[Keys.SHIELD_MODE]) {
            ShieldMode.ELDERLY.name -> ShieldMode.ELDERLY
            else -> ShieldMode.MERCHANT
        }
        val autoSpeak = prefs[Keys.AUTO_SPEAK] ?: true
        UserPreferences(
            language = language,
            shieldMode = mode,
            autoSpeakAlerts = autoSpeak
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.veriPayDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setShieldMode(mode: ShieldMode) {
        context.veriPayDataStore.edit { it[Keys.SHIELD_MODE] = mode.name }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.veriPayDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }
}
