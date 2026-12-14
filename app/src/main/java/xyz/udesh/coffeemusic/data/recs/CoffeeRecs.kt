package xyz.udesh.coffeemusic.data.recs

import java.io.File
import android.content.Context
import androidx.core.content.edit
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import xyz.udesh.coffeemusic.data.subsonic.isExternal
import kotlinx.coroutines.sync.withLock
import xyz.udesh.coffeemusic.data.subsonic.SubsonicAccount
import xyz.udesh.coffeemusic.utils.ProcessLifecycleScope

/** How a category's items are shown. */
enum class RecKind { ARTIST, RELEASE, SONG }

/** The Discover page's sections, in page order; each opens its full list with "See all". */
enum class RecCategory(
        val title: String,
        val kind: RecKind,
        val path: String,
        val params: List<Pair<String, String>>,
        val empty: String,
        /** Release cards and song rows show the (release's) full date instead of the year / nothing. */
        val showDate: Boolean = false,
) {
    NEW_RELEASES("New from your artists", RecKind.RELEASE, "/releases/new", listOf("scope" to "library"),
            "No new or upcoming releases from your artists lately", showDate = true),
    /** Tracks from recent singles, EPs and albums by your artists, then by artists like them; each plays alone. */
    NEW_SONGS("New songs for you", RecKind.SONG, "/recommendations/songs/new", emptyList(),
            "No new songs from your artists or artists like them lately", showDate = true),
    ARTISTS("Artists for you", RecKind.ARTIST, "/recommendations/artists", emptyList(),
            "No artist recommendations yet. They appear after Coffee Recs finishes its first run."),
    ALBUMS("Albums for you", RecKind.RELEASE, "/recommendations/albums", listOf("source" to "related"),
            "No album recommendations yet"),
    SONGS("Songs for you", RecKind.SONG, "/recommendations/songs", emptyList(),
            "No song recommendations. They need a ListenBrainz token (LISTENBRAINZ_TOKEN) on the Coffee Recs service."),
    MISSING_ALBUMS("Missing from your artists", RecKind.RELEASE, "/recommendations/albums", listOf("source" to "library"),
            "You have every album by your artists that MusicBrainz knows of"),
    RELATED_RELEASES("New from artists you might like", RecKind.RELEASE, "/releases/new", listOf("scope" to "related"),
            "No new releases from recommended artists lately", showDate = true),
}

/** Songs added from Discover: to the library (MBIDs) and to playlists (MBID -> playlist names). */
data class RecAdditions(val library: Set<String> = emptySet(), val playlists: Map<String, List<String>> = emptyMap())

/** True if [item] is, or is credited to, one of [mbids] (dismissing an artist hides its albums and songs). */
fun hiddenBy(item: RecItem, mbids: Set<String>): Boolean =
        item.mbid in mbids || item.artistCredit.orEmpty().any { it.mbid != null && it.mbid in mbids }

/**
 * Coffee Recs: whether it's on and its address (in the `recs` prefs file, excluded from backup),
 * the lists, likes and dismissals, and finding recommended items on the music server.
 * Recommendations only make sense with the server source, whose library the service reads: it
 * signs in with the music server account (no key of its own), so it's off until the user turns it on.
 */
