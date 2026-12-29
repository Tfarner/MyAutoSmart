package com.twentyfourseven.myautosmart.order

import org.junit.Assert.*
import org.junit.Test

class AksOrderingTest {
    private fun card(
        blank: String = "HU101",
        chip: String = "NXP Hitag Pro ID49 (128-bit)",
        remote: String = "315 MHz",
        fccId: String? = null,
        oem: String? = null,
        sourceUrls: List<String> = listOf("https://example.com/key"),
        make: String = "Ford",
        model: String = "F-150",
    ) = AksOrdering.Card(
        blankKeyway = blank,
        transponderChip = chip,
        remoteFreq = remote,
        fccId = fccId,
        oemPartNumbers = oem,
        sourceUrls = sourceUrls,
        make = make,
        model = model,
    )

    @Test fun searchUrlUsesLiveStorefrontFormat() {
        assertEquals(
            "https://www.americankeysupply.com/search.php?search_query=N5F-A08TDA",
            AksOrdering.searchUrl("N5F-A08TDA"),
        )
        assertEquals(
            "https://www.americankeysupply.com/search.php?search_query=Ford%20F-150%20ID49",
            AksOrdering.searchUrl("Ford F-150 ID49"),
        )
    }

    @Test fun opensExactAksProductWhenSourceCitesMatchingPage() {
        val plan = AksOrdering.plan(
            card(
                remote = "902 MHz",
                fccId = "N5F-A08TDA",
                sourceUrls = listOf(
                    "https://www.transpondery.com/transponder_catalog/ford_transponder_catalog.html",
                    "https://www.americankeysupply.com/product/ford-2015-2023-4-btn-remote-flip-key-w-rs-n5f-a08tda-oem-refurb-no-logo-12430",
                ),
            )
        )
        assertTrue(plan.opensExactProduct)
        assertEquals(AksOrdering.Kind.PRODUCT, plan.actions.single().kind)
        assertTrue(plan.actions.single().url.contains("/product/"))
        assertTrue(plan.actions.single().label.contains("Open AKS product page"))
        assertTrue(plan.actions.single().label.contains("N5F-A08TDA"))
    }

    @Test fun volvoZeroOhConfusionStillMatchesCitedProduct() {
        val plan = AksOrdering.plan(
            card(
                fccId = "YG0HUF8423",
                sourceUrls = listOf("https://www.americankeysupply.com/product/volvo-2016-2021-4-button-smart-key-w-trunk-ygohuf8423-oem-refurb-great"),
                make = "Volvo",
                model = "XC90 / XC60 / S60 / V60 (SPA)",
            )
        )
        assertTrue(plan.opensExactProduct)
    }

    @Test fun conflictingFccIdsFallBackToSeparateSearches() {
        val plan = AksOrdering.plan(
            card(
                fccId = "GQ4-76T, OHT-4882056",
                sourceUrls = listOf("https://www.americankeysupply.com/product/ram-1500-pickup-2019-2024-4-btn-smart-key-w-start-oht-4882056-oem-new-12237"),
                make = "Ram",
                model = "1500",
            )
        )
        assertFalse(plan.opensExactProduct)
        assertEquals(setOf("GQ4-76T", "OHT-4882056"), plan.actions.map { it.query }.toSet())
        assertTrue(plan.actions.all { it.kind == AksOrdering.Kind.SEARCH })
        assertTrue(plan.actions.none { "/product/" in it.url })
    }

    @Test fun slashSeparatedFccIdsBecomeSeparateTaps() {
        val plan = AksOrdering.plan(
            card(fccId = "SY5DMFNA433 / SY5HMFNA04", make = "Hyundai", model = "Santa Fe (DM)")
        )
        assertEquals(listOf("SY5DMFNA433", "SY5HMFNA04"), plan.actions.map { it.query })
    }

    @Test fun fccIdPreferredOverOemPartNumber() {
        val plan = AksOrdering.plan(
            card(fccId = "OUCD6000022", oem = "164-R8130", model = "Escape")
        )
        assertEquals(listOf("OUCD6000022"), plan.actions.map { it.query })
        assertEquals("Search AKS for FCC OUCD6000022", plan.actions.single().label)
    }

    @Test fun oemPartUsedWhenNoFccId() {
        val plan = AksOrdering.plan(card(oem = "164-R8130"))
        assertEquals(listOf("164-R8130"), plan.actions.map { it.query })
        assertEquals("Search AKS for part 164-R8130", plan.actions.single().label)
    }

    @Test fun severalOemPartsGetOneTapEach() {
        val plan = AksOrdering.plan(card(oem = "164-R8197, JL1T-15K601-AC", model = "Bronco Sport"))
        assertEquals(listOf("164-R8197", "JL1T-15K601-AC"), plan.actions.map { it.query })
        assertEquals(2, plan.actions.size)
    }

    @Test fun placeholdersAreNeverSearched() {
        val plan = AksOrdering.plan(
            card(
                blank = "HU100",
                chip = "Not stated in cited sources",
                remote = "Not stated in cited sources",
                fccId = "M3N-32337100",
                make = "Chevrolet/GMC",
                model = "Silverado 1500 / Sierra 1500",
            )
        )
        val queries = plan.actions.map { it.query ?: it.url }
        assertTrue(queries.none { it.contains("Not stated", ignoreCase = true) })
        assertEquals("M3N-32337100", plan.actions.single().query)
    }

    @Test fun unstatedFccAndOemAreIgnored() {
        val plan = AksOrdering.plan(
            card(
                fccId = "Not stated in cited sources",
                oem = "Not stated in cited sources",
                model = "Explorer",
            )
        )
        assertEquals("Ford Explorer ID49", plan.actions.single().query)
        assertFalse(plan.actions.single().query!!.contains("Not stated"))
    }

    @Test fun vehicleAndChipUsedWhenNoFccOem() {
        val plan = AksOrdering.plan(card(model = "Explorer"))
        assertEquals("Ford Explorer ID49", plan.actions.single().query)
        assertTrue(plan.actions.single().label.contains("Search AKS for"))
    }

    @Test fun conflictedChipFallsBackToVehicleWithoutPlaceholder() {
        val plan = AksOrdering.plan(
            card(
                blank = "Reported as Y170 or Y159/Y172 - confirm",
                chip = "Hitag AES ID4A",
                remote = "Not stated in cited sources",
                make = "Dodge",
                model = "Charger / Challenger",
            )
        )
        assertEquals("Dodge Charger Challenger ID4A", plan.actions.single().query)
        assertFalse(plan.actions.single().query!!.contains("Not stated"))
    }

    @Test fun productPageNotUsedWhenSlugDoesNotMatchCardFcc() {
        val plan = AksOrdering.plan(
            card(
                fccId = "OUCD6000022",
                sourceUrls = listOf("https://www.americankeysupply.com/product/ford-2015-2023-4-btn-remote-flip-key-w-rs-n5f-a08tda-oem-refurb-no-logo-12430"),
            )
        )
        assertFalse(plan.opensExactProduct)
        assertEquals("OUCD6000022", plan.actions.single().query)
    }

    @Test fun vehicleBrowseUsesMakeAndModel() {
        assertEquals(
            "https://www.americankeysupply.com/search.php?search_query=Ford%20F-150",
            AksOrdering.vehicleBrowseUrl("Ford", "F-150"),
        )
    }
}
