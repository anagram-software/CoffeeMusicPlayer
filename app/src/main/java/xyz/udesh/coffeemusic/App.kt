package xyz.udesh.coffeemusic

import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import xyz.udesh.coffeemusic.utils.ProcessLifecycleScope
import xyz.udesh.coffeemusic.widget.WidgetPreviews
import android.app.Application
import android.os.StrictMode
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import xyz.udesh.coffeemusic.utils.AlbumArt
import xyz.udesh.coffeemusic.utils.AlbumArtFetcher
import xyz.udesh.coffeemusic.utils.CoverArtCache
import xyz.udesh.coffeemusic.utils.CoverArtMapper
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import org.koin.core.context.GlobalContext
import xyz.udesh.coffeemusic.di.appModule
import org.jaudiotagger.tag.TagOptionSingleton
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class App : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        if (BuildConfig.DEBUG) enableStrictMode()
        super.onCreate()
        startKoin {
            androidContext(this@App)
            modules(appModule)
        }
        instance = this

        TagOptionSingleton.getInstance().isAndroid = true
        // The home-screen widget's preview in the widget picker (once per version, off the main thread).
        ProcessLifecycleScope.launch(Dispatchers.IO) { WidgetPreviews.publish(this@App) }
    }

    /** Debug builds log disk/network access on the main thread and leaked resources. */
    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder()
                .detectAll()
                .penaltyLog()
                .build())
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectLeakedRegistrationObjects()
                .detectActivityLeaks()
                .detectFileUriExposure()
                .detectContentUriWithoutPermission()
                .penaltyLog()
                .build())
    }

    /** Coil's app-wide loader, with MediaStore album art support (see [AlbumArt]). */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
            ImageLoader.Builder(context)
                    .components {
                        add(AlbumArtFetcher.Factory())
                        add(AlbumArtFetcher.Key())
                        // Server artwork: mapped to an authenticated URL, cached under the model (not the URL with its token).
                        // (A Keyer<CoverArt> wouldn't run: keyers see the mapped URL.)
                        add(CoverArtCache.Keys())
                        add(CoverArtMapper { GlobalContext.get().get<SubsonicRepository>() })
                    }
                    .eventListener(CoverArtCache.KeepLatest())
                    .build()

    companion object {

        @get: Synchronized lateinit var instance: App
    }
}
