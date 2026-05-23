package com.mediaflow.domain.usecase.radio

import com.mediaflow.core.util.Result
import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.repository.RadioRepository
import javax.inject.Inject

class SearchRadioStationsUseCase @Inject constructor(
    private val repository: RadioRepository,
) {
    suspend operator fun invoke(query: String): Result<List<RadioStation>> {
        if (query.isBlank()) return Result.Success(emptyList())
        return repository.searchStations(query.trim())
    }
}
