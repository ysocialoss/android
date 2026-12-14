package cc.ysocial.android.search

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFiltersTest {
    private val day = 1_797_206_400_000L // 14 Dec 2026, midnight UTC

    @Test
    fun daysAreThePhonesAndTheLastIsIncluded() {
        val api = SearchFilters(from = day, to = day).forApi(TimeZone.getTimeZone("Europe/Vienna"))
        assertEquals("2026-12-13T23:00:00Z", api.from)
        assertEquals("2026-12-14T23:00:00Z", api.to)
    }

    @Test
    fun handlesAndCounting() {
        assertEquals("kit", SearchFilters.normalizeUser(" @Kit "))
        assertFalse(SearchFilters(oldestFirst = true).narrowsPosts)
        assertTrue(SearchFilters(user = "kit").narrowsPosts)
        assertEquals(2, SearchFilters(user = "kit", oldestFirst = true).count)
    }
}
