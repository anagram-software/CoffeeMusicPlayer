package xyz.udesh.coffeemusic.data.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageAnchorTest {
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun resetStartsFromZeroIncludingTheBucketInProgress() {
        // The window's totals already hold 500 mobile bytes from before the reset (same bucket).
        val anchor = UsageAnchor.reset(now = 10 * day) { start ->
            assertEquals(9 * day, start)
            Traffic(mobile = 500, wifi = 2_000)
        }
        assertEquals(10 * day, anchor.since)
        assertEquals(Traffic(), anchor.usage(Traffic(mobile = 500, wifi = 2_000)))
        assertEquals(Traffic(mobile = 300, wifi = 1_000), anchor.usage(Traffic(mobile = 800, wifi = 3_000)))
    }

    @Test
    fun usageNeverGoesNegative() {
        val anchor = UsageAnchor(0, 0, baseline = Traffic(100, 100), carried = Traffic(5, 5))
        assertEquals(Traffic(5, 5), anchor.usage(Traffic(50, 0)))
    }

    @Test
    fun reanchorKeepsTheCount() {
        val anchor = UsageAnchor(since = 0, windowStart = 0, baseline = Traffic(100, 200), carried = Traffic(10, 20))
        assertFalse(anchor.needsReanchor(30 * day))
        assertTrue(anchor.needsReanchor(31 * day))

        val moved = anchor.reanchor(currentTotals = Traffic(1_100, 2_200), newWindowStart = 30 * day, newTotals = Traffic(400, 600))
        assertEquals(0, moved.since)
        assertEquals(30 * day, moved.windowStart)
        assertEquals(Traffic(1_010, 2_020), moved.usage(Traffic(400, 600)))
        assertEquals(Traffic(1_110, 2_120), moved.usage(Traffic(500, 700)))
    }
}
