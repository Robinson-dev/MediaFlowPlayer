package com.mediaflow.domain.usecase.media

import com.mediaflow.core.security.TokenManager
import com.mediaflow.domain.model.AppStartState
import com.mediaflow.domain.model.AudioPermissionChecker
import javax.inject.Inject

class GetAppStartStateUseCase @Inject constructor(
    private val tokenManager: TokenManager,
    private val permissionChecker: AudioPermissionChecker,
) {
    operator fun invoke(): AppStartState = AppStartState(
        isSignedIn = tokenManager.isSignedIn(),
        hasAudioPermission = permissionChecker.hasAudioPermission(),
    )
}
