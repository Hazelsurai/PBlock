package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HardMomentBadgeTest {
    @Test fun onlyCompletedSessionsCount() {
        assertFalse(HardMomentBadges.isCompleted(0))
        assertFalse(HardMomentBadges.isCompleted(BoxBreathing.TOTAL_MS - 1))
        assertTrue(HardMomentBadges.isCompleted(BoxBreathing.TOTAL_MS)) // all 6 rounds = 96 s
    }

    @Test fun tiers() {
        assertTrue(BadgeRules.hardMomentBadges(0).isEmpty())
        assertEquals(listOf("hm:1"), BadgeRules.hardMomentBadges(1))
        assertEquals(listOf("hm:1", "hm:5"), BadgeRules.hardMomentBadges(9))
        assertEquals(listOf("hm:1", "hm:5", "hm:10"), BadgeRules.hardMomentBadges(10))
        assertEquals(listOf("hm:1", "hm:5", "hm:10", "hm:25"), BadgeRules.hardMomentBadges(100))
    }

    @Test fun noCooldownSessionsBackToBackAllCount() {
        // The rule is a plain count: five sessions in a row earn the 5-session badge.
        var n = 0
        repeat(5) { n++ }
        assertTrue("hm:5" in BadgeRules.hardMomentBadges(n))
    }

    @Test fun nextGoal() {
        assertEquals(1, BadgeRules.nextHardMomentGoal(0))
        assertEquals(5, BadgeRules.nextHardMomentGoal(1))
        assertEquals(25, BadgeRules.nextHardMomentGoal(24))
        assertNull(BadgeRules.nextHardMomentGoal(25))
    }
}
