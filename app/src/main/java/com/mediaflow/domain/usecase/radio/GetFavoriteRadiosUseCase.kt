package com.mediaflow.domain.usecase.radio

import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.repository.RadioRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetFavoriteRadiosUseCase @Inject constructor(
    private val repository: RadioRepository,
) {
    operator fun invoke(): Flow<List<RadioStation>> = repository.getFavoriteStations()
}
