package com.ah.vcam

import org.junit.Assert.*
import org.junit.Test

class UrlTest {
    @Test fun validation() {
        assertTrue(isValidStreamUrl("https://example.com/a.m3u8"))
        assertFalse(isValidStreamUrl("http://example.com/a.m3u8"))
        assertFalse(isValidStreamUrl("https://u:p@example.com/a"))
        assertFalse(isValidStreamUrl("not a url"))
    }
}
