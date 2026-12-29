package com.twentyfourseven.myautosmart.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class ReferenceDataTest {
    private lateinit var ctx: Context
    private lateinit var db: AppDatabase
    private lateinit var dao: AutoDao

    @Before fun setup() {
        ctx = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        dao = db.dao()
    }
    @After fun teardown() = db.close()

    private fun seed() = runBlocking { ReferenceDataSeeder.seedIfNeeded(ctx, db) }

    @Test fun assetParsesAndLoadsIntoRoom() = runBlocking {
        val root = ReferenceDataSeeder.parse(ReferenceDataSeeder.readAsset(ctx))
        assertEquals(2, root.getInt("datasetVersion"))
        val summary = seed()
        assertNotNull(summary)
        assertEquals(root.getJSONArray("vehicles").length(), dao.vehicleCount())
        assertTrue(dao.vehicleCount() >= 12)
        assertTrue(dao.pinCount() > 0)
        assertTrue(dao.keyBlankCount() > 0)
        assertTrue(dao.procedureCount() > 0)
        // idempotent
        assertNull(seed())
        assertEquals(root.getJSONArray("vehicles").length(), dao.vehicleCount())
    }

    @Test fun everyRowHasRealSourceAndNothingIsUnverified() = runBlocking {
        seed()
        assertEquals(0, dao.pinsWithoutSource())
        assertEquals(0, dao.keyBlanksWithoutSource())
        assertEquals(0, dao.proceduresWithoutSource())
        val sources = dao.allSources()
        assertTrue(sources.isNotEmpty())
        for (s in sources) {
            assertTrue("empty name", s.sourceName.isNotBlank())
            val urls = (s.sourceUrl ?: "").split("|").map { it.trim() }.filter { it.isNotEmpty() }
            assertTrue("no URL for " + s.sourceName, urls.isNotEmpty())
            assertTrue("bad URL for " + s.sourceName, urls.all { it.startsWith("http://") || it.startsWith("https://") })
            assertNotEquals("UNVERIFIED source " + s.sourceName, VerificationStatus.UNVERIFIED, s.verificationStatus)
            if (s.verificationStatus == VerificationStatus.CROSS_VERIFIED) assertTrue("cross-verified with <2 URLs: " + s.sourceName, urls.size >= 2)
            assertEquals("2026-12-28", s.verifiedDate)
            assertTrue(s.verifiedBy!!.contains("locksmith bench sign-off"))
            assertFalse(s.sourceName.contains("DEMO"))
        }
        // every pin/key/procedure resolves to a source through the UI relations
        for (v in dao.searchVehicles("", null).first()) {
            assertFalse(v.isDemo)
            assertFalse(v.make.contains("DEMO"))
            dao.keyBlanksFor(v.id).first().forEach { assertNotNull(it.source) }
            dao.proceduresFor(v.id).first().forEach { assertNotNull(it.source) }
            for (m in dao.modulesFor(v.id).first()) dao.pinsFor(m.id).first().forEach { assertNotNull(it.source) }
        }
    }

    @Test fun demoDataFromOldApkIsReplaced() = runBlocking {
        DemoSeeder.seedIfEmpty(dao)
        assertEquals(1, dao.vehicleCount())
        seed()
        val all = dao.searchVehicles("", null).first()
        assertTrue(all.none { it.isDemo || it.make.contains("DEMO") })
        assertTrue(dao.allSources().none { it.sourceName == DemoSeeder.DEMO_SOURCE_NAME })
        assertTrue(all.size >= 12)
    }

    @Test fun searchFindsFordGmAndStellantisVehicles() = runBlocking {
        seed()
        suspend fun makes(q: String, year: Int? = null) = dao.searchVehicles(q, year).first()
        assertTrue(makes("Ford").all { it.make == "Ford" } && makes("Ford").size >= 3)
        assertTrue(makes("F-150").isNotEmpty())
        assertTrue(makes("Silverado").isNotEmpty())
        assertTrue(makes("GMC").isNotEmpty())
        assertTrue(makes("Sierra").isNotEmpty())
        assertTrue(makes("Tahoe").isNotEmpty())
        assertTrue(makes("Ram").any { it.make == "Ram" })
        assertTrue(makes("Jeep").size >= 2)
        assertTrue(makes("Dodge").isNotEmpty())
        assertTrue(makes("Wrangler").size >= 2)
        assertTrue(makes("Grand Cherokee").isNotEmpty())
        val f150_2018 = makes("F-150", 2018)
        assertEquals(1, f150_2018.size)
        assertTrue(makes("F-150", 2010).isEmpty())
    }

    @Test fun crossVerifiedModulesHaveExpectedPins() = runBlocking {
        seed()
        val silverado = dao.searchVehicles("Silverado 1500 / Sierra 1500", 2016).first().single()
        val e92 = dao.modulesFor(silverado.id).first().single { it.type.contains("E92") }
        val pins = dao.pinsFor(e92.id).first().associate { (it.pin.connector + ":" + it.pin.pinNumber) to it.pin.function }
        assertEquals(PinFunction.B_PLUS, pins["X1 Blue:52"])
        assertEquals(PinFunction.IGNITION, pins["X1 Blue:51"])
        assertEquals(PinFunction.GROUND, pins["X3 Gray:73"])
        assertEquals(PinFunction.CAN_H, pins["X1 Blue:39"])
        assertEquals(PinFunction.CAN_L, pins["X1 Blue:40"])
        assertFalse(pins.containsKey("X1 Blue:22"))
    }

    @Test fun invalidDataIsRejected() {
        val root = JSONObject(ReferenceDataSeeder.readAsset(ctx))
        root.getJSONArray("sources").getJSONObject(0).put("verificationStatus", "UNVERIFIED")
        try { ReferenceDataSeeder.parse(root.toString()); fail("UNVERIFIED accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }

        val root2 = JSONObject(ReferenceDataSeeder.readAsset(ctx))
        root2.getJSONArray("sources").getJSONObject(0).put("sourceUrl", "")
        try { ReferenceDataSeeder.parse(root2.toString()); fail("missing URL accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }

        val root3 = JSONObject(ReferenceDataSeeder.readAsset(ctx))
        root3.getJSONArray("vehicles").getJSONObject(0).getJSONArray("keyBlanks").getJSONObject(0).put("source", "nope")
        try { ReferenceDataSeeder.parse(root3.toString()); fail("dangling source accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }
    }
}
