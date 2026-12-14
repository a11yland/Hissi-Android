package com.a11yland.hissi.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.nearbyWidgetDataStore by preferencesDataStore(name = "nearby-widget")

// The clock of the nearby widget's expiry (FR19c, StatusExpiry.applyNearby):
// when its status request last got an answer. Nearby rows carry no check
// time per elevator, so this one time stands for all of them.
class NearbyWidgetRepository(private val context: Context) {
    private val key = longPreferencesKey("lastStatusRequestEpochMillis")

    suspend fun lastStatusRequest(): Long? = context.nearbyWidgetDataStore.data.first()[key]

    suspend fun markStatusRequest(epochMillis: Long) {
        context.nearbyWidgetDataStore.edit { it[key] = epochMillis }
    }
}
