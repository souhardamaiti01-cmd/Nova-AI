package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.novaDataStore by preferencesDataStore(name = "nova_preferences")

class PreferencesRepository(private val context: Context) {

    private val themeKey = stringPreferencesKey("theme_mode")
    private val defaultModeKey = stringPreferencesKey("default_model_mode")
    private val replyLanguageKey = stringPreferencesKey("reply_language")

    val preferencesFlow: Flow<UserPreferences> = context.novaDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = ThemeMode.fromRaw(prefs[themeKey]),
            defaultModelMode = ModelMode.fromRaw(prefs[defaultModeKey]),
            replyLanguage = ReplyLanguage.fromRaw(prefs[replyLanguageKey])
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.novaDataStore.edit { prefs -> prefs[themeKey] = mode.name }
    }

    suspend fun setDefaultModelMode(mode: ModelMode) {
        context.novaDataStore.edit { prefs -> prefs[defaultModeKey] = mode.name }
    }

    suspend fun setReplyLanguage(language: ReplyLanguage) {
        context.novaDataStore.edit { prefs -> prefs[replyLanguageKey] = language.name }
    }
}
