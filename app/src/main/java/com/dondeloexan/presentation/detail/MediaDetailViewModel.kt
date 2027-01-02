package com.dondeloexan.presentation.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dondeloexan.domain.model.Content
import com.dondeloexan.domain.model.ContentPreview
import com.dondeloexan.domain.model.ContentType
import com.dondeloexan.domain.model.CriticReview
import com.dondeloexan.domain.model.DataResult
import com.dondeloexan.domain.model.EpisodeRating
import com.dondeloexan.domain.model.ExternalLinks
import com.dondeloexan.domain.model.detail.CastSocialInfo
import com.dondeloexan.domain.model.detail.CascadeProposal
import com.dondeloexan.domain.model.detail.EpisodeToggleResult
import com.dondeloexan.domain.model.detail.Season
import com.dondeloexan.domain.model.detail.SeasonDetail
import com.dondeloexan.domain.model.detail.SeriesTracking
import com.dondeloexan.domain.repository.SeriesRatingsRepository
import com.dondeloexan.domain.usecase.MediaDetailUseCases
import com.dondeloexan.domain.usecase.SeriesState
import com.dondeloexan.util.AppLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DetailUiState(
    val isLoading: Boolean = true,
    val content: Content? = null,
    val error: String? = null,
    val seasons: List<Season> = emptyList(),
    val selectedSeason: Int = 0,
    val seasonDetail: SeasonDetail? = null,
    val watchedEpisodes: Set<String> = emptySet(),
    val cascadeProposal: CascadeProposal? = null,
    val lastWatchedSeason: Int? = null,
    val lastWatchedEpisode: Int? = null,
    val isMovieWatched: Boolean? = null,
    val isMovieFavorite: Boolean? = null,
    val isMovieInLibrary: Boolean? = null,
    val isSeriesInLibrary: Boolean? = null,
    val isSeriesFavorite: Boolean? = null,
    val isSeriesWatched: Boolean? = null,
    /** Estreno en España (ISO) de la temporada pendiente, para series. */
    val spanishReleaseDate: String? = null,
    val pendingSpanishSeason: Int? = null,
    val criticReviews: List<CriticReview>? = null,
    val isCriticReviewsLoading: Boolean = false,
    val collectionMovies: List<ContentPreview>? = null,
    val isCollectionLoading: Boolean = false,
    val similarContent: List<ContentPreview>? = null,
    val isSimilarLoading: Boolean = false,
    val directorMovies: List<ContentPreview>? = null,
    val isDirectorLoading: Boolean = false,
    val seriesRelationships: List<ContentPreview>? = null,
    val isSeriesRelationshipsLoading: Boolean = false,
    val seriesRelationshipTargetIds: Set<String> = emptySet(),
    val episodeRatings: List<EpisodeRating> = emptyList()
)

