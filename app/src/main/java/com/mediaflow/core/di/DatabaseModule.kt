package com.mediaflow.core.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.mediaflow.data.local.dao.CacheDao
import com.mediaflow.data.local.dao.MediaDao
import com.mediaflow.data.local.dao.PlaylistDao
import com.mediaflow.data.local.dao.RadioStationDao
import com.mediaflow.data.local.database.AppDatabase
import com.mediaflow.data.local.database.MIGRATION_1_2
import com.mediaflow.data.local.database.MIGRATION_2_3
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "mediaflow.db")
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    @Provides
    fun provideMediaDao(db: AppDatabase): MediaDao = db.mediaDao()

    @Provides
    fun providePlaylistDao(db: AppDatabase): PlaylistDao = db.playlistDao()

    @Provides
    fun provideCacheDao(db: AppDatabase): CacheDao = db.cacheDao()

    @Provides
    fun provideRadioStationDao(db: AppDatabase): RadioStationDao = db.radioStationDao()
}
