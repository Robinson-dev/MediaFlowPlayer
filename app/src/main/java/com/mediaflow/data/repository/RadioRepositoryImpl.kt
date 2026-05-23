package com.mediaflow.data.repository

import com.mediaflow.core.util.Result
import com.mediaflow.data.radio.RadioApiException
import com.mediaflow.data.radio.RadioBrowserApiClient
import com.mediaflow.data.radio.toDomain
import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.repository.RadioRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RadioRepositoryImpl @Inject constructor(
    private val apiClient: RadioBrowserApiClient,
) : RadioRepository {

    override suspend fun searchStations(query: String, limit: Int): Result<List<RadioStation>> =
        safeCall { apiClient.searchStations(query, limit).map { it.toDomain() } }

    override suspend fun getStationsByTag(tag: String, limit: Int): Result<List<RadioStation>> =
        safeCall { apiClient.getByTag(tag, limit).map { it.toDomain() } }

    override suspend fun getPopularTags(limit: Int): Result<List<String>> =
        safeCall { apiClient.getPopularTags(limit).map { it.name } }

    // Implemented in Bloque K once RadioStationDao is available
    override fun getFavoriteStations(): Flow<List<RadioStation>> = flowOf(emptyList())

    // Implemented in Bloque K once RadioStationDao is available
    override suspend fun toggleFavorite(station: RadioStation) = Unit

    private suspend fun <T> safeCall(block: suspend () -> T): Result<T> =
        try {
            Result.Success(block())
        } catch (e: IOException) {
            Result.Error(e, "Sin conexión a internet")
        } catch (e: RadioApiException) {
            Result.Error(e, "Error del servidor de radio (${e.code})")
        } catch (e: Exception) {
            Result.Error(e, e.message ?: "Error inesperado")
        }
}
