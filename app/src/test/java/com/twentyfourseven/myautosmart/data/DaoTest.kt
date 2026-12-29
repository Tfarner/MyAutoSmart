package com.twentyfourseven.myautosmart.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class DaoTest {
    private lateinit var db: AppDatabase; private lateinit var dao: AutoDao
    @Before fun setup() { db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).allowMainThreadQueries().build(); dao = db.dao() }
    @After fun teardown() = db.close()

    @Test fun demoSeedIsUnverifiedAndLabeled() = runTest {
        DemoSeeder.seedIfEmpty(dao); DemoSeeder.seedIfEmpty(dao)
        assertEquals(1, dao.vehicleCount())
        val v = dao.searchVehicles("", null).first().single(); assertTrue(v.isDemo)
        val m = dao.modulesFor(v.id).first().single()
        val pins = dao.pinsFor(m.id).first()
        assertEquals(PinFunction.entries.size, pins.size)
        assertTrue(pins.all { it.source.verificationStatus == VerificationStatus.UNVERIFIED && it.source.sourceName == DemoSeeder.DEMO_SOURCE_NAME })
        assertTrue(dao.keyBlanksFor(v.id).first().all { it.source.verificationStatus == VerificationStatus.UNVERIFIED })
        assertTrue(dao.proceduresFor(v.id).first().all { it.source.verificationStatus == VerificationStatus.UNVERIFIED })
    }

    @Test fun searchByYear() = runTest {
        dao.insertVehicle(Vehicle(make = "A", model = "X", yearFrom = 2005, yearTo = 2010))
        assertEquals(1, dao.searchVehicles("a", 2007).first().size)
        assertEquals(0, dao.searchVehicles("a", 2011).first().size)
    }

    @Test(expected = SQLiteConstraintException::class) fun pinWithoutSourceRejected() = runTest {
        val v = dao.insertVehicle(Vehicle(make = "A", model = "X", yearFrom = 1, yearTo = 2))
        val m = dao.insertModule(Module(vehicleId = v, type = "ECU", partNumbers = "", locationNotes = ""))
        dao.insertPin(Pin(moduleId = m, connector = "A", pinNumber = "1", function = PinFunction.GROUND, wireColor = "", notes = "", sourceId = 999))
    }
}
