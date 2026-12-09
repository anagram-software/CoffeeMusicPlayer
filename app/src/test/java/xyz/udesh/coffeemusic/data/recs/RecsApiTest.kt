package xyz.udesh.coffeemusic.data.recs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.udesh.coffeemusic.data.subsonic.SubsonicCredentials
import xyz.udesh.coffeemusic.ui.compose.settings.connectionSummary

class RecsApiTest {

    private val api = RecsApi("https://recs.example.com", SubsonicCredentials("https://music.example.com", "alice", salt = "c0ffee", token = "abc123"))

    @Test fun `signs in with the music server's Subsonic token, after the request's own parameters`() {
        assertEquals("https://recs.example.com/api/v1/releases/new?scope=library&limit=15&u=alice&t=abc123&s=c0ffee",
                api.url("/releases/new", listOf("scope" to "library", "limit" to "15")).toString())
    }

    @Test fun `only 401 is an auth error`() {
        assertTrue(RecsException(401, "").isAuthError)
        assertFalse(RecsException(403, "").isAuthError)
        assertFalse(RecsException(503, "").isAuthError)
    }

    @Test fun `parses the user in status, ignoring unknown fields`() {
        val status = RecsApi.json.decodeFromString(RecsStatus.serializer(), """
            {"version":"1.2","running":false,"current_run_id":null,
             "library":{"artists":100,"albums":50,"confirmed":120,"unconfirmed":10,"unmatched":20},
             "user":{"username":"alice","display_name":"Alice","is_admin":false,"state":"syncing",
                     "library_synced_at":null,"scored_at":null,"auth_valid":true,"last_seen_at":null},
             "users":null,"updating":["alice"]}
        """.trimIndent())
        assertEquals("Alice", status.user.name)
        assertFalse(status.user.isReady)
        assertTrue(status.isUpdatingYou)
        assertEquals("Signed in as Alice · preparing your recommendations…", connectionSummary(status))
        val ready = status.copy(user = status.user.copy(state = "ready", displayName = ""), updating = emptyList())
        assertFalse(ready.isUpdatingYou)
        assertEquals("Signed in as alice · 120 of 150 items matched", connectionSummary(ready))
    }

    @Test fun `parses a song's Canvas and builds its signed-in video URL from the configured address`() {
        val motion = RecsApi.json.decodeFromString(SongMotion.serializer(), """
            {"song_id":"s1","album_id":"a1","tall":{"source":"canvas","url":"http://internal/api/v1/songs/s1/motion/tall.mp4",
             "width":720,"height":1280,"duration":7.5,"size":1234567,"poster_url":null,"bg_color":null}}
        """.trimIndent())
        assertEquals(720 to 1280, motion.tall!!.width to motion.tall!!.height)
        assertEquals(1234567L, motion.tall!!.size)
        assertEquals("https://recs.example.com/api/v1/songs/s1/motion/tall.mp4?u=alice&t=abc123&s=c0ffee", api.canvasVideoUrl("s1").toString())
        assertEquals("https://recs.example.com/api/v1/albums/a1/motion/square.mp4?u=alice&t=abc123&s=c0ffee", api.squareVideoUrl("a1").toString())
    }

    @Test fun `motion artwork defaults to Canvas, also for the tall mode it replaced`() {
        assertEquals(MotionMode.CANVAS, MotionMode.fromName(null))
        assertEquals(MotionMode.CANVAS, MotionMode.fromName("TALL"))
        assertEquals(MotionMode.SQUARE, MotionMode.fromName("SQUARE"))
        assertEquals(MotionMode.NONE, MotionMode.fromName("NONE"))
    }
}
