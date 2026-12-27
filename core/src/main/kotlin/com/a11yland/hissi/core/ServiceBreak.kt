package com.a11yland.hissi.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

// The service break: the nights to Monday through Friday, 00:00 to 05:00
// (Europe/Berlin). The provider reports about 148 elevators as out of service
// in those hours, without a breakdown; in the nights to Saturday and Sunday
// trains run through and it reports none (a11yland/Hissi#39). One definition
// for the alerts (FR21a) and the disruption history (FR27) — ported from the
// iOS `Shared/ServiceBreak.swift`, both tested against
// `fixtures/service_break.json`.
object ServiceBreak {
    val zone: ZoneId = ZoneId.of("Europe/Berlin")
    const val START_HOUR = 0
    const val END_HOUR = 5

    // The days on whose early morning the break lies.
    val days: Set<DayOfWeek> = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )

    // Start inclusive, end exclusive.
    data class Interval(val start: Instant, val end: Instant)

    fun contains(instant: Instant): Boolean = interval(instant) != null

    // The service break `instant` lies in. Its end is not part of it.
    fun interval(instant: Instant): Interval? {
        val local = instant.atZone(zone)
        if (local.dayOfWeek !in days || local.hour !in START_HOUR until END_HOUR) return null
        val day = local.toLocalDate()
        return Interval(
            start = day.atTime(START_HOUR, 0).atZone(zone).toInstant(),
            end = day.atTime(END_HOUR, 0).atZone(zone).toInstant(),
        )
    }

    // Whether a period lies entirely within one service break. A period that
    // ends exactly with the break does.
    fun covers(start: Instant, end: Instant): Boolean {
        if (start > end) return false
        val night = interval(start) ?: return false
        return end <= night.end
    }
}
