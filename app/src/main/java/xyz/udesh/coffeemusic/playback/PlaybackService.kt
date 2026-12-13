package xyz.udesh.coffeemusic.playback

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import android.os.Bundle
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import xyz.udesh.coffeemusic.R
import xyz.udesh.coffeemusic.data.DataRepository
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.data.source.MusicSourceStore
import xyz.udesh.coffeemusic.data.download.DownloadRepository
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzScrobbler
import xyz.udesh.coffeemusic.data.recs.RecsScrobbler
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.ui.MainActivity
import xyz.udesh.coffeemusic.utils.PreferenceUtil
import xyz.udesh.coffeemusic.widget.WidgetData
import xyz.udesh.coffeemusic.widget.WidgetSong
import xyz.udesh.coffeemusic.widget.WidgetTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Background playback: an ExoPlayer exposed through a Media3 MediaLibrarySession.
 *
 * Media3 handles the notification, foreground state, media buttons, audio focus, headphone
 * unplugging and playback resumption. This class adds the app's own behaviour: queue
 * persistence, play counts, ListenBrainz listens, widget updates, the fade and on-call settings, and a browse tree for Android Auto and other media browsers.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private val dataRepository: DataRepository by inject()
    private val mediaRepository: MediaRepository by inject()
    private val subsonic: SubsonicRepository by inject()
    private val queueStore: QueueStore by inject()
    private val sourceStore: MusicSourceStore by inject()
    private val downloads: DownloadRepository by inject()
    private val listenBrainz: ListenBrainzScrobbler by inject()
    private val recsScrobbler: RecsScrobbler by inject()

    /** Listening time of the current play, for ListenBrainz listens. */
    private val scrobbles = ScrobbleTracker()
    private var nowPlayingSent = false

    private lateinit var player: ExoPlayer
    private lateinit var prefs: SharedPreferences
    private lateinit var browser: LibraryBrowser
    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The item that was playing before the latest transition, for play counts. */
    private var lastItem: MediaItem? = null

    override fun onCreate() {
        super.onCreate()
        prefs = PreferenceManager.getDefaultSharedPreferences(this)
        browser = LibraryBrowser(mediaRepository, subsonic, sourceStore)

        player = ExoPlayer.Builder(this)
                .setMediaSourceFactory(playbackMediaSourceFactory(this, downloads.cache))
                .setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(), /* handleAudioFocus = */ true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build()
        player.repeatMode = RepeatModes.fromPreference(prefs.getInt(PreferenceUtil.REPEAT_MODE, RepeatModes.PREF_ALL))
        player.addListener(playerListener)
        // Send plays queued while offline.
        listenBrainz.flush()
        recsScrobbler.flush()

        val sessionActivity = PendingIntent.getActivity(this, 0,
                Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val sessionPlayer = SessionPlayer(player,
                initialShuffle = prefs.getBoolean(PreferenceUtil.SHUFFLE, false),
                isFadeEnabled = { prefs.getBoolean(PreferenceUtil.PREF_FADE, true) },
                onShuffleChanged = { prefs.edit { putBoolean(PreferenceUtil.SHUFFLE, it) } })
        session = MediaLibrarySession.Builder(this, sessionPlayer, LibraryCallback())
                .setSessionActivity(sessionActivity)
                .build()

        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply {
            setSmallIcon(R.drawable.ic_notification)
        })
        running = this
    }

    /**
     * The widget's transport buttons (main thread), through the session's player as other controllers.
     * With nothing queued (a service started for the widget, or restarted by the system after the
     * process died) the saved queue is restored first, paused as when the app opens.
     */
    suspend fun widgetTransport(action: WidgetTransport) {
        val sessionPlayer = session?.player ?: return
        if (sessionPlayer.mediaItemCount == 0) {
            val saved = try {
                queueStore.load()
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't restore queue for the widget", e)
                null
            } ?: return
            sessionPlayer.setMediaItems(saved.songs.map { it.toMediaItem() }, saved.index, saved.positionMs)
            sessionPlayer.prepare()
        }
        when (action) {
            WidgetTransport.PLAY_PAUSE -> if (sessionPlayer.isPlaying) sessionPlayer.pause() else sessionPlayer.play()
            WidgetTransport.NEXT -> sessionPlayer.seekToNext()
            WidgetTransport.PREVIOUS -> sessionPlayer.seekToPrevious()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing in the background; otherwise there's no reason to stay alive.
        if (!isPlaybackOngoing) {
            saveQueue()
            pauseAllPlayersAndStopSelf()
        }
    }

    override fun onDestroy() {
        running = null
        scrobbleIfDue()
        saveQueue()
        widgetProgress?.cancel()
        if (::player.isInitialized) WidgetData.stopped(this, player.currentPosition.coerceAtLeast(0))
        session?.run {
            player.release()
            release()
        }
        session = null
        scope.cancel()
        super.onDestroy()
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
                lastItem?.let { countPlay(it) }
            lastItem = mediaItem
            // ListenBrainz: the previous play counts if it was listened to long enough (skips included).
            scrobbleIfDue()
            scrobbles.start(mediaItem?.toSong(), player.isPlaying, System.currentTimeMillis(), SystemClock.elapsedRealtime())
            nowPlayingSent = false
            if (player.isPlaying) sendNowPlaying()
            // Server songs: tell the server what's playing (scrobbling "now playing").
            mediaItem?.toSong()?.remoteId?.let { id -> scope.launch { subsonic.scrobble(id, submission = false) } }
            saveQueue()
            updateWidgets(PlaybackEvents.METADATA_CHANGED)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            scrobbles.setPlaying(isPlaying, System.currentTimeMillis(), SystemClock.elapsedRealtime())
            if (isPlaying) sendNowPlaying() else scrobbleIfDue()
            if (!isPlaying) saveQueue()
            updateWidgets(PlaybackEvents.PLAYBACK_STATE_CHANGED)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                // End of the queue with repeat off: count the last song and rewind to the start, paused.
                player.currentMediaItem?.let { countPlay(it) }
                // Playing it again from the start is a new play (no transition when the queue is one song).
                scrobbleIfDue()
                scrobbles.start(player.currentMediaItem?.toSong(), false, System.currentTimeMillis(), SystemClock.elapsedRealtime())
                nowPlayingSent = false
                player.playWhenReady = false
                if (player.mediaItemCount > 0) player.seekTo(0, 0)
            }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) saveQueue()
        }

        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            // "On call" setting: stay paused after a transient focus loss instead of resuming.
            if (reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS &&
                    prefs.getBoolean(PreferenceUtil.PREF_CALL, false))
                player.pause()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) updateWidgets(PlaybackEvents.PLAYBACK_STATE_CHANGED)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            prefs.edit { putInt(PreferenceUtil.REPEAT_MODE, RepeatModes.toPreference(repeatMode)) }
        }
    }

    /**
     * Submits the current play once it has been listened to long enough ([ScrobbleTracker]), to the
     * listen service in use (each scrobbler sends only while it's the chosen one).
     */
    private fun scrobbleIfDue() {
        val play = scrobbles.due(SystemClock.elapsedRealtime()) ?: return
        listenBrainz.scrobble(play.song, play.startedAtSec)
        recsScrobbler.scrobble(play.song, play.startedAtSec)
    }

    private fun sendNowPlaying() {
        if (nowPlayingSent) return
        val song = player.currentMediaItem?.toSong() ?: return
        nowPlayingSent = true
        listenBrainz.nowPlaying(song)
        recsScrobbler.nowPlaying(song, player.currentPosition)
    }

    private fun countPlay(item: MediaItem) {
        val song = item.toSong()
        // Server songs are counted by the server (and passed on to ListenBrainz / Last.fm there).
        song.remoteId?.let { id -> scope.launch { subsonic.scrobble(id, submission = true) }; return }
        scope.launch {
            try {
                dataRepository.increasePlayCount(song)
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't update play count", e)
            }
        }
    }

    private fun saveQueue() {
        if (!::player.isInitialized || player.mediaItemCount == 0) return
        val songs = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() }
        queueStore.save(songs, player.currentMediaItemIndex, player.currentPosition)
    }

    /** Pushes the song, play state and position to the home-screen widget; while playing, keeps its progress moving. */
    @Suppress("UNUSED_PARAMETER")
    private fun updateWidgets(what: String) {
        if (!::player.isInitialized) return
        val item = player.currentMediaItem
        val song = item?.let {
            val metadata = it.mediaMetadata
            WidgetSong(metadata.title?.toString().orEmpty(), metadata.artist?.toString().orEmpty(), metadata.artworkUri,
                    player.duration.takeIf { d -> d > 0 } ?: metadata.durationMs ?: 0)
        }
        WidgetData.update(this, song, player.isPlaying, player.currentPosition.coerceAtLeast(0))
        if (player.isPlaying) startWidgetProgress() else widgetProgress?.cancel()
    }

    private var widgetProgress: Job? = null
    private val power by lazy { getSystemService(PowerManager::class.java) }

    /** Moves the widget's progress every [WIDGET_PROGRESS_MS] while playing, skipped while the screen is off. */
    private fun startWidgetProgress() {
        if (widgetProgress?.isActive == true) return
        widgetProgress = scope.launch {
            while (isActive && player.isPlaying) {
                delay(WIDGET_PROGRESS_MS)
                if (power.isInteractive) updateWidgets(PlaybackEvents.PLAYBACK_STATE_CHANGED)
            }
        }
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val result = super.onConnect(session, controller)
            // Only the widget's own controller (marked by a hint, from this app) gets the widget's command; every
            // other controller keeps the default result (the media notification controller's sets the system session's).
            if (!result.isAccepted || controller.packageName != packageName || !controller.connectionHints.getBoolean(WIDGET_TRANSPORT)) return result
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(result.availableSessionCommands.buildUpon().add(SessionCommand(WIDGET_TRANSPORT, Bundle.EMPTY)).build())
                    .setAvailablePlayerCommands(result.availablePlayerCommands)
                    .build()
        }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo,
                                     customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            if (customCommand.customAction != WIDGET_TRANSPORT) return super.onCustomCommand(session, controller, customCommand, args)
            val action = args.getString(WIDGET_TRANSPORT_ACTION)?.let { runCatching { WidgetTransport.valueOf(it) }.getOrNull() }
                    ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
            return scope.future {
                widgetTransport(action)
                SessionResult(SessionResult.RESULT_SUCCESS)
            }
        }

        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
                                     mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> {
            // Voice search ("play X" from Assistant / Android Auto) arrives as a single item with a query.
            mediaItems.singleOrNull()?.requestMetadata?.searchQuery?.let { query ->
                return scope.future { browser.search(query).toMutableList() }
            }
            // Our own UI sends complete items; external browsers may send only a media ID.
            if (mediaItems.all { it.mediaMetadata.title != null })
                return Futures.immediateFuture(mediaItems.map { it.withPlaybackUri() }.toMutableList())
            return scope.future {
                mediaItems.map { item -> browser.song(item.mediaId) ?: item.withPlaybackUri() }.toMutableList()
            }
        }

        override fun onPlaybackResumption(mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
                                          isForPlayback: Boolean): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
                scope.future {
                    val saved = queueStore.load() ?: throw UnsupportedOperationException("No saved queue")
                    MediaSession.MediaItemsWithStartPosition(saved.songs.map { it.toMediaItem() }, saved.index, saved.positionMs)
                }

        override fun onSetMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
                                     startIndex: Int, startPositionMs: Long): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            // A song picked from a list in a media browser (Android Auto): play the list from that song.
            val single = mediaItems.singleOrNull()
            if (single != null && QueueIds.decode(single.mediaId) != null) {
                return scope.future {
                    val (items, index) = browser.queue(single.mediaId) ?: throw UnsupportedOperationException("Song not found")
                    MediaSession.MediaItemsWithStartPosition(items, index, C.TIME_UNSET)
                }
            }
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }

        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
                                      params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> {
            val library = this@PlaybackService.browser
            val rootParams = LibraryParams.Builder()
                    .setOffline(params?.isOffline ?: false)
                    .setRecent(params?.isRecent ?: false)
                    .setSuggested(params?.isSuggested ?: false)
                    .setExtras(library.rootExtras)
                    .build()
            return Futures.immediateFuture(LibraryResult.ofItem(library.root, rootParams))
        }

        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String,
                                   page: Int, pageSize: Int, params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val library = this@PlaybackService.browser
            setupError()?.let { return Futures.immediateFuture(LibraryResult.ofError(it)) }
            return scope.future {
                val all = try {
                    library.children(parentId)
                } catch (e: SecurityException) {
                    // Device music without the audio permission (granted in the app).
                    return@future LibraryResult.ofError(SessionError(SessionError.ERROR_SESSION_SETUP_REQUIRED, getString(R.string.auto_setup_permission)))
                }
                val from = (page * pageSize).coerceAtMost(all.size)
                val to = (from + pageSize).coerceAtMost(all.size)
                LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
            }
        }

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
                               mediaId: String): ListenableFuture<LibraryResult<MediaItem>> =
                scope.future {
                    this@PlaybackService.browser.song(mediaId)?.let { LibraryResult.ofItem(it, null) }
                            ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                }

        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String,
                              params: LibraryParams?): ListenableFuture<LibraryResult<Void>> {
            setupError()?.let { return Futures.immediateFuture(LibraryResult.ofError(it)) }
            scope.launch {
                val count = try { this@PlaybackService.browser.searchResults(query).size } catch (_: SecurityException) { 0 }
                session.notifySearchResultChanged(browser, query, count, params)
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String,
                                       page: Int, pageSize: Int, params: LibraryParams?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
                scope.future {
                    val all = try { this@PlaybackService.browser.searchResults(query) } catch (_: SecurityException) { emptyList() }
                    val from = (page * pageSize).coerceAtMost(all.size)
                    val to = (from + pageSize).coerceAtMost(all.size)
                    LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
                }

        /** Why the library can't be browsed yet (no source set up in the app), or null. */
        private fun setupError(): SessionError? =
                if (browser.isConfigured) null
                else SessionError(SessionError.ERROR_SESSION_SETUP_REQUIRED, getString(R.string.auto_setup_source))
    }

    companion object {
        /** The running service, for the widget's buttons (they act on it directly; see [widgetTransport]). */
        @Volatile var running: PlaybackService? = null
            private set

        /** The widget's previous/next as a session command, for when the service isn't running (see [widgetTransport]). */
        const val WIDGET_TRANSPORT = "xyz.udesh.coffeemusic.WIDGET_TRANSPORT"
        /** [WIDGET_TRANSPORT]'s argument: a [WidgetTransport] name. */
        const val WIDGET_TRANSPORT_ACTION = "action"

        /** How often the widget's progress moves while playing (each move redraws the widget). */
        private const val WIDGET_PROGRESS_MS = 2_000L
        private const val TAG = "PlaybackService"
    }
}

/** Maps the stored repeat preference (1 = one, 2 = all, 3 = none) to Player modes. */
object RepeatModes {
    const val PREF_ONE = 1
    const val PREF_ALL = 2
    const val PREF_NONE = 3

    fun fromPreference(value: Int): Int = when (value) {
        PREF_ONE -> Player.REPEAT_MODE_ONE
        PREF_NONE -> Player.REPEAT_MODE_OFF
        else -> Player.REPEAT_MODE_ALL
    }

    fun toPreference(mode: Int): Int = when (mode) {
        Player.REPEAT_MODE_ONE -> PREF_ONE
        Player.REPEAT_MODE_OFF -> PREF_NONE
        else -> PREF_ALL
    }
}
