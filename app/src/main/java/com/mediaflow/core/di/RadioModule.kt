package com.mediaflow.core.di

import com.mediaflow.data.repository.RadioRepositoryImpl
import com.mediaflow.domain.repository.RadioRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class RadioApi

@Module
@InstallIn(SingletonComponent::class)
abstract class RadioModule {

    @Binds
    @Singleton
    abstract fun bindRadioRepository(impl: RadioRepositoryImpl): RadioRepository

    companion object {

        @Provides
        @Singleton
        @RadioApi
        fun provideRadioOkHttpClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                    }
                )
                .build()
    }
}
