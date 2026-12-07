package com.myworld.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.myworld.core.media.BoundedImageLoaderFactory
import com.myworld.core.notifications.MyWorldNotificationChannels
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MyWorldApp : Application(), ImageLoaderFactory, Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        MyWorldNotificationChannels.ensureCreated(this)
    }

    override fun newImageLoader(): ImageLoader = BoundedImageLoaderFactory.create(this)
}
