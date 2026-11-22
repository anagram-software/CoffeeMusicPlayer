package com.udeshcoffee.android.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueIdsTest {

    @Test
    fun roundTripsDeviceSong() {
        assertEquals("album:42" to "1234", QueueIds.decode(QueueIds.encode("album:42", "1234")))
    }

    @Test
    fun roundTripsIdsWithSeparators() {
        val parent = "server-playlist:pl/qobuz:99 x"
        val song = "subsonic:ext-qobuz-song-1/2?a=b&c"
        assertEquals(parent to song, QueueIds.decode(QueueIds.encode(parent, song)))
    }

    @Test
    fun ignoresOtherMediaIds() {
        assertNull(QueueIds.decode("1234"))
        assertNull(QueueIds.decode("subsonic:abc"))
        assertNull(QueueIds.decode("album:42"))
    }
}
