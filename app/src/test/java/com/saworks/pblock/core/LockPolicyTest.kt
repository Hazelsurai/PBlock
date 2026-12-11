package com.saworks.pblock.core

import java.time.ZoneId
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class LockPolicyTest {
    private fun t(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) =
        ZonedDateTime.of(y, mo, d, h, mi, s, 0, LockPolicy.ZONE).toInstant().toEpochMilli()

    private val activated = t(2026, 10, 30, 12, 0)

    @Test fun lockedDuringNovember() {
        assertTrue(LockPolicy.isLocked(activated, t(2026, 11, 15, 3, 0)))
        assertTrue(LockPolicy.isLocked(activated, t(2026, 11, 30, 23, 59, 59)))
    }

    @Test fun unlocksAtMidnightBudapest() {
        assertFalse(LockPolicy.isLocked(activated, t(2026, 12, 1, 0, 0)))
        assertTrue(LockPolicy.isFinished(activated, t(2026, 12, 1, 0, 0)))
        assertFalse(LockPolicy.canActivate(t(2026, 12, 1, 0, 0)))
    }

    @Test fun notActivatedNeverLocked() {
        assertFalse(LockPolicy.isLocked(0L, t(2026, 11, 10, 10, 0)))
        assertFalse(LockPolicy.isFinished(0L, t(2026, 12, 10, 10, 0)))
    }

    @Test fun remainingTime() {
        assertEquals(1L, LockPolicy.remaining(t(2026, 11, 30, 0, 0)).toDays())
        assertEquals(0L, LockPolicy.remaining(t(2026, 12, 2, 0, 0)).toMillis())
    }

    @Test fun customEndMillis() {
        val spec = ChallengeSpec.custom(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28), LockPolicy.ZONE)
        assertTrue(LockPolicy.isLocked(activated, spec.endAt - 1, spec.endAt))
        assertFalse(LockPolicy.isLocked(activated, spec.endAt, spec.endAt))
        assertTrue(LockPolicy.isFinished(activated, spec.endAt, spec.endAt))
        assertEquals(1000L, LockPolicy.remaining(spec.endAt - 1000, spec.endAt).toMillis())
    }

    @Test fun canActivateASpec() {
        val spec = ChallengeSpec.custom(LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 28), ZoneId.of("UTC"))
        assertTrue(LockPolicy.canActivate(spec, spec.startAt - 1))
        assertTrue(LockPolicy.canActivate(spec, spec.endAt - 1))
        assertFalse(LockPolicy.canActivate(spec, spec.endAt))
        val tooLong = ChallengeSpec.custom(LocalDate.of(2027, 1, 1), LocalDate.of(2028, 1, 1), ZoneId.of("UTC"))
        assertFalse(LockPolicy.canActivate(tooLong, tooLong.startAt))
    }

    @Test fun legacyEndIsUnchanged() {
        assertEquals(LockPolicy.LOCK_END_MILLIS, LockPolicy.LEGACY_NNN_2026_END)
    }
}
