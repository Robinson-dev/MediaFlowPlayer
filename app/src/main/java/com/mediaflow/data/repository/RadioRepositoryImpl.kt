package com.mediaflow.data.repository

import com.mediaflow.core.util.Result
import com.mediaflow.data.local.dao.RadioStationDao
import com.mediaflow.data.local.entity.toDomain
import com.mediaflow.data.local.entity.toEntity
import com.mediaflow.data.radio.CHILEAN_RADIO_PRESETS
import com.mediaflow.data.radio.RadioApiException
import com.mediaflow.data.radio.RadioBrowserApiClient
import com.mediaflow.data.radio.toDomain
import com.mediaflow.domain.model.RadioStation
import com.mediaflow.domain.repository.RadioRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RadioRepositoryImpl @Inject constructor(
    private val apiClient: RadioBrowserApiClient,
    private val dao: RadioStationDao,
) : RadioRepository {

    override suspend fun searchStations(query: String, limit: Int): Result<List<RadioStation>> =
        safeCall { apiClient.searchStations(query, limit).map { it.toDomain() } }

    override suspend fun getStationsByTag(tag: String, limit: Int): Result<List<RadioStation>> =
        safeCall { apiClient.getByTag(tag, limit).map { it.toDomain() } }

    override suspend fun getPopularTags(limit: Int): Result<List<String>> =
        safeCall { apiClient.getPopularTags(limit).map { it.name } }

    override fun getFavoriteStations(): Flow<List<RadioStation>> =
        dao.getAllFavorites().map { list -> list.map { it.toDomain() } }

    override suspend fun toggleFavorite(station: RadioStation) {
        if (dao.isFavorite(station.id)) dao.delete(station.id)
        else dao.insert(station.toEntity())
    }

    override fun getNationalPresets(): List<RadioStation> = CHILEAN_RADIO_PRESETS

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
