package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildLockTest {
    @Test fun autoFollowsSupervisedFilterMode() {
        assertTrue(ChildLock.isChildLock(ChildLock.AUTO, filterMode = true, pinConfigured = true, familyAppInstalled = false))
        assertFalse(ChildLock.isChildLock(ChildLock.AUTO, filterMode = true, pinConfigured = false, familyAppInstalled = false))
        assertFalse(ChildLock.isChildLock(ChildLock.AUTO, filterMode = false, pinConfigured = true, familyAppInstalled = false))
    }

    @Test fun explicitSetting() {
        assertTrue(ChildLock.isChildLock(ChildLock.ON, filterMode = false, pinConfigured = false, familyAppInstalled = false))
        assertFalse(ChildLock.isChildLock(ChildLock.OFF, filterMode = true, pinConfigured = true, familyAppInstalled = false))
    }

    @Test fun familyAppForcesItOn() {
        assertTrue(ChildLock.isChildLock(ChildLock.OFF, filterMode = false, pinConfigured = false, familyAppInstalled = true))
        assertTrue(ChildLock.isChildLock(ChildLock.AUTO, filterMode = false, pinConfigured = false, familyAppInstalled = true))
    }

    @Test fun normalize() {
        assertEquals(ChildLock.AUTO, ChildLock.normalize(null))
        assertEquals(ChildLock.AUTO, ChildLock.normalize("weird"))
        assertEquals(ChildLock.ON, ChildLock.normalize("on"))
        assertEquals(ChildLock.OFF, ChildLock.normalize("off"))
    }

    @Test fun familyPackages() {
        assertEquals(3, ChildLock.FAMILY_PACKAGES.size)
        assertTrue("com.google.android.apps.kids.familylinkhelper" in ChildLock.FAMILY_PACKAGES)
        assertTrue("com.google.android.apps.kids.familylink" in ChildLock.FAMILY_PACKAGES)
        assertTrue("com.microsoft.familysafety" in ChildLock.FAMILY_PACKAGES)
        assertTrue(ChildLock.familyAppInstalled { it == "com.microsoft.familysafety" })
        assertFalse(ChildLock.familyAppInstalled { it == "com.example" })
    }
}
