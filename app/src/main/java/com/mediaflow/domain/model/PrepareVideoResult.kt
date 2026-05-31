package com.mediaflow.domain.model

sealed class PrepareVideoResult {
    data class Downloading(val progress: Float) : PrepareVideoResult()
    data class Ready(val localPath: String) : PrepareVideoResult()
    data class Error(val message: String) : PrepareVideoResult()
}
