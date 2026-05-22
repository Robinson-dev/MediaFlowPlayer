package com.mediaflow.core.di

import com.mediaflow.core.util.AudioPermissionCheckerImpl
import com.mediaflow.domain.model.AudioPermissionChecker
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindAudioPermissionChecker(
        impl: AudioPermissionCheckerImpl,
    ): AudioPermissionChecker
}
