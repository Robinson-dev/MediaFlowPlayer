package com.mediaflow.data.repository

import com.google.common.truth.Truth.assertThat
import com.mediaflow.core.util.Result
import com.mediaflow.data.local.dao.RadioStationDao
import com.mediaflow.data.local.entity.RadioStationEntity
import com.mediaflow.data.radio.RadioBrowserApiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

class RadioRepositoryImplTest {

    private lateinit var server: MockWebServer
    private lateinit var apiClient: RadioBrowserApiClient
    private lateinit var dao: FakeRadioStationDao
    private lateinit var repository: RadioRepositoryImpl

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()

        apiClient = RadioBrowserApiClient(OkHttpClient())
        apiClient.baseUrl = server.url("/").toString().trimEnd('/')
        dao = FakeRadioStationDao()
        repository = RadioRepositoryImpl(apiClient, dao)
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `searchStations returns parsed stations on success`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(SINGLE_STATION_JSON)
                .addHeader("Content-Type", "application/json")
        )

        val result = repository.searchStations("rock")

        assertThat(result).isInstanceOf(Result.Success::class.java)
        val stations = (result as Result.Success).data
        assertThat(stations).hasSize(1)
        assertThat(stations.first().name).isEqualTo("Test Rock FM")
        assertThat(stations.first().id).isEqualTo("uuid-001")
        assertThat(stations.first().streamUrl).isEqualTo("https://stream.example.com/rock")
    }

    @Test
    fun `searchStations parses comma-separated tags correctly`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(STATION_WITH_TAGS_JSON)
                .addHeader("Content-Type", "application/json")
        )

        val result = repository.searchStations("pop")

        assertThat(result).isInstanceOf(Result.Success::class.java)
        val station = (result as Result.Success).data.first()
        assertThat(station.tags).containsExactly("pop", "hits", "dance")
    }

    @Test
    fun `searchStations maps empty favicon to null`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(STATION_WITH_EMPTY_FAVICON_JSON)
                .addHeader("Content-Type", "application/json")
        )

        val result = repository.searchStations("news")

        assertThat(result).isInstanceOf(Result.Success::class.java)
        val station = (result as Result.Success).data.first()
        assertThat(station.faviconUrl).isNull()
    }

    @Test
    fun `searchStations returns Error on server error`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))

        val result = repository.searchStations("anything")

        assertThat(result).isInstanceOf(Result.Error::class.java)
        val error = result as Result.Error
        assertThat(error.message).contains("500")
    }

    // ── Fake DAO ─────────────────────────────────────────────────────────────

    private class FakeRadioStationDao : RadioStationDao {
        private val store = mutableMapOf<String, RadioStationEntity>()

        override suspend fun insert(station: RadioStationEntity) {
            store[station.id] = station
        }

        override suspend fun delete(id: String) {
            store.remove(id)
        }

        override fun getAllFavorites(): Flow<List<RadioStationEntity>> =
            flowOf(store.values.toList())

        override suspend fun isFavorite(id: String): Boolean = store.containsKey(id)
    }

    // ── JSON fixtures ────────────────────────────────────────────────────────

    companion object {
        private val SINGLE_STATION_JSON = """
            [
              {
                "stationuuid": "uuid-001",
                "name": "Test Rock FM",
                "url_resolved": "https://stream.example.com/rock",
                "favicon": "https://example.com/icon.png",
                "tags": "rock",
                "country": "Germany",
                "countrycode": "DE",
                "language": "english",
                "codec": "MP3",
                "bitrate": 128
              }
            ]
        """.trimIndent()

        private val STATION_WITH_TAGS_JSON = """
            [
              {
                "stationuuid": "uuid-002",
                "name": "Pop Station",
                "url_resolved": "https://stream.example.com/pop",
                "favicon": "https://example.com/pop.png",
                "tags": "pop,hits,dance",
                "country": "France",
                "countrycode": "FR",
                "language": "french",
                "codec": "AAC",
                "bitrate": 96
              }
            ]
        """.trimIndent()

        private val STATION_WITH_EMPTY_FAVICON_JSON = """
            [
              {
                "stationuuid": "uuid-003",
                "name": "News Radio",
                "url_resolved": "https://stream.example.com/news",
                "favicon": "",
                "tags": "news",
                "country": "UK",
                "countrycode": "GB",
                "language": "english",
                "codec": "MP3",
                "bitrate": 64
              }
            ]
        """.trimIndent()
    }
}
