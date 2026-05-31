package com.mediaflow.data.repository

import android.content.Context
import com.mediaflow.core.di.DriveApi
import com.mediaflow.core.util.FlowLog
import com.mediaflow.core.security.TokenManager
import com.mediaflow.data.cache.CacheDataSource
import com.mediaflow.domain.model.DownloadProgress
import com.mediaflow.domain.model.MediaItem
import com.mediaflow.domain.repository.DriveRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DriveRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    @DriveApi private val okHttpClient: OkHttpClient,
    private val tokenManager: TokenManager,
    private val cacheDataSource: CacheDataSource,
) : DriveRepository {

    internal var driveApiBaseUrl = "https://www.googleapis.com"

    override fun downloadVideoToCache(item: MediaItem): Flow<DownloadProgress> = flow {
        val fileId = requireNotNull(item.driveFileId) { "driveFileId null para ${item.id}" }
        val token  = tokenManager.getAccessToken() ?: run {
            emit(DownloadProgress.Error("Sin token de acceso"))
            return@flow
        }

        val url = "$driveApiBaseUrl/drive/v3/files/$fileId?alt=media"
        FlowLog.d(TAG, "VIDEO_DOWNLOAD_START: mediaId=${item.id}, driveFileId=$fileId, sizeBytes=${item.sizeBytes}")

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .build()

        val response = okHttpClient.newCall(request).execute()
        if (!response.isSuccessful) {
            emit(DownloadProgress.Error("HTTP ${response.code}"))
            return@flow
        }

        val body          = response.body ?: run { emit(DownloadProgress.Error("Respuesta vacía")); return@flow }
        val contentLength = response.header("Content-Length")?.toLongOrNull() ?: item.sizeBytes
        val videoCacheDir = File(context.cacheDir, "video_cache").also { it.mkdirs() }
        val outputFile    = File(videoCacheDir, item.id)

        var bytesRead = 0L
        var lastReportedPercent = -1

        body.byteStream().use { input ->
            outputFile.outputStream().use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                    bytesRead += read
                    if (contentLength > 0) {
                        val percent = (bytesRead * 100 / contentLength).toInt()
                        if (percent != lastReportedPercent) {
                            lastReportedPercent = percent
                            FlowLog.d(TAG, "VIDEO_DOWNLOAD_PROGRESS: mediaId=${item.id}, progress=$percent%")
                            emit(DownloadProgress.InProgress(bytesRead.toFloat() / contentLength))
                        }
                    }
                }
            }
        }

        cacheDataSource.registerVideoCache(item.id, outputFile.absolutePath, outputFile.length())
        FlowLog.d(TAG, "VIDEO_DOWNLOAD_COMPLETE: mediaId=${item.id}, localPath=${outputFile.absolutePath}")
        emit(DownloadProgress.Complete(outputFile.absolutePath))
    }.flowOn(Dispatchers.IO)

    companion object {
        private const val TAG         = "MediaFlow.VideoCache"
        private const val BUFFER_SIZE = 8 * 1024
    }
}
