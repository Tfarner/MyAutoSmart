package com.twentyfourseven.myautosmart.order

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Builds American Key Supply (AKS) order links from a key card's stated identifiers.
 *
 * Live storefront search (confirmed on americankeysupply.com): GET
 * `https://www.americankeysupply.com/search.php?search_query=...`
 */
object AksOrdering {
    const val SEARCH_BASE = "https://www.americankeysupply.com/search.php"
    const val REMINDER = "Confirm the button count and part number on the original fob before buying."
    const val UNSTATED = "Not stated in cited sources"

    enum class Kind { PRODUCT, SEARCH }

    data class Action(
        val label: String,
        val url: String,
        val kind: Kind,
        val query: String? = null,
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
        val sourceUrl: String? = null,
    )

    fun searchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8).replace("+", "%20")
        return "$SEARCH_BASE?search_query=$encoded"
    }

    fun vehicleBrowseUrl(make: String, model: String): String =
        searchUrl(cleanVehicleQuery(make, model))

    fun plan(card: Card): Plan {
        val fccIds = statedFccIds(card)
        val oemParts = statedOemParts(card)
        val productUrls = aksProductUrls(card)

        if (productUrls.size == 1 && canOpenExactProduct(fccIds, oemParts, productUrls.single())) {
            val id = fccIds.singleOrNull() ?: oemParts.singleOrNull()
            val label = if (id != null) "Open AKS product page ($id)" else "Open AKS product page"
            return Plan(listOf(Action(label, productUrls.single(), Kind.PRODUCT)), opensExactProduct = true)
        }

        val actions = when {
            fccIds.isNotEmpty() -> fccIds.map { id ->
                Action("Search AKS for FCC $id", searchUrl(id), Kind.SEARCH, id)
            }
            oemParts.isNotEmpty() -> oemParts.map { pn ->
                Action("Search AKS for part $pn", searchUrl(pn), Kind.SEARCH, pn)
            }
            else -> listOf(fallbackSearch(card))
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
            .filter { url ->
                val lower = url.lowercase()
                (lower.startsWith("https://") || lower.startsWith("http://")) &&
                    "americankeysupply.com" in lower &&
                    "/product/" in lower
            }
            .distinct()
    }

    internal fun splitIdentifiers(value: String): List<String> =
        value.split(Regex("""\s*(?:,|/|\bor\b|\bvs\b)\s*""", RegexOption.IGNORE_CASE))
            .map { it.trim().trimEnd('.', ';') }
            .filter { it.isNotBlank() && isStated(it) }
            .distinct()

    internal fun extractFccIds(text: String): List<String> {
        val found = LinkedHashSet<String>()
        FCC_LABELED.findAll(text).forEach { m ->
            val token = m.groupValues[1].trim().trimEnd('.', ',', ';', ')')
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

    internal fun extractKeyways(text: String): List<String> {
        val found = LinkedHashSet<String>()
        KEYWAY.findAll(text).forEach { found += it.value.uppercase() }
        return found.toList()
    }

    internal fun extractChip(chipField: String): String? {
        if (!isStated(chipField) || isConflicted(chipField)) return null
        return CHIP.find(chipField)?.value?.uppercase()
    }

    private fun canOpenExactProduct(fccIds: List<String>, oemParts: List<String>, productUrl: String): Boolean {
        if (fccIds.size > 1 || oemParts.size > 1 && fccIds.isEmpty()) return false
        if (fccIds.size == 1) return slugContains(productUrl, fccIds.single())
        if (oemParts.size == 1) return slugContains(productUrl, oemParts.single())
        return fccIds.isEmpty() && oemParts.isEmpty()
    }

    private fun slugContains(productUrl: String, identifier: String): Boolean {
        val slug = normalizeSlug(productUrl)
        val id = normalizeSlug(identifier)
        return id.isNotBlank() && id in slug
    }

    /** Compare product slugs loosely: ignore hyphens and treat 0/O as the same glyph. */
    private fun normalizeSlug(value: String): String =
        value.lowercase().replace("-", "").replace("0", "o")

    private fun fallbackSearch(card: Card): Action {
        val chip = extractChip(card.transponderChip)
        val keyways = extractKeyways(card.blankKeyway.takeIf(::isStated) ?: "")
        val vehicle = cleanVehicleQuery(card.make, card.model)
        val query = when {
            chip != null && vehicle.isNotBlank() -> "$vehicle $chip"
            keyways.size == 1 && isStated(card.blankKeyway) && !isConflicted(card.blankKeyway) -> keyways.single()
            vehicle.isNotBlank() -> vehicle
            keyways.isNotEmpty() -> keyways.first()
            else -> "automotive key"
        }
        val label = when {
            chip != null && vehicle.isNotBlank() -> "Search AKS for $vehicle $chip"
            keyways.size == 1 && isStated(card.blankKeyway) && !isConflicted(card.blankKeyway) ->
                "Search AKS for keyway ${keyways.single()}"
            else -> "Search AKS for $query"
        }
        return Action(label, searchUrl(query), Kind.SEARCH, query)
    }

    private fun cleanVehicleQuery(make: String, model: String): String {
        val makeClean = make.replace('/', ' ').replace(Regex("\\s+"), " ").trim()
        val modelClean = model
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace('/', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        return listOf(makeClean, modelClean).filter { it.isNotBlank() }.joinToString(" ")
    }

    internal fun isStated(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val v = value.trim()
        return !v.equals(UNSTATED, ignoreCase = true) &&
            !v.contains("not stated", ignoreCase = true) &&
            !v.equals("Not recorded", ignoreCase = true)
    }

    private fun isConflicted(value: String): Boolean {
        val v = value.lowercase()
        return " or " in v || "reported as" in v || " vs " in v || "either" in v ||
            (value.contains('/') && extractKeyways(value).size > 1)
    }

    private fun looksLikeFccId(token: String): Boolean {
        val t = token.uppercase()
        if (t.length < 5) return false
        if (t in CHIP_FALSE_POSITIVES) return false
        if (t.startsWith("ID") && t.length <= 5) return false
        if (t.startsWith("PCF")) return false
        if (KEYWAY.matches(t)) return false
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
    private val KEYWAY = Regex("""\b(?:HU\d{2,3}[A-Z]?|SIP22|CY24|Y1\d{2}|B1\d{2}(?:-PT)?|H128-PT|LXP90|DA34)\b""", RegexOption.IGNORE_CASE)
    private val CHIP = Regex("""\bID\d{1,2}[A-Z]?\b""", RegexOption.IGNORE_CASE)
    private val CHIP_FALSE_POSITIVES = setOf("ID49", "ID46", "ID46E", "ID4A", "ID63", "ID48")
}
