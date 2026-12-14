package cc.ysocial.android.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenTargetTest {
    @Test
    fun readsThePagesNotificationsLinkTo() {
        assertEquals(OpenTarget.Post("p1"), OpenTarget.of("/posts/p1"))
        assertEquals(OpenTarget.Profile("kit"), OpenTarget.of("/@kit"))
        assertEquals(OpenTarget.Messages("c1"), OpenTarget.of("/messages/c1"))
        assertEquals(OpenTarget.Messages("c1", answer = true), OpenTarget.of("/messages/c1?answer=1"))
        assertEquals(OpenTarget.Messages(null), OpenTarget.of("/messages"))
        assertEquals(OpenTarget.Invite("abcdefghijklmnop"), OpenTarget.of("/invite/abcdefghijklmnop"))
        assertNull(OpenTarget.of("/invite/short"))
        assertNull(OpenTarget.of("/"))
        assertNull(OpenTarget.of("/@"))
    }
}
