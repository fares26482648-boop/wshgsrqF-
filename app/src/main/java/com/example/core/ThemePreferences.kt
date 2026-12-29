package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appDataStore by preferencesDataStore(name = "fb_ai_manager_prefs")

class ThemePreferences(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("dark_mode")
    private val arabicRtlKey = booleanPreferencesKey("arabic_rtl")
    private val pendingOauthStateKey = stringPreferencesKey("pending_oauth_state")

    val darkModeFlow: Flow<Boolean> = context.appDataStore.data.map { it[darkModeKey] ?: false }
    val arabicRtlFlow: Flow<Boolean> = context.appDataStore.data.map { it[arabicRtlKey] ?: true }
    val pendingOauthStateFlow: Flow<String> = context.appDataStore.data.map { it[pendingOauthStateKey] ?: "" }

    suspend fun setDarkMode(enabled: Boolean) {
        context.appDataStore.edit { it[darkModeKey] = enabled }
    }

    suspend fun setArabicRtl(enabled: Boolean) {
        context.appDataStore.edit { it[arabicRtlKey] = enabled }
    }

    suspend fun setPendingOauthState(state: String) {
        context.appDataStore.edit { it[pendingOauthStateKey] = state }
    }
}
