package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SupervisionTest {
    private val day = 24 * 60 * 60_000L
    private val t0 = 1_800_000_000_000L

    @Test fun startsWhenSupervised() {
        assertEquals(t0, Supervision.streakSince(0L, supervised = true, now = t0, warningTimes = emptyList()))
    }

    @Test fun notSupervisedResets() {
        assertEquals(0L, Supervision.streakSince(t0, supervised = false, now = t0 + day, warningTimes = emptyList()))
    }

    @Test fun keepsRunning() {
        assertEquals(t0, Supervision.streakSince(t0, true, t0 + 5 * day, emptyList()))
    }

    @Test fun warningRestartsFromTheWarning() {
        val w = t0 + 2 * day + 3_600_000
        assertEquals(w, Supervision.streakSince(t0, true, t0 + 5 * day, listOf(t0 - day, w)))
    }

    @Test fun oldWarningsBeforeTheStreakAreIgnored() {
        assertEquals(t0, Supervision.streakSince(t0, true, t0 + day, listOf(t0 - 10, t0 - day)))
    }

    @Test fun futureStartIsClamped() {
        assertEquals(t0, Supervision.streakSince(t0 + day, true, t0, emptyList()))
    }

    @Test fun days() {
        assertEquals(0, Supervision.streakDays(0L, t0))
        assertEquals(0, Supervision.streakDays(t0, t0 + day - 1))
        assertEquals(1, Supervision.streakDays(t0, t0 + day))
        assertEquals(30, Supervision.streakDays(t0, t0 + 30 * day + 5))
        assertEquals(0, Supervision.streakDays(t0, 0L)) // no trusted time yet
    }

    @Test fun badgesByDays() {
        assertEquals(emptyList<String>(), BadgeRules.supervisionBadges(2))
        assertEquals(listOf("sup:3"), BadgeRules.supervisionBadges(3))
        assertEquals(listOf("sup:3", "sup:7", "sup:14"), BadgeRules.supervisionBadges(20))
        assertEquals(listOf("sup:3", "sup:7", "sup:14", "sup:30"), BadgeRules.supervisionBadges(45))
        assertEquals(7, BadgeRules.nextSupervisionGoal(3))
        assertEquals(null, BadgeRules.nextSupervisionGoal(30))
    }
}
