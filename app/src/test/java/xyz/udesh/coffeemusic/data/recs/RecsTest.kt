package xyz.udesh.coffeemusic.data.recs

import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class RecsTest {

    private fun album(title: String, artist: String, remoteId: String) = Album(1, title, artist, 2020, 0, remoteId)

    @Test fun `normalise drops accents, punctuation and ampersands`() {
        assertEquals("beyonce and jay z", normalise("Beyoncé & JAY-Z"))
    }

    @Test fun `coreTitle drops edition labels but keeps live and remix`() {
        assertEquals("song", coreTitle("Song (Remastered 2011)"))
        assertEquals("song", coreTitle("Song - 2011 Remaster"))
        assertEquals("song", coreTitle("Song feat. Someone"))
        assertEquals("song live", coreTitle("Song (Live)"))
    }

    @Test fun `searchTitle drops bracketed parts`() {
        assertEquals("Song", searchTitle("Song (Live at Wembley)"))
        assertEquals("(Untitled)", searchTitle("(Untitled)"))
    }

    @Test fun `artistMatches allows The and featured artists on a word boundary`() {
        assertTrue(artistMatches("Beatles", "The Beatles"))
        assertTrue(artistMatches("Daft Punk", "Daft Punk feat. Pharrell Williams"))
        assertFalse(artistMatches("Hole", "Holes"))
    }

    @Test fun `pickSong prefers library songs, then exact titles`() {
        val provider = song(1, title = "One More Time", artist = "Daft Punk").copy(remoteId = "ext-deezer-song-1")
        val library = song(2, title = "One More Time (Radio Edit)", artist = "Daft Punk").copy(remoteId = "abc")
        val other = song(3, title = "One More Time", artist = "Someone Else").copy(remoteId = "def")
        assertEquals("abc", pickSong("Daft Punk", "One More Time", listOf(provider, library, other))?.remoteId)
        assertEquals("ext-deezer-song-1", pickSong("Daft Punk", "One More Time", listOf(provider, other))?.remoteId)
        assertNull(pickSong("Daft Punk", "Around the World", listOf(provider, library)))
    }

    @Test fun `pickSong skips karaoke versions`() {
        val karaoke = song(1, title = "Song", album = "Karaoke Hits", artist = "Band").copy(remoteId = "a")
        assertNull(pickSong("Band", "Song", listOf(karaoke)))
    }

    @Test fun `pickAlbum takes an exact title, else another edition`() {
        val deluxe = album("Discovery (Deluxe Edition)", "Daft Punk", "ext-qobuz-album-1")
        val plain = album("Discovery", "Daft Punk", "ext-qobuz-album-2")
        assertEquals("ext-qobuz-album-2", pickAlbum("Discovery", listOf("Daft Punk"), listOf(deluxe, plain))?.remoteId)
        assertEquals("ext-qobuz-album-1", pickAlbum("Discovery", listOf("Daft Punk"), listOf(deluxe))?.remoteId)
        assertNull(pickAlbum("Discovery", listOf("Someone"), listOf(plain)))
    }

    @Test fun `pickArtist prefers the library artist`() {
        val provider = Artist(1, "The Weeknd", "ext-deezer-artist-1")
        val library = Artist(2, "Weeknd", "lib")
        assertEquals("lib", pickArtist("The Weeknd", listOf(provider, library))?.remoteId)
        assertNull(pickArtist("Weekend", listOf(provider)))
    }

    @Test fun `parses an item page and ignores unknown fields`() {
        val page = RecsApi.json.decodeFromString(RecPage.serializer(), """
            {"total": 2, "extra": 1, "items": [
              {"mbid": "a", "kind": "release-group", "name": "Album", "reason": ["By X", "You have Y"],
               "cover_url": "https://c/1", "first_release_date": "2026-03", "musicbrainz_url": "https://mb/a",
               "artist_credit": [{"mbid": "x", "name": "X"}, {"mbid": "z", "name": ""}], "upcoming": true, "new_field": [1]},
              {"mbid": "b", "kind": "artist", "name": "Artist", "musicbrainz_url": "https://mb/b", "cover_url": null}
            ]}""".trimIndent())
        assertEquals(2, page.total)
        val first = page.items[0]
        assertEquals(listOf("X"), first.artists)
        assertEquals("You have Y", first.reasonText)
        assertEquals(true, first.upcoming)
        assertNull(page.items[1].coverUrl)
    }

    @Test fun `parses a new song with its release and hides the reason step the row shows`() {
        val page = RecsApi.json.decodeFromString(RecPage.serializer(), """
            {"total": 2, "items": [
              {"mbid": "r1", "kind": "recording", "name": "Song", "musicbrainz_url": "https://mb/r1",
               "reason": ["From X's new album Big Album", "X and Y are similar"], "release_name": "Big Album",
               "release_group_mbid": "rg1", "first_release_date": "2026-11-20", "cover_url": "https://c/rg1"},
              {"mbid": "r2", "kind": "recording", "name": "Single", "musicbrainz_url": "https://mb/r2",
               "reason": ["New single from Z"], "release_group_mbid": "rg2"}
            ]}""".trimIndent())
        val (album, single) = page.items
        assertEquals("rg1", album.releaseGroupMbid)
        assertEquals("X and Y are similar", album.reasonText)
        assertEquals("", single.reasonText)
        assertNull(RecItem("s", "recording", "Old", reason = listOf("A top track by X")).releaseGroupMbid)
    }

    @Test fun `hiddenBy covers the item and anything credited to it`() {
        val album = RecItem("a", "release-group", "Album", artistCredit = listOf(RecCredit("x", "X")))
        assertTrue(hiddenBy(album, setOf("a")))
        assertTrue(hiddenBy(album, setOf("x")))
        assertFalse(hiddenBy(album, setOf("y")))
    }

    @Test fun `formats partial dates`() {
        assertEquals("14 Mar 2026", formatPartialDate("2026-03-14", Locale.UK))
        assertEquals("Mar 2026", formatPartialDate("2026-03", Locale.UK))
        assertEquals("2026", formatPartialDate("2026", Locale.UK))
        assertNull(formatPartialDate(null))
    }

    @Test fun `normalises addresses and resizes Apple Music pictures`() {
        assertEquals("https://recs.example.com", RecsApi.normaliseUrl(" recs.example.com/ "))
        assertEquals("http://lan:8098", RecsApi.normaliseUrl("http://lan:8098"))
        assertEquals("https://is1-ssl.mzstatic.com/image/a/300x300bb.jpg", resizedArtistImage("https://is1-ssl.mzstatic.com/image/a/600x600bb.jpg", 300))
        assertEquals("https://nav/share/img/x", resizedArtistImage("https://nav/share/img/x", 300))
    }
}
