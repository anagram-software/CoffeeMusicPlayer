package xyz.udesh.coffeemusic.ui.compose.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackDataEstimateTest {

    @Test
    fun `estimates a four-minute song at the bit rate, rounded up`() {
        // 320 kbps × 240 s = 76,800 kbit = 9.6 MB.
        assertEquals("Up to about 10 MB per song", trackDataEstimate(320))
        assertEquals("Up to about 8 MB per song", trackDataEstimate(256))
        assertEquals("Up to about 6 MB per song", trackDataEstimate(192))
        assertEquals("Up to about 4 MB per song", trackDataEstimate(128))
        assertEquals("Up to about 3 MB per song", trackDataEstimate(96))
    }

    @Test
    fun `exact megabytes stay as they are`() {
        // 400 kbps × 240 s = 12 MB exactly.
        assertEquals("Up to about 12 MB per song", trackDataEstimate(400))
    }

    @Test
    fun `no limit has no estimate`() {
        assertNull(trackDataEstimate(0))
    }
}
