package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "meter_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val BUSINESS_NAME = stringPreferencesKey("business_name")
        val COLLECTOR_PHONE = stringPreferencesKey("collector_phone")
        val DEFAULT_RATE = doublePreferencesKey("default_rate_per_kwh")
        val DEFAULT_FIXED_FEE = doublePreferencesKey("default_fixed_fee")
        val CURRENCY = stringPreferencesKey("currency")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SYSTEM)
        AppSettings(
            businessName = prefs[Keys.BUSINESS_NAME] ?: "خدمات قراءة الكهرباء",
            collectorPhone = prefs[Keys.COLLECTOR_PHONE] ?: "",
            defaultRatePerKwh = prefs[Keys.DEFAULT_RATE] ?: 0.50,
            defaultFixedFee = prefs[Keys.DEFAULT_FIXED_FEE] ?: 0.0,
            currency = prefs[Keys.CURRENCY] ?: "ر.س",
            themeMode = theme
        )
    }

    suspend fun updateSettings(settings: AppSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.BUSINESS_NAME] = settings.businessName.trim().ifEmpty { "خدمات قراءة الكهرباء" }
            prefs[Keys.COLLECTOR_PHONE] = settings.collectorPhone.trim()
            prefs[Keys.DEFAULT_RATE] = settings.defaultRatePerKwh.coerceAtLeast(0.0)
            prefs[Keys.DEFAULT_FIXED_FEE] = settings.defaultFixedFee.coerceAtLeast(0.0)
            prefs[Keys.CURRENCY] = settings.currency.trim().ifEmpty { "ر.س" }
            prefs[Keys.THEME_MODE] = settings.themeMode.name
        }
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }
}
