package org.dsh.d75settings.domain

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Taxonomy/order tests against the real bundled catalog (test resource copy of
 * app/src/main/assets/catalog.json): 255 settings, section counts 83/29/16/89/19/8/11,
 * approved section order, and subgroup integrity.
 */
class TaxonomyTest {

    private val catalog: CatalogFile by lazy {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream("catalog.json")) {
            "catalog.json missing from test resources"
        }
        CatalogParser.parse(stream.bufferedReader().use { it.readText() })
    }

    private fun sectionCounts(): Map<Taxonomy.Section, Int> {
        val counts = mutableMapOf<Taxonomy.Section, Int>()
        for (s in catalog.settings) {
            val sec = Taxonomy.sectionOf(s.category, s.id)
            counts[sec] = (counts[sec] ?: 0) + 1
        }
        return counts
    }

    @Test
    fun catalogHas255Settings() {
        assertEquals(255, catalog.settings.size)
    }

    @Test
    fun sectionCountsMatchPlan() {
        val c = sectionCounts()
        assertEquals(83, c[Taxonomy.Section.APRS])
        assertEquals(29, c[Taxonomy.Section.DV])
        assertEquals(16, c[Taxonomy.Section.GPS])
        assertEquals(89, c[Taxonomy.Section.RADIO])
        assertEquals(19, c[Taxonomy.Section.AUDIO])
        assertEquals(8, c[Taxonomy.Section.DISPLAY])
        assertEquals(11, c[Taxonomy.Section.CONNECTIONS])
        // Favorites is virtual — nothing maps to it directly.
        assertEquals(0, c[Taxonomy.Section.FAVORITES] ?: 0)
        assertEquals(255, c.values.sum())
    }

    @Test
    fun sectionOrderIsApprovedOrder() {
        assertEquals(
            listOf(
                Taxonomy.Section.FAVORITES,
                Taxonomy.Section.APRS,
                Taxonomy.Section.DV,
                Taxonomy.Section.GPS,
                Taxonomy.Section.RADIO,
                Taxonomy.Section.AUDIO,
                Taxonomy.Section.DISPLAY,
                Taxonomy.Section.CONNECTIONS,
            ),
            Taxonomy.defaultOrder,
        )
    }

    @Test
    fun favoritesIsVirtualAndPinnedFirst() {
        assertTrue(Taxonomy.Section.FAVORITES.virtual)
        assertEquals(Taxonomy.Section.FAVORITES, Taxonomy.defaultOrder.first())
    }

    @Test
    fun dvAutoReplyLandsInDvSection() {
        // Plan §1: menu 312 lives in the raw `radio` category but belongs to D-STAR / DV.
        val s = catalog.settings.first { it.id == "dv.AutoReply" }
        assertEquals("radio", s.category)
        assertEquals(Taxonomy.Section.DV, Taxonomy.sectionOf(s.category, s.id))
    }

    @Test
    fun unknownCategoryFallsBackToRadioBasics() {
        assertEquals(Taxonomy.Section.RADIO, Taxonomy.sectionOf("nonsense", "nonsense.Id"))
    }

    @Test
    fun allSubgroupIdsExistInCatalog() {
        val ids = catalog.settings.mapTo(mutableSetOf()) { it.id }
        for ((section, groups) in Taxonomy.subOrder) {
            for (g in groups) {
                for (id in g.ids) {
                    assertTrue(
                        id in ids,
                        "subgroup '${g.name}' (${section.id}) references unknown id '$id'",
                    )
                }
            }
        }
    }

    @Test
    fun subgroupIdsAreUnique() {
        val seen = mutableSetOf<String>()
        for (groups in Taxonomy.subOrder.values) {
            for (g in groups) {
                for (id in g.ids) {
                    assertTrue(seen.add(id), "id '$id' appears in more than one subgroup")
                }
            }
        }
    }

    @Test
    fun subgroupLookupWorks() {
        assertEquals("Identity & Beacon Control", Taxonomy.subgroupOf("aprs.MyCallsign"))
        assertEquals("DV Auto Reply", Taxonomy.subgroupOf("dv.AutoReply"))
        assertNull(Taxonomy.subgroupOf("no.such.Id"))
    }
}