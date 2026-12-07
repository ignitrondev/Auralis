package com.ignitrondev.auralis.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ListeningStreakTest {
    @Test
    fun startsEmptyAndCountsEachLocalDayOnce() {
        assertEquals(ListeningStreak(), ListeningStreak.from(emptySet(), 10))
        assertEquals(ListeningStreak(1, 1), ListeningStreak.from(setOf(10L, 10L), 10))
    }

    @Test
    fun yesterdayKeepsTheStreakAliveUntilTheEndOfToday() {
        val days = setOf(13L, 12L, 11L)
        assertEquals(ListeningStreak(3, 3), ListeningStreak.from(days, 14))
        assertEquals(ListeningStreak(0, 3), ListeningStreak.from(days, 15))
        assertEquals(ListeningStreak(1, 3), ListeningStreak.from(days + 15L, 15))
    }

    @Test
    fun previouslyEarnedMilestonesSurviveMovingTheClockBack() {
        assertEquals(ListeningStreak(1, 3), ListeningStreak.from(setOf(11L, 12L, 13L), 11))
    }
}
