package com.mediaflow.domain.model

interface AudioPermissionChecker {
    fun hasAudioPermission(): Boolean
}
