package com.mediaflow.domain.usecase.player

import com.mediaflow.domain.model.PlayerState
import com.mediaflow.domain.repository.PlayerRepository
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

class GetPlayerStateUseCase @Inject constructor(
    private val repository: PlayerRepository,
) {
    operator fun invoke(): StateFlow<PlayerState> = repository.playerState
}
