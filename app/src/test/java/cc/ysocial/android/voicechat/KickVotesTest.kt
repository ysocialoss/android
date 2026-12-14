package cc.ysocial.android.voicechat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KickVotesTest {
    @Test
    fun threeQuartersOfTheOthersButAtLeastTwo() {
        assertNull(kickVotesNeeded(1))
        assertNull(kickVotesNeeded(2))
        assertEquals(2, kickVotesNeeded(3))
        assertEquals(3, kickVotesNeeded(4))
        assertEquals(6, kickVotesNeeded(9))
    }
}
