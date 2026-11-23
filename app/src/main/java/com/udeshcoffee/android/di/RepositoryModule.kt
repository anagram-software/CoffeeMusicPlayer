package com.udeshcoffee.android.di

import androidx.room.Room
import com.udeshcoffee.android.data.DataRepository
import com.udeshcoffee.android.data.MediaRepository
import com.udeshcoffee.android.data.source.MusicSourceStore
import com.udeshcoffee.android.data.download.DownloadRepository
import com.udeshcoffee.android.ui.MusicSourceSwitcher
import com.udeshcoffee.android.data.subsonic.SubsonicRepository
import com.udeshcoffee.android.data.metabrainz.ListenBrainzAccount
import com.udeshcoffee.android.data.metabrainz.ListenBrainzScrobbler
import com.udeshcoffee.android.data.local.LocalDataSource
import com.udeshcoffee.android.data.local.LocalDatabase
import com.udeshcoffee.android.playback.PlayerConnection
import com.udeshcoffee.android.playback.QueueStore
import org.koin.dsl.module
import com.udeshcoffee.android.data.recs.CoffeeRecs

/**
* Created by Udathari on 1/14/2018.
*/
val repositoryModule = module {

    // One database instance for the whole app. All queries run off the main thread (suspend/Flow DAOs).
    single {
        Room.databaseBuilder(get(), LocalDatabase::class.java, "CoffeePlayer.db")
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

    single { ListenBrainzScrobbler(get(), get(), get(), get()) }

    single { MusicSourceStore(get(), get()) }

    single { DownloadRepository(get(), get()) }

    single { MusicSourceSwitcher(get(), get(), get(), get(), get(), get()) }

    single { QueueStore(get(), get(), get()) }

    single { PlayerConnection(get(), get(), get()) }

}