package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PlayerPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "vector_strike_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val CALLSIGN = stringPreferencesKey("callsign")
        val SENSITIVITY = floatPreferencesKey("sensitivity")
        val AUTO_FIRE = booleanPreferencesKey("auto_fire")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val TOTAL_KILLS = intPreferencesKey("total_kills")
        val TOTAL_MATCHES = intPreferencesKey("total_matches")
        val TOTAL_WINS = intPreferencesKey("total_wins")
    }

    val preferences: Flow<PlayerPreferences> = context.dataStore.data.map { prefs ->
        PlayerPreferences(
            callsign = prefs[Keys.CALLSIGN] ?: "STRIKER",
            sensitivity = prefs[Keys.SENSITIVITY] ?: 1.0f,
            autoFire = prefs[Keys.AUTO_FIRE] ?: false,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            totalKills = prefs[Keys.TOTAL_KILLS] ?: 0,
            totalMatches = prefs[Keys.TOTAL_MATCHES] ?: 0,
            totalWins = prefs[Keys.TOTAL_WINS] ?: 0
        )
    }

    suspend fun updateSettings(
        callsign: String,
        sensitivity: Float,
        autoFire: Boolean,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean
    ) {
        val cleanCallsign = callsign.trim().uppercase().take(12).ifEmpty { "STRIKER" }
        context.dataStore.edit { prefs ->
            prefs[Keys.CALLSIGN] = cleanCallsign
            prefs[Keys.SENSITIVITY] = sensitivity.coerceIn(0.4f, 2.5f)
            prefs[Keys.AUTO_FIRE] = autoFire
            prefs[Keys.SOUND_ENABLED] = soundEnabled
            prefs[Keys.HAPTICS_ENABLED] = hapticsEnabled
        }
    }

    suspend fun recordMatchResult(killsAdded: Int, won: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOTAL_KILLS] = (prefs[Keys.TOTAL_KILLS] ?: 0) + killsAdded
            prefs[Keys.TOTAL_MATCHES] = (prefs[Keys.TOTAL_MATCHES] ?: 0) + 1
            if (won) {
                prefs[Keys.TOTAL_WINS] = (prefs[Keys.TOTAL_WINS] ?: 0) + 1
            }
        }
    }
}
