package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ChallengeSpecTest {
    private val bud = ZoneId.of("Europe/Budapest")
    private val ny = ZoneId.of("America/New_York")
    private fun t(y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0, z: ZoneId = bud) =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, z).toInstant().toEpochMilli()

    @Test fun customRangeIsWholeDaysInZone() {
        val s = ChallengeSpec.custom(LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 16), bud)
        assertEquals(t(2027, 1, 10), s.startAt)
        assertEquals(t(2027, 1, 17), s.endAt) // exclusive: midnight after the last day
        assertEquals(7, s.days)
        assertEquals(LocalDate.of(2027, 1, 10), s.firstDay)
        assertEquals(LocalDate.of(2027, 1, 16), s.lastDay)
        assertEquals(ChallengeKind.CUSTOM, s.kind)
    }

    @Test fun oneDayChallenge() {
        val s = ChallengeSpec.custom(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 1), ny)
        assertEquals(1, s.days)
        assertEquals(t(2027, 3, 2, z = ny), s.endAt)
    }

    @Test fun daysCountAcrossDaylightSavingChange() {
        // Budapest leaves summer time on 2026-10-25: that day has 25 hours, still one calendar day.
        val s = ChallengeSpec.custom(LocalDate.of(2026, 10, 24), LocalDate.of(2026, 10, 26), bud)
        assertEquals(3, s.days)
        assertEquals(LocalDate.of(2026, 10, 26), s.lastDay)
    }

    @Test fun rangeValidation() {
        val today = LocalDate.of(2027, 2, 1)
        assertEquals(ChallengeSpec.Companion.RangeCheck.OK, ChallengeSpec.checkRange(today, today, today))
        assertEquals(ChallengeSpec.Companion.RangeCheck.START_IN_PAST, ChallengeSpec.checkRange(today.minusDays(1), today, today))
        assertEquals(ChallengeSpec.Companion.RangeCheck.END_BEFORE_START, ChallengeSpec.checkRange(today.plusDays(3), today.plusDays(2), today))
        assertEquals(ChallengeSpec.Companion.RangeCheck.OK, ChallengeSpec.checkRange(today, today.plusDays(364), today)) // 365 days
        assertEquals(ChallengeSpec.Companion.RangeCheck.TOO_LONG, ChallengeSpec.checkRange(today, today.plusDays(365), today))
    }

    @Test fun nnnPresetWindow() {
        assertFalse(ChallengeSpec.nnnAvailable(LocalDate.of(2027, 10, 24)))
        assertTrue(ChallengeSpec.nnnAvailable(LocalDate.of(2027, 10, 25)))
        assertTrue(ChallengeSpec.nnnAvailable(LocalDate.of(2027, 11, 1)))
        assertTrue(ChallengeSpec.nnnAvailable(LocalDate.of(2027, 11, 30)))
        assertFalse(ChallengeSpec.nnnAvailable(LocalDate.of(2027, 12, 1)))
        assertFalse(ChallengeSpec.nnnAvailable(LocalDate.of(2027, 6, 1)))
    }

    @Test fun nnnStartedInOctoberIsArmedUntilNovember1() {
        val s = ChallengeSpec.nnn(LocalDate.of(2027, 10, 28), bud)
        assertEquals(ChallengeKind.NNN, s.kind)
        assertEquals(t(2027, 11, 1), s.startAt)
        assertEquals(t(2027, 12, 1), s.endAt)
        assertEquals(30, s.days)
        val activated = t(2027, 10, 28, 20)
        assertTrue(s.isArmed(activated, t(2027, 10, 31, 23, 59)))
        assertFalse(s.isArmed(activated, t(2027, 11, 1)))
        assertFalse(s.isArmed(0L, t(2027, 10, 30))) // not started
        assertEquals(0, ChallengeSpec.nnnMissedDays(LocalDate.of(2027, 10, 28)))
    }

    @Test fun nnnUsesDeviceZone() {
        val s = ChallengeSpec.nnn(LocalDate.of(2027, 10, 30), ny)
        assertEquals(t(2027, 11, 1, z = ny), s.startAt)
        assertEquals(t(2027, 12, 1, z = ny), s.endAt)
        assertEquals(ny, s.zone)
    }

    @Test fun nnnStartedOnNovember1IsStillOnTime() {
        val s = ChallengeSpec.nnn(LocalDate.of(2027, 11, 1), bud)
        assertEquals(ChallengeKind.NNN, s.kind)
        assertFalse(s.isArmed(t(2027, 11, 1, 9), t(2027, 11, 1, 9)))
    }

    @Test fun lateNnnStartBecomesCustomPushedIntoDecember() {
        val s = ChallengeSpec.nnn(LocalDate.of(2027, 11, 5), bud)
        assertEquals(ChallengeKind.CUSTOM, s.kind) // no late NNN starters
        assertEquals(LocalDate.of(2027, 11, 5), s.firstDay)
        assertEquals(LocalDate.of(2027, 12, 4), s.lastDay) // Dec 1 + 4 missed days, exclusive Dec 5
        assertEquals(30, s.days)
        assertEquals(4, ChallengeSpec.nnnMissedDays(LocalDate.of(2027, 11, 5)))
    }

    @Test fun extendOnlyForward() {
        val s = ChallengeSpec.custom(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), bud)
        val now = t(2027, 1, 10)
        val longer = ChallengeSpec.extendedTo(s, LocalDate.of(2027, 2, 14))
        assertEquals(LocalDate.of(2027, 2, 14), longer.lastDay)
        assertEquals(s.startAt, longer.startAt)
        assertTrue(ChallengeSpec.canExtend(s, longer.endAt, now))
        assertFalse(ChallengeSpec.canExtend(s, s.endAt, now)) // same end
        assertFalse(ChallengeSpec.canExtend(s, ChallengeSpec.extendedTo(s, LocalDate.of(2027, 1, 20)).endAt, now)) // shorter
        assertTrue(ChallengeSpec.canExtend(s, ChallengeSpec.extendedTo(s, LocalDate.of(2027, 12, 31)).endAt, now)) // 365 days
        assertFalse(ChallengeSpec.canExtend(s, ChallengeSpec.extendedTo(s, LocalDate.of(2028, 1, 1)).endAt, now)) // 366 days
    }

    @Test fun legacyRunIsNnn2026Budapest() {
        val s = ChallengeSpec.legacyNnn2026()
        assertEquals(ChallengeKind.NNN, s.kind)
        assertEquals(bud, s.zone)
        assertEquals(t(2026, 11, 1), s.startAt)
        assertEquals(LockPolicy.LOCK_END_MILLIS, s.endAt)
        assertEquals(LockPolicy.CHALLENGE, s.toChallenge())
    }

    @Test fun kindIds() {
        assertEquals(ChallengeKind.NNN, ChallengeKind.of("nnn"))
        assertEquals(ChallengeKind.CUSTOM, ChallengeKind.of("custom"))
        assertEquals(ChallengeKind.CUSTOM, ChallengeKind.of(null))
        assertEquals(ChallengeKind.CUSTOM, ChallengeKind.of("garbage"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun endMustBeAfterStart() {
        ChallengeSpec(10L, 10L, ChallengeKind.CUSTOM, bud)
    }

    @Test fun nullWhenNothing() {
        assertNull(LegacyMigration.plan(0L, 0L, hasStart = false))
    }
}
