package xyz.udesh.coffeemusic.ui.compose.discover

import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.udesh.coffeemusic.data.recs.CachedSection
import xyz.udesh.coffeemusic.data.recs.RecCategory
import xyz.udesh.coffeemusic.data.recs.RecItem

class DiscoverSectionsTest {

    private fun item(mbid: String) = RecItem(mbid, "release-group", mbid)
    private val first = RecCategory.entries[0]
    private val second = RecCategory.entries[1]

    @Test
    fun `cached sections come in page order, unknown categories left out`() {
        val cached = listOf(CachedSection(second.name, 1, listOf(item("b"))), CachedSection("GONE", 1, listOf(item("x"))),
                CachedSection(first.name, 2, listOf(item("a"))))
        assertEquals(listOf(first, second), cachedSections(cached).map { it.category })
    }

    @Test
    fun `failed sections show the cached items and keep their error, loaded ones replace the cache`() {
        val cached = listOf(CachedSection(first.name, 5, listOf(item("old1"))), CachedSection(second.name, 5, listOf(item("old2"))))
        val loaded = listOf(DiscoverSection(first, listOf(item("new1")), 9), DiscoverSection(second, emptyList(), 0, error = "Offline"))
        val merged = withCachedFallback(loaded, cached)
        assertEquals(listOf("new1"), merged[0].items.map { it.mbid })
        assertEquals(9, merged[0].total)
        assertEquals(listOf("old2"), merged[1].items.map { it.mbid })
        assertEquals("Offline", merged[1].error)
    }

    @Test
    fun `without a cache, failed sections stay empty`() {
        val loaded = listOf(DiscoverSection(first, emptyList(), 0, error = "Offline"))
        assertEquals(loaded, withCachedFallback(loaded, null))
    }
}
