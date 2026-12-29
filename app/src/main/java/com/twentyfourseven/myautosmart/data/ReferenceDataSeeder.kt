package com.twentyfourseven.myautosmart.data

import android.content.Context
import androidx.room.withTransaction
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Loads the curated public-source reference dataset from assets/[ASSET] into Room.
 *
 * Rules enforced before anything is written (the whole import is rejected otherwise):
 * - every key blank, pin and procedure references a declared source;
 * - every source, pin, procedure and stated key-blank field has http(s) source URLs;
 * - each fact's verificationCount equals the number of its own distinct sourceUrls;
 * - verificationStatus matches that count (CROSS_VERIFIED iff count >= 2);
 * - no production row is UNVERIFIED;
 * - every pin has a verificationCount of at least 2;
 * - a pin or procedure agrees with its linked source record;
 * - a key-blank row count is the minimum of its stated field counts.
 *
 * Key-blank cards are validated from fieldVerification and the row's own
 * verificationCount/verificationStatus. The linked sources[] record may list every
 * URL for the card and therefore carry a higher count than the row.
 *
 * Demo data from the original scaffold (vehicles flagged isDemo) is removed first.
 * When the asset datasetVersion or content hash differs from Room, existing
 * reference rows are replaced so installed apps pick up a swapped dataset.
 */
object ReferenceDataSeeder {
    const val ASSET = "reference_data.json"

    data class Summary(val vehicles: Int, val modules: Int, val pins: Int, val keyBlanks: Int, val procedures: Int, val sources: Int)

    class InvalidReferenceData(message: String) : IllegalArgumentException(message)

    fun readAsset(ctx: Context): String = ctx.assets.open(ASSET).bufferedReader().use { it.readText() }

