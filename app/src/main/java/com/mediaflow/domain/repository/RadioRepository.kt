package com.mediaflow.domain.repository

import com.mediaflow.core.util.Result
import com.mediaflow.domain.model.RadioStation
import kotlinx.coroutines.flow.Flow

interface RadioRepository {
    suspend fun searchStations(query: String, limit: Int = 30): Result<List<RadioStation>>
    suspend fun getStationsByTag(tag: String, limit: Int = 30): Result<List<RadioStation>>
    suspend fun getPopularTags(limit: Int = 50): Result<List<String>>
    fun getFavoriteStations(): Flow<List<RadioStation>>
    suspend fun toggleFavorite(station: RadioStation)
    fun getNationalPresets(): List<RadioStation>
}
