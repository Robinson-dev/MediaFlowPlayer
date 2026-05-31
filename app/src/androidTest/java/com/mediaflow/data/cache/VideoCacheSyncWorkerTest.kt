package com.mediaflow.data.cache

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.common.truth.Truth.assertThat
import com.mediaflow.data.local.dao.CacheDao
import com.mediaflow.data.local.entity.CacheEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoCacheSyncWorkerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var fakeDao: FakeCacheDaoForWorker
    private lateinit var cacheDataSource: CacheDataSource
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setup() {
        fakeDao = FakeCacheDaoForWorker()
        cacheDataSource = CacheDataSource(fakeDao)
    }

    @Test
    fun worker_retorna_success_sin_entradas() = runTest {
        val worker = buildWorker(mediaId = "v1", requiredBytes = 100_000L)
        val result = worker.doWork()
        assertThat(result).isEqualTo(ListenableWorker.Result.success())
    }

    @Test
    fun worker_evicta_entrada_mas_antigua_cuando_supera_limite() = runTest {
        val limitBytes = 500_000L
        // Insertar entrada existente que ocupa todo el presupuesto
        fakeDao.insert(buildEntry("v-old", 500_000L))

        val worker = buildWorker(
            mediaId       = "v-new",
            requiredBytes = 100_000L,
            limitBytes    = limitBytes,
        )
        val result = worker.doWork()

        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        // La entrada antigua fue evictada
        assertThat(fakeDao.getByMediaId("v-old")).isNull()
    }

    @Test
    fun worker_no_evicta_cuando_hay_espacio_suficiente() = runTest {
        val limitBytes = 1_000_000L
        fakeDao.insert(buildEntry("v-keep", 200_000L))

        val worker = buildWorker(
            mediaId       = "v-new",
            requiredBytes = 100_000L,
            limitBytes    = limitBytes,
        )
        worker.doWork()

        // La entrada existente se mantiene
        assertThat(fakeDao.getByMediaId("v-keep")).isNotNull()
    }

    // --- helpers ---

    private fun buildWorker(
        mediaId: String,
        requiredBytes: Long,
        limitBytes: Long = CacheDataSource.DEFAULT_VIDEO_LIMIT_BYTES,
    ): VideoCacheSyncWorker {
        return TestListenableWorkerBuilder<VideoCacheSyncWorker>(context)
            .setInputData(
                androidx.work.workDataOf(
                    VideoCacheSyncWorker.KEY_MEDIA_ID       to mediaId,
                    VideoCacheSyncWorker.KEY_REQUIRED_BYTES to requiredBytes,
                    VideoCacheSyncWorker.KEY_LIMIT_BYTES    to limitBytes,
                )
            )
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = VideoCacheSyncWorker(appContext, workerParameters, cacheDataSource)
            })
            .build()
    }

    private fun buildEntry(mediaId: String, sizeBytes: Long) = CacheEntry(
        mediaId      = mediaId,
        localPath    = tempFolder.newFile(mediaId).absolutePath,
        downloadedAt = System.currentTimeMillis(),
        expiresAt    = Long.MAX_VALUE,
        sizeBytes    = sizeBytes,
        cacheType    = "VIDEO",
    )

    private inner class FakeCacheDaoForWorker : CacheDao {
        private val store = mutableMapOf<String, CacheEntry>()

        override suspend fun insert(entry: CacheEntry) { store[entry.mediaId] = entry }
        override suspend fun getByMediaId(mediaId: String) = store[mediaId]
        override suspend fun deleteExpired(before: Long) {}
        override suspend fun getTotalSize() = store.values.sumOf { it.sizeBytes }
        override suspend fun getLruEntry() = store.values.firstOrNull()
        override fun getAllEntries(): Flow<List<CacheEntry>> = flowOf(store.values.toList())
        override suspend fun deleteByMediaId(mediaId: String) { store.remove(mediaId) }
        override suspend fun getTotalSizeByType(cacheType: String) =
            store.values.filter { it.cacheType == cacheType }.sumOf { it.sizeBytes }
        override suspend fun getOldestVideoCacheEntry() =
            store.values.filter { it.cacheType == "VIDEO" }.minByOrNull { it.downloadedAt }
    }
}
