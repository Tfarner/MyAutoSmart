package com.twentyfourseven.myautosmart.order

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Builds American Key Supply (AKS) order links from a key card's stated identifiers.
 *
 * Live storefront search is Seekmodo-backed:
 * `https://www.americankeysupply.com/search.php?search_query=...`
 * Hyphenless identifier queries keep the matching products and drop the loose
 * hyphen-token matches. Vehicle cards without an FCC ID or part number open a
 * YMM-filtered results URL when make and model can be mapped.
 */
object AksOrdering {
    const val SEARCH_BASE = "https://www.americankeysupply.com/search.php"
    const val REMOTES_BY_MAKE = "https://www.americankeysupply.com/category/automotive/remotes/remotes-by-make"
    const val REMINDER = "Confirm the button count and part number on the original fob before buying."
    const val UNSTATED = "Not stated in cited sources"

    enum class Kind { PRODUCT, SEARCH, VEHICLE, CATEGORY }

    data class Action(
        val label: String,
        val url: String,
        val kind: Kind,
        val query: String? = null,
        val primary: Boolean = true,
    )

    data class Plan(
        val actions: List<Action>,
        val opensExactProduct: Boolean,
    )

    data class Card(
        val blankKeyway: String,
        val transponderChip: String,
        val remoteFreq: String,
        val fccId: String? = null,
        val oemPartNumbers: String? = null,
        val sourceName: String = "",
        val sourceUrls: List<String> = emptyList(),
        val make: String,
        val model: String,
        val yearFrom: Int? = null,
        val yearTo: Int? = null,
        val sourceUrl: String? = null,
    )

