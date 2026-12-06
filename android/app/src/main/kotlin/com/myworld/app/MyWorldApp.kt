package com.myworld.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.myworld.core.media.BoundedImageLoaderFactory
import com.myworld.core.notifications.MyWorldNotificationChannels
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MyWorldApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        MyWorldNotificationChannels.ensureCreated(this)
    }

    override fun newImageLoader(): ImageLoader = BoundedImageLoaderFactory.create(this)
}
