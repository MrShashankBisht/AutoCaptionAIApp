package com.vakedit.feature.projects.util

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

internal fun formatDurationMmSs(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1_000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}

internal fun formatRelativeDayGroup(epochMs: Long, nowEpochMs: Long): String {
    if (epochMs <= 0L || nowEpochMs <= 0L) return "RECENT"
    val tz = TimeZone.currentSystemDefault()
    val targetDate = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(tz).date
    val todayDate = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(tz).date
    return when (targetDate) {
        todayDate -> "TODAY"
        todayDate.minus(1, DateTimeUnit.DAY) -> "YESTERDAY"
        else -> formatEpochDate(epochMs).uppercase()
    }
}

internal fun formatEpochDate(epochMs: Long): String {
    if (epochMs <= 0L) return "Today"
    val localDate = Instant.fromEpochMilliseconds(epochMs)
        .toLocalDateTime(TimeZone.currentSystemDefault())
        .date
    val month = when (localDate.monthNumber) {
        1 -> "Jan"
        2 -> "Feb"
        3 -> "Mar"
        4 -> "Apr"
        5 -> "May"
        6 -> "Jun"
        7 -> "Jul"
        8 -> "Aug"
        9 -> "Sep"
        10 -> "Oct"
        11 -> "Nov"
        else -> "Dec"
    }
    val day = localDate.dayOfMonth.toString().padStart(2, '0')
    return "$day $month ${localDate.year}"
}
