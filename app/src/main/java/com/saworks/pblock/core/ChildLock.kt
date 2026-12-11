package com.saworks.pblock.core

/**
 * Child-lock view: PBlock used as a parental content filter. The No Nut November / challenge parts are hidden and
 * "Hard moment" is shown as "Relaxation". Pure Kotlin, unit-tested.
 */
object ChildLock {
    const val AUTO = "auto"
    const val ON = "on"
    const val OFF = "off"

    /** Parental-control apps: if any is installed, the child-lock view is always on. */
    val FAMILY_PACKAGES = listOf(
        "com.google.android.apps.kids.familylinkhelper", // Google Family Link, child side
        "com.google.android.apps.kids.familylink", // Google Family Link
        "com.microsoft.familysafety", // Microsoft Family Safety
    )

    fun normalize(setting: String?): String = when (setting) {
        ON -> ON
        OFF -> OFF
        else -> AUTO
    }

    /**
     * ON: always. OFF: never, unless a family app is installed (forced on). AUTO: on in content-filter mode with a parent
     * PIN (a supervised device), or when a family app is installed.
     */
    fun isChildLock(setting: String?, filterMode: Boolean, pinConfigured: Boolean, familyAppInstalled: Boolean): Boolean {
        if (familyAppInstalled) return true
        return when (normalize(setting)) {
            ON -> true
            OFF -> false
            else -> filterMode && pinConfigured
        }
    }

    fun familyAppInstalled(installed: (String) -> Boolean): Boolean = FAMILY_PACKAGES.any(installed)
}