    fun searchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8).replace("+", "%20")
        return "$SEARCH_BASE?search_query=$encoded"
    }

    /** Seekmodo matches hyphenless identifiers tightly without dropping the hyphenated products. */
    fun identifierSearchUrl(identifier: String): String = searchUrl(identifier.replace("-", ""))

    fun vehicleBrowseUrl(make: String, model: String, year: Int? = null): String =
        vehicleResultsUrl(make, model, year) ?: makeCategoryUrl(make)

    fun plan(card: Card): Plan {
        val fccIds = statedFccIds(card)
        val oemParts = statedOemParts(card)
        val productUrls = aksProductUrls(card)

        if (productUrls.size == 1 && canOpenExactProduct(fccIds, oemParts, productUrls.single())) {
            val id = fccIds.singleOrNull() ?: oemParts.singleOrNull()
            val label = if (id != null) "Open AKS product page ($id)" else "Open AKS product page"
            val actions = mutableListOf(Action(label, productUrls.single(), Kind.PRODUCT))
            if (id != null) {
                actions += Action(
                    label = "See other AKS versions for $id",
                    url = identifierSearchUrl(id),
                    kind = Kind.SEARCH,
                    query = id.replace("-", ""),
                    primary = false,
                )
            }
            return Plan(actions, opensExactProduct = true)
        }

        val actions = when {
            fccIds.isNotEmpty() -> fccIds.map { id ->
                Action("Search AKS for FCC $id", identifierSearchUrl(id), Kind.SEARCH, id.replace("-", ""))
            }
            oemParts.isNotEmpty() -> oemParts.map { pn ->
                Action("Search AKS for part $pn", identifierSearchUrl(pn), Kind.SEARCH, pn.replace("-", ""))
            }
            else -> listOf(fallbackBrowse(card))
        }
        return Plan(actions, opensExactProduct = false)
    }

    internal fun statedFccIds(card: Card): List<String> {
        if (isStated(card.fccId)) return splitIdentifiers(card.fccId!!)
        return extractFccIds(statedCardText(card))
    }

    internal fun statedOemParts(card: Card): List<String> {
        if (isStated(card.oemPartNumbers)) return splitIdentifiers(card.oemPartNumbers!!)
        return extractOemParts(statedCardText(card))
    }

    internal fun statedCardText(card: Card): String =
        listOf(card.blankKeyway, card.transponderChip, card.remoteFreq, card.fccId, card.oemPartNumbers)
            .mapNotNull { it?.takeIf(::isStated) }
            .joinToString("\n")

    internal fun aksProductUrls(card: Card): List<String> {
        val urls = ArrayList<String>()
        urls += card.sourceUrls
        urls += (card.sourceUrl ?: "").split("|")
        return urls.map { it.trim() }
            .filter { isAksProductUrl(it) }
            .distinct()
    }

    internal fun isAksProductUrl(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.lowercase() ?: return false
        if (host != "americankeysupply.com" && host != "www.americankeysupply.com") return false
        val path = uri.path ?: return false
        return path.startsWith("/product/")
    }

    internal fun splitIdentifiers(value: String): List<String> =
        value.split(Regex("""\s*(?:,|/|\bor\b|\bvs\b)\s*""", RegexOption.IGNORE_CASE))
            .map { cleanIdentifier(it) }
            .filter { it.isNotBlank() && isStated(it) }
            .distinct()

    internal fun cleanIdentifier(value: String): String =
        value.replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('.', ';', ',')

    internal fun extractFccIds(text: String): List<String> {
        val found = LinkedHashSet<String>()
        FCC_LABELED.findAll(text).forEach { m ->
            val token = cleanIdentifier(m.groupValues[1])
            if (looksLikeFccId(token)) found += token.uppercase()
        }
        FCC_FAMILY.findAll(text).forEach { m ->
            val token = m.value
            if (looksLikeFccId(token)) found += token.uppercase()
        }
        return collapseHyphenVariants(found)
    }

    private fun collapseHyphenVariants(ids: Collection<String>): List<String> {
        val byKey = LinkedHashMap<String, String>()
        for (id in ids) {
            val key = id.replace("-", "")
            val existing = byKey[key]
            byKey[key] = when {
                existing == null -> id
                '-' in id && '-' !in existing -> id
                else -> existing
            }
        }
        return byKey.values.toList()
    }

    internal fun extractOemParts(text: String): List<String> {
        val found = LinkedHashSet<String>()
        OEM_FORD.findAll(text).forEach { found += it.value.uppercase() }
        OEM_CHRYSLER.findAll(text).forEach { found += it.value.uppercase() }
        return found.toList()
    }

    private fun canOpenExactProduct(fccIds: List<String>, oemParts: List<String>, productUrl: String): Boolean {
        if (fccIds.size > 1 || (oemParts.size > 1 && fccIds.isEmpty())) return false
        if (fccIds.size == 1) return slugContains(productUrl, fccIds.single())
        if (oemParts.size == 1) return slugContains(productUrl, oemParts.single())
        return fccIds.isEmpty() && oemParts.isEmpty()
    }

    private fun slugContains(productUrl: String, identifier: String): Boolean {
        val slug = normalizeSlug(productUrl)
        val id = normalizeSlug(identifier)
        return id.isNotBlank() && id in slug
    }

    private fun normalizeSlug(value: String): String =
        value.lowercase().replace("-", "").replace("0", "o")

    private fun fallbackBrowse(card: Card): Action {
        val year = card.yearTo ?: card.yearFrom
        val ymm = vehicleResultsUrl(card.make, card.model, year)
        if (ymm != null) {
            val make = aksMake(card.make)
            val model = aksModel(card.model)
            val label = if (year != null) "Browse AKS for $year $make $model" else "Browse AKS for $make $model"
            return Action(label, ymm, Kind.VEHICLE, "$make $model")
        }
        val make = aksMake(card.make).ifBlank { card.make }
        return Action("Browse AKS $make remotes", makeCategoryUrl(card.make), Kind.CATEGORY, make)
    }

    internal fun vehicleResultsUrl(make: String, model: String, year: Int?): String? {
        val aksMake = aksMake(make)
        val aksModel = aksModel(model)
        if (aksMake.isBlank() || aksModel.isBlank()) return null
        val params = mutableListOf(
            "search_query=*",
            "seekmodo_ymm=1",
            "seekmodo_vmk=${encode(aksMake)}",
            "seekmodo_vmd=${encode(aksModel)}",
        )
        if (year != null && year > 0) params += "seekmodo_vy=$year"
        return "$SEARCH_BASE?${params.joinToString("&")}"
    }

    internal fun makeCategoryUrl(make: String): String {
        val slug = MAKE_CATEGORY[aksMake(make).lowercase()] ?: MAKE_CATEGORY[make.lowercase()]
        return if (slug != null) "$REMOTES_BY_MAKE/$slug" else REMOTES_BY_MAKE
    }

    internal fun aksMake(make: String): String {
        val first = make.split("/").first().trim()
        return when (first.lowercase()) {
            "mercedes-benz", "mercedes" -> "Mercedes"
            "ram" -> "RAM"
            "chevy" -> "Chevrolet"
            else -> first
        }
    }

    internal fun aksModel(model: String): String {
        var value = model.replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        value = value.split("/").first().trim()
        value = value.replace(Regex("""\s+(1500|2500|3500)(\s+HD)?$""", RegexOption.IGNORE_CASE), "")
        value = when (value.lowercase()) {
            "4runner" -> "4-Runner"
            else -> value
        }
        value = value.replace(Regex("""\b(ES|RX|GS|IS|LS|NX)\s+(\d{3}h?)\b""", RegexOption.IGNORE_CASE), "$1$2")
        return value
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20")

    internal fun isStated(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val v = value.trim()
        return !v.equals(UNSTATED, ignoreCase = true) &&
            !v.contains("not stated", ignoreCase = true) &&
            !v.equals("Not recorded", ignoreCase = true)
    }

    private fun looksLikeFccId(token: String): Boolean {
        val t = token.uppercase()
        if (t.length < 5) return false
        if (t in CHIP_FALSE_POSITIVES) return false
        if (t.startsWith("ID") && t.length <= 5) return false
        if (t.startsWith("PCF")) return false
        return t.any { it.isLetter() } && t.any { it.isDigit() }
    }

    private val FCC_LABELED = Regex(
        """FCC(?:\s*IDs?)?\s*[:#]?\s*([A-Z0-9][A-Z0-9-]{3,})""",
        RegexOption.IGNORE_CASE,
    )
    private val FCC_FAMILY = Regex(
        """\b(?:N5F-[A-Z0-9]+|OUCD[A-Z0-9-]+|M3N-?[A-Z0-9]{5,}|GQ4-[A-Z0-9]+|OHT-?[A-Z0-9]{5,}|HYQ[A-Z0-9]{2,}|KR5[A-Z0-9-]+|IYZ-?[A-Z0-9]+|SY5[A-Z0-9]+|YG0HUF[A-Z0-9]+|YGOHUF[A-Z0-9]+|NBG[A-Z0-9]+|CWTWB[A-Z0-9]+|MLBHLIK[A-Z0-9-]*|TQ8-[A-Z0-9-]+|CQOFD[A-Z0-9]+)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val OEM_FORD = Regex("""\b\d{3}-R\d{4}[A-Z]?\b""", RegexOption.IGNORE_CASE)
    private val OEM_CHRYSLER = Regex("""\b\d{8}[A-Z]{2}\b""", RegexOption.IGNORE_CASE)
    private val CHIP_FALSE_POSITIVES = setOf("ID49", "ID46", "ID46E", "ID4A", "ID63", "ID48")

    private val MAKE_CATEGORY = mapOf(
        "acura" to "honda-acura",
        "honda" to "honda-acura",
        "audi" to "audi-volkswagen",
        "volkswagen" to "audi-volkswagen",
        "bmw" to "bmw-mini",
        "mini" to "bmw-mini",
        "chrysler" to "chrysler-dodge-jeep-ram",
        "dodge" to "chrysler-dodge-jeep-ram",
        "jeep" to "chrysler-dodge-jeep-ram",
        "ram" to "chrysler-dodge-jeep-ram",
        "ford" to "ford-lincoln-mercury",
        "chevrolet" to "gm",
        "gmc" to "gm",
        "buick" to "gm",
        "cadillac" to "gm",
        "hyundai" to "hyundai-kia",
        "kia" to "hyundai-kia",
        "jaguar" to "jaguar-land-rover",
        "mazda" to "mazda",
        "mercedes-benz" to "mercedes",
        "mitsubishi" to "mitsubishi",
        "nissan" to "nissan-infiniti",
        "infiniti" to "nissan-infiniti",
        "subaru" to "subaru",
        "toyota" to "toyota-scion-lexus",
        "lexus" to "toyota-scion-lexus",
        "volvo" to "volvo",
    )
}
