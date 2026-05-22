package com.mediaflow.domain.model

data class AppStartState(
    val isSignedIn: Boolean,
    val hasAudioPermission: Boolean,
) {
    val canStart: Boolean get() = isSignedIn
    val showLocalTab: Boolean get() = hasAudioPermission
    val showDriveTab: Boolean get() = true
}
