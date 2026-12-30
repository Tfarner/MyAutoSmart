package com.twentyfourseven.myautosmart.radio

/**
 * Honda/Acura radio anti-theft helper.
 *
 * There is NO public serial->code algorithm to implement: Honda codes are a
 * database lookup by radio serial (+ VIN/owner verification). GitHub search
 * (2026-12-29) found only a no-license Arduino brute-forcer for 03-07 Accord
 * 7BK0 radios and Ford/Renault calculators -- nothing lawful/useful to copy
 * for Honda. This helper therefore does the legitimate locksmith workflow:
 * validate/normalize the serial, explain how to display it, and point to
 * Honda's official lookup. Owner-authorized radio unlock is normal trade work;
 * verify ownership/authorization and record serial+code on the invoice.
 */
object HondaRadio {
    const val OFFICIAL_LOOKUP_URL = "https://radio-navicode.honda.com"
    const val ACURA_LOOKUP_URL = "https://radio-navicode.acura.com"

    /** Honda serials vary by year/model (often 8 digits, sometimes alphanumeric). Accept 6-12 alphanumerics, reject junk. */
    fun normalizeSerial(raw: String): String? {
        val s = raw.uppercase().filter { it.isLetterOrDigit() }
        return s.takeIf { it.length in 6..12 && it.any { c -> c.isDigit() } }
    }

    /** Displayed serials are often two 4-digit groups; format for reading back to the customer/Honda. */
    fun formatSerial(raw: String): String? = normalizeSerial(raw)?.let {
        if (it.length == 8) it.substring(0, 4) + " " + it.substring(4) else it
    }

    /** Honda radio codes are 4 or 5 digits; many 2000s units use digits 1-6 only (preset buttons). */
    fun isPlausibleCode(raw: String): Boolean {
        val c = raw.trim()
        return (c.length == 4 || c.length == 5) && c.all { it.isDigit() }
    }
    fun usesPresetDigitsOnly(raw: String): Boolean = isPlausibleCode(raw) && raw.trim().all { it in '1'..'6' }

    val serialDisplaySteps: List<String> = listOf(
        "Try the glovebox/owner-manual code card first.",
        "Many Honda/Acura units: ignition ON, radio OFF, hold preset 1 + 6, press Power -- serial displays in two groups.",
        "If that fails, the serial is on the radio chassis label (unit removal) -- photograph it before disconnecting.",
        "Retrieve the code from Honda's official lookup with serial + VIN, or via dealer/NASTF LSID channels.",
        "Enter with preset buttons. After repeated wrong entries the unit locks (often ~1 hour powered-on) -- do not guess.",
    )
}
