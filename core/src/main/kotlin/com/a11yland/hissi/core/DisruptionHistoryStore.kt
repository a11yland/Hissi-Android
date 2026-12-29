package com.a11yland.hissi.core

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// In-memory cache of each elevator's status history (FR27). The detail asks
// for it when it opens; a result is reused for RefreshInterval.interval, the
// update rhythm, so opening the same detail again sends no request. A failed
// fetch is not cached. Ported from `Shared/DisruptionHistoryStore.swift`
// (an actor there): the map is guarded by a mutex, the fetch runs outside
// it. The clock and the fetch are injectable for tests.
class DisruptionHistoryStore(
    private val maxAge: Duration = Duration.ofMinutes(RefreshInterval.MINUTES.toLong()),
    private val clock: () -> Instant = Instant::now,
    private val fetch: suspend (elevatorId: String, now: Instant) -> List<DisruptionHistory.Span>?,
) {
    private class Entry(val spans: List<DisruptionHistory.Span>, val fetchedAt: Instant)

    private val mutex = Mutex()
    private val entries = mutableMapOf<String, Entry>()

    // The raw spans of the window; null when the request failed. The rules
    // (DisruptionHistory.evaluate) run on the caller's `now`.
    suspend fun spans(elevatorId: String): List<DisruptionHistory.Span>? {
        val now = clock()
        mutex.withLock {
            entries[elevatorId]
                ?.takeIf { Duration.between(it.fetchedAt, now) < maxAge }
                ?.let { return it.spans }
        }
        val spans = fetch(elevatorId, now) ?: return null
        mutex.withLock { entries[elevatorId] = Entry(spans, now) }
        return spans
    }
}
