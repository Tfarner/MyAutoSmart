package com.twentyfourseven.myautosmart.data

import android.content.Context
import androidx.room.*

class Converters {
    @TypeConverter fun fromStatus(s: VerificationStatus) = s.name
    @TypeConverter fun toStatus(s: String) = VerificationStatus.valueOf(s)
    @TypeConverter fun fromFn(f: PinFunction) = f.name
    @TypeConverter fun toFn(s: String) = PinFunction.valueOf(s)
}

@Database(entities = [Source::class, Vehicle::class, Module::class, Pin::class, KeyBlank::class, Procedure::class], version = 2, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AutoDao
    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(ctx: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(ctx.applicationContext, AppDatabase::class.java, "myautosmart.db")
                // v1 held only scaffold demo data and the schema is unchanged, so recreating the file on
                // upgrade is safe; the reference dataset is then loaded from assets by ReferenceDataSeeder.
                .fallbackToDestructiveMigration()
                .build().also { INSTANCE = it }
        }
    }
}
