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

    @Test
    fun `refresca logos ausentes en peliculas guardadas para ver`() = runTest {
        val pendingMovie = MovieEntity(
            id = 8,
            tmdbId = 999075,
            title = "La chica zurda",
            status = WatchStatus.POR_VER,
            liked = false,
            streamingPlatforms = """[{"platformName":"Filmin","platformId":"63","logoUrl":"","availabilityType":"SUBSCRIPTION"}]""",
            lastRefreshedAt = 0L
        )
        every { movieDao.getPendingFlow() } returns flowOf(emptyList())
        every { movieDao.getWatchedMoviesFlow() } returns flowOf(emptyList())
        every { movieDao.getFavoritesFlow() } returns flowOf(emptyList())
        coEvery { movieDao.getAll() } returns listOf(pendingMovie)
        coEvery { movieDao.getByTmdbId(999075) } returns pendingMovie
        coEvery { movieDao.update(any()) } returns Unit
        coEvery { tmdbApi.getMovieWatchProviders(999075) } returns TmdbWatchProvidersResponse(
            id = 999075,
            results = mapOf(
                "ES" to TmdbCountryProviders(
                    flatrate = listOf(
                        TmdbProvider(
                            providerId = 63,
                            providerName = "Filmin",
                            logoPath = "/filmin.png"
                        )
                    )
                )
            )
        )

        MovieRepositoryImpl(movieDao, tmdbApi, refreshCoordinator).refreshPlatforms()

        coVerify {
            movieDao.update(match {
                it.streamingPlatforms?.contains("\"logoUrl\":\"https://image.tmdb.org/t/p/w92/filmin.png\"") == true
            })
        }
    }
}
