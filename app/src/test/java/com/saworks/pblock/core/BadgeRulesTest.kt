package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BadgeRulesTest {
    private fun d(mo: Int, day: Int, y: Int = 2027) = LocalDate.of(y, mo, day)
    private fun nnn(warn: Set<LocalDate> = emptySet(), slip: Boolean = false, first: LocalDate = d(11, 1), last: LocalDate = d(11, 30)) =
        BadgeRules.Run(ChallengeKind.NNN, first, last, warn, slip)
    private fun custom(first: LocalDate, last: LocalDate, warn: Set<LocalDate> = emptySet(), slip: Boolean = false) =
        BadgeRules.Run(ChallengeKind.CUSTOM, first, last, warn, slip)

    @Test fun nnnWeeksAreCalendarBound() {
        assertTrue(BadgeRules.nnnBadges(nnn(), d(11, 6)).isEmpty())
        assertEquals(listOf("nnn:2027:w1"), BadgeRules.nnnBadges(nnn(), d(11, 7)))
        assertEquals(listOf("nnn:2027:w1", "nnn:2027:w2"), BadgeRules.nnnBadges(nnn(), d(11, 14)))
        assertEquals(listOf("nnn:2027:w1", "nnn:2027:w2", "nnn:2027:w3"), BadgeRules.nnnBadges(nnn(), d(11, 29)))
        assertEquals(listOf("nnn:2027:w1", "nnn:2027:w2", "nnn:2027:w3", "nnn:2027:full"), BadgeRules.nnnBadges(nnn(), d(11, 30)))
        assertEquals(4, BadgeRules.nnnBadges(nnn(), d(12, 20)).size)
    }

    @Test fun nnnNothingBeforeAnyDayIsComplete() {
        assertTrue(BadgeRules.nnnBadges(nnn(), null).isEmpty())
        assertTrue(BadgeRules.nnnBadges(nnn(), d(10, 31)).isEmpty())
    }

    @Test fun oneWarnDayIsForgiven() {
        val r = nnn(warn = setOf(d(11, 3)))
        assertEquals(4, BadgeRules.nnnBadges(r, d(11, 30)).size)
    }

    @Test fun secondWarnDayStopsLaterTiers() {
        val r = nnn(warn = setOf(d(11, 3), d(11, 10)))
        // Week 1 had one (forgiven) warning; from week 2 on there are two.
        assertEquals(listOf("nnn:2027:w1"), BadgeRules.nnnBadges(r, d(11, 30)))
    }

    @Test fun warningsOutsideNovemberDoNotCount() {
        val r = nnn(warn = setOf(d(10, 30), d(10, 31), d(12, 2)))
        assertEquals(4, BadgeRules.nnnBadges(r, d(12, 5)).size)
    }

    @Test fun selfReportedSlipMeansNoCleanBadges() {
        assertTrue(BadgeRules.nnnBadges(nnn(slip = true), d(11, 30)).isEmpty())
        assertTrue(BadgeRules.customBadges(custom(d(1, 1), d(1, 31), slip = true), finished = true).isEmpty())
    }

    @Test fun blockedAttemptsNeverCount() {
        // Attempts are not part of the run at all: a run with no warnings earns everything.
        assertEquals(4, BadgeRules.nnnBadges(nnn(), d(11, 30)).size)
    }

    @Test fun lateOrCustomRunsGetNoNnnBadges() {
        assertTrue(BadgeRules.nnnBadges(custom(d(11, 5), d(12, 4)), d(12, 10)).isEmpty())
        assertTrue(BadgeRules.nnnBadges(nnn(first = d(11, 5)), d(11, 30)).isEmpty())
    }

    @Test fun nnnEndedEarlyStopsAtItsLastDay() {
        assertEquals(listOf("nnn:2027:w1", "nnn:2027:w2"), BadgeRules.nnnBadges(nnn(last = d(11, 20)), d(12, 1)))
    }

    @Test fun yearBoundIds() {
        assertEquals(listOf("nnn:2026:w1"), BadgeRules.nnnBadges(nnn(first = d(11, 1, 2026), last = d(11, 30, 2026)), d(11, 7, 2026)))
    }

    @Test fun customOnlyWhenFinished() {
        assertTrue(BadgeRules.customBadges(custom(d(1, 1), d(1, 31)), finished = false).isEmpty())
    }

    @Test fun customCompletionAndLengthTiers() {
        assertEquals(listOf("custom:2027:done"), BadgeRules.customBadges(custom(d(3, 1), d(3, 3)), true))
        assertEquals(listOf("custom:2027:done", "custom:2027:w1"), BadgeRules.customBadges(custom(d(3, 1), d(3, 7)), true))
        assertEquals(listOf("custom:2027:done", "custom:2027:w1", "custom:2027:w2"), BadgeRules.customBadges(custom(d(3, 1), d(3, 14)), true))
        assertEquals(listOf("custom:2027:done", "custom:2027:w1", "custom:2027:w2", "custom:2027:m1"), BadgeRules.customBadges(custom(d(3, 1), d(3, 30)), true))
        assertEquals(5, BadgeRules.customBadges(custom(d(1, 1), d(3, 31)), true).size) // 90 days
    }

    @Test fun customYearIsTheYearOfTheLastDay() {
        assertEquals("custom:2028:done", BadgeRules.customBadges(custom(d(12, 20), d(1, 5, 2028)), true).first())
    }

    @Test fun customWarnTolerance() {
        assertEquals(2, BadgeRules.customBadges(custom(d(3, 1), d(3, 10), warn = setOf(d(3, 4))), true).size)
        assertTrue(BadgeRules.customBadges(custom(d(3, 1), d(3, 10), warn = setOf(d(3, 4), d(3, 5))), true).isEmpty())
    }

    @Test fun nnnRunsGetNoCustomBadges() {
        assertTrue(BadgeRules.customBadges(nnn(), true).isEmpty())
    }

    @Test fun parseIds() {
        assertEquals(BadgeRules.ParsedId("nnn", 2026, "full"), BadgeRules.parse("nnn:2026:full"))
        assertEquals(BadgeRules.ParsedId("custom", 2027, "m3"), BadgeRules.parse("custom:2027:m3"))
        assertEquals(BadgeRules.ParsedId("sup", null, "14"), BadgeRules.parse("sup:14"))
        assertEquals(BadgeRules.ParsedId("hm", null, "25"), BadgeRules.parse("hm:25"))
        assertNull(BadgeRules.parse("nnn:abc:w1"))
        assertNull(BadgeRules.parse("other:1"))
        assertNull(BadgeRules.parse(""))
    }
}
