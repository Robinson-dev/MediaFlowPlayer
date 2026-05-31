package com.mediaflow.domain.model

sealed class DownloadProgress {
    data class InProgress(val fraction: Float) : DownloadProgress()
    data class Complete(val localPath: String) : DownloadProgress()
    data class Error(val message: String) : DownloadProgress()
}
