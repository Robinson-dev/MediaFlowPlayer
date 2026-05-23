package com.mediaflow.domain.usecase.radio

import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.repository.RadioRepository
import javax.inject.Inject

class ToggleRadioFavoriteUseCase @Inject constructor(
    private val repository: RadioRepository,
) {
    suspend operator fun invoke(station: RadioStation) = repository.toggleFavorite(station)
}
