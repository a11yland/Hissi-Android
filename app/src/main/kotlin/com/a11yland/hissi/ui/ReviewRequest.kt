package com.a11yland.hissi.ui

import android.app.Activity
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CancellationException

// The Play-specific part of the store rating (FR18a): the In-App Review
// dialog of Google Play services. Best effort — Play decides whether the
// dialog appears and does not say, and errors are ignored (the caller stores
// the request either way). Kept in this one file so a build without Play
// services (an F-Droid flavour) can swap it for a no-op.
suspend fun requestPlayReview(activity: Activity) {
    try {
        val manager = ReviewManagerFactory.create(activity)
        manager.launchReview(activity, manager.requestReview())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        // Best effort: no dialog, nothing to tell the user.
    }
}
