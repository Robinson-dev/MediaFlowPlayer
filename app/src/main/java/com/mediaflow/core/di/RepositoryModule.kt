package com.mediaflow.core.di

import com.mediaflow.data.cache.CacheDataSource
import com.mediaflow.data.repository.DriveRepositoryImpl
import com.mediaflow.data.repository.MediaRepositoryImpl
import com.mediaflow.domain.repository.CacheRepository
import com.mediaflow.domain.repository.DriveRepository
import com.mediaflow.domain.repository.MediaRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindMediaRepository(impl: MediaRepositoryImpl): MediaRepository

    @Binds
    @Singleton
    abstract fun bindDriveRepository(impl: DriveRepositoryImpl): DriveRepository

    @Binds
    @Singleton
    abstract fun bindCacheRepository(impl: CacheDataSource): CacheRepository
}
