package com.myworld.app

import com.myworld.core.network.BackendEndpointConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object EndpointConfigModule {

    @Provides
    @Singleton
    fun provideEndpointConfig(): BackendEndpointConfig = BackendEndpointConfig(
        apiBaseUrl = BuildConfig.API_BASE_URL,
        googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
    )
}
