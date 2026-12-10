package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AnalysisEngineMode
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
    val autoSpeakAlerts: Boolean = true,
    val engineMode: AnalysisEngineMode = AnalysisEngineMode.HYBRID_ML_GEMINI,
    val fastApiBaseUrl: String = DEFAULT_FASTAPI_URL
) {
    companion object {
        const val DEFAULT_FASTAPI_URL = "http://10.0.2.2:8000"
    }
}

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val SHIELD_MODE = stringPreferencesKey("shield_mode")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_alerts")
        val ENGINE_MODE = stringPreferencesKey("analysis_engine_mode")
        val FASTAPI_BASE_URL = stringPreferencesKey("fastapi_base_url")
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
        val engineMode = when (prefs[Keys.ENGINE_MODE]) {
            AnalysisEngineMode.LOCAL_ML_ONLY.name -> AnalysisEngineMode.LOCAL_ML_ONLY
            AnalysisEngineMode.FASTAPI_SERVER.name -> AnalysisEngineMode.FASTAPI_SERVER
            else -> AnalysisEngineMode.HYBRID_ML_GEMINI
        }
        val baseUrl = prefs[Keys.FASTAPI_BASE_URL]
            ?.trim()
            ?.ifBlank { UserPreferences.DEFAULT_FASTAPI_URL }
            ?: UserPreferences.DEFAULT_FASTAPI_URL

        UserPreferences(
            language = language,
            shieldMode = mode,
            autoSpeakAlerts = autoSpeak,
            engineMode = engineMode,
            fastApiBaseUrl = baseUrl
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

    suspend fun setEngineMode(mode: AnalysisEngineMode) {
        context.veriPayDataStore.edit { it[Keys.ENGINE_MODE] = mode.name }
    }

    suspend fun setFastApiBaseUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        context.veriPayDataStore.edit {
            it[Keys.FASTAPI_BASE_URL] = cleaned.ifBlank { UserPreferences.DEFAULT_FASTAPI_URL }
        }
    }
}
