package xyz.udesh.coffeemusic.data.recs

import xyz.udesh.coffeemusic.data.metabrainz.MetaBrainz
import xyz.udesh.coffeemusic.data.remote.Http
import xyz.udesh.coffeemusic.data.subsonic.SubsonicCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/*
 * Coffee Recs (~/Projects/coffee-recs): the recommendation service that matches the music
 * server's library with MusicBrainz. REST under /api/v1. Every request signs in as the signed-in
 * music server user with the same Subsonic parameters the app sends to the server (u, t =
 * md5(password + salt), s; never the password); the service checks them against its own
 * Navidrome, so it must be the same server, and each user gets their own lists. Its API is a
 * contract shared with the web player (lib/recs/client.ts there), so these DTOs only read it.
 */

/** One item of any recommendation or release list (the API's RecommendationItem). */
@Serializable
data class RecItem(
        val mbid: String,
        /** "artist", "release-group" or "recording". */
        val kind: String,
        val name: String,
        val score: Double? = null,
        /** Why it's recommended, as a path from the library: ["You have X", "X and Y are …"]. */
        val reason: List<String> = emptyList(),
        /**
         * Release groups and songs: a Cover Art Archive URL. Artists: their picture (Navidrome's for
         * library artists, else Apple Music's; null until the service has looked it up).
         */
        @SerialName("cover_url") val coverUrl: String? = null,
        /** MusicBrainz partial date: "2026", "2026-03" or "2026-03-14". */
        @SerialName("first_release_date") val firstReleaseDate: String? = null,
        /** Set when the item is already in the library. */
        @SerialName("subsonic_id") val subsonicId: String? = null,
        @SerialName("musicbrainz_url") val musicBrainzUrl: String = "",
        @SerialName("artist_credit") val artistCredit: List<RecCredit>? = null,
        @SerialName("primary_type") val primaryType: String? = null,
        @SerialName("secondary_types") val secondaryTypes: List<String>? = null,
        val upcoming: Boolean? = null,
        /** Songs: the album it's on (new songs: the single, EP or album it's from). */
        @SerialName("release_name") val releaseName: String? = null,
        @SerialName("length_ms") val lengthMs: Long? = null,
        /** New songs: the release group it's from ([coverUrl], [releaseName] and [firstReleaseDate] are that release's). */
        @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
) {
    /** Credited artist names, e.g. ["Daft Punk", "Pharrell Williams"]. */
    val artists: List<String> get() = artistCredit.orEmpty().mapNotNull { it.name?.takeIf(String::isNotBlank) }

    /**
     * The reason path without the step a card or row already shows ("By X", "New from X", "A top track by X",
     * and new songs' "New single from X" / "From X's new album Y", which the row's artist, release and date cover).
     */
    val reasonText: String get() = reason.filterNot { REASON_SHOWN.containsMatchIn(it) }.joinToString(" · ")

    private companion object {
        val REASON_SHOWN = Regex("^(By |New from |A top track by |New single from |From .+'s new (album|EP) )")
    }
}

@Serializable
data class RecCredit(val mbid: String? = null, val name: String? = null)

@Serializable
data class RecPage(val total: Int = 0, val items: List<RecItem> = emptyList())

@Serializable
data class RecFeedback(val mbid: String, val kind: String, val action: String)

@Serializable
private data class FeedbackBody(val mbid: String, val kind: String, val action: String)

@Serializable
private data class FeedbackResult(val mbid: String, val action: String)

/** The parts of GET /status the app shows. */
@Serializable
data class RecsStatus(
        val version: String = "",
        val running: Boolean = false,
        /** Your library, as matched to MusicBrainz. */
        val library: RecsLibraryStatus = RecsLibraryStatus(),
        val user: RecsUser = RecsUser(),
        /** Users whose lists are being recomputed right now (yours, if you're in it). */
        val updating: List<String> = emptyList(),
        /** What this Coffee Recs offers beyond recommendations, e.g. "listens", "stats", "now_playing" (older versions: none). */
        val features: List<String> = emptyList(),
) {
    /** Takes listens and gives listening stats ([ListenService.COFFEE_RECS][xyz.udesh.coffeemusic.data.listens.ListenService]). */
    val supportsListens: Boolean get() = FEATURE_LISTENS in features && FEATURE_STATS in features

    /** Your lists are being recomputed (after feedback, or the first sign-in). */
    val isUpdatingYou: Boolean get() = !user.isReady || user.username in updating
}

