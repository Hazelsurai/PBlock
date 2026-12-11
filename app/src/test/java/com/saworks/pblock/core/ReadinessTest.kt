package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadinessTest {
    private fun input(
        vpn: Boolean = true, acc: Boolean = true, admin: Boolean = true,
        alwaysOn: Boolean = true, lockdown: Boolean = false, strictDns: Boolean = false,
    ) = Readiness.Input(vpn, acc, admin, alwaysOn, lockdown, strictDns)

    @Test fun allGood() {
        val r = Readiness.evaluate(input())
        assertTrue(r.canStart)
        assertFalse(r.needsOverride)
        assertEquals(Readiness.ORDER.toSet(), r.ok.toSet())
    }

    @Test fun alwaysOnMissingIsOnlySoft() {
        val r = Readiness.evaluate(input(alwaysOn = false))
        assertTrue(r.canStart)
        assertTrue(r.needsOverride)
        assertEquals(listOf(Readiness.Item.ALWAYS_ON), r.warnings)
        assertTrue(r.blockers.isEmpty())
    }

    @Test fun lockdownBlocksBecauseVpnOnlyRoutesDns() {
        val r = Readiness.evaluate(input(lockdown = true))
        assertFalse(r.canStart)
        assertEquals(listOf(Readiness.Item.LOCKDOWN_OFF), r.blockers)
    }

    @Test fun strictPrivateDnsBlocks() {
        val r = Readiness.evaluate(input(strictDns = true))
        assertFalse(r.canStart)
        assertEquals(listOf(Readiness.Item.PRIVATE_DNS), r.blockers)
    }

    @Test fun eachProtectionIsRequired() {
        assertEquals(listOf(Readiness.Item.VPN), Readiness.evaluate(input(vpn = false, alwaysOn = false)).blockers)
        assertEquals(listOf(Readiness.Item.ACCESSIBILITY), Readiness.evaluate(input(acc = false)).blockers)
        assertEquals(listOf(Readiness.Item.ADMIN), Readiness.evaluate(input(admin = false)).blockers)
    }

    @Test fun vpnOffMeansAlwaysOnUnknownWarning() {
        val r = Readiness.evaluate(input(vpn = false, alwaysOn = true, lockdown = true))
        // Lockdown can't be read without the VPN: only the VPN row blocks; always-on is not confirmed.
        assertEquals(listOf(Readiness.Item.VPN), r.blockers)
        assertEquals(listOf(Readiness.Item.ALWAYS_ON), r.warnings)
        assertFalse(r.needsOverride) // blocked first
    }

    @Test fun severalBlockersAtOnce() {
        val r = Readiness.evaluate(input(acc = false, admin = false, strictDns = true, alwaysOn = false))
        assertEquals(listOf(Readiness.Item.ACCESSIBILITY, Readiness.Item.ADMIN, Readiness.Item.PRIVATE_DNS), r.blockers)
        assertFalse(r.canStart)
    }
}
