package org.dsh.d75settings.domain

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Drift/coverage guard for the shipped descriptions asset: parses
 * app/src/main/assets/descriptions.json and docs/manual-descriptions-v2.json
 * (source of truth) from the repo, resolved by walking up from the test working
 * dir until the docs file is found. Deliberately reads the real bundled catalog
 * asset, not the test-resource copy.
 */
class DescriptionsTest {

    private fun repoRoot(): File {
        val cwd = checkNotNull(System.getProperty("user.dir"))
        var dir: File? = File(cwd)
        while (dir != null) {
            if (dir.resolve("docs/manual-descriptions-v2.json").isFile) return dir
            dir = dir.parentFile
        }
        error("docs/manual-descriptions-v2.json not found above $cwd")
    }

    private val root: File by lazy { repoRoot() }

    private val asset: Map<String, SettingDescription> by lazy {
        DescriptionsParser.parse(root.resolve("app/src/main/assets/descriptions.json").readText())
    }

    private val docs: Map<String, SettingDescription> by lazy {
        // Same parser: `ref` is an unknown key and is ignored.
        DescriptionsParser.parse(root.resolve("docs/manual-descriptions-v2.json").readText())
    }

    private val catalogIds: Set<String> by lazy {
        val text = root.resolve("app/src/main/assets/catalog.json").readText()
        CatalogParser.parse(text).settings.mapTo(mutableSetOf()) { it.id }
    }

    @Test
    fun bothFilesHave255Entries() {
        assertEquals(255, asset.size)
        assertEquals(255, docs.size)
    }

    @Test
    fun idsMatchEachOtherAndTheBundledCatalog() {
        assertEquals(docs.keys, asset.keys)
        assertEquals(catalogIds, asset.keys)
    }

    @Test
    fun everyEntryNonBlankAndEqualToFile() {
        for ((id, d) in asset) {
            assertTrue(d.what.isNotBlank(), "$id: what is blank")
            assertTrue(d.input.isNotBlank(), "$id: input is blank")
            val doc = docs[id]!!
            assertEquals(doc.what, d.what, "$id: what drifted from docs")
            assertEquals(doc.input, d.input, "$id: input drifted from docs")
        }
    }

    @Test
    fun noDocsRefsPointersInAsset() {
        for ((id, d) in asset) {
            assertTrue(!d.what.contains("docs/refs"), "$id: what contains a docs/refs pointer")
            assertTrue(!d.input.contains("docs/refs"), "$id: input contains a docs/refs pointer")
        }
    }

    @Test
    fun longestWhatWithinSanityBound() {
        val longest = asset.values.maxOf { it.what.length }
        assertTrue(longest < 1000, "longest what is $longest chars (bound 1000)")
    }
}