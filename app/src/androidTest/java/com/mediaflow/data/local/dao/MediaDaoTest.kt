package com.mediaflow.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.mediaflow.data.local.database.AppDatabase
import com.mediaflow.data.local.entity.MediaEntity
import com.mediaflow.domain.model.Source
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: MediaDao

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = db.mediaDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun insertAndReadMedia() = runTest {
        val item = buildMediaEntity("1")
        dao.upsertAll(listOf(item))

        dao.getAll().test {
            val list = awaitItem()
            assertThat(list).hasSize(1)
            assertThat(list.first().id).isEqualTo("1")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun upsertUpdatesExistingItem() = runTest {
        dao.upsertAll(listOf(buildMediaEntity("1", title = "Original")))
        dao.upsertAll(listOf(buildMediaEntity("1", title = "Updated")))

        dao.getAll().test {
            val list = awaitItem()
            assertThat(list).hasSize(1)
            assertThat(list.first().title).isEqualTo("Updated")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun deleteByIdRemovesItem() = runTest {
        dao.upsertAll(listOf(buildMediaEntity("1"), buildMediaEntity("2")))
        dao.deleteById("1")

        dao.getAll().test {
            assertThat(awaitItem().map { it.id }).containsExactly("2")
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun buildMediaEntity(id: String, title: String = "Track $id") = MediaEntity(
        id = id,
        title = title,
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        source = Source.LOCAL,
        filePath = "/storage/$id.mp3",
        driveFileId = null,
        mimeType = "audio/mpeg",
        sizeBytes = 5_000_000L,
        isFavorite = false,
        lastPlayedAt = null,
        fileModifiedAt = null,
        createdAt = System.currentTimeMillis(),
    )
}
