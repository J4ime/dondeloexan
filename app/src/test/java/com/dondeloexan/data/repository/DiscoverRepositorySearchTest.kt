package com.dondeloexan.data.repository

import com.dondeloexan.data.local.dao.CriticReviewDao
import com.dondeloexan.data.local.dao.FaMovieDataDao
import com.dondeloexan.data.local.dao.MovieDao
import com.dondeloexan.data.local.dao.TvShowDao
import com.dondeloexan.data.local.dao.TvShowProgressDao
import com.dondeloexan.data.local.dao.UserPlatformDao
import com.dondeloexan.data.local.datastore.UserPreferencesDataStore
import com.dondeloexan.data.local.entity.FaMovieDataEntity
import com.dondeloexan.data.remote.api.OmdbApi
import com.dondeloexan.data.remote.api.TmdbApi
import com.dondeloexan.data.remote.api.WikidataApi
import com.dondeloexan.data.remote.dto.TmdbCollectionDto
import com.dondeloexan.data.remote.dto.TmdbCollectionPartDto
import com.dondeloexan.data.remote.dto.TmdbCountryProviders
import com.dondeloexan.data.remote.dto.TmdbMultiSearchResponse
import com.dondeloexan.data.remote.dto.TmdbMultiSearchResult
import com.dondeloexan.data.remote.dto.TmdbProvider
import com.dondeloexan.data.remote.dto.TmdbTrendingResponse
import com.dondeloexan.data.remote.dto.TmdbWatchProvidersResponse
import com.dondeloexan.data.remote.filmaffinity.FilmaffinityScraper
import com.dondeloexan.domain.model.Content
import com.dondeloexan.domain.model.ContentPreview
import com.dondeloexan.domain.model.ContentSource
import com.dondeloexan.domain.model.ContentType
import com.dondeloexan.domain.repository.TrackingRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class DiscoverRepositorySearchTest {

    private val tmdbApi: TmdbApi = mockk()
    private val omdbApi: OmdbApi = mockk()
    private val userPlatformDao: UserPlatformDao = mockk()
    private val movieDao: MovieDao = mockk()
    private val tvShowDao: TvShowDao = mockk()
    private val tvShowProgressDao: TvShowProgressDao = mockk()
    private val userPreferencesDataStore: UserPreferencesDataStore = mockk()
    private val filmaffinityScraper: FilmaffinityScraper = mockk()
    private val criticReviewDao: CriticReviewDao = mockk()
    private val wikidataApi: WikidataApi = mockk()
    private val faMovieDataDao: FaMovieDataDao = mockk()
    private val trackingRepository: TrackingRepository = mockk(relaxed = true)

    private val repo: DiscoverRepositoryImpl = DiscoverRepositoryImpl(
        tmdbApi = tmdbApi,
        omdbApi = omdbApi,
        wikidataApi = wikidataApi,
        userPlatformDao = userPlatformDao,
        movieDao = movieDao,
        tvShowDao = tvShowDao,
        tvShowProgressDao = tvShowProgressDao,
        userPreferencesDataStore = userPreferencesDataStore,
        filmaffinityScraper = filmaffinityScraper,
        criticReviewDao = criticReviewDao,
        faMovieDataDao = faMovieDataDao,
        trackingRepository = trackingRepository
    )

    private fun response(vararg results: TmdbMultiSearchResult) = TmdbMultiSearchResponse(
        page = 1,
        totalResults = results.size,
        totalPages = 1,
        results = results.toList()
    )

    @Test
    fun `busqueda encuentra por titulo original aunque el localizado no coincida`() = runTest {
        coEvery { tmdbApi.searchMulti(any(), any(), any()) } returns response(
            TmdbMultiSearchResult(id = 603, mediaType = "movie", title = "Matrix", originalTitle = "The Matrix")
        )
        coEvery { tmdbApi.getMovieWatchProviders(any()) } returns TmdbWatchProvidersResponse(id = 0, results = null)

        val result = repo.fetchSearchPage("the matrix", 1)

        assert(result.any { it.id == "tmdb-603" })
    }

    @Test
    fun `busqueda reintenta sin language cuando la localizada no devuelve nada`() = runTest {
        coEvery { tmdbApi.searchMulti("zzz", "es-ES", 1) } returns response()
        coEvery { tmdbApi.searchMulti("zzz", null, 1) } returns response(
            TmdbMultiSearchResult(id = 5, mediaType = "movie", title = "ZZZ")
        )
        coEvery { tmdbApi.getMovieWatchProviders(any()) } returns TmdbWatchProvidersResponse(id = 0, results = null)

        val result = repo.fetchSearchPage("zzz", 1)

        assert(result.any { it.id == "tmdb-5" })
        coVerify(exactly = 1) { tmdbApi.searchMulti("zzz", null, 1) }
    }

    @Test
    fun `busqueda vuelve a consultar plataformas cuando una respuesta anterior llego vacia`() = runTest {
        coEvery { tmdbApi.searchMulti("Test Movie", "es-ES", 1) } returns response(
            TmdbMultiSearchResult(id = 603, mediaType = "movie", title = "Test Movie")
        )
        coEvery { tmdbApi.getMovieWatchProviders(603) } returnsMany listOf(
            TmdbWatchProvidersResponse(results = mapOf("ES" to TmdbCountryProviders())),
            TmdbWatchProvidersResponse(
                results = mapOf(
                    "ES" to TmdbCountryProviders(
                        flatrate = listOf(TmdbProvider(providerId = 63, providerName = "Filmin"))
                    )
                )
            )
        )

        val firstResult = repo.fetchSearchPage("Test Movie", 1)
        val secondResult = repo.fetchSearchPage("Test Movie", 1)

        assert(firstResult.single().streamingPlatforms.isEmpty())
        assert(secondResult.single().streamingPlatforms.single().platformName == "Filmin")
        coVerify(exactly = 2) { tmdbApi.getMovieWatchProviders(603) }
    }

    @Test
    fun `recomendaciones y peliculas de coleccion se enriquecen con plataformas`() = runTest {
        coEvery { tmdbApi.getMovieRecommendations(42) } returns TmdbTrendingResponse(
            page = 1,
            totalResults = 1,
            results = listOf(
                TmdbMultiSearchResult(
                    id = 999075,
                    mediaType = "movie",
                    title = "La chica zurda",
                    posterPath = "/poster.jpg"
                )
            )
        )
        coEvery { tmdbApi.getCollection(8) } returns TmdbCollectionDto(
            id = 8,
            parts = listOf(
                TmdbCollectionPartDto(
                    id = 999075,
                    title = "La chica zurda",
                    posterPath = "/poster.jpg"
                )
            )
        )
        coEvery { tmdbApi.getMovieWatchProviders(999075) } returns TmdbWatchProvidersResponse(
            results = mapOf(
                "ES" to TmdbCountryProviders(
                    flatrate = listOf(TmdbProvider(providerId = 35, providerName = "Filmin"))
                )
            )
        )

        val recommended = repo.getRecommendations("tmdb-42", ContentType.MOVIE)
        val collection = repo.getCollectionMovies(8)

        assert(recommended.single().streamingPlatforms.single().platformName == "Filmin")
        assert(collection.single().streamingPlatforms.single().platformName == "Filmin")
        coVerify(exactly = 1) { tmdbApi.getMovieWatchProviders(999075) }
    }

    @Test
    fun `getFaId reads the locally cached FilmAffinity id`() = runTest {
        val content = Content(
            id = "tmdb-603",
            source = ContentSource.TMDB,
            title = "Test Movie",
            type = ContentType.MOVIE
        )
        coEvery { movieDao.getByContentId(content.id) } returns null
        coEvery { tvShowDao.getByContentId(content.id) } returns null
        coEvery { faMovieDataDao.getByContentId(content.id) } returns FaMovieDataEntity(
            contentId = content.id,
            faId = 12345,
            faRating = 8.1f,
            platformReleasesJson = null
        )

        assert(repo.getFaId(content) == 12345)
    }
}
