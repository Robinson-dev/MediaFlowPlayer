package com.mediaflow.domain.usecase.radio

import com.mediaflow.core.util.Result
import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.repository.RadioRepository
import javax.inject.Inject

class GetRadioByGenreUseCase @Inject constructor(
    private val repository: RadioRepository,
) {
    suspend operator fun invoke(tag: String): Result<List<RadioStation>> =
        repository.getStationsByTag(tag)
}
