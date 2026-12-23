package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class LockModelTest {
    @Test fun timeLockFailsClosed() {
        val until = 2_000_000L
        assertFalse(TimeModel.isLockedUntil(0L, 5_000_000L))
        assertTrue(TimeModel.isLockedUntil(until, 0L)) // no trusted time yet
        assertTrue(TimeModel.isLockedUntil(until, until - 1))
        assertFalse(TimeModel.isLockedUntil(until, until))
    }

    @Test fun awaitingTrustedUntil() {
        val until = 2_000_000L
        assertTrue(TimeModel.awaitingTrustedUntil(until, 1_000_000L, until + 10))
        assertFalse(TimeModel.awaitingTrustedUntil(until, 1_000_000L, until - 10))
        assertFalse(TimeModel.awaitingTrustedUntil(until, until, until + 10))
    }

    @Test fun defaultChallengeIsNovember2026() {
        val c = LockPolicy.CHALLENGE
        assertEquals(listOf(YearMonth.of(2026, 11)), c.months)
        assertEquals(LockPolicy.LOCK_END_MILLIS, c.endMillis)
        assertEquals(LocalDate.of(2026, 12, 1), c.end.toLocalDate())
    }

    @Test fun challengeSpanningMonths() {
        val c = Challenge(LocalDate.of(2026, 12, 15), LocalDate.of(2027, 2, 2), ZoneId.of("UTC"))
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1), YearMonth.of(2027, 2)), c.months)
        assertEquals(java.time.Instant.parse("2027-02-03T00:00:00Z").toEpochMilli(), c.endMillis)
    }

    @Test(expected = IllegalArgumentException::class)
    fun challengeEndBeforeStartRejected() {
        Challenge(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 1), ZoneId.of("UTC"))
    }

    @Test fun dateTimeGuardOnlyForTimeLocks() {
        val s = SettingsGuard.Screen("com.android.settings", "com.android.settings.SubSettings",
            "Date & time\nSet time automatically\nTime zone")
        assertTrue(SettingsGuard.shouldBounce(s))
        assertFalse(SettingsGuard.shouldBounce(s, guardDateTime = false))
        val app = SettingsGuard.Screen("com.android.settings", "com.android.settings.SubSettings", "PBlock\nUninstall\nForce stop")
        assertTrue(SettingsGuard.shouldBounce(app, guardDateTime = false))
    }

    @Test fun specToChallenge() {
        val z = ZoneId.of("Asia/Tokyo")
        val c = ChallengeSpec.custom(LocalDate.of(2027, 3, 30), LocalDate.of(2027, 5, 2), z).toChallenge()
        assertEquals(LocalDate.of(2027, 3, 30), c.start)
        assertEquals(LocalDate.of(2027, 5, 2), c.endInclusive)
        assertEquals(3, c.months.size)
        assertEquals(ChallengeSpec.startOf(LocalDate.of(2027, 5, 3), z), c.endMillis)
    }

    @Test fun armedChallengeIsNotLockedButFinishedLocks() {
        val spec = ChallengeSpec.nnn(LocalDate.of(2027, 10, 26), ZoneId.of("Europe/Budapest"))
        val act = spec.startAt - 5 * 86_400_000L
        assertTrue(TimeModel.isArmed(act, spec.startAt, spec.startAt - 1))
        assertFalse(TimeModel.isLocked(act, spec.startAt - 1, spec.endAt, spec.startAt, spec.startAt - 1))
        assertTrue(TimeModel.isLocked(act, spec.startAt, spec.endAt, spec.startAt, spec.startAt))
    }

    @Test fun scheduledFilterTimeLockLifecycle() {
        val startAt = 2_000_000L
        val until = 5_000_000L

        // Before startAt: armed, not yet locked
        assertTrue(TimeModel.isTimeLockArmed(startAt, until, startAt - 1))
        assertFalse(TimeModel.isLockedUntil(until, startAt - 1, startAt, startAt - 1))
        assertFalse(TimeModel.awaitingTrustedUntil(until, 0L, startAt - 1, startAt))

        // At startAt: no longer armed, now locked (even without trusted lowerBound -> fail closed)
        assertFalse(TimeModel.isTimeLockArmed(startAt, until, startAt))
        assertTrue(TimeModel.isLockedUntil(until, 0L, startAt, startAt))
        assertTrue(TimeModel.isLockedUntil(until, startAt, startAt, startAt))

        // Device clock passes until, trusted lowerBound hasn't yet -> still locked & awaiting trusted time
        assertTrue(TimeModel.isLockedUntil(until, until - 1, startAt, until + 10))
        assertTrue(TimeModel.awaitingTrustedUntil(until, until - 1, until + 10, startAt))

        // Trusted time passes until -> unlocked
        assertFalse(TimeModel.isLockedUntil(until, until, startAt, until + 10))
        assertFalse(TimeModel.awaitingTrustedUntil(until, until, until + 10, startAt))
    }
}
