package xyz.udesh.coffeemusic.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import xyz.udesh.coffeemusic.data.subsonic.ServerAlbumSort
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.song
import xyz.udesh.coffeemusic.ui.compose.components.albumScrollLabel
import xyz.udesh.coffeemusic.ui.compose.components.letterOf
import xyz.udesh.coffeemusic.ui.compose.components.serverAlbumScrollLabel
import xyz.udesh.coffeemusic.ui.compose.components.songScrollLabel

class FastScrollerTest {

    private fun album(title: String, artist: String, year: Int) = Album(1, title, artist, year, 0)

    @Test
    fun `letters are the first letter, uppercase, without accents`() {
        assertEquals("A", letterOf("abba"))
        assertEquals("E", letterOf("Émilie Simon"))
        assertEquals("O", letterOf("Ólafur Arnalds"))
        // Leading punctuation is skipped.
        assertEquals("W", letterOf("(Whispers)"))
    }

    @Test
    fun `digits and names without letters go under hash`() {
        assertEquals("#", letterOf("2Pac"))
        assertEquals("#", letterOf("!!!"))
        assertEquals("#", letterOf(""))
        assertEquals("#", letterOf(null))
    }

    @Test
    fun `other scripts keep their own letter`() {
        assertEquals("Б", letterOf("бумбокс"))
    }

    @Test
    fun `song labels follow the sort`() {
        val s = song(1, title = "Roses", artist = "The Chainsmokers", album = "Bouquet", duration = 226_000, year = 2015)
        assertEquals("R", songScrollLabel(s, SortManager.SongSort.NAME))
        assertEquals("R", songScrollLabel(s, SortManager.SongSort.DEFAULT))
        assertEquals("T", songScrollLabel(s, SortManager.SongSort.ARTIST_NAME))
        assertEquals("B", songScrollLabel(s, SortManager.SongSort.ALBUM_NAME))
        assertEquals("2015", songScrollLabel(s, SortManager.SongSort.YEAR))
        assertEquals("3 min", songScrollLabel(s, SortManager.SongSort.DURATION))
        // Orders without a meaningful label show no bubble.
        assertNull(songScrollLabel(s, SortManager.SongSort.DATE))
        assertNull(songScrollLabel(s, SortManager.SongSort.TRACK_NUMBER))
    }

    @Test
    fun `album labels follow the sort, unknown years as a dash`() {
        val a = album("Instinct", "Angèle", 2026)
        assertEquals("I", albumScrollLabel(a, SortManager.AlbumSort.NAME))
        assertEquals("A", albumScrollLabel(a, SortManager.AlbumSort.ARTIST_NAME))
        assertEquals("2026", albumScrollLabel(a, SortManager.AlbumSort.YEAR))
        assertEquals("–", albumScrollLabel(album("Demo", "X", 0), SortManager.AlbumSort.YEAR))
        assertEquals("I", serverAlbumScrollLabel(a, ServerAlbumSort.NAME))
        assertEquals("A", serverAlbumScrollLabel(a, ServerAlbumSort.ARTIST))
        assertEquals("2026", serverAlbumScrollLabel(a, ServerAlbumSort.YEAR))
        assertNull(serverAlbumScrollLabel(a, ServerAlbumSort.NEWEST))
        assertNull(serverAlbumScrollLabel(a, ServerAlbumSort.RANDOM))
    }
}
