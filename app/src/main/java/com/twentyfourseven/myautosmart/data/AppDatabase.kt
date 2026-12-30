package com.twentyfourseven.myautosmart.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter fun fromStatus(s: VerificationStatus) = s.name
    @TypeConverter fun toStatus(s: String) = VerificationStatus.valueOf(s)
    @TypeConverter fun fromFn(f: PinFunction) = f.name
    @TypeConverter fun toFn(s: String) = PinFunction.valueOf(s)
}

@Database(
    entities = [Source::class, Vehicle::class, Module::class, Pin::class, KeyBlank::class, Procedure::class, DatasetMeta::class, JobRecord::class],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AutoDao
    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        /** Adds per-fact verification columns and dataset version tracking. Reference rows are reloaded by the seeder. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sources ADD COLUMN verificationCount INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE pins ADD COLUMN verificationCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE pins ADD COLUMN verificationStatus TEXT NOT NULL DEFAULT 'UNVERIFIED'")
                db.execSQL("ALTER TABLE pins ADD COLUMN sourceUrls TEXT")
                db.execSQL("ALTER TABLE key_blanks ADD COLUMN fccId TEXT")
                db.execSQL("ALTER TABLE key_blanks ADD COLUMN oemPartNumbers TEXT")
                db.execSQL("ALTER TABLE key_blanks ADD COLUMN immobilizerSystem TEXT")
                db.execSQL("ALTER TABLE key_blanks ADD COLUMN verificationCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE key_blanks ADD COLUMN verificationStatus TEXT NOT NULL DEFAULT 'UNVERIFIED'")
                db.execSQL("ALTER TABLE key_blanks ADD COLUMN fieldVerificationJson TEXT")
                db.execSQL("ALTER TABLE procedures ADD COLUMN verificationCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE procedures ADD COLUMN verificationStatus TEXT NOT NULL DEFAULT 'UNVERIFIED'")
                db.execSQL("ALTER TABLE procedures ADD COLUMN sourceUrls TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS `dataset_meta` (`id` INTEGER NOT NULL, `datasetVersion` INTEGER NOT NULL, `contentHash` TEXT NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        /** v4: customer/job records (local only). Independent table; reference reseeds never touch it. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `jobs` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `customerName` TEXT NOT NULL, " +
                    "`phone` TEXT NOT NULL, `dateEpochDay` INTEGER NOT NULL, `vin` TEXT NOT NULL, " +
                    "`vehicle` TEXT NOT NULL, `ecuLabel` TEXT NOT NULL, `jobType` TEXT NOT NULL, " +
                    "`keysProgrammed` INTEGER NOT NULL, `keyType` TEXT NOT NULL, `keyCutCode` TEXT NOT NULL, " +
                    "`radioCode` TEXT NOT NULL, `paidCents` INTEGER NOT NULL, `oweCents` INTEGER NOT NULL, " +
                    "`paymentType` TEXT NOT NULL, `address` TEXT NOT NULL, `latitude` REAL, `longitude` REAL, " +
                    "`photoRefs` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, " +
                    "`updatedAtMs` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_jobs_dateEpochDay` ON `jobs` (`dateEpochDay`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_jobs_vin` ON `jobs` (`vin`)")
            }
        }

        fun get(ctx: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(ctx.applicationContext, AppDatabase::class.java, "myautosmart.db")
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                // v1 held only scaffold demo data; recreating that file is safe. v2 upgrades through MIGRATION_2_3.
                .fallbackToDestructiveMigrationFrom(1)
                .build().also { INSTANCE = it }
        }
    }
}
