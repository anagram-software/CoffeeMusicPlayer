package xyz.udesh.coffeemusic.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Playlist

class LibraryPinsTest {

    private val album = Pin.of(Album(7, "Album", "Artist", 2001, 0, remoteId = "al-1", coverArt = "al-1_abc"))
    private val userPlaylist = Pin.of(Playlist(Playlist.USER, 3, "Old name"))
    private val favorites = Pin.of(Playlist(Playlist.FAVORITES))

    private fun RecentItem.title() = when (this) {
        is RecentItem.OfAlbum -> album.title
        is RecentItem.OfPlaylist -> playlist.title
    }

    @Test
    fun `pins round-trip through JSON`() {
        val pins = listOf(album, userPlaylist, favorites)
        val json = Json.encodeToString(pins)
        assertEquals(pins, Json.decodeFromString<List<Pin>>(json))
    }

    @Test
    fun `pin keys match the recently played keys`() {
        assertEquals(RecentItem.OfAlbum((album as Pin.OfAlbum).toAlbum(), 0).key, album.key)
        assertEquals(RecentItem.OfPlaylist((userPlaylist as Pin.OfPlaylist).toPlaylist(), 0).key, userPlaylist.key)
    }

    @Test
    fun `without the playlists, every pin shows as pinned`() {
        val items = resolvePins(listOf(album, userPlaylist, favorites), null)
        assertEquals(listOf("Album", "Old name", "Favorites"), items.map { it.title() })
    }

    @Test
    fun `user playlists show as they are now, and deleted ones drop out`() {
        val renamed = resolvePins(listOf(userPlaylist, favorites), listOf(Playlist(Playlist.USER, 3, "New name")))
        assertEquals(listOf("New name", "Favorites"), renamed.map { it.title() })

        val deleted = resolvePins(listOf(album, userPlaylist, favorites), emptyList())
        assertEquals(listOf("Album", "Favorites"), deleted.map { it.title() })
    }
}
