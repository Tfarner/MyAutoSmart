package com.twentyfourseven.myautosmart.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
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
    private fun asset() = ReferenceDataSeeder.readAsset(ctx)

    @Test fun assetParsesAndLoadsIntoRoom() = runBlocking {
        val json = asset()
        val root = ReferenceDataSeeder.parse(json)
        assertTrue(root.getInt("datasetVersion") >= 5)
        val summary = seed()
        assertNotNull(summary)
        assertEquals(root.getJSONArray("vehicles").length(), dao.vehicleCount())
        assertTrue(dao.vehicleCount() > 1)
        assertTrue(dao.pinCount() > 0)
        assertTrue(dao.keyBlankCount() > 0)
        assertTrue(dao.procedureCount() > 0)
        assertEquals(root.getInt("datasetVersion"), dao.datasetMeta()!!.datasetVersion)
        assertEquals(ReferenceDataSeeder.contentHash(json), dao.datasetMeta()!!.contentHash)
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
            val urls = Verification.splitPipeUrls(s.sourceUrl)
            assertTrue("no URL for " + s.sourceName, urls.isNotEmpty())
            assertTrue("bad URL for " + s.sourceName, urls.all { it.startsWith("http://") || it.startsWith("https://") })
            assertNotEquals("UNVERIFIED source " + s.sourceName, VerificationStatus.UNVERIFIED, s.verificationStatus)
            assertEquals(urls.size, s.verificationCount)
            assertEquals(Verification.expectedStatus(s.verificationCount), s.verificationStatus)
            assertTrue(s.verifiedBy!!.contains("locksmith bench sign-off"))
            assertFalse(s.sourceName.contains("DEMO"))
        }
        for (pin in dao.allPins()) {
            assertTrue(pin.verificationCount >= 2)
            assertEquals(VerificationStatus.CROSS_VERIFIED, pin.verificationStatus)
            assertEquals(pin.verificationCount, Verification.splitPipeUrls(pin.sourceUrls).size)
        }
        for (proc in dao.allProcedures()) {
            assertNotEquals(VerificationStatus.UNVERIFIED, proc.verificationStatus)
            assertEquals(proc.verificationCount, Verification.splitPipeUrls(proc.sourceUrls).size)
            assertEquals(Verification.expectedStatus(proc.verificationCount), proc.verificationStatus)
        }
        for (v in dao.searchVehicles("", null).first()) {
            assertFalse(v.isDemo)
            assertFalse(v.make.contains("DEMO"))
            dao.keyBlanksFor(v.id).first().forEach { row ->
                assertNotNull(row.source)
                val fields = Verification.parseFieldVerification(row.keyBlank.fieldVerificationJson)
                assertTrue(fields.isNotEmpty())
                val statedCounts = ArrayList<Int>()
                fun checkField(name: String, value: String?) {
                    if (!Verification.isStated(value)) {
                        assertFalse("$name unstated but has a count", fields.containsKey(name))
                        return
                    }
                    val fact = fields[name]
                    assertNotNull("$name missing fieldVerification", fact)
                    assertEquals(fact!!.sourceUrls.size, fact.verificationCount)
                    assertEquals(Verification.expectedStatus(fact.verificationCount), fact.verificationStatus)
                    statedCounts.add(fact.verificationCount)
                }
                checkField("blankKeyway", row.keyBlank.blankKeyway)
                checkField("transponderChip", row.keyBlank.transponderChip)
                checkField("remoteFreq", row.keyBlank.remoteFreq)
                checkField("fccId", row.keyBlank.fccId)
                checkField("oemPartNumbers", row.keyBlank.oemPartNumbers)
                checkField("immobilizerSystem", row.keyBlank.immobilizerSystem)
                assertEquals(statedCounts.min(), row.keyBlank.verificationCount)
                assertEquals(Verification.expectedStatus(row.keyBlank.verificationCount), row.keyBlank.verificationStatus)
            }
            dao.proceduresFor(v.id).first().forEach { assertNotNull(it.source) }
            for (m in dao.modulesFor(v.id).first()) {
                assertTrue(m.locationNotes.isNotBlank())
                dao.pinsFor(m.id).first().forEach { assertNotNull(it.source) }
            }
        }
    }

    @Test fun keyBlankSourceRecordMayExceedRowCount() = runBlocking {
        seed()
        var sawHigherSourceCount = false
        for (v in dao.searchVehicles("", null).first()) {
            for (row in dao.keyBlanksFor(v.id).first()) {
                if (row.source.verificationCount > row.keyBlank.verificationCount) sawHigherSourceCount = true
                assertTrue(row.keyBlank.verificationCount >= 1)
            }
        }
        assertTrue("final dataset includes key cards whose sources[] count is higher than the row minimum", sawHigherSourceCount)
    }

    @Test fun demoDataFromOldApkIsReplaced() = runBlocking {
        DemoSeeder.seedIfEmpty(dao)
        assertEquals(1, dao.vehicleCount())
        seed()
        val all = dao.searchVehicles("", null).first()
        assertTrue(all.none { it.isDemo || it.make.contains("DEMO") })
        assertTrue(dao.allSources().none { it.sourceName == DemoSeeder.DEMO_SOURCE_NAME })
        assertTrue(all.size > 1)
    }

    @Test fun searchAndMakeGroupingWork() = runBlocking {
        seed()
        val all = dao.searchVehicles("", null).first()
        val grouped = groupVehiclesByMake(all)
        assertTrue(grouped.size > 1)
        assertEquals(all.size, grouped.sumOf { it.second.size })
        assertEquals(grouped.map { it.first }, grouped.map { it.first }.sorted())
        val sample = all.first()
        val byMake = dao.searchVehicles(sample.make, null).first()
        assertTrue(byMake.isNotEmpty())
        assertTrue(byMake.all { it.make.contains(sample.make, ignoreCase = true) || it.model.contains(sample.make, ignoreCase = true) })
        val byModel = dao.searchVehicles(sample.model, sample.yearFrom).first()
        assertTrue(byModel.any { it.id == sample.id })
        assertTrue(dao.searchVehicles(sample.model, sample.yearFrom - 50).first().none { it.id == sample.id && sample.yearFrom - 50 !in it.yearFrom..it.yearTo })
    }

    @Test fun otherPinFunctionLoadsWhenPresent() = runBlocking {
        seed()
        val other = dao.allPins().filter { it.function == PinFunction.OTHER }
        assertTrue(other.all { it.verificationCount >= 2 })
    }

    @Test fun swappedDatasetWithSameVersionReloads() = runBlocking {
        seed()
        val original = dao.vehicleCount()
        val root = JSONObject(asset())
        val vehicles = root.getJSONArray("vehicles")
        val kept = JSONArray().put(vehicles.getJSONObject(0))
        root.put("vehicles", kept)
        val summary = ReferenceDataSeeder.seedJson(root.toString(), db)
        assertNotNull(summary)
        assertEquals(1, dao.vehicleCount())
        assertTrue(original > 1)
        ReferenceDataSeeder.seedIfNeeded(ctx, db)
        assertEquals(original, dao.vehicleCount())
    }

    @Test fun invalidDataIsRejected() {
        val root = JSONObject(asset())
        root.getJSONArray("sources").getJSONObject(0).put("verificationStatus", "UNVERIFIED")
        try { ReferenceDataSeeder.parse(root.toString()); fail("UNVERIFIED accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }

        val root2 = JSONObject(asset())
        root2.getJSONArray("sources").getJSONObject(0).put("sourceUrl", "")
        root2.getJSONArray("sources").getJSONObject(0).put("sourceUrls", JSONArray())
        try { ReferenceDataSeeder.parse(root2.toString()); fail("missing URL accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }

        val root3 = JSONObject(asset())
        root3.getJSONArray("vehicles").getJSONObject(0).getJSONArray("keyBlanks").getJSONObject(0).put("source", "nope")
        try { ReferenceDataSeeder.parse(root3.toString()); fail("dangling source accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }

        val root4 = JSONObject(asset())
        val pin = firstPin(root4)
        pin.put("verificationCount", 1)
        pin.put("verificationStatus", "SINGLE_SOURCE")
        pin.put("sourceUrls", JSONArray().put(pin.getJSONArray("sourceUrls").getString(0)))
        try { ReferenceDataSeeder.parse(root4.toString()); fail("single-source pin accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }

        val root5 = JSONObject(asset())
        val pin5 = firstPin(root5)
        pin5.put("verificationCount", pin5.getInt("verificationCount") + 1)
        try { ReferenceDataSeeder.parse(root5.toString()); fail("pin count mismatch accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }

        val root6 = JSONObject(asset())
        val kb = firstKeyBlank(root6)
        kb.put("verificationCount", kb.getInt("verificationCount") + 1)
        kb.put("verificationStatus", Verification.expectedStatus(kb.getInt("verificationCount")).name)
        try { ReferenceDataSeeder.parse(root6.toString()); fail("key row not equal to field minimum accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }

        val root7 = JSONObject(asset())
        val proc = firstProcedure(root7)
        proc.put("verificationStatus", "CROSS_VERIFIED")
        try { ReferenceDataSeeder.parse(root7.toString()); fail("procedure status mismatch accepted") } catch (e: ReferenceDataSeeder.InvalidReferenceData) { }
    }

    private fun firstPin(root: JSONObject): JSONObject {
        val vehicles = root.getJSONArray("vehicles")
        for (i in 0 until vehicles.length()) {
            val mods = vehicles.getJSONObject(i).getJSONArray("modules")
            for (j in 0 until mods.length()) {
                val pins = mods.getJSONObject(j).getJSONArray("pins")
                if (pins.length() > 0) return pins.getJSONObject(0)
            }
        }
        error("no pins")
    }

    private fun firstKeyBlank(root: JSONObject): JSONObject {
        val vehicles = root.getJSONArray("vehicles")
        for (i in 0 until vehicles.length()) {
            val kbs = vehicles.getJSONObject(i).getJSONArray("keyBlanks")
            if (kbs.length() > 0) return kbs.getJSONObject(0)
        }
        error("no key blanks")
    }

    private fun firstProcedure(root: JSONObject): JSONObject {
        val vehicles = root.getJSONArray("vehicles")
        for (i in 0 until vehicles.length()) {
            val procs = vehicles.getJSONObject(i).getJSONArray("procedures")
            if (procs.length() > 0) return procs.getJSONObject(0)
        }
        error("no procedures")
    }
}
