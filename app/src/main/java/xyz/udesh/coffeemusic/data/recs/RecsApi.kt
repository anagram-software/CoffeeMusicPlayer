package xyz.udesh.coffeemusic.data.recs

import xyz.udesh.coffeemusic.data.metabrainz.MetaBrainz
import xyz.udesh.coffeemusic.data.remote.Http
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
 * server's library with MusicBrainz. REST under /api/v1 with one static bearer key. Its API is a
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
data class RecsStatus(val version: String = "", val running: Boolean = false, val library: RecsLibraryStatus = RecsLibraryStatus())

@Serializable
data class RecsLibraryStatus(val artists: Int = 0, val albums: Int = 0, val confirmed: Int = 0)

/** A Coffee Recs error: [status] is the HTTP status (0 for network or parse failures). */
class RecsException(val status: Int, message: String) : Exception(message) {
    val isAuthError get() = status == 401 || status == 403
}

/** Calls to one Coffee Recs instance. Main-safe; throws [RecsException]. */
class RecsApi(val baseUrl: String, private val key: String) {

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

    private suspend fun <T> get(path: String, params: List<Pair<String, String>>, serializer: KSerializer<T>): T =
            execute(Request.Builder().url(url(path, params)), serializer)

    private fun url(path: String, params: List<Pair<String, String>>) =
            ("$baseUrl/api/v1$path").toHttpUrlOrNull()?.newBuilder()?.apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }?.build()
                    ?: throw RecsException(0, "The Coffee Recs address isn't valid")

    private suspend fun <T> execute(builder: Request.Builder, serializer: KSerializer<T>): T = withContext(Dispatchers.IO) {
        builder.header("Authorization", "Bearer $key").header("User-Agent", MetaBrainz.USER_AGENT)
        val (code, body) = try {
            Http.client.newCall(builder.build()).execute().use { it.code to it.body.string() }
        } catch (e: IOException) {
            throw RecsException(0, "Couldn't reach Coffee Recs")
        }
        if (code == 401 || code == 403) throw RecsException(code, "Coffee Recs didn't accept the API key")
        if (code !in 200..299) {
            val detail = runCatching { (json.parseToJsonElement(body).jsonObject["detail"] as? JsonPrimitive)?.contentOrNull }.getOrNull()
            throw RecsException(code, detail?.let { "Coffee Recs: $it" } ?: "Coffee Recs returned HTTP $code")
        }
        try {
            json.decodeFromString(serializer, body)
        } catch (e: IllegalArgumentException) {
            throw RecsException(0, "Unexpected response from Coffee Recs")
        }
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
