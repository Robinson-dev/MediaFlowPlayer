package com.mediaflow.domain.usecase.radio

import com.mediaflow.core.util.Result
import com.mediaflow.domain.repository.RadioRepository
import javax.inject.Inject

class GetPopularTagsUseCase @Inject constructor(
    private val repository: RadioRepository,
) {
    suspend operator fun invoke(limit: Int = 50): Result<List<String>> =
        repository.getPopularTags(limit)
}
