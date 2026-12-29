package com.twentyfourseven.myautosmart.vin

/** Local-only VIN validation (ISO 3779 / 49 CFR 565). Check digit is mandatory for North American VINs. */
object Vin {
    private val weights = intArrayOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)
    private const val YEAR_CODES = "ABCDEFGHJKLMNPRSTVWXY123456789" // 30-year cycle starting 1980

    fun transliterate(c: Char): Int? = when (c) {
        in '0'..'9' -> c - '0'
        'A', 'J' -> 1; 'B', 'K', 'S' -> 2; 'C', 'L', 'T' -> 3; 'D', 'M', 'U' -> 4
        'E', 'N', 'V' -> 5; 'F', 'W' -> 6; 'G', 'P', 'X' -> 7; 'H', 'Y' -> 8; 'R', 'Z' -> 9
        else -> null // I, O, Q and anything else are invalid
    }

    fun normalize(vin: String) = vin.trim().uppercase()

    fun computeCheckDigit(vin: String): Char? {
        val v = normalize(vin); if (v.length != 17) return null
        var sum = 0
        for (i in 0 until 17) sum += (transliterate(v[i]) ?: return null) * weights[i]
        val r = sum % 11
        return if (r == 10) 'X' else '0' + r
    }

    fun isValid(vin: String): Boolean { val v = normalize(vin); return v.length == 17 && computeCheckDigit(v) == v[8] }

    /**
     * Position 10 repeats every 30 years. Disambiguated with position 7 per NHTSA convention for
     * passenger cars/light trucks: numeric pos 7 => 1980-2009, letter => 2010-2039. Heuristic only.
     */
    fun modelYearCandidates(vin: String): List<Int> {
        val v = normalize(vin); if (v.length != 17) return emptyList()
        val idx = YEAR_CODES.indexOf(v[9]); if (idx < 0) return emptyList()
        return listOf(1980 + idx, 2010 + idx)
    }

    fun modelYear(vin: String): Int? {
        val c = modelYearCandidates(vin); if (c.isEmpty()) return null
        return if (normalize(vin)[6].isDigit()) c[0] else c[1]
    }

    fun wmi(vin: String): String? = normalize(vin).takeIf { it.length == 17 }?.substring(0, 3)

    fun region(vin: String): String? = when (normalize(vin).firstOrNull()) {
        in 'A'..'H' -> "Africa"; in 'J'..'R' -> "Asia"; in 'S'..'Z' -> "Europe"
        in '1'..'5' -> "North America"; '6', '7' -> "Oceania"; '8', '9' -> "South America"; else -> null
    }

    /** Small, well-known WMI table (manufacturer only). Unknown WMIs return null — never guessed. */
    private val WMI = mapOf(
        "1FA" to "Ford", "1FT" to "Ford (truck)", "1FM" to "Ford (MPV)", "1G1" to "Chevrolet", "1GC" to "Chevrolet (truck)",
        "1GT" to "GMC (truck)", "1G6" to "Cadillac", "1HG" to "Honda (USA)", "1J4" to "Jeep", "1C4" to "Chrysler/Jeep/Dodge",
        "1C6" to "Ram", "1N4" to "Nissan (USA)", "2HG" to "Honda (Canada)", "2T1" to "Toyota (Canada)", "3FA" to "Ford (Mexico)",
        "3VW" to "Volkswagen (Mexico)", "4T1" to "Toyota (USA)", "5YJ" to "Tesla", "5UX" to "BMW (USA SUV)", "JHM" to "Honda",
        "JN1" to "Nissan", "JT2" to "Toyota", "JTD" to "Toyota", "KMH" to "Hyundai", "KNA" to "Kia", "SAL" to "Land Rover",
        "WAU" to "Audi", "WBA" to "BMW", "WDB" to "Mercedes-Benz", "WDD" to "Mercedes-Benz", "WP0" to "Porsche",
        "WVW" to "Volkswagen", "YV1" to "Volvo", "ZFF" to "Ferrari",
    )
    fun manufacturer(vin: String): String? = wmi(vin)?.let { WMI[it] }

    data class Decoded(val vin: String, val valid: Boolean, val wmi: String?, val manufacturer: String?, val region: String?, val modelYear: Int?)
    fun decode(vin: String): Decoded = normalize(vin).let { Decoded(it, isValid(it), wmi(it), manufacturer(it), region(it), modelYear(it)) }
}
