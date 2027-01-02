package com.dondeloexan.data.remote.api

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class OmdbApiProxyTest {

    private lateinit var server: MockWebServer
    private lateinit var client: HttpClient
    private lateinit var api: OmdbApi

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            defaultRequest {
                url(server.url("/").toString())
            }
        }
        api = OmdbApi(client)
    }

    @AfterEach
    fun tearDown() {
        client.close()
        server.shutdown()
    }

    @Test
    fun `OMDb request forwards search parameters without provider api key`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"Response":"True","imdbID":"tt1234567"}""")
        )

        val result = api.getByImdbId("tt1234567")
        val request = server.takeRequest()

        assertEquals("tt1234567", result.imdbID)
        assertEquals("tt1234567", request.requestUrl?.queryParameter("i"))
        assertEquals("full", request.requestUrl?.queryParameter("plot"))
        assertNull(request.requestUrl?.queryParameter("apikey"))
    }
}
