package xyz.udesh.coffeemusic.data.recs

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import xyz.udesh.coffeemusic.BuildConfig
import xyz.udesh.coffeemusic.data.listens.ListenService
import xyz.udesh.coffeemusic.data.listens.ListeningStats
import xyz.udesh.coffeemusic.data.listens.TopItem
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.utils.CoverArt

/*
 * Coffee Recs' listens and stats (coffee-recs PLAN-scrobbling.md): `POST /listens`,
 * `POST /listens/now-playing` and `GET /stats`, signed in like every /api/v1 route.
 */

internal const val RANGE_ALL_TIME = "all_time"
internal const val RANGE_WEEK = "week"

/** One play, as sent to `POST /listens`. Also the queued form (with [username], kept on the device only). */
@Serializable
data class RecsListen(
        /** Unix seconds, when the play started. */
        @SerialName("listened_at") val listenedAt: Long,
        /** The song's ID on the music server. */
        @SerialName("subsonic_id") val subsonicId: String,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        @SerialName("duration_ms") val durationMs: Long? = null,
        @SerialName("track_number") val trackNumber: Int? = null,
        @SerialName("artist_id") val artistId: String? = null,
        @SerialName("album_id") val albumId: String? = null,
        val client: String? = null,
) {
    companion object {
        /** A listen of [song] started at [startedAtSec], or null for a song that isn't on the music server. */
        fun of(song: Song, startedAtSec: Long): RecsListen? {
            val id = song.remoteId ?: return null
            return RecsListen(startedAtSec, id, song.title.ifBlank { null }, song.artistName.ifBlank { null },
                    song.albumName.ifBlank { null }, song.duration.takeIf { it > 0 }, song.track.takeIf { it > 0 },
                    song.artistRemoteId, song.albumRemoteId, CLIENT)
        }

        /** As in the User-Agent: `CoffeeMusicPlayer/<version>`. */
        val CLIENT = "CoffeeMusicPlayer/${BuildConfig.VERSION_NAME}"
    }
}

@Serializable
internal data class RecsListenBatch(val listens: List<RecsListen>)

/** `POST /listens`: [accepted] are stored, now or before ([stored] of them new); [rejected] are invalid. */
@Serializable
data class RecsListensResult(
        val accepted: Int = 0,
        val stored: Int = 0,
        val duplicates: Int = 0,
        val rejected: List<RecsRejected> = emptyList(),
)

@Serializable
data class RecsRejected(val index: Int = 0, val error: String = "")

/** `POST /listens/now-playing`. */
@Serializable
data class RecsNowPlaying(
        @SerialName("subsonic_id") val subsonicId: String,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        @SerialName("duration_ms") val durationMs: Long? = null,
        @SerialName("artist_id") val artistId: String? = null,
        @SerialName("album_id") val albumId: String? = null,
        @SerialName("position_ms") val positionMs: Long = 0,
        val client: String? = null,
) {
    companion object {
        fun of(song: Song, positionMs: Long): RecsNowPlaying? {
            val id = song.remoteId ?: return null
            return RecsNowPlaying(id, song.title.ifBlank { null }, song.artistName.ifBlank { null }, song.albumName.ifBlank { null },
                    song.duration.takeIf { it > 0 }, song.artistRemoteId, song.albumRemoteId, positionMs.coerceAtLeast(0), RecsListen.CLIENT)
        }
    }
}

/** `GET /stats`. */
@Serializable
data class RecsStats(
        /** Navidrome's play history is being imported; the totals are still growing. */
        val importing: Boolean = false,
        val ranges: Map<String, RecsRangeStats> = emptyMap(),
)

@Serializable
data class RecsRangeStats(
        val totals: RecsTotals = RecsTotals(),
        @SerialName("top_artists") val topArtists: List<RecsTopItem> = emptyList(),
        @SerialName("top_albums") val topAlbums: List<RecsTopItem> = emptyList(),
        @SerialName("top_songs") val topSongs: List<RecsTopItem> = emptyList(),
)

@Serializable
data class RecsTotals(val listens: Long = 0, val artists: Long = 0, val albums: Long = 0, val tracks: Long = 0)

/** An artist, album or song in a top list: Navidrome's [id] and [coverArt] (a getCoverArt ID). */
@Serializable
data class RecsTopItem(
        val id: String? = null,
        val name: String = "",
        val plays: Long = 0,
        val artist: String? = null,
        @SerialName("cover_art") val coverArt: String? = null,
)

/** Turns `GET /stats` into the Home card's stats (unit tested). */
object RecsStatsParser {

    fun stats(username: String, response: RecsStats): ListeningStats {
        val all = response.ranges[RANGE_ALL_TIME] ?: RecsRangeStats()
        val week = response.ranges[RANGE_WEEK] ?: RecsRangeStats()
        return ListeningStats(
                service = ListenService.COFFEE_RECS,
                name = username,
                profileUrl = null,
                listens = all.totals.listens,
                artists = all.totals.artists,
                albums = all.totals.albums,
                tracks = all.totals.tracks,
                topAlbum = items(week.topAlbums).firstOrNull(),
                topArtists = items(week.topArtists),
                topTracks = items(week.topSongs),
                topArtistAllTime = items(all.topArtists).firstOrNull(),
                importing = response.importing)
    }

    private fun items(list: List<RecsTopItem>): List<TopItem> = list.filter { it.name.isNotBlank() }.map { item ->
        TopItem(item.name, item.artist, item.plays, artwork = item.coverArt?.takeIf { it.isNotBlank() }?.let(::CoverArt))
    }
}
