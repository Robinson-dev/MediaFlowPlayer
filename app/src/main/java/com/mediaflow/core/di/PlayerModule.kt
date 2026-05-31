package com.mediaflow.core.di

import android.content.Context
import androidx.media3.exoplayer.ExoPlayer
import com.mediaflow.core.media.PlayerController
import com.mediaflow.domain.repository.PlayerRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlayerModule {

    @Binds
    @Singleton
    abstract fun bindPlayerRepository(impl: PlayerController): PlayerRepository

    companion object {

        @Provides
        @Singleton
        fun provideExoPlayer(@ApplicationContext context: Context): ExoPlayer =
            ExoPlayer.Builder(context).build()
    }
}