/** `user` in GET /status (and GET /me): who the service signed you in as. */
@Serializable
data class RecsUser(
        /** Lower-cased. */
        val username: String = "",
        @SerialName("display_name") val displayName: String = "",
        @SerialName("is_admin") val isAdmin: Boolean = false,
        /** "ready" (lists computed), "syncing" (signed in, first lists on the way) or "waiting_for_login". */
        val state: String = STATE_READY,
        @SerialName("scored_at") val scoredAt: String? = null,
) {
    val isReady: Boolean get() = state == STATE_READY
    val name: String get() = displayName.ifBlank { username }

    companion object {
        const val STATE_READY = "ready"
    }
}

internal const val FEATURE_LISTENS = "listens"
internal const val FEATURE_STATS = "stats"
internal const val FEATURE_NOW_PLAYING = "now_playing"

@Serializable
data class RecsLibraryStatus(val artists: Int = 0, val albums: Int = 0, val confirmed: Int = 0)

/** A Coffee Recs error: [status] is the HTTP status (0 for network or parse failures). */
class RecsException(val status: Int, message: String) : Exception(message) {
    /** The service couldn't confirm the sign-in with its Navidrome (wrong server, or it refused). */
    val isAuthError get() = status == 401

    /**
     * Worth sending again later: offline, Coffee Recs or its Navidrome down (5xx), the sign-in not
     * confirmed (401: Coffee Recs doesn't sign the user out), or a version without the route yet (404).
     */
    val isRetryable get() = status == 0 || status == 401 || status == 404 || status >= 500
}

/** Calls to one Coffee Recs instance, signed in as [credentials]' user. Main-safe; throws [RecsException]. */
class RecsApi(val baseUrl: String, private val credentials: SubsonicCredentials) {

    val username: String get() = credentials.username

    /** The music server this signs in with (Coffee Recs checks the user against it). */
    val serverUrl: String get() = credentials.url

    suspend fun page(path: String, params: List<Pair<String, String>>, offset: Int, limit: Int): RecPage =
            get(path, params + listOf("offset" to "$offset", "limit" to "$limit"), RecPage.serializer())

    suspend fun feedback(): List<RecFeedback> = get("/feedback", emptyList(), ListSerializer(RecFeedback.serializer()))

    /** [action]: "like", "dismiss" or "clear". Returns the MBID the service stored it under (merged MBIDs resolve). */
    suspend fun sendFeedback(item: RecItem, action: String): String {
        val body = json.encodeToString(FeedbackBody.serializer(), FeedbackBody(item.mbid, item.kind, action))
        val request = Request.Builder().url(url("/feedback", emptyList())).post(body.toRequestBody(JSON_TYPE))
        return execute(request, FeedbackResult.serializer()).mbid
    }

    suspend fun status(): RecsStatus = get("/status", emptyList(), RecsStatus.serializer())

    /** Stores 1 to 100 listens; a listen sent again is counted once. */
    suspend fun submitListens(listens: List<RecsListen>): RecsListensResult =
            post("/listens", json.encodeToString(RecsListenBatch.serializer(), RecsListenBatch(listens)), RecsListensResult.serializer())

    /** What's playing now (kept by the service until the song would end, never stored). */
    suspend fun nowPlaying(playing: RecsNowPlaying) {
        call(Request.Builder().url(url("/listens/now-playing", emptyList()))
                .post(json.encodeToString(RecsNowPlaying.serializer(), playing).toRequestBody(JSON_TYPE)))
    }

    /** Live listening stats: all time, and the last 7 days, with [limit] items per top list. */
    suspend fun stats(limit: Int = 5): RecsStats =
            get("/stats", listOf("ranges" to "$RANGE_ALL_TIME,$RANGE_WEEK", "limit" to "$limit"), RecsStats.serializer())

