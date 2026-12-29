package com.a11yland.hissi.core

// Where "Barriere melden" leads: the issue form of the shared tracker of
// both apps (a11yland/Hissi), German for German and English otherwise. The
// form sets the `a11y` label for every reporter (a `labels=` link only works
// for people with triage rights); maintainers add `Android`. `appInfo`
// fills the form's "App, Gerät und System" field, so nobody has to look up
// versions. Pure and unit-tested; ported from `Shared/FeedbackLinks.swift`.
// The support page is a string resource per language (about_support_url).
object FeedbackLinks {
    const val GERMAN_FORM = "https://github.com/a11yland/Hissi/issues/new?template=barriere-melden.yml"
    const val ENGLISH_FORM = "https://github.com/a11yland/Hissi/issues/new?template=report-a-barrier.yml"

    // `language`: the language the app shows (a string resource, so a
    // device in French that gets the German UI also gets the German form).
    fun reportBarrier(language: String?, appInfo: String): String =
        (if (language == "de") GERMAN_FORM else ENGLISH_FORM) + "&app=" + percentEncode(appInfo)

    // The rating page of the Play listing (iOS: FeedbackLinks.rateApp). The
    // market: link opens the Play Store app, where the rating is written; the
    // https link is the fallback for a device without one (ActivityNotFound).
    const val RATE_APP_MARKET = "market://details?id=com.a11yland.Hissi"
    const val RATE_APP_WEB = "https://play.google.com/store/apps/details?id=com.a11yland.Hissi"

    // "Hissi 1.7 (10), Google Pixel 8, Android 16".
    fun appInfo(
        versionName: String?,
        versionCode: Long?,
        manufacturer: String,
        model: String,
        androidRelease: String,
    ): String {
        var app = "Hissi"
        if (!versionName.isNullOrEmpty()) app += " $versionName"
        if (versionCode != null) app += " ($versionCode)"
        return "$app, $manufacturer $model, Android $androidRelease"
    }

    // Everything but the RFC 3986 unreserved characters, as UTF-8 bytes. Not
    // URLEncoder: it writes a space as "+", and the iOS link encodes "*".
    private fun percentEncode(value: String): String = buildString {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val char = (byte.toInt() and 0xFF).toChar()
            if (char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char in "-._~") {
                append(char)
            } else {
                append('%').append("%02X".format(byte.toInt() and 0xFF))
            }
        }
    }
}
