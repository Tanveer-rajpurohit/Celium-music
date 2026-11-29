package app.celium.music.ui.library

import kotlin.test.Test
import kotlin.test.assertEquals

class CivilDateTest {
    @Test fun dates() {
        assertEquals("1970-01-01", civilDate(0))
        assertEquals("2026-11-29", civilDate(20_786))
        assertEquals("2024-02-29", civilDate(19_782))
    }
}
