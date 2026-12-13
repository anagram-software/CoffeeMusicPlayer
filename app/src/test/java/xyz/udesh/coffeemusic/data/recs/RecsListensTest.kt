package xyz.udesh.coffeemusic.data.recs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.udesh.coffeemusic.data.listens.ListenService
import xyz.udesh.coffeemusic.data.listens.ListenServiceStore
import xyz.udesh.coffeemusic.song
import xyz.udesh.coffeemusic.utils.CoverArt

class RecsListensTest {

    private val json = RecsApi.json

    @Test fun `parses stats into the Home card, all-time totals and top artist, the week's lists`() {
        val response = json.decodeFromString(RecsStats.serializer(), """
            {"live":true,"last_updated":"2026-12-13T10:00:00Z","last_listen_at":null,"importing":true,
             "ranges":{
               "all_time":{"range":"all_time","from":null,"to":"2026-12-13T10:00:00Z",
                 "totals":{"listens":1200,"artists":80,"albums":150,"tracks":900,"listening_ms":1},
                 "top_artists":[{"id":"a1","name":"Muse","plays":300,"artist":null,"artist_id":null,"album":null,"album_id":null,
                                 "cover_art":"ar-a1","mbid":null,"release_mbid":null}],
                 "top_albums":[],"top_songs":[]},
               "week":{"range":"week","from":"2026-12-06T10:00:00Z","to":"2026-12-13T10:00:00Z",
                 "totals":{"listens":40,"artists":5,"albums":6,"tracks":30,"listening_ms":1},
                 "top_artists":[{"id":"a2","name":"Radiohead","plays":12,"cover_art":"ar-a2"},{"id":null,"name":"","plays":3}],
                 "top_albums":[{"id":"al1","name":"OK Computer","plays":10,"artist":"Radiohead","cover_art":"al-al1"}],
                 "top_songs":[{"id":"s1","name":"Airbag","plays":4,"artist":"Radiohead","album":"OK Computer","cover_art":null}]}}}
        """.trimIndent())
        val s = RecsStatsParser.stats("alice", response)
        assertEquals(ListenService.COFFEE_RECS, s.service)
        assertEquals("alice", s.name)
        assertNull(s.profileUrl)
        assertEquals(1200L, s.listens)
        assertEquals(80L, s.artists)
        assertEquals(150L, s.albums)
        assertEquals(900L, s.tracks)
        assertTrue(s.importing)
        assertEquals("Muse", s.topArtistAllTime?.name)
        assertEquals(CoverArt("ar-a1"), s.topArtistAllTime?.image)
        assertEquals("OK Computer", s.topAlbum?.name)
        assertEquals("Radiohead", s.topAlbum?.artist)
        // Items without a name are left out; songs without artwork have none.
        assertEquals(listOf("Radiohead"), s.topArtists.map { it.name })
        assertEquals("Airbag", s.topTrack?.name)
        assertNull(s.topTrack?.image)
        assertEquals("7 days", s.weekly)
    }

    @Test fun `a new user's empty stats are zeros`() {
        val s = RecsStatsParser.stats("bob", json.decodeFromString(RecsStats.serializer(), """{"ranges":{}}"""))
        assertEquals(0L, s.listens)
        assertEquals(0L, s.tracks)
        assertNull(s.topAlbum)
        assertTrue(s.topArtists.isEmpty())
        assertFalse(s.importing)
    }

    @Test fun `a listen carries the server's IDs, and no nulls`() {
        val remote = song(1, title = "Airbag", album = "OK Computer", artist = "Radiohead", duration = 284_000, track = 1)
                .copy(remoteId = "s1", albumRemoteId = "al1", artistRemoteId = "ar1")
        val listen = RecsListen.of(remote, 1_765_640_000)!!
        val body = json.encodeToString(RecsListenBatch.serializer(), RecsListenBatch(listOf(listen)))
        assertTrue(body, body.startsWith("""{"listens":[{"listened_at":1765640000,"subsonic_id":"s1","title":"Airbag","artist":"Radiohead",""" +
                """"album":"OK Computer","duration_ms":284000,"track_number":1,"artist_id":"ar1","album_id":"al1","client":"CoffeeMusicPlayer/"""))
        // Device songs aren't sent to Coffee Recs.
        assertNull(RecsListen.of(song(2), 0))
        assertNull(RecsNowPlaying.of(song(2), 0))
        // Unknown fields (track number 0) are left out.
        val bare = json.encodeToString(RecsListen.serializer(), RecsListen.of(song(3, track = 0).copy(remoteId = "s3"), 5)!!)
        assertFalse(bare, "track_number" in bare || "album_id" in bare)
    }

    @Test fun `status says whether this Coffee Recs takes listens`() {
        val old = json.decodeFromString(RecsStatus.serializer(), """{"version":"1.0","user":{"username":"alice"}}""")
        assertFalse(old.supportsListens)
        val new = json.decodeFromString(RecsStatus.serializer(), """
            {"features":["listens","stats","now_playing"],
             "listens":{"plugin_connected":true,"history_state":"done","history_imported":12345}}
        """.trimIndent())
        assertTrue(new.supportsListens)
    }

    @Test fun `retries what may work later, drops what the service refuses`() {
        listOf(0, 401, 404, 500, 503).forEach { assertTrue("$it", RecsException(it, "").isRetryable) }
        listOf(400, 403, 422).forEach { assertFalse("$it", RecsException(it, "").isRetryable) }
    }

    @Test fun `device music always uses ListenBrainz`() {
        assertEquals(ListenService.LISTENBRAINZ, ListenServiceStore.effective(ListenService.COFFEE_RECS, isServer = false))
        assertEquals(ListenService.COFFEE_RECS, ListenServiceStore.effective(ListenService.COFFEE_RECS, isServer = true))
        // Installs from before the choice (no value) keep ListenBrainz.
        assertEquals(ListenService.LISTENBRAINZ, ListenService.of(null))
    }
}
