package cc.ysocial.android.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkDomainTest {
    @Test
    fun keepsOnlyTheDomain() {
        assertEquals("example.com", linkDomain("https://Example.com/a?b=c#d"))
        assertEquals("a.example.com", linkDomain("http://a.example.com:8080/"))
        assertNull(linkDomain("not a link"))
        assertNull(linkDomain("mailto:someone@example.com"))
    }
}
