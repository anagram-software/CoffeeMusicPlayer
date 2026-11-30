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
}
