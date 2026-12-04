package com.daejeontransit.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

class Settings(private val context: Context) {
    private val leadKey = intPreferencesKey("last_train_lead_minutes")

    /** 막차 몇 분 전에 알릴지 (10~60, 기본 30). 도보 시간은 따로 뺀다. */
    val lastTrainLeadMinutes: Flow<Int> = context.dataStore.data.map { it[leadKey] ?: DEFAULT_LEAD }

    suspend fun lastTrainLead(): Int = lastTrainLeadMinutes.first()

    suspend fun setLastTrainLead(minutes: Int) {
        context.dataStore.edit { it[leadKey] = minutes.coerceIn(10, 60) }
    }

    companion object {
        const val DEFAULT_LEAD = 30
    }
}
