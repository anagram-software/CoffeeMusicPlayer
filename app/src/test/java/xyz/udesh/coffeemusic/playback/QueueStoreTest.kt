package xyz.udesh.coffeemusic.playback

import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.udesh.coffeemusic.data.subsonic.toSong

class QueueStoreTest {

    @Test
    fun `queues keep device ids and server song details`() {
        val local = xyz.udesh.coffeemusic.song(26)
        val remote = xyz.udesh.coffeemusic.data.subsonic.SubSong(
                id = "s1", title = "Butch", album = "Imagine Us", albumId = "al1", artist = "Back On Earth",
                artistId = "ar1", coverArt = "mf-s1", duration = 192, track = 3, discNumber = 2, year = 2015)
        val entries = QueueStore.decodeEntries(QueueStore.encodeEntries(listOf(local, remote.toSong())))
        assertEquals(26L, entries[0].localId)
        val saved = entries[1].remote!!
        assertEquals("s1", saved.id)
        assertEquals("Butch", saved.title)
        assertEquals(192_000L, saved.durationMs)
        assertEquals(3, saved.track)
        assertEquals(2, saved.disc)
        assertEquals("mf-s1", saved.coverArt)
    }

    @Test
    fun `entries restore only for their music source`() {
        val device = QueueStore.Entry(localId = 26)
        val server = QueueStore.Entry(remote = xyz.udesh.coffeemusic.data.subsonic.ServerSong(id = "s1", title = "Butch", album = "Imagine Us", artist = "Back On Earth"))
        assertEquals(true, device.belongsTo(xyz.udesh.coffeemusic.data.source.MusicSource.DEVICE))
        assertEquals(false, device.belongsTo(xyz.udesh.coffeemusic.data.source.MusicSource.SERVER))
        assertEquals(true, server.belongsTo(xyz.udesh.coffeemusic.data.source.MusicSource.SERVER))
        assertEquals(false, server.belongsTo(xyz.udesh.coffeemusic.data.source.MusicSource.DEVICE))
    }

    @Test
    fun `corrupt saved queues decode as empty`() {
        assertEquals(emptyList<QueueStore.Entry>(), QueueStore.decodeEntries("not json"))
    }
}
