package xyz.udesh.coffeemusic.extensions

import androidx.appcompat.app.AppCompatActivity
import xyz.udesh.coffeemusic.playback.PlayerConnection
import kotlinx.coroutines.flow.SharedFlow
import org.koin.core.context.GlobalContext

/** The playback connection while it is connected to [xyz.udesh.coffeemusic.playback.PlaybackService], else null. */
fun connectedPlayer(): PlayerConnection? = GlobalContext.get().get<PlayerConnection>().takeIf { it.isConnected }

/** Playback change events ([xyz.udesh.coffeemusic.playback.PlaybackEvents] names), delivered on the main thread. */
fun playbackEvents(): SharedFlow<String> = GlobalContext.get().get<PlayerConnection>().events

fun AppCompatActivity.getPlayer(): PlayerConnection? = connectedPlayer()


