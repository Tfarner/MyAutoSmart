package com.twentyfourseven.myautosmart

import android.app.Application
import com.twentyfourseven.myautosmart.data.*
import kotlinx.coroutines.*

class MyAutoSmartApp : Application() {
    val db by lazy { AppDatabase.get(this) }
    val prefs by lazy { Prefs(this) }
    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ReferenceDataSeeder.seedIfNeeded(this@MyAutoSmartApp, db)
            } catch (e: Exception) {
                // Never fall back to demo or partial data: leave the DB as-is and log.
                android.util.Log.e("MyAutoSmart", "Reference data load failed", e)
            }
        }
    }
}
