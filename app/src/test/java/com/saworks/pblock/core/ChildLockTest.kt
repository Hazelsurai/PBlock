package com.saworks.pblock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildLockTest {
    @Test fun autoFollowsSupervisedFilterMode() {
        assertTrue(ChildLock.isChildLock(ChildLock.AUTO, filterMode = true, pinConfigured = true, familySupervised = false))
        assertFalse(ChildLock.isChildLock(ChildLock.AUTO, filterMode = true, pinConfigured = false, familySupervised = false))
        assertFalse(ChildLock.isChildLock(ChildLock.AUTO, filterMode = false, pinConfigured = true, familySupervised = false))
    }

    @Test fun explicitSetting() {
        assertTrue(ChildLock.isChildLock(ChildLock.ON, filterMode = false, pinConfigured = false, familySupervised = false))
        assertFalse(ChildLock.isChildLock(ChildLock.OFF, filterMode = true, pinConfigured = true, familySupervised = false))
    }

    @Test fun activeSupervisionForcesChildLockOn() {
        assertTrue(ChildLock.isChildLock(ChildLock.OFF, filterMode = false, pinConfigured = false, familySupervised = true))
        assertTrue(ChildLock.isChildLock(ChildLock.AUTO, filterMode = false, pinConfigured = false, familySupervised = true))
    }

    @Test fun normalize() {
        assertEquals(ChildLock.AUTO, ChildLock.normalize(null))
        assertEquals(ChildLock.AUTO, ChildLock.normalize("weird"))
        assertEquals(ChildLock.ON, ChildLock.normalize("on"))
        assertEquals(ChildLock.OFF, ChildLock.normalize("off"))
    }

    @Test fun parentAppsAloneDoNotTriggerChildLock() {
        // Parent's own phone with Google Family Link parent app and inactive gms.supervision stub
        val parentGoogle = SupervisionSignals(
            installedPackages = setOf("com.google.android.apps.kids.familylink", ChildLock.GOOGLE_SUPERVISION_PKG),
        )
        assertFalse(ChildLock.isFamilySupervised(parentGoogle))

        // Parent's own phone with Microsoft Family Safety installed but no admin / accessibility
        val parentMs = SupervisionSignals(
            installedPackages = setOf(ChildLock.MS_FAMILY_SAFETY_PKG),
        )
        assertFalse(ChildLock.isFamilySupervised(parentMs))
    }

    @Test fun googleChildSupervisionSignals() {
        assertTrue(ChildLock.isFamilySupervised(SupervisionSignals(installedPackages = setOf(ChildLock.GOOGLE_HELPER_PKG))))
        assertTrue(ChildLock.isFamilySupervised(SupervisionSignals(installedPackages = setOf(ChildLock.GOOGLE_MANAGER_PKG))))
        assertTrue(ChildLock.isFamilySupervised(SupervisionSignals(supervisionProfileOwner = true)))
        assertTrue(
            ChildLock.isFamilySupervised(
                SupervisionSignals(
                    activeAdmins = listOf(
                        ChildLock.GOOGLE_SUPERVISION_PKG to "com.google.android.gms.kids.account.receiver.ProfileOwnerReceiver",
                    ),
                ),
            ),
        )
        assertTrue(
            ChildLock.isFamilySupervised(
                SupervisionSignals(
                    activeAdmins = listOf(
                        ChildLock.GOOGLE_GMS_PKG to "com.google.android.gms.kids.account.receiver.ProfileOwnerReceiver",
                    ),
                ),
            ),
        )
        // Non-kids GMS admin must NOT trigger child lock
        assertFalse(
            ChildLock.isFamilySupervised(
                SupervisionSignals(
                    activeAdmins = listOf(
                        ChildLock.GOOGLE_GMS_PKG to "com.google.android.gms.mdm.receivers.MdmDeviceAdminReceiver",
                    ),
                ),
            ),
        )
    }

    @Test fun microsoftChildSupervisionSignals() {
        assertTrue(
            ChildLock.isFamilySupervised(
                SupervisionSignals(
                    installedPackages = setOf(ChildLock.MS_FAMILY_SAFETY_PKG),
                    activeAdmins = listOf(ChildLock.MS_FAMILY_SAFETY_PKG to "com.microsoft.familysafety.AdminReceiver"),
                ),
            ),
        )
        assertTrue(
            ChildLock.isFamilySupervised(
                SupervisionSignals(
                    installedPackages = setOf(ChildLock.MS_FAMILY_SAFETY_PKG),
                    enabledAccessibilityPackages = setOf(ChildLock.MS_FAMILY_SAFETY_PKG),
                ),
            ),
        )
    }
}
