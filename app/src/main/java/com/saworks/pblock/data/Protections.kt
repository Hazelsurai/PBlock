package com.saworks.pblock.data

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.provider.Settings
import com.saworks.pblock.access.BlockerAccessibilityService
import com.saworks.pblock.admin.PBlockAdminReceiver
import com.saworks.pblock.core.ChildLock
import com.saworks.pblock.core.Readiness
import com.saworks.pblock.core.SupervisionSignals
import com.saworks.pblock.vpn.PBlockVpnService

object Protections {
    fun vpnActive(): Boolean = PBlockVpnService.running

    fun accessibilityEnabled(ctx: Context): Boolean {
        val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(ctx, BlockerAccessibilityService::class.java)
        return s.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    fun adminActive(ctx: Context): Boolean =
        ctx.getSystemService(DevicePolicyManager::class.java).isAdminActive(PBlockAdminReceiver.component(ctx))

    fun allActive(ctx: Context): Boolean = vpnActive() && accessibilityEnabled(ctx) && adminActive(ctx)

    /** The system restores the VPN by itself (Always-on VPN). Only readable while the VPN runs. */
    fun alwaysOn(): Boolean = vpnActive() && PBlockVpnService.alwaysOn

    /** "Block connections without VPN" is on: with PBlock (DNS-only VPN) that would cut off the internet. */
    fun lockdown(): Boolean = vpnActive() && PBlockVpnService.lockdown

    /** Pre-start checklist input for [Readiness]. */
    fun readiness(ctx: Context): Readiness.Result = Readiness.evaluate(
        Readiness.Input(
            vpn = vpnActive(),
            accessibility = accessibilityEnabled(ctx),
            admin = adminActive(ctx),
            alwaysOn = alwaysOn(),
            lockdown = lockdown(),
            privateDnsStrict = privateDnsStrictHost(ctx) != null,
        )
    )

    /** Collects on-device signals to distinguish a supervised child device from a parent's own phone. */
    fun supervisionSignals(ctx: Context): SupervisionSignals {
        val pm = ctx.packageManager
        val installed = ChildLock.QUERIED_PACKAGES.filterTo(HashSet()) { pkg ->
            try { pm.getApplicationInfo(pkg, 0); true } catch (_: Exception) { false }
        }
        val dpm = try { ctx.getSystemService(DevicePolicyManager::class.java) } catch (_: Exception) { null }
        val profileOwner = try { dpm?.isProfileOwnerApp(ChildLock.GOOGLE_SUPERVISION_PKG) == true } catch (_: Exception) { false }
        val admins = try {
            dpm?.activeAdmins?.map { it.packageName to it.className } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        val a11yPkgs = try {
            val raw = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            raw?.split(':')?.mapNotNull { ComponentName.unflattenFromString(it)?.packageName }?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
        return SupervisionSignals(
            installedPackages = installed,
            supervisionProfileOwner = profileOwner,
            activeAdmins = admins,
            enabledAccessibilityPackages = a11yPkgs,
        )
    }

    /** Active parental supervision (Google Family Link child mode or Microsoft Family Safety child mode) is detected. */
    fun familySupervised(ctx: Context): Boolean = ChildLock.isFamilySupervised(supervisionSignals(ctx))

    /** The child-lock view is active (setting, supervised filter mode, or active family supervision). */
    fun childLock(ctx: Context): Boolean =
        ChildLock.isChildLock(Prefs.childLockSetting(ctx), Prefs.isFilterMode(ctx), Lock.pinConfigured(ctx), familySupervised(ctx))

    /** Hostname of a strict ("Private DNS provider hostname") Private DNS setting, which bypasses the filter. */
    @Suppress("DEPRECATION")
    fun privateDnsStrictHost(ctx: Context): String? {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
        return try {
            cm.allNetworks.firstNotNullOfOrNull { n -> cm.getLinkProperties(n)?.privateDnsServerName?.takeIf { it.isNotBlank() } }
        } catch (_: SecurityException) {
            null
        }
    }
}
