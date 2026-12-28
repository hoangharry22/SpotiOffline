package com.spotioffline.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.spotioffline.core.common.notification.SonaNotifications
import com.spotioffline.core.data.LibraryRepository
import com.spotioffline.core.datastore.SettingsLoader
import com.spotioffline.core.designsystem.component.cover.MediaThumbnailFetcher
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.runBlocking

@HiltAndroidApp
class SpotiOfflineApplication : Application(), SingletonImageLoader.Factory {

    @Inject
    lateinit var settingsLoader: SettingsLoader

    // A provider: the repository reads settings as it is built, so it must not be created before they load.
    @Inject
    lateinit var libraryRepository: Provider<LibraryRepository>

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(MediaThumbnailFetcher.Factory) }
            .build()

    override fun onCreate() {
        super.onCreate()
        // Settings are small and must be in memory before the player service or any screen starts.
        runBlocking { settingsLoader.load() }
        SonaNotifications.createChannels(this)
        // Starts the database read early so the first frame rarely waits for it.
        libraryRepository.get()
    }
}
