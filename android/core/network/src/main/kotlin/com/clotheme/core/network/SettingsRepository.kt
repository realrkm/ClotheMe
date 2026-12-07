package com.clotheme.core.network

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore by preferencesDataStore(name = "clotheme_settings")

data class AppPreferences(
    val backendBaseUrl: String = DEFAULT_BACKEND_URL,
    val apiKey: String = "",
    val preferredProvider: String = "fal",
    val onboardingCompleted: Boolean = false,
    val autoDeleteCapturesAfterTryOn: Boolean = false,
    val darkModeOverride: String = "system", // system | light | dark
) {
    companion object {
        // Default points to Android emulator localhost alias; configurable in Settings for LAN / cloud HTTPS.
        const val DEFAULT_BACKEND_URL = "http://10.0.2.2:8000/"
    }
}

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val keyBaseUrl = stringPreferencesKey("backend_base_url")
    private val keyApiKey = stringPreferencesKey("api_key")
    private val keyProvider = stringPreferencesKey("preferred_provider")
    private val keyOnboarding = booleanPreferencesKey("onboarding_completed")
    private val keyAutoDelete = booleanPreferencesKey("auto_delete_captures")
    private val keyDarkMode = stringPreferencesKey("dark_mode_override")

    @Volatile
    var currentBaseUrl: String = AppPreferences.DEFAULT_BACKEND_URL
        private set

    @Volatile
    var currentApiKey: String = ""
        private set

    val preferencesFlow: Flow<AppPreferences> = context.settingsDataStore.data.map { prefs ->
        val url = normalizeBaseUrl(prefs[keyBaseUrl] ?: AppPreferences.DEFAULT_BACKEND_URL)
        val key = prefs[keyApiKey] ?: ""
        currentBaseUrl = url
        currentApiKey = key
        AppPreferences(
            backendBaseUrl = url,
            apiKey = key,
            preferredProvider = prefs[keyProvider] ?: "fal",
            onboardingCompleted = prefs[keyOnboarding] ?: false,
            autoDeleteCapturesAfterTryOn = prefs[keyAutoDelete] ?: false,
            darkModeOverride = prefs[keyDarkMode] ?: "system",
        )
    }

    suspend fun getSnapshot(): AppPreferences = preferencesFlow.first()

    suspend fun updateBackendConfig(baseUrl: String, apiKey: String, provider: String) {
        val normalized = normalizeBaseUrl(baseUrl)
        currentBaseUrl = normalized
        currentApiKey = apiKey.trim()
        context.settingsDataStore.edit { prefs ->
            prefs[keyBaseUrl] = normalized
            prefs[keyApiKey] = apiKey.trim()
            prefs[keyProvider] = provider.trim().ifBlank { "fal" }
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[keyOnboarding] = completed }
    }

    suspend fun setAutoDeleteCaptures(enabled: Boolean) {
        context.settingsDataStore.edit { it[keyAutoDelete] = enabled }
    }

    suspend fun setDarkModeOverride(mode: String) {
        context.settingsDataStore.edit { it[keyDarkMode] = mode }
    }

    companion object {
        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().ifBlank { AppPreferences.DEFAULT_BACKEND_URL }
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
        }
    }
}
