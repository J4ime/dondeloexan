package com.dondeloexan.presentation.detail

import com.dondeloexan.domain.model.PersonInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MediaDetailScreenTest {

    @Test
    fun `technical cast text keeps only the first ten credits in order`() {
        val cast = (1..12).map { PersonInfo(name = "Actor $it") }

        assertEquals(
            (1..10).map { "Actor $it" },
            technicalCastText(cast)?.split(", ")
        )
    }

    @Test
    fun `technical cast text is absent when there are no credits`() {
        assertNull(technicalCastText(emptyList()))
    }
}
