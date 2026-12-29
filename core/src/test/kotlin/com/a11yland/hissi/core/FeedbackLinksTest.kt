package com.a11yland.hissi.core

import java.net.URI
import java.net.URLDecoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Ported from HissiTests/Tests/FeedbackLinksTests.swift. Expected URLs are
// literals: a wrong form name must fail here, not move with a constant.
class FeedbackLinksTest {
    private val info = "Hissi 1.7 (10), Google Pixel 8, Android 16"

    @Test
    fun reportOpensTheGermanFormForGerman() {
        assertEquals(
            "https://github.com/a11yland/Hissi/issues/new?template=barriere-melden.yml" +
                "&app=Hissi%201.7%20%2810%29%2C%20Google%20Pixel%208%2C%20Android%2016",
            FeedbackLinks.reportBarrier("de", info),
        )
    }

    @Test
    fun reportOpensTheEnglishFormOtherwise() {
        assertEquals(
            "https://github.com/a11yland/Hissi/issues/new?template=report-a-barrier.yml" +
                "&app=Hissi%201.7%20%2810%29%2C%20Google%20Pixel%208%2C%20Android%2016",
            FeedbackLinks.reportBarrier("en", info),
        )
        for (language in listOf("fr", null)) {
            assertEquals(
                "https://github.com/a11yland/Hissi/issues/new?template=report-a-barrier.yml&app=Hissi",
                FeedbackLinks.reportBarrier(language, "Hissi"),
            )
        }
    }

    // "+" and "&" would otherwise read as a space and a new field; non-ASCII
    // goes as UTF-8.
    @Test
    fun appInfoSurvivesTheQuery() {
        val value = "Hissi 1.7 + beta & co=1, HMD Nokia G22 ü~*, Android 16"
        val query = URI(FeedbackLinks.reportBarrier("de", value)).rawQuery
        assertFalse("+" in query)
        assertEquals(2, query.split("&").size)
        assertEquals(value, URLDecoder.decode(query.substringAfter("&app="), Charsets.UTF_8))
        assertTrue("%C3%BC~%2A" in query, query)
    }

    // Literals, as above: the Play listing's package name must not drift.
    @Test
    fun rateAppOpensThePlayListingOrItsWebPage() {
        assertEquals("market://details?id=com.a11yland.Hissi", FeedbackLinks.RATE_APP_MARKET)
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.a11yland.Hissi",
            FeedbackLinks.RATE_APP_WEB,
        )
    }

    @Test
    fun appInfoNamesAppDeviceAndSystem() {
        assertEquals(info, FeedbackLinks.appInfo("1.7", 10, "Google", "Pixel 8", "16"))
        assertEquals(
            "Hissi 1.7, Google Pixel 8, Android 16",
            FeedbackLinks.appInfo("1.7", null, "Google", "Pixel 8", "16"),
        )
        assertEquals(
            "Hissi (10), Google Pixel 8, Android 16",
            FeedbackLinks.appInfo("", 10, "Google", "Pixel 8", "16"),
        )
    }
}
