package com.ignitrondev.auralis.domain.model

import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

data class ListeningStreak(val current: Int = 0, val best: Int = 0) {
    companion object {
        val milestones = listOf(1, 3, 7, 30)

        fun from(days: Set<Long>, today: Long): ListeningStreak {
            var previous: Long? = null
            var run = 0
            var longest = 0
            var current = 0
            for (day in days.sorted()) {
                run = if (previous == day - 1) run + 1 else 1
                if (day == today || day == today - 1) current = run
                longest = maxOf(longest, run)
                previous = day
            }
            return ListeningStreak(current, longest)
        }
    }
}

interface ListeningDays {
    val days: Flow<Set<Long>>
    fun record(day: LocalDate)
}

fun localListeningDate(): Flow<LocalDate> = flow {
    while (true) {
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        emit(today)
        val midnight = today.plusDays(1).atStartOfDay(now.zone)
        delay(Duration.between(now, midnight).toMillis().coerceIn(1, 60_000))
    }
}.distinctUntilChanged()
