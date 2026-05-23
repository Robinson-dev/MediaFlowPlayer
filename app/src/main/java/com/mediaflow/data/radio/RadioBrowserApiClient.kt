package com.mediaflow.data.radio

import com.mediaflow.core.di.RadioApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import javax.inject.Inject

class RadioBrowserApiClient @Inject constructor(
    @RadioApi private val client: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private companion object {
        const val BASE_URL = "https://de1.api.radio-browser.info"
    }

    suspend fun searchStations(query: String, limit: Int): List<RadioStationDto> =
        withContext(Dispatchers.IO) {
            val url = "$BASE_URL/json/stations/search" +
                "?name=${query.encode()}&limit=$limit&order=clickcount&hidebroken=true"
            get(url)
        }

    suspend fun getByTag(tag: String, limit: Int): List<RadioStationDto> =
        withContext(Dispatchers.IO) {
            val url = "$BASE_URL/json/stations/bytag/${tag.encode()}" +
                "?limit=$limit&order=clickcount&hidebroken=true"
            get(url)
        }

    suspend fun getPopularTags(limit: Int): List<RadioTagDto> =
        withContext(Dispatchers.IO) {
            val url = "$BASE_URL/json/tags?order=stationcount&limit=$limit&hidebroken=true"
            get(url)
        }

    private inline fun <reified T> get(url: String): T {
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "MediaFlowPlayer/1.0")
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw RadioApiException(response.code, response.message)
        }
        val body = response.body?.string() ?: throw RadioApiException(0, "Empty response body")
        return json.decodeFromString(body)
    }

    private fun String.encode(): String = URLEncoder.encode(this, "UTF-8")
}

class RadioApiException(val code: Int, message: String) : Exception("HTTP $code: $message")
