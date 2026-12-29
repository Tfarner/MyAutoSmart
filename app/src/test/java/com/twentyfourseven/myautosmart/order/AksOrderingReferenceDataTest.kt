package com.twentyfourseven.myautosmart.order

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.twentyfourseven.myautosmart.data.ReferenceDataSeeder
import com.twentyfourseven.myautosmart.data.Verification
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class AksOrderingReferenceDataTest {
    private data class Classified(val vehicle: String, val plan: AksOrdering.Plan, val card: AksOrdering.Card)

    private fun classifyAll(): List<Classified> {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val root = JSONObject(ReferenceDataSeeder.readAsset(ctx))
        val sources = root.getJSONArray("sources")
        val byId = HashMap<String, JSONObject>()
        for (i in 0 until sources.length()) {
            val s = sources.getJSONObject(i)
            byId[s.getString("id")] = s
        }
        val out = ArrayList<Classified>()
        val vehicles = root.getJSONArray("vehicles")
        for (i in 0 until vehicles.length()) {
            val v = vehicles.getJSONObject(i)
            val keys = v.getJSONArray("keyBlanks")
            for (j in 0 until keys.length()) {
                val k = keys.getJSONObject(j)
                val src = byId.getValue(k.getString("source"))
                val urls = LinkedHashSet<String>()
                urls += Verification.urlsFromJson(src)
                urls += Verification.urlsFromJson(k)
                val fv = k.optJSONObject("fieldVerification")
                if (fv != null) {
                    val fields = fv.keys()
                    while (fields.hasNext()) {
                        urls += Verification.urlsFromJson(fv.getJSONObject(fields.next()), pipeKey = null)
                    }
                }
                val card = AksOrdering.Card(
                    blankKeyway = k.getString("blankKeyway"),
                    transponderChip = k.getString("transponderChip"),
                    remoteFreq = k.getString("remoteFreq"),
                    fccId = k.optString("fccId").takeIf { it.isNotBlank() },
                    oemPartNumbers = k.optString("oemPartNumbers").takeIf { it.isNotBlank() },
                    sourceName = src.getString("sourceName"),
                    sourceUrls = urls.toList(),
                    make = v.getString("make"),
                    model = v.getString("model"),
                    yearFrom = v.getInt("yearFrom"),
                    yearTo = v.getInt("yearTo"),
                )
                out += Classified("${v.getString("make")} ${v.getString("model")}", AksOrdering.plan(card), card)
            }
        }
        return out
    }

    @Test fun everyKeyCardGetsAtLeastOneAksAction() {
        val cards = classifyAll()
        assertTrue(cards.size >= 100)
        for (c in cards) {
            assertTrue("${c.vehicle} has no AKS action", c.plan.actions.isNotEmpty())
            for (a in c.plan.actions) {
                assertTrue(a.url.startsWith("https://www.americankeysupply.com/"))
                assertFalse(a.url.contains("Not stated", ignoreCase = true))
                assertFalse((a.query ?: "").contains("Not stated", ignoreCase = true))
                when (a.kind) {
                    AksOrdering.Kind.SEARCH ->
                        assertTrue(a.url.startsWith("https://www.americankeysupply.com/search.php?search_query="))
                    AksOrdering.Kind.PRODUCT ->
                        assertTrue(AksOrdering.isAksProductUrl(a.url))
                    AksOrdering.Kind.VEHICLE -> {
                        assertTrue(a.url.contains("seekmodo_ymm=1"))
                        assertFalse(a.url.contains("Sierra") && a.url.contains("Silverado"))
                    }
                    AksOrdering.Kind.CATEGORY ->
                        assertTrue(a.url.startsWith("https://www.americankeysupply.com/category/automotive/remotes/remotes-by-make"))
                }
                if (a.kind == AksOrdering.Kind.SEARCH) assertFalse((a.query ?: "").contains("-"))
            }
        }
    }

    @Test fun exactProductPagesOnlyWhenCitedAndUnambiguous() {
        val cards = classifyAll()
        val exact = cards.filter { it.plan.opensExactProduct }
        val search = cards.filter { !it.plan.opensExactProduct }
        assertTrue("expected some exact AKS product pages, got ${exact.size}", exact.isNotEmpty())
        assertTrue("expected some search fallbacks, got ${search.size}", search.isNotEmpty())
        for (c in exact) {
            val urls = AksOrdering.aksProductUrls(c.card)
            assertEquals(1, urls.size)
            assertEquals(urls.single(), c.plan.actions.first().url)
            assertTrue(c.plan.actions.first().kind == AksOrdering.Kind.PRODUCT)
            assertTrue(AksOrdering.statedFccIds(c.card).size <= 1)
        }
    }

    @Test fun citedMatchingProductPagesOpenExactly() {
        val cards = classifyAll()
        fun cardWithUrl(fragment: String) = cards.single { fragment in AksOrdering.aksProductUrls(it.card).joinToString() }
        assertTrue(cardWithUrl("n5f-a08tda-oem-refurb").plan.opensExactProduct)
        assertTrue(cardWithUrl("hyq1ea-oem-new").plan.opensExactProduct)
        assertTrue(cardWithUrl("oht692713aa-oem-new").plan.opensExactProduct)
        val jlFamily = cards.filter { urls -> "oht1130261-brk" in AksOrdering.aksProductUrls(urls.card).joinToString() }
        assertEquals(2, jlFamily.size)
        assertTrue(jlFamily.all { it.plan.opensExactProduct })
        assertTrue(cardWithUrl("ygohuf8423-oem-refurb").plan.opensExactProduct)
        assertTrue(cardWithUrl("nbgidgng1-id49").plan.opensExactProduct)
    }

    @Test fun multiFccCardsOfferOneSearchPerId() {
        val cards = classifyAll()
        val bmw = cards.single { it.vehicle == "BMW X5 (E70)" }
        assertFalse(bmw.plan.opensExactProduct)
        assertEquals(
            setOf("KR55WK49127", "KR55WK49145", "KR55WK49147"),
            bmw.plan.actions.map { it.query }.toSet(),
        )
        assertTrue(bmw.plan.actions.all { it.url.contains("search_query=KR55WK") && !it.url.contains("-") })
    }

    @Test fun cardsWithoutFccOrOemDoNotUseBroadKeywordQueries() {
        val cards = classifyAll()
        val fallback = cards.filter {
            AksOrdering.statedFccIds(it.card).isEmpty() && AksOrdering.statedOemParts(it.card).isEmpty()
        }
        assertTrue(fallback.isNotEmpty())
        for (c in fallback) {
            assertTrue(c.plan.actions.all { it.kind == AksOrdering.Kind.VEHICLE || it.kind == AksOrdering.Kind.CATEGORY })
            assertTrue(c.plan.actions.none { (it.query ?: "").contains("ID49") || (it.query ?: "").contains("Sierra") })
        }
    }
}