class MediaDetailViewModel(
    private val useCases: MediaDetailUseCases,
    private val seriesRatingsRepository: SeriesRatingsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private var seasonJob: Job? = null
    private val personSocialCache = mutableMapOf<Int, CastSocialInfo>()
    private val _castSocialInfo = MutableStateFlow<Map<Int, CastSocialInfo>>(emptyMap())
    val castSocialInfo: StateFlow<Map<Int, CastSocialInfo>> = _castSocialInfo.asStateFlow()

    fun getPersonSocialUrl(personId: Int, onUrl: (String?) -> Unit) {
        viewModelScope.launch {
            val cached = personSocialCache[personId]
            val social = if (cached != null) cached
            else {
                try {
                    useCases.getPersonSocialInfo(personId)?.also { personSocialCache[personId] = it }
                } catch (e: Exception) {
                    null
                }
            }
            onUrl(social?.url)
        }
    }

    private fun loadCastSocialInfo(cast: List<com.dondeloexan.domain.model.PersonInfo>) {
        cast.forEach { person ->
            val tmdbId = person.tmdbId ?: return@forEach
            if (personSocialCache.containsKey(tmdbId)) {
                val cached = personSocialCache[tmdbId]
                if (cached != null) {
                    _castSocialInfo.value = _castSocialInfo.value + (tmdbId to cached)
                }
                return@forEach
            }
            viewModelScope.launch {
                val social = try {
                    useCases.getPersonSocialInfo(tmdbId)
                } catch (e: Exception) {
                    AppLogger.w("DetailVM", "personExternalIds failed for tmdb=$tmdbId: ${e.message}")
                    null
                }
                if (social != null) {
                    personSocialCache[tmdbId] = social
                    _castSocialInfo.value = _castSocialInfo.value + (tmdbId to social)
                }
            }
        }
    }

    private fun loadCriticReviews(content: Content) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCriticReviewsLoading = true)
            try {
                val reviews = useCases.getCriticReviews(content)
                AppLogger.i("DetailVM", "loadCriticReviews: got ${reviews.size} reviews")
                _uiState.value = _uiState.value.copy(
                    criticReviews = reviews,
                    isCriticReviewsLoading = false
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.e("DetailVM", "Error loading critic reviews", e)
                _uiState.value = _uiState.value.copy(
                    criticReviews = emptyList(),
                    isCriticReviewsLoading = false
                )
            }
        }
    }

    private fun loadFaMovieData(content: Content) {
        if (content.type != ContentType.MOVIE && content.type != ContentType.SERIES) return
        viewModelScope.launch {
            try {
                val (rating, releases) = useCases.getFaMovieData(content)
                val faId = try {
                    useCases.getFaId(content)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.e("DetailVM", "Error loading FilmAffinity ID", e)
                    null
                }
                val currentContent = _uiState.value.content
                if (currentContent != null && (rating != null || releases.isNotEmpty() || faId != null)) {
                    val externalLinks = faId?.let { id ->
                        val faUrl = "https://www.filmaffinity.com/es/film$id.html"
                        (currentContent.externalLinks ?: ExternalLinks()).copy(filmaffinityUrl = faUrl)
                    } ?: currentContent.externalLinks
                    _uiState.value = _uiState.value.copy(
                        content = currentContent.copy(
                            ratingFilmaffinity = rating,
                            platformReleaseDates = releases,
                            externalLinks = externalLinks
                        )
                    )
                }
                if (content.type == ContentType.SERIES) {
                    registerUpcomingSpanishRelease(content, releases)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.e("DetailVM", "Error loading FA movie data", e)
            }
        }
    }

    /**
     * Filmaffinity marca con "(próx.)" los estrenos que aún no han llegado a
     * España. Mientras esa fecha siga en el futuro, la temporada no cuenta como
     * emitida (TMDB solo publica la fecha original de emisión).
     */
    private suspend fun registerUpcomingSpanishRelease(
        content: Content,
        releases: List<com.dondeloexan.domain.model.PlatformReleaseDate>
    ) {
        val today = java.time.LocalDate.now()
        val upcoming = releases.firstOrNull { release ->
            val iso = release.releaseDate ?: return@firstOrNull false
            try {
                java.time.LocalDate.parse(iso.substringBefore("T").substringBefore(" ")).isAfter(today)
            } catch (e: Exception) {
                false
            }
        } ?: return

        val isoDate = upcoming.releaseDate ?: return
        val season = _uiState.value.seasons.maxOfOrNull { it.seasonNumber }
        val info = useCases.registerSpanishRelease(content, upcoming.platformName, isoDate, season) ?: return
        AppLogger.i(
            "DetailVM",
            "estreno en España de '${content.title}': ${info.label()} (${info.platform ?: "-"}), temporada pendiente=${info.season}"
        )
        _uiState.value = _uiState.value.copy(
            spanishReleaseDate = info.isoDate(),
            pendingSpanishSeason = info.season.takeIf { info.date.isAfter(today) }
        )
    }

    private fun loadCollection(content: Content) {
        if (content.type != ContentType.MOVIE) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCollectionLoading = true)
            try {
                val movies = useCases.getCollectionMovies(content)
                _uiState.value = _uiState.value.copy(
                    collectionMovies = movies,
                    isCollectionLoading = false
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.e("DetailVM", "Error loading collection", e)
                _uiState.value = _uiState.value.copy(
                    collectionMovies = emptyList(),
                    isCollectionLoading = false
                )
            }
        }
    }

    private fun loadSimilar(content: Content) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSimilarLoading = true)
            try {
                val similar = useCases.getSimilar(content)
                _uiState.value = _uiState.value.copy(
                    similarContent = similar,
                    isSimilarLoading = false
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.e("DetailVM", "Error loading similar", e)
                _uiState.value = _uiState.value.copy(
                    similarContent = emptyList(),
                    isSimilarLoading = false
                )
            }
        }
    }

    private fun loadDirectorMovies(content: Content) {
        if (content.type != ContentType.MOVIE) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isDirectorLoading = true)
            try {
                val movies = useCases.getDirectorMovies(content)
                _uiState.value = _uiState.value.copy(
                    directorMovies = movies,
                    isDirectorLoading = false
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.e("DetailVM", "Error loading director movies", e)
                _uiState.value = _uiState.value.copy(
                    directorMovies = emptyList(),
                    isDirectorLoading = false
                )
            }
        }
    }

    private fun loadSeriesRelationships(content: Content) {
        if (content.type != ContentType.SERIES) return
        val wikidataId = content.externalLinks?.wikidataId
        val imdbId = content.externalLinks?.imdbId ?: content.imdbId
        if (wikidataId == null && imdbId == null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSeriesRelationshipsLoading = true)
            try {
                val (previews, excludeIds) = useCases.getSeriesRelationships(content)
                _uiState.value = _uiState.value.copy(
                    seriesRelationships = previews,
                    isSeriesRelationshipsLoading = false,
                    seriesRelationshipTargetIds = excludeIds
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.e("DetailVM", "Error loading series relationships", e)
                _uiState.value = _uiState.value.copy(
                    seriesRelationships = emptyList(),
                    isSeriesRelationshipsLoading = false
                )
            }
        }
    }

    fun loadContent(contentId: String, contentType: ContentType = ContentType.MOVIE) {
        viewModelScope.launch {
            _uiState.value = DetailUiState(isLoading = true)

            try {
                useCases.getDetail(contentId, contentType).collect { result ->
                    when (result) {
                        is DataResult.Loading -> {}
                        is DataResult.Success -> {
                            val content = result.data
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                content = content,
                                error = null
                            )

                            if (content.type == ContentType.SERIES) {
                                loadSeasons(content)
                                loadEpisodeRatings(content)
                            } else {
                                viewModelScope.launch {
                                    val movieState = useCases.loadMovieState(content)
                                    _uiState.value = _uiState.value.copy(
                                        isMovieWatched = movieState.isWatched,
                                        isMovieFavorite = movieState.isFavorite,
                                        isMovieInLibrary = movieState.inLibrary
                                    )
                                }
                            }
                            loadCastSocialInfo(content.cast.take(10))
                            loadCriticReviews(content)
                            loadFaMovieData(content)
                            loadCollection(content)
                            loadSimilar(content)
                            loadDirectorMovies(content)
                            loadSeriesRelationships(content)
                        }
                        is DataResult.Error -> {
                            AppLogger.e("DetailVM", "getDetail error for $contentId", result.exception)
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = result.exception.message ?: "Error al cargar detalle"
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                AppLogger.e("DetailVM", "Error loading content", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Error desconocido"
                )
            }
        }
    }

    fun toggleMovieWatched() {
        viewModelScope.launch {
            val content = _uiState.value.content ?: return@launch
            val newState = useCases.toggleMovieWatched(content)
            _uiState.value = _uiState.value.copy(
                isMovieWatched = newState.isWatched,
                isMovieFavorite = newState.isFavorite,
                isMovieInLibrary = newState.inLibrary
            )
        }
    }

    fun toggleMovieFavorite() {
        viewModelScope.launch {
            val content = _uiState.value.content ?: return@launch
            val newState = useCases.toggleMovieFavorite(content)
            _uiState.value = _uiState.value.copy(
                isMovieFavorite = newState.isFavorite,
                isMovieWatched = newState.isWatched,
                isMovieInLibrary = newState.inLibrary
            )
        }
    }

    fun addMovieToLibrary() {
        viewModelScope.launch {
            val content = _uiState.value.content ?: return@launch
            val newState = useCases.addMovieToLibrary(content)
            _uiState.value = _uiState.value.copy(
                isMovieInLibrary = newState.inLibrary,
                isMovieWatched = newState.isWatched,
                isMovieFavorite = newState.isFavorite
            )
        }
    }

    fun addSeriesToLibrary() {
        viewModelScope.launch {
            val content = _uiState.value.content ?: return@launch
            val added = useCases.addSeriesToLibrary(content)
            if (added) {
                _uiState.value = _uiState.value.copy(isSeriesInLibrary = true)
                loadSeasons(content)
            }
        }
    }

    fun toggleSeriesWatched() {
        viewModelScope.launch {
            val content = _uiState.value.content ?: return@launch
            val isWatched = _uiState.value.isSeriesWatched == true
            useCases.toggleSeriesWatched(content, !isWatched)
            loadSeasons(content)
        }
    }

    fun toggleSeriesFavorite() {
        viewModelScope.launch {
            val content = _uiState.value.content ?: return@launch
            val isFavorite = _uiState.value.isSeriesFavorite == true
            useCases.toggleSeriesFavorite(content, !isFavorite)
            loadSeasons(content)
        }
    }

    private suspend fun loadSeasons(content: Content) {
        try {
            val seriesState = useCases.loadSeriesState(content)
            // Estreno en España persistido: el detalle no depende de que Filmaffinity
            // responda ahora (si no, la temporada por estrenar parecería emitida).
            val pendingSeason = seriesState.tracking.pendingSpanishSeason()
            _uiState.value = _uiState.value.copy(
                seasons = seriesState.seasons,
                watchedEpisodes = seriesState.tracking.watchedEpisodes,
                lastWatchedSeason = seriesState.tracking.lastWatchedSeason,
                lastWatchedEpisode = seriesState.tracking.lastWatchedEpisode,
                selectedSeason = seriesState.selectedSeason,
                seasonDetail = seriesState.seasonDetail,
                isSeriesInLibrary = seriesState.tracking.exists,
                isSeriesFavorite = seriesState.tracking.isFavorite,
                isSeriesWatched = seriesState.tracking.watchedToDate,
                pendingSpanishSeason = pendingSeason,
                spanishReleaseDate = if (pendingSeason != null) {
                    seriesState.tracking.spanishReleaseDate
                } else {
                    null
                }
            )
        } catch (e: Exception) {
            AppLogger.e("DetailVM", "Error loading seasons", e)
        }
    }

    private fun loadEpisodeRatings(content: Content) {
        val tmdbId = content.tmdbId ?: return
        viewModelScope.launch {
            try {
                val ratings = seriesRatingsRepository.getEpisodeRatings(tmdbId)
                if (_uiState.value.content?.id == content.id) {
                    _uiState.value = _uiState.value.copy(episodeRatings = ratings)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.e("DetailVM", "Error loading episode ratings for $tmdbId", e)
            }
        }
    }

    fun selectSeason(seasonNumber: Int) {
        seasonJob?.cancel()
        seasonJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(selectedSeason = seasonNumber, cascadeProposal = null)

            val content = _uiState.value.content ?: return@launch
            try {
                val seasonDetail = useCases.loadSeasonDetail(content, seasonNumber)
                _uiState.value = _uiState.value.copy(seasonDetail = seasonDetail)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AppLogger.e("DetailVM", "Error loading season $seasonNumber", e)
            }
        }
    }

    fun toggleEpisodeWatched(episodeNumber: Int) {
        viewModelScope.launch {
            val currentState = _uiState.value
            val content = currentState.content ?: return@launch
            val seasonNumber = currentState.selectedSeason
            val result = useCases.toggleEpisode(
                content = content,
                selectedSeason = seasonNumber,
                episodeNumber = episodeNumber,
                currentWatched = currentState.watchedEpisodes,
                seasonDetail = currentState.seasonDetail,
                seasons = currentState.seasons
            )
            when (result) {
                is EpisodeToggleResult.NeedsCascade -> {
                    _uiState.value = _uiState.value.copy(cascadeProposal = result.proposal)
                }
                is EpisodeToggleResult.Applied -> {
                    _uiState.value = _uiState.value.copy(
                        watchedEpisodes = result.tracking.watchedEpisodes,
                        cascadeProposal = null
                    )
                }
            }
        }
    }

    fun confirmCascadeWatched() {
        viewModelScope.launch {
            val currentState = _uiState.value
            val proposal = currentState.cascadeProposal ?: return@launch
            val content = currentState.content ?: return@launch
            val tracking = useCases.confirmCascade(
                content = content,
                proposal = proposal,
                seasonDetail = currentState.seasonDetail,
                currentWatched = currentState.watchedEpisodes,
                seasons = currentState.seasons
            )
            _uiState.value = _uiState.value.copy(
                watchedEpisodes = tracking.watchedEpisodes,
                cascadeProposal = null
            )
        }
    }

    fun dismissCascadeWatched() {
        viewModelScope.launch {
            val currentState = _uiState.value
            val proposal = currentState.cascadeProposal ?: return@launch
            val content = currentState.content ?: return@launch
            val tracking = useCases.dismissCascade(
                content = content,
                proposal = proposal,
                seasonDetail = currentState.seasonDetail
            )
            _uiState.value = _uiState.value.copy(
                watchedEpisodes = tracking.watchedEpisodes,
                cascadeProposal = null
            )
        }
    }

    fun markSeasonWatched() {
        viewModelScope.launch {
            val currentState = _uiState.value
            val content = currentState.content ?: return@launch
            val season = currentState.selectedSeason
            val pendingInSpain = currentState.pendingSpanishSeason == season
            val episodeNumbers = currentState.seasonDetail
                ?.markableEpisodeNumbers(pendingInSpain)
                .orEmpty()
            val tracking = useCases.toggleSeasonWatched(
                content = content,
                selectedSeason = season,
                episodeNumbers = episodeNumbers
            )
            _uiState.value = _uiState.value.copy(
                watchedEpisodes = tracking.watchedEpisodes,
                cascadeProposal = null
            )
        }
    }
}