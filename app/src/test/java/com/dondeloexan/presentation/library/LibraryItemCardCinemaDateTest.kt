package com.dondeloexan.presentation.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

class LibraryItemCardCinemaDateTest {

    private val today = LocalDate.of(2026, 9, 28)

    @Test
    fun `mantiene fechas futuras y estrenos recientes`() {
        assertEquals(
            "Estreno en cines: 03/10/2026",
            cinemaReleaseLabel("2026-10-03", today)
        )
        assertEquals(
            "Estreno en cines: 30/06/2026",
            cinemaReleaseLabel(today.minusDays(90).toString(), today)
        )
    }

    @Test
    fun `oculta estrenos con mas de 90 dias`() {
        assertNull(cinemaReleaseLabel(today.minusDays(91).toString(), today))
        assertNull(cinemaReleaseLabel("2024-01-01", today))
    }

    @Test
    fun `ignora fechas vacias o invalidas`() {
        assertNull(cinemaReleaseLabel(null, today))
        assertNull(cinemaReleaseLabel("fecha", today))
    }
}
