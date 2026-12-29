package com.a11yland.hissi.core

import java.time.Duration
import java.time.Instant

// Decides whether the app may ask for a store rating now (FR18a): the Play
// dialog only after the app has helped — enough starts and days, at least
// one favorite — at a calm moment, and at most once per app version with a
// gap to the last request, because Play limits the dialog itself and does
// not tell us whether it appeared. Pure; the app feeds it the persisted state
// (ReviewRepository) and what the screen shows (`Moment`). Ported from
// `Shared/ReviewGate.swift`; review_gate.json is shared with Hissi-iOS.
object ReviewGate {
    data class Thresholds(
        val minStarts: Int = 5,
        val minDaysSinceFirstStart: Long = 7,
        val minFavorites: Int = 1,
        val minDaysSinceLastRequest: Long = 120,
    )

    // What the screen shows at the moment of asking. The app reads it from
    // its own state and passes the result in; `isCalm` says all of it holds.
    data class Moment(
        // The favorites refresh that just landed reached every favorite.
        val refreshSucceeded: Boolean,
        // Every favorite is "in Betrieb" — none out of service, none unknown.
        val allFavoritesWorking: Boolean,
        // The activity is in the foreground (resumed).
        val appInForeground: Boolean,
        // The favorites list itself: no query, search closed, not the nearby
        // screen, not reordering.
        val onFavorites: Boolean,
        // A welcome, "Was ist neu", alerts or "Über Hissi" sheet is open.
        val sheetOpen: Boolean,
        // The undo snackbar of a removed favorite is showing.
        val undoShowing: Boolean,
        // The detail or station overlay is open (full screen on Android).
        val detailOpen: Boolean,
    )

    fun isCalm(moment: Moment): Boolean =
        moment.refreshSucceeded &&
            moment.allFavoritesWorking &&
            moment.appInForeground &&
            moment.onFavorites &&
            !moment.sheetOpen &&
            !moment.undoShowing &&
            !moment.detailOpen

    fun mayAsk(
        starts: Int,
        firstStart: Instant?,
        favorites: Int,
        lastRequest: Instant?,
        versionAsked: String?,
        currentVersion: String,
        now: Instant,
        isCalm: Boolean,
        thresholds: Thresholds = Thresholds(),
    ): Boolean {
        if (!isCalm ||
            starts < thresholds.minStarts ||
            firstStart == null ||
            favorites < thresholds.minFavorites ||
            versionAsked == currentVersion ||
            Duration.between(firstStart, now) < days(thresholds.minDaysSinceFirstStart)
        ) return false
        // Never asked (no request) or asked in an older version: the gap to
        // the last request applies in both cases.
        if (lastRequest == null) return true
        return Duration.between(lastRequest, now) >= days(thresholds.minDaysSinceLastRequest)
    }

    private fun days(count: Long): Duration = Duration.ofDays(count)
}
