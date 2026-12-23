package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DateRangeSelectionTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val maxDate = today.plusYears(2)

    @Test fun twoTapForwardRange() {
        val s0 = DateRangeSelection()
        assertFalse(s0.isComplete)
        assertEquals(0, s0.days)

        val dec31 = LocalDate.of(2026, 12, 31)
        val jan30 = LocalDate.of(2027, 1, 30)

        val s1 = s0.tap(dec31, today, maxDate, 365)
        assertEquals(dec31, s1.start)
        assertNull(s1.end)
        assertFalse(s1.isComplete)

        val s2 = s1.tap(jan30, today, maxDate, 365)
        assertEquals(dec31, s2.start)
        assertEquals(jan30, s2.end)
        assertTrue(s2.isComplete)
        assertEquals(31, s2.days)
        assertTrue(s2.isBetween(LocalDate.of(2027, 1, 15)))
        assertFalse(s2.isBetween(dec31))
        assertFalse(s2.isBetween(jan30))
    }

    @Test fun tappingEarlierDateMovesStart() {
        val dec31 = LocalDate.of(2026, 12, 31)
        val dec26 = LocalDate.of(2026, 12, 26)
        val s1 = DateRangeSelection().tap(dec31, today, maxDate, 365)
        val s2 = s1.tap(dec26, today, maxDate, 365)
        assertEquals(dec26, s2.start)
        assertNull(s2.end)
    }

    @Test fun thirdTapStartsFreshRange() {
        val a = LocalDate.of(2026, 12, 24)
        val b = LocalDate.of(2026, 12, 28)
        val c = LocalDate.of(2026, 12, 31)
        val full = DateRangeSelection().tap(a, today, maxDate, 365).tap(b, today, maxDate, 365)
        assertTrue(full.isComplete)

        val fresh = full.tap(c, today, maxDate, 365)
        assertEquals(c, fresh.start)
        assertNull(fresh.end)
        assertFalse(fresh.isComplete)
    }

    @Test fun singleDayRangeAllowed() {
        val dec31 = LocalDate.of(2026, 12, 31)
        val s = DateRangeSelection().tap(dec31, today, maxDate, 365).tap(dec31, today, maxDate, 365)
        assertTrue(s.isComplete)
        assertEquals(1, s.days)
        assertEquals(dec31, s.start)
        assertEquals(dec31, s.end)
    }

    @Test fun pastAndBeyondBoundsIgnored() {
        val yesterday = today.minusDays(1)
        val tooFar = maxDate.plusDays(1)
        val s0 = DateRangeSelection()
        assertEquals(s0, s0.tap(yesterday, today, maxDate, 365))
        assertEquals(s0, s0.tap(tooFar, today, maxDate, 365))

        val start = LocalDate.of(2026, 12, 31)
        val s1 = s0.tap(start, today, maxDate, 30)
        val day30 = start.plusDays(29)
        val day31 = start.plusDays(30)
        assertTrue(s1.isSelectable(day30, today, maxDate, 30))
        assertFalse(s1.isSelectable(day31, today, maxDate, 30))
        assertEquals(s1, s1.tap(day31, today, maxDate, 30))
        assertEquals(30, s1.tap(day30, today, maxDate, 30).days)
    }
}