    fun contentHash(json: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(json.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { b -> "%02x".format(b) }
    }

    /** Parses and validates without touching the database. Throws [InvalidReferenceData] on any problem. */
    fun parse(json: String): JSONObject {
        val root = JSONObject(json)
        if (!root.has("datasetVersion")) throw InvalidReferenceData("Missing datasetVersion")
        val sources = root.getJSONArray("sources")
        val ids = HashSet<String>()
        val sourceById = HashMap<String, JSONObject>()
        for (i in 0 until sources.length()) {
            val s = sources.getJSONObject(i)
            val id = s.getString("id")
            if (!ids.add(id)) throw InvalidReferenceData("Duplicate source id $id")
            sourceById[id] = s
            if (s.getString("sourceName").isBlank()) throw InvalidReferenceData("Source $id has empty name")
            val urls = requireUrls(s, "Source $id")
            requireCountAndStatus(s, urls, "Source $id", minCount = 1)
            if (s.optString("verifiedBy").isBlank() || s.optString("verifiedDate").isBlank())
                throw InvalidReferenceData("Source $id lacks verifiedBy/verifiedDate")
        }
        fun linkedSource(o: JSONObject, what: String): JSONObject {
            val ref = o.getString("source")
            return sourceById[ref] ?: throw InvalidReferenceData("$what references unknown source $ref")
        }
        val vehicles = root.getJSONArray("vehicles")
        if (vehicles.length() == 0) throw InvalidReferenceData("No vehicles")
        for (i in 0 until vehicles.length()) {
            val v = vehicles.getJSONObject(i)
            if (v.optBoolean("isDemo", false)) throw InvalidReferenceData("Demo vehicle in production seed")
            val label = "${v.optString("make")} ${v.optString("model")}".trim()
            val mods = v.getJSONArray("modules")
            for (j in 0 until mods.length()) {
                val pins = mods.getJSONObject(j).getJSONArray("pins")
                for (k in 0 until pins.length()) {
                    val p = pins.getJSONObject(k)
                    PinFunction.valueOf(p.getString("function"))
                    val src = linkedSource(p, "Pin")
                    val urls = requireUrls(p, "Pin on $label")
                    requireCountAndStatus(p, urls, "Pin on $label", minCount = 2)
                    requireAgreesWithSource(p, urls, src, "Pin on $label")
                }
            }
            val kbs = v.getJSONArray("keyBlanks")
            for (j in 0 until kbs.length()) {
                val kb = kbs.getJSONObject(j)
                linkedSource(kb, "KeyBlank")
                validateKeyBlank(kb, "KeyBlank on $label")
            }
            val procs = v.getJSONArray("procedures")
            for (j in 0 until procs.length()) {
                val p = procs.getJSONObject(j)
                val src = linkedSource(p, "Procedure")
                val urls = requireUrls(p, "Procedure on $label")
                requireCountAndStatus(p, urls, "Procedure on $label", minCount = 1)
                requireAgreesWithSource(p, urls, src, "Procedure on $label")
            }
        }
        return root
    }

    private fun requireUrls(o: JSONObject, what: String): List<String> {
        val urls = Verification.urlsFromJson(o)
        if (urls.isEmpty() || urls.any { !(it.startsWith("https://") || it.startsWith("http://")) })
            throw InvalidReferenceData("$what lacks http(s) URL")
        return urls
    }

    private fun requireCountAndStatus(o: JSONObject, urls: List<String>, what: String, minCount: Int) {
        if (!o.has("verificationCount")) throw InvalidReferenceData("$what missing verificationCount")
        val count = o.getInt("verificationCount")
        if (count != urls.size)
            throw InvalidReferenceData("$what verificationCount $count != ${urls.size} distinct sourceUrls")
        if (count < minCount) throw InvalidReferenceData("$what verificationCount $count is below $minCount")
        val status = VerificationStatus.valueOf(o.getString("verificationStatus"))
        if (status == VerificationStatus.UNVERIFIED) throw InvalidReferenceData("$what is UNVERIFIED")
        val expected = Verification.expectedStatus(count)
        if (status != expected)
            throw InvalidReferenceData("$what status $status does not match verificationCount $count")
    }

    private fun requireAgreesWithSource(fact: JSONObject, urls: List<String>, src: JSONObject, what: String) {
        val srcUrls = Verification.urlsFromJson(src)
        if (fact.getInt("verificationCount") != src.getInt("verificationCount") ||
            fact.getString("verificationStatus") != src.getString("verificationStatus") ||
            urls.toSet() != srcUrls.toSet()
        ) throw InvalidReferenceData("$what disagrees with linked source ${src.getString("id")}")
    }

    private fun validateKeyBlank(kb: JSONObject, what: String) {
        if (!kb.has("fieldVerification")) throw InvalidReferenceData("$what missing fieldVerification")
        val fv = kb.getJSONObject("fieldVerification")
        val statedCounts = ArrayList<Int>()
        for (field in Verification.KEY_BLANK_FIELDS) {
            val present = kb.has(field) && !kb.isNull(field)
            val value = if (present) kb.optString(field) else ""
            val stated = Verification.isStated(value)
            if (field in Verification.KEY_BLANK_OPTIONAL_FIELDS && !present) {
                if (fv.has(field)) throw InvalidReferenceData("$what fieldVerification has $field but the field is absent")
                continue
            }
            if (!stated) {
                if (fv.has(field)) throw InvalidReferenceData("$what fieldVerification has unstated field $field")
                continue
            }
            if (!fv.has(field)) throw InvalidReferenceData("$what stated field $field missing fieldVerification")
            val fact = fv.getJSONObject(field)
            val urls = requireUrls(fact, "$what.$field")
            requireCountAndStatus(fact, urls, "$what.$field", minCount = 1)
            statedCounts.add(fact.getInt("verificationCount"))
        }
        val extra = fv.keys()
        while (extra.hasNext()) {
            val field = extra.next()
            if (field !in Verification.KEY_BLANK_FIELDS)
                throw InvalidReferenceData("$what fieldVerification has unknown field $field")
        }
        if (statedCounts.isEmpty()) throw InvalidReferenceData("$what has no stated fields")
        val min = statedCounts.min()
        if (!kb.has("verificationCount")) throw InvalidReferenceData("$what missing verificationCount")
        val rowCount = kb.getInt("verificationCount")
        if (rowCount != min)
            throw InvalidReferenceData("$what verificationCount $rowCount != minimum field count $min")
        val status = VerificationStatus.valueOf(kb.getString("verificationStatus"))
        if (status == VerificationStatus.UNVERIFIED) throw InvalidReferenceData("$what is UNVERIFIED")
        val expected = Verification.expectedStatus(rowCount)
        if (status != expected)
            throw InvalidReferenceData("$what status $status does not match verificationCount $rowCount")
        // Row/sourceUrls on the key blank (and the linked sources[] record) may list every
        // URL for the card. Do not require those counts to equal the row minimum.
    }

    /** Removes scaffold demo data and loads the asset when the DB is empty or the dataset payload changed. */
    suspend fun seedIfNeeded(ctx: Context, db: AppDatabase): Summary? {
        val json = readAsset(ctx)
        return seedJson(json, db)
    }

    suspend fun seedJson(json: String, db: AppDatabase): Summary? {
        val dao = db.dao()
        val root = parse(json)
        val assetVersion = root.getInt("datasetVersion")
        val hash = contentHash(json)
        return db.withTransaction {
            dao.deleteDemoVehicles()
            dao.deleteOrphanSources()
            val loaded = dao.datasetMeta()
            if (dao.realVehicleCount() > 0 && loaded?.datasetVersion == assetVersion && loaded.contentHash == hash)
                return@withTransaction null
            dao.deleteAllVehicles()
            dao.deleteAllSources()
            dao.deleteDatasetMeta()
            val summary = insert(dao, root)
            dao.upsertDatasetMeta(DatasetMeta(datasetVersion = assetVersion, contentHash = hash))
            summary
        }
    }

    private suspend fun insert(dao: AutoDao, root: JSONObject): Summary {
        val srcIds = HashMap<String, Long>()
        val sources = root.getJSONArray("sources")
        for (i in 0 until sources.length()) {
            val s = sources.getJSONObject(i)
            val urls = Verification.urlsFromJson(s)
            srcIds[s.getString("id")] = dao.insertSource(
                Source(
                    sourceName = s.getString("sourceName"),
                    sourceUrl = s.optString("sourceUrl").ifBlank { Verification.joinUrls(urls) },
                    verifiedBy = s.getString("verifiedBy"),
                    verifiedDate = s.getString("verifiedDate"),
                    verificationStatus = VerificationStatus.valueOf(s.getString("verificationStatus")),
                    verificationCount = s.getInt("verificationCount"),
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
                    dao.insertPin(Pin(
                        moduleId = mid, connector = p.getString("connector"), pinNumber = p.getString("pinNumber"),
                        function = PinFunction.valueOf(p.getString("function")),
                        wireColor = p.getString("wireColor"), notes = p.getString("notes"),
                        sourceId = srcIds.getValue(p.getString("source")),
                        verificationCount = p.getInt("verificationCount"),
                        verificationStatus = VerificationStatus.valueOf(p.getString("verificationStatus")),
                        sourceUrls = Verification.joinUrls(Verification.urlsFromJson(p)),
                    ))
                    pins++
                }
            }
            val ks = v.getJSONArray("keyBlanks")
            for (j in 0 until ks.length()) {
                val k = ks.getJSONObject(j)
                dao.insertKeyBlank(KeyBlank(
                    vehicleId = vid,
                    blankKeyway = k.getString("blankKeyway"),
                    transponderChip = k.getString("transponderChip"),
                    remoteFreq = k.getString("remoteFreq"),
                    sourceId = srcIds.getValue(k.getString("source")),
                    fccId = optionalField(k, "fccId"),
                    oemPartNumbers = optionalField(k, "oemPartNumbers"),
                    immobilizerSystem = optionalField(k, "immobilizerSystem"),
                    verificationCount = k.getInt("verificationCount"),
                    verificationStatus = VerificationStatus.valueOf(k.getString("verificationStatus")),
                    fieldVerificationJson = k.getJSONObject("fieldVerification").toString(),
                ))
                kbs++
            }
            val pr = v.getJSONArray("procedures")
            for (j in 0 until pr.length()) {
                val p = pr.getJSONObject(j)
                dao.insertProcedure(Procedure(
                    vehicleId = vid, title = p.getString("title"), steps = p.getString("steps"),
                    toolsRequired = p.getString("toolsRequired"),
                    sourceId = srcIds.getValue(p.getString("source")),
                    verificationCount = p.getInt("verificationCount"),
                    verificationStatus = VerificationStatus.valueOf(p.getString("verificationStatus")),
                    sourceUrls = Verification.joinUrls(Verification.urlsFromJson(p)),
                ))
                procs++
            }
        }
        return Summary(vehicles.length(), modules, pins, kbs, procs, sources.length())
    }

    private fun optionalField(o: JSONObject, key: String): String? {
        if (!o.has(key) || o.isNull(key)) return null
        val v = o.optString(key)
        return v.takeIf { it.isNotBlank() }
    }
}
