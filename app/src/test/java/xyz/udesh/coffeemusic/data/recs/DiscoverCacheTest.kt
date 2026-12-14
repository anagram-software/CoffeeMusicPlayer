package xyz.udesh.coffeemusic.data.recs

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DiscoverCacheTest {

    @get:Rule val folder = TemporaryFolder()

    private val sections = listOf(CachedSection("SONGS", 40, listOf(RecItem("s1", "recording", "Song", reason = listOf("You have X")))))

    private fun cache() = DiscoverCache(File(folder.root, "discover.json"))

    @Test
    fun `reads back what it wrote, for the same owner only`() = runBlocking {
        cache().write("me", sections)
        assertEquals(sections, cache().read("me"))
        assertNull(cache().read("someone else"))
    }

    @Test
    fun `nothing cached, or a broken file, reads as nothing`() = runBlocking {
        assertNull(cache().read("me"))
        File(folder.root, "discover.json").writeText("{ not json")
        assertNull(cache().read("me"))
    }

    @Test
    fun `clear removes it`() = runBlocking {
        cache().write("me", sections)
        cache().clear()
        assertNull(cache().read("me"))
    }
}
