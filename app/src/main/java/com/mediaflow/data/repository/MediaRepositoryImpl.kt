package com.mediaflow.data.repository

import com.mediaflow.data.local.dao.MediaDao
import com.mediaflow.data.local.mapper.toMediaItem
import com.mediaflow.data.local.mapper.toNewEntity
import com.mediaflow.data.local.mapper.toUpdatedEntity
import com.mediaflow.data.mediastore.LocalMediaDataSource
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.model.ScanResult
import com.mediaflow.domain.model.Source
import com.mediaflow.domain.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class MediaRepositoryImpl @Inject constructor(
    private val mediaDao: MediaDao,
    private val localDataSource: LocalMediaDataSource,
) : MediaRepository {

    override fun getLocalMedia(): Flow<List<MediaItem>> =
        mediaDao.getAll().map { entities ->
            entities.filter { it.source == Source.LOCAL }.map { it.toMediaItem() }
        }

    override suspend fun scanLocalLibrary(): ScanResult = withContext(Dispatchers.IO) {
        val audioFiles      = localDataSource.queryAudioFiles()
        val videoFiles      = localDataSource.scanVideoFiles()
        val mediaStoreMap   = (audioFiles + videoFiles).associateBy { it.uri }

        val roomIndex = mediaDao.getLocalFileIndex()
        val roomMap   = roomIndex.associateBy { it.file_path }

        val toUpsert  = mutableListOf<com.mediaflow.data.local.entity.MediaEntity>()
        val toDelete  = mutableListOf<String>()
        var updated   = 0

        // Nuevos y modificados
        for ((uri, file) in mediaStoreMap) {
            val existing = roomMap[uri]
            when {
                existing == null -> toUpsert.add(file.toNewEntity())
                existing.file_modified_at != file.dateModified -> {
                    toUpsert.add(file.toUpdatedEntity(existing))
                    updated++
                }
            }
        }

        // Eliminados
        for ((path, item) in roomMap) {
            if (path != null && !mediaStoreMap.containsKey(path)) {
                toDelete.add(item.id)
            }
        }

        if (toUpsert.isNotEmpty()) mediaDao.upsertAll(toUpsert)
        if (toDelete.isNotEmpty()) mediaDao.deleteByIds(toDelete)

        ScanResult(
            added   = toUpsert.size - updated,
            updated = updated,
            deleted = toDelete.size,
        )
    }
}