    private suspend fun <T> post(path: String, body: String, serializer: KSerializer<T>): T =
            execute(Request.Builder().url(url(path, emptyList())).post(body.toRequestBody(JSON_TYPE)), serializer)

    /**
     * The album's motion artwork, or null when it has none (404). [albumId] is the server's album ID
     * (a song's albumId).
     */
    suspend fun motion(albumId: String): AlbumMotion? = try {
        get("/albums/${encode(albumId)}/motion", emptyList(), AlbumMotion.serializer())
    } catch (e: RecsException) {
        if (e.status == 404) null else throw e
    }

    /** The song's own motion artwork (its Spotify Canvas), or null when it has none (404). [songId] is the server's song ID. */
    suspend fun songMotion(songId: String): SongMotion? = try {
        get("/songs/${encode(songId)}/motion", emptyList(), SongMotion.serializer())
    } catch (e: RecsException) {
        if (e.status == 404) null else throw e
    }

    /** An album's square motion artwork video (MP4), signed in: carries the token, like a stream URL. */
    fun squareVideoUrl(albumId: String) = url("/albums/${encode(albumId)}/motion/square.mp4", emptyList())

    /** A song's Canvas video (MP4), signed in like [squareVideoUrl]. */
    fun canvasVideoUrl(songId: String) = url("/songs/${encode(songId)}/motion/tall.mp4", emptyList())

    private fun encode(segment: String) = java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    private suspend fun <T> get(path: String, params: List<Pair<String, String>>, serializer: KSerializer<T>): T =
            execute(Request.Builder().url(url(path, params)), serializer)

    /** Carries the Subsonic token: treat it as sensitive, like a stream URL. */
    internal fun url(path: String, params: List<Pair<String, String>>) =
            ("$baseUrl/api/v1$path").toHttpUrlOrNull()?.newBuilder()?.apply {
                params.forEach { (k, v) -> addQueryParameter(k, v) }
                addQueryParameter("u", credentials.username)
                addQueryParameter("t", credentials.token)
                addQueryParameter("s", credentials.salt)
            }?.build() ?: throw RecsException(0, "The Coffee Recs address isn't valid")

    private suspend fun <T> execute(builder: Request.Builder, serializer: KSerializer<T>): T = withContext(Dispatchers.IO) {
        val body = call(builder)
        try {
            json.decodeFromString(serializer, body)
        } catch (e: IllegalArgumentException) {
            throw RecsException(0, "Unexpected response from Coffee Recs")
        }
    }

    /** Sends the request; returns the body of a 2xx response, else throws [RecsException]. */
    private suspend fun call(builder: Request.Builder): String = withContext(Dispatchers.IO) {
        builder.header("User-Agent", MetaBrainz.USER_AGENT)
        val (code, body) = try {
            Http.client.newCall(builder.build()).execute().use { it.code to it.body.string() }
        } catch (e: IOException) {
            throw RecsException(0, "Couldn't reach Coffee Recs")
        }
        if (code == 401) throw RecsException(code, "Coffee Recs couldn't confirm your sign-in. It checks it with its own Navidrome server, " +
                "which must be the music server you're signed in to.")
        if (code == 403) throw RecsException(code, "Only the Coffee Recs admin can do that")
        if (code !in 200..299) {
            val detail = runCatching { (json.parseToJsonElement(body).jsonObject["detail"] as? JsonPrimitive)?.contentOrNull }.getOrNull()
            throw RecsException(code, detail?.let { "Coffee Recs: $it" } ?: "Coffee Recs returned HTTP $code")
        }
        body
    }

    companion object {
        private val JSON_TYPE = "application/json".toMediaType()
        internal val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

        /** "recs.example.com/" -> "https://recs.example.com". */
        fun normaliseUrl(input: String): String {
            var url = input.trim()
            if (url.isEmpty()) return ""
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) url = "https://$url"
            return url.trimEnd('/')
        }
    }
}
