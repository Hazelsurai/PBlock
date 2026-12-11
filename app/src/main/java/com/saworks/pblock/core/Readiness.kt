package com.saworks.pblock.core

/**
 * Pre-start checklist for the challenge and the content-filter locks. Pure Kotlin, unit-tested.
 *
 * Blockers: a protection is off, "Block connections without VPN" (lockdown) is on (PBlock routes only DNS through the
 * VPN, so lockdown would cut off the internet), or a strict Private DNS bypasses the filter.
 * Always-on VPN is recommended but only a soft warning: the user may start anyway after a typed confirmation.
 */
object Readiness {
    enum class Item { VPN, ACCESSIBILITY, ADMIN, LOCKDOWN_OFF, PRIVATE_DNS, ALWAYS_ON }

    data class Input(
        val vpn: Boolean,
        val accessibility: Boolean,
        val admin: Boolean,
        val alwaysOn: Boolean,
        val lockdown: Boolean,
        val privateDnsStrict: Boolean,
    )

    data class Result(val ok: List<Item>, val blockers: List<Item>, val warnings: List<Item>) {
        val canStart: Boolean get() = blockers.isEmpty()
        /** Everything required is fine but a recommendation is missing: start needs the typed override. */
        val needsOverride: Boolean get() = canStart && warnings.isNotEmpty()
    }

    /** Checklist order shown on the main screen. */
    val ORDER = listOf(Item.VPN, Item.ACCESSIBILITY, Item.ADMIN, Item.LOCKDOWN_OFF, Item.PRIVATE_DNS, Item.ALWAYS_ON)

    fun evaluate(i: Input): Result {
        val ok = ArrayList<Item>()
        val blockers = ArrayList<Item>()
        val warnings = ArrayList<Item>()
        fun hard(item: Item, good: Boolean) { if (good) ok += item else blockers += item }
        hard(Item.VPN, i.vpn)
        hard(Item.ACCESSIBILITY, i.accessibility)
        hard(Item.ADMIN, i.admin)
        // Lockdown can only be read while the VPN runs; with the VPN off the VPN row already blocks.
        hard(Item.LOCKDOWN_OFF, !(i.vpn && i.lockdown))
        hard(Item.PRIVATE_DNS, !i.privateDnsStrict)
        if (i.vpn && i.alwaysOn) ok += Item.ALWAYS_ON else warnings += Item.ALWAYS_ON
        return Result(ok, blockers, warnings)
    }
}
