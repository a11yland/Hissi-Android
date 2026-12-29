package com.a11yland.hissi.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The same addresses as the iOS AppDeepLinkTests: the printed code has to do
// the same on both platforms.
class AppLinkTest {
    @Test
    fun printedCodeOpensTheSearch() {
        for (url in listOf("https://hissi.app/app", "https://hissi.app/app/", "https://hissi.app/app?utm_medium=qr", "https://Hissi.app/app")) {
            assertTrue(AppLink.opensSearch(url), url)
        }
    }

    @Test
    fun otherAddressesDoNot() {
        for (url in listOf(
            null, "", "not a url", "https://hissi.app/", "https://hissi.app/apple", "https://hissi.app/app/x",
            "https://example.com/app", "http://hissi.app/app", "hissi://search",
        )) {
            assertFalse(AppLink.opensSearch(url), url)
        }
    }
}
