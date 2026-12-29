package com.twentyfourseven.myautosmart.data

import org.json.JSONArray
import org.json.JSONObject

/** Per-fact verification helpers shared by the seeder, Room rows, and UI. */
object Verification {
    const val UNSTATED = "Not stated in cited sources"
    val KEY_BLANK_FIELDS = listOf(
        "blankKeyway", "transponderChip", "remoteFreq", "fccId", "oemPartNumbers", "immobilizerSystem",
    )
    val KEY_BLANK_CORE_FIELDS = listOf("blankKeyway", "transponderChip", "remoteFreq")
    val KEY_BLANK_OPTIONAL_FIELDS = listOf("fccId", "oemPartNumbers", "immobilizerSystem")

    fun isStated(value: String?): Boolean =
        !value.isNullOrBlank() && value != UNSTATED

    fun expectedStatus(count: Int): VerificationStatus =
        if (count >= 2) VerificationStatus.CROSS_VERIFIED else VerificationStatus.SINGLE_SOURCE

    fun label(count: Int, status: VerificationStatus = expectedStatus(count)): String = when {
        status == VerificationStatus.UNVERIFIED || count <= 0 -> "UNVERIFIED"
        count >= 2 -> "Verified ${count}x"
        else -> "1 source"
    }

    fun distinctUrls(urls: Iterable<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (raw in urls) {
            val u = raw.trim()
            if (u.isNotEmpty()) out.add(u)
        }
        return out.toList()
    }

    fun splitPipeUrls(sourceUrl: String?): List<String> =
        distinctUrls((sourceUrl ?: "").split("|"))

    fun jsonUrls(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val raw = ArrayList<String>(array.length())
        for (i in 0 until array.length()) raw.add(array.optString(i))
        return distinctUrls(raw)
    }

    fun urlsFromJson(o: JSONObject, arrayKey: String = "sourceUrls", pipeKey: String? = "sourceUrl"): List<String> {
        if (o.has(arrayKey) && !o.isNull(arrayKey)) return jsonUrls(o.getJSONArray(arrayKey))
        if (pipeKey != null) return splitPipeUrls(o.optString(pipeKey))
        return emptyList()
    }

    fun joinUrls(urls: List<String>): String = urls.joinToString(" | ")

    fun parseFieldVerification(json: String?): Map<String, FieldVerification> {
        if (json.isNullOrBlank()) return emptyMap()
        val root = JSONObject(json)
        val out = LinkedHashMap<String, FieldVerification>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val field = keys.next()
            val fv = root.getJSONObject(field)
            val urls = urlsFromJson(fv, pipeKey = null)
            val count = fv.optInt("verificationCount", urls.size)
            val status = fv.optString("verificationStatus").takeIf { it.isNotBlank() }?.let { VerificationStatus.valueOf(it) }
                ?: expectedStatus(count)
            out[field] = FieldVerification(count, status, urls)
        }
        return out
    }
}

data class FieldVerification(
    val verificationCount: Int,
    val verificationStatus: VerificationStatus,
    val sourceUrls: List<String>,
)
