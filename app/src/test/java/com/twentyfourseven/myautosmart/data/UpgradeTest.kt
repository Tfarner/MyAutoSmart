package com.twentyfourseven.myautosmart.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class UpgradeTest {
    @Test fun version2DatabaseUpgradesAndLoadsNewDataset() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(ctx.cacheDir, "upgrade-v2.db")
        dbFile.delete()
        File(dbFile.path + "-shm").delete()
        File(dbFile.path + "-wal").delete()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbFile.absolutePath)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `sources` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceName` TEXT NOT NULL, `sourceUrl` TEXT, `verifiedBy` TEXT, `verifiedDate` TEXT, `verificationStatus` TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `vehicles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `make` TEXT NOT NULL, `model` TEXT NOT NULL, `yearFrom` INTEGER NOT NULL, `yearTo` INTEGER NOT NULL, `isDemo` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `modules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `type` TEXT NOT NULL, `partNumbers` TEXT NOT NULL, `locationNotes` TEXT NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `pins` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `moduleId` INTEGER NOT NULL, `connector` TEXT NOT NULL, `pinNumber` TEXT NOT NULL, `function` TEXT NOT NULL, `wireColor` TEXT NOT NULL, `notes` TEXT NOT NULL, `sourceId` INTEGER NOT NULL, FOREIGN KEY(`moduleId`) REFERENCES `modules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`sourceId`) REFERENCES `sources`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `key_blanks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `blankKeyway` TEXT NOT NULL, `transponderChip` TEXT NOT NULL, `remoteFreq` TEXT NOT NULL, `sourceId` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`sourceId`) REFERENCES `sources`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `procedures` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `title` TEXT NOT NULL, `steps` TEXT NOT NULL, `toolsRequired` TEXT NOT NULL, `sourceId` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`sourceId`) REFERENCES `sources`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_modules_vehicleId` ON `modules` (`vehicleId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pins_moduleId` ON `pins` (`moduleId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pins_sourceId` ON `pins` (`sourceId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_key_blanks_vehicleId` ON `key_blanks` (`vehicleId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_key_blanks_sourceId` ON `key_blanks` (`sourceId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_procedures_vehicleId` ON `procedures` (`vehicleId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_procedures_sourceId` ON `procedures` (`sourceId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                        db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '929521e7d3f6a8c622f28773683b577b')")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                }).build()
        )
        helper.writableDatabase.use { sqlite ->
            sqlite.execSQL("INSERT INTO sources (sourceName, sourceUrl, verifiedBy, verifiedDate, verificationStatus) VALUES ('Old source', 'https://example.com/old', 'tester', '2026-12-28', 'SINGLE_SOURCE')")
            sqlite.execSQL("INSERT INTO vehicles (make, model, yearFrom, yearTo, isDemo) VALUES ('OldMake', 'OldModel', 2010, 2012, 0)")
            sqlite.execSQL("INSERT INTO key_blanks (vehicleId, blankKeyway, transponderChip, remoteFreq, sourceId) VALUES (1, 'OLD', 'OLD', 'OLD', 1)")
        }
        helper.close()

        val db = Room.databaseBuilder(ctx, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.dao()
            assertEquals(1, dao.vehicleCount())
            assertEquals("OldMake", dao.searchVehicles("", null).first().single().make)
            val summary = ReferenceDataSeeder.seedIfNeeded(ctx, db)
            assertNotNull(summary)
            val vehicles = dao.searchVehicles("", null).first()
            assertTrue(vehicles.none { it.make == "OldMake" })
            assertTrue(vehicles.size > 1)
            assertTrue(dao.allPins().all { it.verificationCount >= 2 })
            assertNotNull(dao.datasetMeta())
        } finally {
            db.close()
        }
    }
}
