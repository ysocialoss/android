package cc.ysocial.android.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardStylesTest {
    @Test
    fun shortPostsGetBigText() {
        assertEquals(ShareTextSize.XL, shareTextSize(70, false))
        assertEquals(ShareTextSize.L, shareTextSize(71, false))
        assertEquals(ShareTextSize.S, shareTextSize(241, false))
        assertEquals(ShareTextSize.L, shareTextSize(10, true))
        assertEquals(ShareTextSize.M, shareTextSize(100, true))
    }

    @Test
    fun countsAndTimesAreShort() {
        assertEquals(listOf("999", "1k", "1.2k", "12k"), listOf(999, 1000, 1240, 12_400).map(::shareCount))
        assertEquals("3:05", shareDuration(185.2))
        assertEquals("0:00", shareDuration(-1.0))
    }

    @Test
    fun wavesFillTheirBars() {
        assertEquals(List(36) { 30 }, shareWave(emptyList()))
        val wave = shareWave(listOf(0, 50))
        assertEquals(36, wave.size)
        assertEquals(12, wave.first())
        assertEquals(100, wave.last())
    }

    @Test
    fun theNameFillsALine() {
        assertTrue(echoLine("kit").length >= 40)
        assertTrue(echoLine(" ").startsWith("ysocial ysocial"))
    }
}
