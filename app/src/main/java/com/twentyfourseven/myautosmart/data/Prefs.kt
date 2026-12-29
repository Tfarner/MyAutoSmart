package com.twentyfourseven.myautosmart.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

class Prefs(private val ctx: Context) {
    private val ACK = booleanPreferencesKey("safety_ack_v1")
    val safetyAcknowledged = ctx.dataStore.data.map { it[ACK] ?: false }
    suspend fun acknowledge() { ctx.dataStore.edit { it[ACK] = true } }
}
