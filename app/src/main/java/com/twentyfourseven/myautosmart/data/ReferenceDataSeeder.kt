package com.twentyfourseven.myautosmart.data

import android.content.Context
import androidx.room.withTransaction
import org.json.JSONObject

/**
 * Loads the curated public-source reference dataset from assets/[ASSET] into Room.
 *
 * Rules enforced before anything is written (the whole import is rejected otherwise):
 * - every key blank, pin and procedure references a declared source;
 * - every source has a non-blank name and at least one http(s) URL;
 * - no source is UNVERIFIED (production data must be SINGLE_SOURCE or CROSS_VERIFIED);
 * - CROSS_VERIFIED sources must cite at least two URLs.
 *
 * Demo data from the original scaffold (vehicles flagged isDemo) is removed first, so an
 * upgrade from the demo APK ends up with only real reference data.
 */
object ReferenceDataSeeder {
    const val ASSET = "reference_data.json"

    data class Summary(val vehicles: Int, val modules: Int, val pins: Int, val keyBlanks: Int, val procedures: Int, val sources: Int)

    class InvalidReferenceData(message: String) : IllegalArgumentException(message)

    fun readAsset(ctx: Context): String = ctx.assets.open(ASSET).bufferedReader().use { it.readText() }

    /** Parses and validates without touching the database. Throws [InvalidReferenceData] on any problem. */
    fun parse(json: String): JSONObject {
        val root = JSONObject(json)
        val sources = root.getJSONArray("sources")
        val ids = HashSet<String>()
        for (i in 0 until sources.length()) {
            val s = sources.getJSONObject(i)
            val id = s.getString("id")
            if (!ids.add(id)) throw InvalidReferenceData("Duplicate source id $id")
            if (s.getString("sourceName").isBlank()) throw InvalidReferenceData("Source $id has empty name")
            val urls = s.getString("sourceUrl").split("|").map { it.trim() }.filter { it.isNotEmpty() }
            if (urls.isEmpty() || urls.any { !(it.startsWith("https://") || it.startsWith("http://")) })
                throw InvalidReferenceData("Source $id lacks http(s) URL")
            val status = VerificationStatus.valueOf(s.getString("verificationStatus"))
            if (status == VerificationStatus.UNVERIFIED) throw InvalidReferenceData("Source $id is UNVERIFIED")
            if (status == VerificationStatus.CROSS_VERIFIED && urls.size < 2)
                throw InvalidReferenceData("Source $id is CROSS_VERIFIED but cites fewer than two URLs")
            if (s.optString("verifiedBy").isBlank() || s.optString("verifiedDate").isBlank())
                throw InvalidReferenceData("Source $id lacks verifiedBy/verifiedDate")
        }
        fun checkRef(o: JSONObject, what: String) {
            val ref = o.getString("source")
            if (ref !in ids) throw InvalidReferenceData("$what references unknown source $ref")
        }
        val vehicles = root.getJSONArray("vehicles")
        if (vehicles.length() == 0) throw InvalidReferenceData("No vehicles")
        for (i in 0 until vehicles.length()) {
            val v = vehicles.getJSONObject(i)
            if (v.optBoolean("isDemo", false)) throw InvalidReferenceData("Demo vehicle in production seed")
            val mods = v.getJSONArray("modules")
            for (j in 0 until mods.length()) {
                val pins = mods.getJSONObject(j).getJSONArray("pins")
                for (k in 0 until pins.length()) {
                    val p = pins.getJSONObject(k)
                    PinFunction.valueOf(p.getString("function"))
                    checkRef(p, "Pin")
                }
            }
            val kbs = v.getJSONArray("keyBlanks")
            for (j in 0 until kbs.length()) checkRef(kbs.getJSONObject(j), "KeyBlank")
            val procs = v.getJSONArray("procedures")
            for (j in 0 until procs.length()) checkRef(procs.getJSONObject(j), "Procedure")
        }
        return root
    }

    /** Removes scaffold demo data and loads the asset if no real vehicles are present. Idempotent. */
    suspend fun seedIfNeeded(ctx: Context, db: AppDatabase): Summary? {
        val dao = db.dao()
        val root = parse(readAsset(ctx))
        return db.withTransaction {
            dao.deleteDemoVehicles()
            dao.deleteOrphanSources()
            if (dao.realVehicleCount() > 0) return@withTransaction null
            insert(dao, root)
        }
    }

    private suspend fun insert(dao: AutoDao, root: JSONObject): Summary {
        val srcIds = HashMap<String, Long>()
        val sources = root.getJSONArray("sources")
        for (i in 0 until sources.length()) {
            val s = sources.getJSONObject(i)
            srcIds[s.getString("id")] = dao.insertSource(
                Source(
                    sourceName = s.getString("sourceName"),
                    sourceUrl = s.getString("sourceUrl"),
                    verifiedBy = s.getString("verifiedBy"),
                    verifiedDate = s.getString("verifiedDate"),
                    verificationStatus = VerificationStatus.valueOf(s.getString("verificationStatus")),
                )
            )
        }
        var modules = 0; var pins = 0; var kbs = 0; var procs = 0
        val vehicles = root.getJSONArray("vehicles")
        for (i in 0 until vehicles.length()) {
            val v = vehicles.getJSONObject(i)
            val vid = dao.insertVehicle(Vehicle(make = v.getString("make"), model = v.getString("model"), yearFrom = v.getInt("yearFrom"), yearTo = v.getInt("yearTo"), isDemo = false))
            val mods = v.getJSONArray("modules")
            for (j in 0 until mods.length()) {
                val m = mods.getJSONObject(j)
                val mid = dao.insertModule(Module(vehicleId = vid, type = m.getString("type"), partNumbers = m.getString("partNumbers"), locationNotes = m.getString("locationNotes")))
                modules++
                val ps = m.getJSONArray("pins")
                for (k in 0 until ps.length()) {
                    val p = ps.getJSONObject(k)
                    dao.insertPin(Pin(moduleId = mid, connector = p.getString("connector"), pinNumber = p.getString("pinNumber"), function = PinFunction.valueOf(p.getString("function")),
                        wireColor = p.getString("wireColor"), notes = p.getString("notes"), sourceId = srcIds.getValue(p.getString("source"))))
                    pins++
                }
            }
            val ks = v.getJSONArray("keyBlanks")
            for (j in 0 until ks.length()) {
                val k = ks.getJSONObject(j)
                dao.insertKeyBlank(KeyBlank(vehicleId = vid, blankKeyway = k.getString("blankKeyway"), transponderChip = k.getString("transponderChip"), remoteFreq = k.getString("remoteFreq"), sourceId = srcIds.getValue(k.getString("source"))))
                kbs++
            }
            val pr = v.getJSONArray("procedures")
            for (j in 0 until pr.length()) {
                val p = pr.getJSONObject(j)
                dao.insertProcedure(Procedure(vehicleId = vid, title = p.getString("title"), steps = p.getString("steps"), toolsRequired = p.getString("toolsRequired"), sourceId = srcIds.getValue(p.getString("source"))))
                procs++
            }
        }
        return Summary(vehicles.length(), modules, pins, kbs, procs, sources.length())
    }
}
