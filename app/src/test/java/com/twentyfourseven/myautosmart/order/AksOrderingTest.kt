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
        yearFrom: Int? = 2015,
        yearTo: Int? = 2020,
    ) = AksOrdering.Card(
        blankKeyway = blank,
        transponderChip = chip,
        remoteFreq = remote,
        fccId = fccId,
        oemPartNumbers = oem,
        sourceUrls = sourceUrls,
        make = make,
        model = model,
        yearFrom = yearFrom,
        yearTo = yearTo,
    )

    @Test fun identifierSearchUsesHyphenlessSeekmodoQuery() {
        assertEquals(
            "https://www.americankeysupply.com/search.php?search_query=N5FA08TDA",
            AksOrdering.identifierSearchUrl("N5F-A08TDA"),
        )
        assertEquals(
            "https://www.americankeysupply.com/search.php?search_query=164R8197",
            AksOrdering.identifierSearchUrl("164-R8197"),
        )
    }

    @Test fun opensExactAksProductAndOffersOtherVersions() {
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
        assertEquals(2, plan.actions.size)
        assertEquals(AksOrdering.Kind.PRODUCT, plan.actions[0].kind)
        assertTrue(plan.actions[0].primary)
        assertTrue(plan.actions[0].label.contains("N5F-A08TDA"))
        assertEquals(AksOrdering.Kind.SEARCH, plan.actions[1].kind)
        assertFalse(plan.actions[1].primary)
        assertEquals("https://www.americankeysupply.com/search.php?search_query=N5FA08TDA", plan.actions[1].url)
        assertTrue(plan.actions[1].label.contains("See other AKS versions"))
    }

    @Test fun rejectsLookalikeHostsThatOnlyContainTheBrandText() {
        assertFalse(AksOrdering.isAksProductUrl("https://evil.example/americankeysupply.com/product/foo"))
        assertFalse(AksOrdering.isAksProductUrl("https://americankeysupply.com.evil.example/product/foo"))
        assertTrue(AksOrdering.isAksProductUrl("https://www.americankeysupply.com/product/foo"))
        val plan = AksOrdering.plan(
            card(
                fccId = "N5F-A08TDA",
                sourceUrls = listOf("https://not-aks.example/?next=https://www.americankeysupply.com/product/ford-n5f-a08tda"),
            )
        )
        assertFalse(plan.opensExactProduct)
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
        assertEquals(setOf("GQ476T", "OHT4882056"), plan.actions.map { it.query }.toSet())
        assertTrue(plan.actions.all { it.kind == AksOrdering.Kind.SEARCH })
        assertTrue(plan.actions.none { "/product/" in it.url })
    }

    @Test fun parentheticalNotesAreStrippedFromIdentifiers() {
        val plan = AksOrdering.plan(card(fccId = "HYQ1EA (Smart Key)", oem = "164-R8130 (flip)"))
        assertEquals("HYQ1EA", plan.actions.single().query)
        assertFalse(plan.actions.single().url.contains("Smart"))
    }

    @Test fun fccIdPreferredOverOemPartNumber() {
        val plan = AksOrdering.plan(card(fccId = "OUCD6000022", oem = "164-R8130", model = "Escape"))
        assertEquals(listOf("OUCD6000022"), plan.actions.map { it.query })
        assertEquals("Search AKS for FCC OUCD6000022", plan.actions.single().label)
    }

    @Test fun severalOemPartsGetOneTapEach() {
        val plan = AksOrdering.plan(card(oem = "164-R8197, JL1T-15K601-AC", model = "Bronco Sport"))
        assertEquals(listOf("164R8197", "JL1T15K601AC"), plan.actions.map { it.query })
        assertEquals(2, plan.actions.size)
    }

    @Test fun placeholdersAreNeverSearched() {
        val plan = AksOrdering.plan(
            card(
                chip = "Not stated in cited sources",
                remote = "Not stated in cited sources",
                fccId = "M3N-32337100",
                make = "Chevrolet/GMC",
                model = "Silverado 1500 / Sierra 1500",
            )
        )
        val queries = plan.actions.map { it.query ?: it.url }
        assertTrue(queries.none { it.contains("Not stated", ignoreCase = true) })
        assertEquals("M3N32337100", plan.actions.single().query)
    }

    @Test fun cardsWithoutIdentifiersOpenYearMakeModelResults() {
        val plan = AksOrdering.plan(card(model = "Focus", yearFrom = 2012, yearTo = 2018))
        assertEquals(AksOrdering.Kind.VEHICLE, plan.actions.single().kind)
        assertEquals(
            "https://www.americankeysupply.com/search.php?search_query=*&seekmodo_ymm=1&seekmodo_vmk=Ford&seekmodo_vmd=Focus&seekmodo_vy=2018",
            plan.actions.single().url,
        )
        assertFalse(plan.actions.single().url.contains("ID49"))
    }

    @Test fun dualModelsAreNotJammedIntoOneQuery() {
        val plan = AksOrdering.plan(
            card(
                chip = "Hitag 2 Extended ID46E",
                make = "Chevrolet/GMC",
                model = "Silverado 1500 / Sierra 1500",
                yearFrom = 2014,
                yearTo = 2018,
            )
        )
        val url = plan.actions.single().url
        assertTrue(url.contains("seekmodo_vmk=Chevrolet"))
        assertTrue(url.contains("seekmodo_vmd=Silverado"))
        assertFalse(url.contains("Sierra"))
        assertFalse(url.contains("GMC"))
        assertTrue(url.contains("seekmodo_vy=2018"))
    }

    @Test fun unstatedFccAndOemAreIgnored() {
        val plan = AksOrdering.plan(
            card(
                fccId = "Not stated in cited sources",
                oem = "Not stated in cited sources",
                model = "Explorer",
            )
        )
        assertEquals(AksOrdering.Kind.VEHICLE, plan.actions.single().kind)
        assertTrue(plan.actions.single().url.contains("seekmodo_vmd=Explorer"))
        assertFalse(plan.actions.single().url.contains("Not"))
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

    @Test fun vehicleBrowseUsesMappedYmmUrl() {
        assertEquals(
            "https://www.americankeysupply.com/search.php?search_query=*&seekmodo_ymm=1&seekmodo_vmk=Ford&seekmodo_vmd=F-150&seekmodo_vy=2018",
            AksOrdering.vehicleBrowseUrl("Ford", "F-150", 2018),
        )
    }
}
