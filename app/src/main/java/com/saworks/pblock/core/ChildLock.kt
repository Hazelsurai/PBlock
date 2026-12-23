package com.saworks.pblock.core

/**
 * Raw signals collected on-device to distinguish a supervised child device from a parent's own phone.
 * Pure data so [ChildLock] stays 100% unit-testable.
 */
data class SupervisionSignals(
    /** Relevant family-app package names installed on the device. */
    val installedPackages: Set<String> = emptySet(),
    /** True when DevicePolicyManager.isProfileOwnerApp("com.google.android.gms.supervision") is true. */
    val supervisionProfileOwner: Boolean = false,
    /** Active Device Admin components as (packageName, className). */
    val activeAdmins: List<Pair<String, String>> = emptyList(),
    /** Package names of currently enabled AccessibilityServices. */
    val enabledAccessibilityPackages: Set<String> = emptySet(),
)

/**
 * Child-lock view: PBlock used as a parental content filter. The No Nut November / challenge parts are hidden and
 * "Hard moment" is shown as "Relaxation". Pure Kotlin, unit-tested.
 */
object ChildLock {
    const val AUTO = "auto"
    const val ON = "on"
    const val OFF = "off"

    const val GOOGLE_HELPER_PKG = "com.google.android.apps.kids.familylinkhelper"
    const val GOOGLE_MANAGER_PKG = "com.google.android.apps.kids.familylinkmanager"
    const val GOOGLE_SUPERVISION_PKG = "com.google.android.gms.supervision"
    const val GOOGLE_GMS_PKG = "com.google.android.gms"
    const val MS_FAMILY_SAFETY_PKG = "com.microsoft.familysafety"

    /** Packages that exist only on a supervised child device (never the parent's Family Link app). */
    val GOOGLE_CHILD_ONLY_PACKAGES = listOf(
        GOOGLE_HELPER_PKG,
        GOOGLE_MANAGER_PKG,
    )

    /** Packages whose installation state we inspect. */
    val QUERIED_PACKAGES = listOf(
        GOOGLE_HELPER_PKG,
        GOOGLE_MANAGER_PKG,
        MS_FAMILY_SAFETY_PKG,
    )

    fun normalize(setting: String?): String = when (setting) {
        ON -> ON
        OFF -> OFF
        else -> AUTO
    }

    /** True if an active Device Admin component belongs to Google Family Link's child supervision receiver. */
    fun isGoogleKidsAdmin(packageName: String, className: String): Boolean {
        if (packageName == GOOGLE_SUPERVISION_PKG) {
            return className.contains("kids", ignoreCase = true) ||
                className.contains("ProfileOwnerReceiver", ignoreCase = true) ||
                className.contains("supervision", ignoreCase = true)
        }
        if (packageName == GOOGLE_GMS_PKG) {
            return className.contains("kids", ignoreCase = true)
        }
        return false
    }

    /**
     * Google Family Link child-mode detection:
     * - Legacy/companion child packages (familylinkhelper / familylinkmanager) installed, OR
     * - System parental controls (com.google.android.gms.supervision) is the active Profile Owner, OR
     * - Active Device Admins include a Google Play services / supervision kids receiver.
     * Note: the parent app (com.google.android.apps.kids.familylink) and an inactive gms.supervision stub never match.
     */
    fun isGoogleSupervised(s: SupervisionSignals): Boolean {
        if (GOOGLE_CHILD_ONLY_PACKAGES.any { it in s.installedPackages }) return true
        if (s.supervisionProfileOwner) return true
        return s.activeAdmins.any { (pkg, cls) -> isGoogleKidsAdmin(pkg, cls) }
    }

    /**
     * Microsoft Family Safety uses a single package for both parents and children. On a child device it enforces
     * limits via Device Admin and/or AccessibilityService; on a parent's phone it only manages the family group.
     */
    fun isMicrosoftSupervised(s: SupervisionSignals): Boolean {
        if (MS_FAMILY_SAFETY_PKG !in s.installedPackages) return false
        return s.activeAdmins.any { (pkg, _) -> pkg == MS_FAMILY_SAFETY_PKG } ||
            MS_FAMILY_SAFETY_PKG in s.enabledAccessibilityPackages
    }

    /** True when the device shows active parental supervision from Google Family Link or Microsoft Family Safety. */
    fun isFamilySupervised(s: SupervisionSignals): Boolean =
        isGoogleSupervised(s) || isMicrosoftSupervised(s)

    /**
     * ON: always. OFF: never, unless parental supervision is active (forced on). AUTO: on in content-filter mode
     * with a parent PIN (a supervised device), or when parental supervision is active.
     */
    fun isChildLock(setting: String?, filterMode: Boolean, pinConfigured: Boolean, familySupervised: Boolean): Boolean {
        if (familySupervised) return true
        return when (normalize(setting)) {
            ON -> true
            OFF -> false
            else -> filterMode && pinConfigured
        }
    }
}
