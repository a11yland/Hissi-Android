package com.a11yland.hissi.core

import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

// Ported from HissiTests/Tests/DisruptionHistoryTests.swift (the cache).
class DisruptionHistoryStoreTest {
    private class Clock(var now: Instant)

    @Test
    fun aSecondRequestWithinThirtyMinutesIsServedFromTheCache() = runTest {
        val start = Instant.parse("2026-12-27T11:00:00Z")
        val clock = Clock(start)
        var calls = 0
        val store = DisruptionHistoryStore(clock = { clock.now }, fetch = { _, _ -> calls += 1; emptyList() })

        store.spans("101")
        clock.now = start.plus(Duration.ofMinutes(29))
        store.spans("101")
        assertEquals(1, calls)

        clock.now = start.plus(Duration.ofMinutes(31))
        store.spans("101")
        assertEquals(2, calls)
    }

    @Test
    fun cacheIsPerElevator() = runTest {
        var calls = 0
        val store = DisruptionHistoryStore(fetch = { _, _ -> calls += 1; emptyList() })
        store.spans("101")
        store.spans("102")
        assertEquals(2, calls)
    }

    @Test
    fun aFailedFetchIsNotCached() = runTest {
        var calls = 0
        val store = DisruptionHistoryStore(fetch = { _, _ ->
            calls += 1
            if (calls == 1) null else emptyList()
        })
        assertNull(store.spans("101"))
        assertEquals(emptyList(), store.spans("101"))
        assertEquals(2, calls)
    }
}
