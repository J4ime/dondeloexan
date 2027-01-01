package com.dondeloexan.data.repository

import com.dondeloexan.data.local.dao.MovieDao
import com.dondeloexan.data.local.entity.MovieEntity
import com.dondeloexan.data.local.entity.WatchStatus
import com.dondeloexan.data.remote.api.TmdbApi
import com.dondeloexan.data.remote.dto.TmdbCountryProviders
import com.dondeloexan.data.remote.dto.TmdbProvider
import com.dondeloexan.data.remote.dto.TmdbWatchProvidersResponse
import com.dondeloexan.util.RefreshCoordinator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MovieRepositoryImplTest {

    private val movieDao: MovieDao = mockk()
    private val tmdbApi: TmdbApi = mockk()
    private val refreshCoordinator = RefreshCoordinator()

    @Test
    fun `refresca plataformas ausentes tambien en peliculas vistas que no son favoritas`() = runTest {
        val watchedMovie = MovieEntity(
            id = 7,
            tmdbId = 42,
            title = "Película vista",
            status = WatchStatus.YA_VISTA,
            liked = false
        )
        every { movieDao.getPendingFlow() } returns flowOf(emptyList())
        every { movieDao.getWatchedMoviesFlow() } returns flowOf(emptyList())
        every { movieDao.getFavoritesFlow() } returns flowOf(emptyList())
        coEvery { movieDao.getAll() } returns listOf(watchedMovie)
        coEvery { movieDao.getByTmdbId(42) } returns watchedMovie
        coEvery { movieDao.update(any()) } returns Unit
        coEvery { tmdbApi.getMovieWatchProviders(42) } returns TmdbWatchProvidersResponse(
            id = 42,
            results = mapOf(
                "ES" to TmdbCountryProviders(
                    flatrate = listOf(
                        TmdbProvider(
                            providerId = 8,
                            providerName = "Netflix",
                            logoPath = "/netflix.png"
                        )
                    )
                )
            )
        )

        MovieRepositoryImpl(movieDao, tmdbApi, refreshCoordinator).refreshPlatforms()

        coVerify {
            movieDao.update(match {
                it.streamingPlatforms?.contains("Netflix") == true &&
                    it.lastRefreshedAt != null
            })
        }
    }
}
