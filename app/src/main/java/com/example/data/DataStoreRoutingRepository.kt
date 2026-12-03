package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.RoutingPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.micLockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "miclock_routing_prefs",
)

class DataStoreRoutingRepository(
    private val context: Context,
) : RoutingPreferencesRepository {

    override val isForcePhoneMicEnabled: Flow<Boolean> =
        context.micLockDataStore.data.map { prefs ->
            prefs[KEY_FORCE_PHONE_MIC_ENABLED] ?: false
        }

    override suspend fun setForcePhoneMicEnabled(enabled: Boolean) {
        context.micLockDataStore.edit { prefs ->
            prefs[KEY_FORCE_PHONE_MIC_ENABLED] = enabled
        }
    }

    companion object {
        private val KEY_FORCE_PHONE_MIC_ENABLED = booleanPreferencesKey("force_phone_mic_enabled")
    }
}
