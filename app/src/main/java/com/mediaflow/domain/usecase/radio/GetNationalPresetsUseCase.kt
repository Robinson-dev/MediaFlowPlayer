package com.mediaflow.domain.usecase.radio

import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.repository.RadioRepository
import javax.inject.Inject

class GetNationalPresetsUseCase @Inject constructor(
    private val repository: RadioRepository,
) {
    operator fun invoke(): List<RadioStation> = repository.getNationalPresets()
}
