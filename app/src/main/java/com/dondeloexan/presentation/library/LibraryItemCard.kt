package com.dondeloexan.presentation.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.dondeloexan.domain.model.SeriesState
import com.dondeloexan.domain.model.StreamingAvailability
import com.dondeloexan.domain.model.seriesStateFor
import com.dondeloexan.presentation.theme.DarkSurfaceVariant
import com.dondeloexan.presentation.theme.EleganteRose
import com.dondeloexan.presentation.theme.RatingHigh
import com.dondeloexan.presentation.theme.RatingLow
import com.dondeloexan.presentation.theme.RatingMedium
import com.dondeloexan.presentation.theme.TextPrimary
import com.dondeloexan.presentation.theme.TextSecondary
import com.dondeloexan.presentation.theme.UbuntuTypography
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import coil.request.CachePolicy
import com.dondeloexan.util.AppLogger
import com.dondeloexan.util.normalizePosterUrl
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
fun LibraryItemCard(
    posterUrl: String?,
    title: String,
    year: Int?,
    ratingImdb: Float? = null,
    streamingPlatforms: List<StreamingAvailability>,
    watchedCount: Int = 0,
    totalEpisodes: Int? = null,
    releasedEpisodes: Int? = null,
    nextEpisodeAirDate: String? = null,
    nextEpisodeNumber: Int? = null,
    nextEpisodeSeasonNumber: Int? = null,
    seriesStatus: String? = null,
    inProduction: Boolean? = null,
    @Suppress("UNUSED_PARAMETER") numberOfSeasons: Int? = null,
    releaseDate: String? = null,
    spanishReleaseDate: String? = null,
    /** Temporada pendiente de estreno en España (no cuenta como emitida). */
    pendingEsSeason: Int? = null,
    isLiked: Boolean = false,
    isWatched: Boolean,
    isSeries: Boolean = false,
    watchedAt: Long? = null,
    showLikeButton: Boolean = true,
    onLikeClick: () -> Unit = {},
    onDeleteClick: (() -> Unit)? = null,
    onWatchedClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        val resolvedPosterUrl = normalizePosterUrl(posterUrl)
        if (resolvedPosterUrl != null) {
            val context = LocalContext.current
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(resolvedPosterUrl)
                    .crossfade(300)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build(),
                contentDescription = "Poster",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                error = painterResource(com.dondeloexan.R.drawable.placeholder_poster)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DarkSurfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Movie, null,
                    tint = TextSecondary.copy(alpha = 0.3f),
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.85f)
                        ),
                        startY = 80f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = UbuntuTypography.titleMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (ratingImdb != null && ratingImdb > 0f) {
                    RatingBadgeSmall(rating = ratingImdb, isImdb = true)
                }
            }

            if (year != null) {
                Text(
                    text = year.toString(),
                    style = UbuntuTypography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }

            // Una temporada pendiente de estreno en España no cuenta como emitida:
            // si no se pasa aquí, la serie cae en TERMINADA (p. ej. Babylon Berlin T5).
            val pendingInSpain = com.dondeloexan.domain.model.SpanishReleaseInfo
                .pendingSpanishReleaseSeason(pendingEsSeason, spanishReleaseDate) != null
            val state = seriesStateFor(
                releasedEpisodes = releasedEpisodes,
                totalEpisodes = totalEpisodes,
                seriesStatus = seriesStatus,
                inProduction = inProduction,
                watchedCount = watchedCount,
                pendingFuture = pendingInSpain
            )
            val isCaughtUp = state != SeriesState.EN_CURSO
            val isFinished = state == SeriesState.TERMINADA
            // Si TMDB no publica próximo episodio (la temporada ya "terminó" en su
            // país), la fecha de estreno en España es la fecha del próximo capítulo.
            val nextAirDate = nextEpisodeAirDate
                ?: spanishReleaseDate.takeIf { pendingInSpain }
            val nextSeasonNumber = nextEpisodeSeasonNumber ?: pendingEsSeason.takeIf { pendingInSpain }
            val nextEpisode = nextEpisodeNumber ?: if (nextAirDate != null) 1 else null

            // "Terminada" ya significa "vista entera y sin más temporadas", que es
            // justo lo que decía el badge "Capítulo Final": se elimina por duplicado.
            if (isFinished) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FinishedBadge()
                }
            }

            val aired = releasedEpisodes
            if (aired != null && aired > 0) {
                Spacer(Modifier.height(6.dp))
                val progress = (watchedCount.toFloat() / aired).coerceIn(0f, 1f)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$watchedCount/$aired episodios",
                            style = UbuntuTypography.labelSmall,
                            color = TextSecondary,
                            fontSize = 10.sp
                        )
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = UbuntuTypography.labelSmall,
                            color = if (progress >= 1f) EleganteRose else TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = EleganteRose,
                        trackColor = Color.White.copy(alpha = 0.15f)
                    )
                }
            }

            if (nextAirDate != null || (state == SeriesState.AL_DIA)) {
                Spacer(Modifier.height(4.dp))
                NextEpisodeLabel(
                    airDate = nextAirDate,
                    season = nextSeasonNumber,
                    episode = nextEpisode,
                    isCaughtUp = isCaughtUp
                )
            }

            if (streamingPlatforms.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                PlatformBadgeRow(platforms = streamingPlatforms)
            } else if (!isSeries) {
                val cinemaDate = spanishReleaseDate ?: releaseDate
                val cinemaLabel = cinemaReleaseLabel(cinemaDate)
                if (cinemaLabel != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        cinemaLabel,
                        style = UbuntuTypography.labelSmall,
                        color = EleganteRose,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (showLikeButton) {
                if (onDeleteClick != null) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Eliminar",
                            tint = EleganteRose,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onLikeClick,
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    ) {
                        Icon(
                            if (isLiked) {
                                if (isSeries) Icons.Filled.Close else Icons.Filled.Favorite
                            } else {
                                if (isSeries) Icons.Outlined.Close else Icons.Outlined.FavoriteBorder
                            },
                            contentDescription = if (isSeries) "Quitar" else "Favorito",
                            tint = if (isLiked) EleganteRose else TextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            val shownAsWatched = isWatched && !(isSeries && releasedEpisodes != null && watchedCount < releasedEpisodes)
            IconButton(
                onClick = onWatchedClick,
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            ) {
                Icon(
                    if (shownAsWatched) Icons.Filled.Check else Icons.Outlined.CheckCircleOutline,
                    contentDescription = "Visto",
                    tint = if (shownAsWatched) EleganteRose else TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        if (isWatched && watchedAt != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                val dateStr = remember(watchedAt) {
                    try {
                        val sdf = java.text.SimpleDateFormat("dd/MM/yy", java.util.Locale.getDefault())
                        sdf.format(java.util.Date(watchedAt))
                    } catch (e: Exception) {
                        AppLogger.e("LibraryItemCard", "dateStr format: $watchedAt", e)
                        ""
                    }
                }
                Text(
                    text = dateStr,
                    style = UbuntuTypography.labelSmall,
                    color = EleganteRose,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FinishedBadge() {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = RatingHigh.copy(alpha = 0.85f)
    ) {
        Text(
            text = "Terminada",
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = UbuntuTypography.labelSmall,
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun RatingBadgeSmall(rating: Float, isImdb: Boolean = false) {
    val badgeColor = when {
        rating >= 7.0f -> RatingHigh
        rating >= 5.0f -> RatingMedium
        else -> RatingLow
    }

    Surface(
        shape = RoundedCornerShape(4.dp),
        color = Color.Black.copy(alpha = 0.7f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (isImdb) {
                Text("IMDb", color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Text("★", color = badgeColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(
                text = String.format("%.1f", rating),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PlatformBadgeRow(platforms: List<StreamingAvailability>, maxVisible: Int = 3) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        platforms.take(maxVisible).forEach { platform ->
            if (platform.logoUrl != null) {
                val context = LocalContext.current
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(platform.logoUrl)
                        .crossfade(200)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    contentDescription = platform.platformName,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Fit
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = Color.White.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = platform.platformName.take(2),
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                        style = UbuntuTypography.labelSmall,
                        color = TextSecondary,
                        fontSize = 8.sp
                    )
                }
            }
        }

        val remaining = platforms.size - maxVisible
        if (remaining > 0) {
            Text(
                text = "+$remaining",
                style = UbuntuTypography.labelSmall,
                color = TextSecondary,
                fontSize = 10.sp
            )
        }
    }
}

internal fun cinemaReleaseLabel(
    isoDate: String?,
    today: LocalDate = LocalDate.now()
): String? {
    if (isoDate.isNullOrBlank()) return null
    val date = try {
        LocalDate.parse(isoDate)
    } catch (_: java.time.format.DateTimeParseException) {
        return null
    }
    if (date.isBefore(today.minusDays(90))) return null
    return "Estreno en cines: ${date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}"
}

/**
 * Texto del próximo capítulo/temporada. Función pura (sin Compose ni reloj) para
 * poder testearla: devuelve null si la fecha ya pasó o no es parseable.
 *
 * [season] decide la redacción del arranque de temporada: la T1 es un "Estreno"
 * (de la serie) y de T2 en adelante es "Próxima temporada".
 */
internal fun nextEpisodeLabel(
    airDate: String?,
    season: Int?,
    episode: Int?,
    isCaughtUp: Boolean,
    today: LocalDate = LocalDate.now()
): String? {
    if (airDate == null) return null
    val startsSeason = episode == 1 || (episode == null && isCaughtUp)
    return try {
        val date = LocalDate.parse(airDate)
        val days = ChronoUnit.DAYS.between(today, date)
        when {
            days < 0 -> null
            startsSeason -> seasonStartLabel(season, days, date)
            else -> nextEpisodeWording(days, date)
        }
    } catch (e: Exception) {
        AppLogger.e("LibraryItemCard", "nextEpisodeLabel: $airDate", e)
        null
    }
}

private fun seasonStartLabel(season: Int?, days: Long, date: LocalDate): String {
    val isFirstSeason = season == 1
    val formatted = date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    return when {
        days == 0L -> if (isFirstSeason) "¡Hoy se estrena!" else "¡Hoy nueva temporada!"
        days == 1L -> if (isFirstSeason) "Mañana se estrena" else "Mañana nueva temporada"
        days <= 7L -> if (isFirstSeason) "Estreno en $days días" else "Próxima temporada en $days días"
        else -> if (isFirstSeason) "Estreno: $formatted" else "Próxima temporada: $formatted"
    }
}

private fun nextEpisodeWording(days: Long, date: LocalDate): String = when {
    days == 0L -> "¡Hoy nuevo episodio!"
    days == 1L -> "Mañana nuevo episodio"
    days <= 7L -> "Próximo en $days días"
    else -> "Próximo: ${date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}"
}

@Composable
private fun NextEpisodeLabel(
    airDate: String?,
    season: Int?,
    episode: Int?,
    isCaughtUp: Boolean = false
) {
    if (airDate == null && isCaughtUp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                Icons.Outlined.Notifications,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = TextSecondary
            )
            Text(
                "Pendiente de confirmar",
                style = UbuntuTypography.labelSmall,
                color = TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    if (airDate == null) return

    val label = remember(airDate, season, episode, isCaughtUp) {
        nextEpisodeLabel(airDate, season, episode, isCaughtUp)
    }
    val seasonEpisode = if (season != null && episode != null) "T${season}E$episode" else null

    if (label != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                Icons.Outlined.Notifications,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = EleganteRose
            )
            Text(
                buildString {
                    append(label)
                    if (seasonEpisode != null) append(" · $seasonEpisode")
                },
                style = UbuntuTypography.labelSmall,
                color = EleganteRose,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
