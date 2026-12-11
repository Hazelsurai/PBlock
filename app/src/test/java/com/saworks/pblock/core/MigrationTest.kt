package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/** Upgrade of 0.5.3 runs (pure part of Prefs.migrate). */
class MigrationTest {
    private fun t(mo: Int, d: Int, h: Int = 0) = ZonedDateTime.of(2026, mo, d, h, 0, 0, 0, LockPolicy.ZONE).toInstant().toEpochMilli()

    @Test fun noRunNothingToDo() {
        assertNull(LegacyMigration.plan(0L, 0L, hasStart = false))
        assertNull(LegacyMigration.plan(0L, LockPolicy.LOCK_END_MILLIS, hasStart = false))
    }

    @Test fun preZeroFiveThreeRunWithoutSavedEnd() {
        val p = LegacyMigration.plan(t(10, 30, 12), 0L, hasStart = false)
        assertNotNull(p)
        assertEquals(ChallengeKind.NNN, p!!.kind)
        assertEquals(LockPolicy.ZONE, p.zone)
        assertEquals(t(11, 1), p.startAt)
        assertEquals(LockPolicy.LEGACY_NNN_2026_END, p.endAt)
    }

    @Test fun savedEndIsKept() {
        val p = LegacyMigration.plan(t(11, 2, 9), LockPolicy.LOCK_END_MILLIS, hasStart = false)!!
        assertEquals(LockPolicy.LOCK_END_MILLIS, p.endAt)
    }

    @Test fun idempotentOnceMigrated() {
        assertNull(LegacyMigration.plan(t(11, 2, 9), LockPolicy.LOCK_END_MILLIS, hasStart = true))
    }

    @Test fun migratedRunLocksExactlyLikeZeroFiveThree() {
        val activated = t(10, 30, 12)
        val p = LegacyMigration.plan(activated, 0L, hasStart = false)!!
        for (now in listOf(t(11, 1), t(11, 15, 3), t(11, 30, 23), t(12, 1), t(12, 10))) {
            // 0.5.3: locked from activation until the fixed end (no armed state for legacy runs that already started).
            val legacy = TimeModel.isLocked(activated, now)
            val migrated = TimeModel.isLocked(activated, now, p.endAt, p.startAt, now)
            assertEquals("at $now", legacy, migrated)
        }
        assertTrue(TimeModel.isFinished(activated, t(12, 1), p.endAt))
        assertFalse(TimeModel.isFinished(activated, t(11, 30, 23), p.endAt))
    }
}