class CoffeeRecs(context: Context, private val subsonic: SubsonicRepository) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The Discover page's sections as last loaded (no-backup storage; dropped on disconnecting). */
    val discoverCache = DiscoverCache(File(context.noBackupFilesDir, "discover.json"))

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    private val _url = MutableStateFlow(prefs.getString(KEY_URL, null) ?: DEFAULT_URL)

    /** Signed in as the music server's user; null while turned off, signed out or without an address. */
    val api: StateFlow<RecsApi?> = combine(_enabled, _url, subsonic.account) { enabled, url, account -> buildApi(enabled, url, account) }
            .stateIn(ProcessLifecycleScope, SharingStarted.Eagerly, buildApi(_enabled.value, _url.value, subsonic.account.value))

    private val _discoverHidden = MutableStateFlow(prefs.getBoolean(KEY_HIDDEN, false))
    /** The user turned the Discover page off (for those who don't use Coffee Recs); Settings turns it back on. */
    val discoverHidden: StateFlow<Boolean> = _discoverHidden.asStateFlow()

    fun setDiscoverHidden(hidden: Boolean) {
        prefs.edit { putBoolean(KEY_HIDDEN, hidden) }
        _discoverHidden.value = hidden
    }

    val url: String get() = _url.value

    /** The music server user Coffee Recs signs in as, or null when signed out. */
    val username: String? get() = subsonic.account.value?.credentials?.username

    private fun buildApi(enabled: Boolean, url: String, account: SubsonicAccount?): RecsApi? {
        val normalised = RecsApi.normaliseUrl(url)
        return if (!enabled || normalised.isEmpty() || account == null) null else RecsApi(normalised, account.credentials)
    }

    /**
     * Signs in to the service at [url] with the music server account (which it checks with its
     * own Navidrome), then turns recommendations on. Throws [RecsException].
     */
    suspend fun connect(url: String): RecsStatus {
        val normalised = RecsApi.normaliseUrl(url)
        if (normalised.isEmpty()) throw RecsException(0, "Enter the Coffee Recs address")
        val account = subsonic.account.value ?: throw RecsException(0, "Sign in to your music server first")
        val status = RecsApi(normalised, account.credentials).status()
        prefs.edit { putString(KEY_URL, normalised); putBoolean(KEY_ENABLED, true) }
        reset()
        _url.value = normalised
        _enabled.value = true
        return status
    }

    /** Turns recommendations off, so nothing is sent to the service (the address stays, for reconnecting). */
    fun disconnect() {
        prefs.edit { putBoolean(KEY_ENABLED, false) }
        ProcessLifecycleScope.launch { discoverCache.clear() }
        reset()
        _enabled.value = false
    }

    private fun reset() {
        _feedback.value = null
        _dismissed.value = emptySet()
    }

    // ---- Likes and dismissals ----

    private val _feedback = MutableStateFlow<Map<String, String>?>(null)
    /** MBID -> "like" / "dismiss"; null until loaded. */
    val feedback: StateFlow<Map<String, String>?> = _feedback.asStateFlow()

    private val _dismissed = MutableStateFlow<Set<String>>(emptySet())
    /**
     * Dismissed this session. The service filters dismissals from its lists, and rescores in the
     * background, so loaded lists drop these locally instead of refetching (which would reshuffle them).
     */
    val dismissed: StateFlow<Set<String>> = _dismissed.asStateFlow()

    private val feedbackLock = Mutex()

    /** Loads the likes once (failures are ignored; it's retried next time). */
    suspend fun ensureFeedbackLoaded() = feedbackLock.withLock {
        if (_feedback.value != null) return@withLock
        val api = api.value ?: return@withLock
        runCatching { api.feedback() }.onSuccess { list -> _feedback.value = list.associate { it.mbid to it.action } }
    }

    fun isLiked(mbid: String) = _feedback.value?.get(mbid) == ACTION_LIKE

    /** Likes [item], or clears an existing like. Returns true if it's now liked. */
    suspend fun toggleLike(item: RecItem): Boolean {
        val liked = isLiked(item.mbid)
        send(item, if (liked) ACTION_CLEAR else ACTION_LIKE)
        return !liked
    }

    suspend fun dismiss(item: RecItem) {
        send(item, ACTION_DISMISS)
        _dismissed.update { it + item.mbid }
    }

    suspend fun undoDismiss(item: RecItem) {
        send(item, ACTION_CLEAR)
        _dismissed.update { it - item.mbid }
    }

    private suspend fun send(item: RecItem, action: String) {
        val api = api.value ?: throw RecsException(0, "Coffee Recs isn't set up")
        val stored = api.sendFeedback(item, action)
        _feedback.update { old ->
            val rest = old.orEmpty() - item.mbid - stored
            if (action == ACTION_CLEAR) rest else rest + (stored to action) + (item.mbid to action)
        }
    }

    // ---- Songs added from Discover (remembered in the prefs; the service doesn't know about playlists) ----

    private val _additions = MutableStateFlow(loadAdditions())
    /** What the user added from Discover, so the rows can show it. */
    val additions: StateFlow<RecAdditions> = _additions.asStateFlow()

    private fun loadAdditions() = RecAdditions(
            prefs.getStringSet(KEY_ADDED_LIBRARY, null).orEmpty().toSet(),
            prefs.getStringSet(KEY_ADDED_PLAYLISTS, null).orEmpty()
                    .mapNotNull { entry -> entry.split(SEPARATOR, limit = 2).takeIf { it.size == 2 } }
                    .groupBy({ it[0] }, { it[1] }))

    fun markAddedToLibrary(item: RecItem) {
        _additions.update { it.copy(library = it.library + item.mbid) }
        prefs.edit { putStringSet(KEY_ADDED_LIBRARY, _additions.value.library) }
    }

    fun markAddedToPlaylist(item: RecItem, playlist: String) {
        _additions.update { old ->
            val names = old.playlists[item.mbid].orEmpty()
            if (playlist in names) old else old.copy(playlists = old.playlists + (item.mbid to names + playlist))
        }
        prefs.edit {
            putStringSet(KEY_ADDED_PLAYLISTS, _additions.value.playlists.flatMap { (mbid, names) -> names.map { "$mbid$SEPARATOR$it" } }.toSet())
        }
    }

    // ---- Lists ----

    /** Your sign-in and whether your lists are ready. */
    suspend fun status(): RecsStatus = (api.value ?: throw RecsException(0, "Coffee Recs isn't set up")).status()

    suspend fun page(category: RecCategory, offset: Int, limit: Int): RecPage {
        val api = api.value ?: throw RecsException(0, "Coffee Recs isn't set up")
        return api.page(category.path, category.params, offset, limit)
    }

    // ---- Finding items on the music server (search3: library first, then Octo-Fiesta's provider) ----

    private val artistCache = HashMap<String, Artist?>()
    private val albumCache = HashMap<String, Album?>()
    private val songCache = HashMap<String, Song?>()

    /** The server's artist for a recommended artist, or null. Throws SubsonicException. */
    suspend fun resolveArtist(item: RecItem): Artist? = cached(artistCache, item.mbid) {
        pickArtist(item.name, subsonic.search(item.name, songCount = 0, albumCount = 0, artistCount = 20).artists)
    }

    suspend fun resolveAlbum(item: RecItem): Album? = cached(albumCache, item.mbid) {
        val artists = item.artists
        val query = listOfNotNull(artists.firstOrNull(), searchTitle(item.name)).joinToString(" ")
        pickAlbum(item.name, artists, subsonic.search(query, songCount = 0, albumCount = 20, artistCount = 0).albums)
    }

    suspend fun resolveSong(item: RecItem): Song? = cached(songCache, item.mbid) {
        val artist = item.artists.firstOrNull().orEmpty()
        val query = listOf(artist, searchTitle(item.name)).filter { it.isNotEmpty() }.joinToString(" ")
        pickSong(artist, item.name, subsonic.search(query, songCount = 20, albumCount = 0, artistCount = 0).songs)
    }.also { song -> _songsInLibrary.update { it + (item.mbid to (song != null && !song.isExternal)) } }

    private val _songsInLibrary = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    /**
     * Recommended songs found on the server this session: MBID -> whether the match is a library song
     * (not the provider's). The service syncs only artists and albums, so songs never carry a subsonicId.
     */
    val songsInLibrary: StateFlow<Map<String, Boolean>> = _songsInLibrary.asStateFlow()

    private val songCheck = Semaphore(2)

    /** Looks a shown song up on the server (through [resolveSong], so playing it later is instant), a couple at a time. */
    suspend fun checkSongInLibrary(item: RecItem) {
        if (item.subsonicId != null || item.mbid in _songsInLibrary.value) return
        songCheck.withPermit { runCatching { resolveSong(item) } }
    }

    /**
     * Pull to refresh: forgets the server matches found this session, looks the shown [songs] up again
     * (their library icons stay until then) and loads the likes again.
     */
    suspend fun refreshSession(songs: List<RecItem>) = coroutineScope {
        listOf<HashMap<String, *>>(artistCache, albumCache, songCache).forEach { synchronized(it) { it.clear() } }
        launch {
            feedbackLock.withLock {
                val api = api.value ?: return@withLock
                runCatching { api.feedback() }.onSuccess { list -> _feedback.value = list.associate { it.mbid to it.action } }
            }
        }
        songs.filter { it.subsonicId == null }.distinctBy { it.mbid }.forEach { item ->
            launch { songCheck.withPermit { runCatching { resolveSong(item) } } }
        }
    }

    /** Each search through Octo-Fiesta also queries the provider, so lookups are remembered (for the session). */
    private suspend fun <T> cached(cache: HashMap<String, T?>, key: String, load: suspend () -> T?): T? {
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        val value = load()
        synchronized(cache) { cache[key] = value }
        return value
    }

    companion object {
        internal const val PREFS = "recs"
        private const val KEY_URL = "url"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_HIDDEN = "discover_hidden"
        private const val KEY_ADDED_LIBRARY = "added_library"
        private const val KEY_ADDED_PLAYLISTS = "added_playlists"
        private const val SEPARATOR = "\t"
        const val DEFAULT_URL = "https://mrecs.udesh.xyz"
        private const val ACTION_LIKE = "like"
        private const val ACTION_DISMISS = "dismiss"
        private const val ACTION_CLEAR = "clear"
    }
}
