package com.a11yland.hissi

import androidx.work.ListenableWorker.Result
import com.a11yland.hissi.alerts.LiveStatusWorker
import org.junit.Assert.assertEquals
import org.junit.Test

// A failed live status check (FR21b): a few quick retries, then back to the
// regular rhythm, so a long outage does not stretch the checks ever further.
class LiveStatusWorkerTest {
    @Test
    fun aFailedCheckIsRetriedAFewTimes() {
        for (attempt in 0 until LiveStatusWorker.MAX_RETRIES) {
            assertEquals(Result.retry(), LiveStatusWorker.afterFailure(attempt))
        }
    }

    @Test
    fun afterThatTheRegularRhythmTakesOver() {
        assertEquals(Result.success(), LiveStatusWorker.afterFailure(LiveStatusWorker.MAX_RETRIES))
        assertEquals(Result.success(), LiveStatusWorker.afterFailure(LiveStatusWorker.MAX_RETRIES + 5))
    }
}
