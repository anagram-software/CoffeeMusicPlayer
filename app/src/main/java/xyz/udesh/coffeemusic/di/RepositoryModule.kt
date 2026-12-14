package xyz.udesh.coffeemusic.di

import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import xyz.udesh.coffeemusic.data.DataRepository
import xyz.udesh.coffeemusic.data.LibraryPins
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.data.source.MusicSourceStore
import xyz.udesh.coffeemusic.data.download.DownloadRepository
import xyz.udesh.coffeemusic.ui.MusicSourceSwitcher
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzAccount
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzScrobbler
import xyz.udesh.coffeemusic.data.local.LocalDataSource
import xyz.udesh.coffeemusic.data.local.LocalDatabase
import xyz.udesh.coffeemusic.playback.PlayerConnection
import xyz.udesh.coffeemusic.playback.QueueStore
import org.koin.dsl.module
import xyz.udesh.coffeemusic.data.usage.DataUsage
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs
import xyz.udesh.coffeemusic.data.recs.RecsScrobbler
import xyz.udesh.coffeemusic.data.listens.ListenServiceStore
import xyz.udesh.coffeemusic.data.recs.MotionArtwork
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider

/**
* Created by Udathari on 1/14/2018.
*/
val repositoryModule = module {

    // One database instance for the whole app. All queries run off the main thread (suspend/Flow DAOs).
    single {
        Room.databaseBuilder(get(), LocalDatabase::class.java, "CoffeePlayer.db")
            .addMigrations(MIGRATION_1_2)
            .build()
    }

    factory { get<LocalDatabase>().dataDao() }

    factory { get<LocalDatabase>().playlistDao() }

    single { LocalDataSource(get(), get(), get()) }

    single { DataRepository(get(), get()) }

    single { MediaRepository(get(), get()) }

    single { SubsonicRepository(get()) }

    single { ListenBrainzAccount(get()) }

    single { CoffeeRecs(get(), get()) }

    single { ListenServiceStore(get(), get()) }

    // One of these sends listens: the ListenService in use.
    single { ListenBrainzScrobbler(get(), get(), get(), get(), get()) }
    single { RecsScrobbler(get(), get(), get(), get()) }

    single { MusicSourceStore(get(), get()) }

    // Media3's database (exoplayer_internal.db), shared by the download and motion artwork caches.
    single { media3Database(get()) }
    single { DownloadRepository(get(), get(), get()) }
    single { MotionArtwork(get(), get(), get()) }
    single { DataUsage(get()) }

    single { MusicSourceSwitcher(get(), get(), get(), get(), get(), get(), get()) }

    single { LibraryPins(get(), get()) }

    single { QueueStore(get(), get(), get()) }

    single { PlayerConnection(get(), get(), get()) }

}
/** 2: playlists.date_modified (when songs were last added), starting at the creation time. */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE playlists ADD COLUMN date_modified INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE playlists SET date_modified = date_added")
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun media3Database(context: android.content.Context): DatabaseProvider = StandaloneDatabaseProvider(context)
