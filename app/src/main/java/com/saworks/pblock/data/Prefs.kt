package com.saworks.pblock.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.appcompat.app.AppCompatDelegate
import com.saworks.pblock.access.BlockerAccessibilityService
import com.saworks.pblock.core.AppSafety
import com.saworks.pblock.core.ChallengeKind
import com.saworks.pblock.core.ChallengeSpec
import com.saworks.pblock.core.ChildLock
import com.saworks.pblock.core.HistoryLogic
import com.saworks.pblock.core.LegacyMigration
import com.saworks.pblock.core.LockPolicy
import com.saworks.pblock.core.PinHasher
import com.saworks.pblock.core.PinThrottle
import com.saworks.pblock.core.TimeModel
import com.saworks.pblock.vpn.Blocklist
import java.time.ZoneId

object Prefs {
    private const val FILE = "pblock"
    private const val KEY_LOCK_AT = "lock_activated_at"
    private const val KEY_VPN_WANTED = "vpn_wanted"
    /** Exclusive end of the running challenge, saved at the start (0 on installs that started before 0.5.3). */
    private const val KEY_LOCK_END = "lock_end_at"
    /** Inclusive start of the running challenge (00:00 of the first day in its zone). Since 0.6.0. */
    private const val KEY_START = "challenge_start_at"
    private const val KEY_KIND = "challenge_kind"
    private const val KEY_ZONE = "challenge_zone"
    private const val KEY_SLIP = "self_reported_slip"
    private const val KEY_SCHEMA = "prefs_schema"
    const val SCHEMA = 2
    private const val K_CHILD_LOCK = "child_lock_ui"

    const val MODE_CHALLENGE = "challenge"
    const val MODE_FILTER = "filter"

    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"

    const val LOCK_NONE = "none"
    const val LOCK_TIME = "time"
    const val LOCK_PIN = "pin"

    private const val K_MODE = "mode"
    private const val K_THEME = "theme"
    private const val K_APPS_ENABLED = "filter_apps_enabled"
    private const val K_APPS = "filter_apps"
    private const val K_BLOCKED = "filter_blocked_domains"
    private const val K_ALLOWED = "filter_allowed_domains"
    private const val K_FAMILY = "filter_family_dns"
    private const val K_LOCK_TYPE = "filter_lock_type"
    private const val K_LOCK_START = "filter_lock_start"
    private const val K_LOCK_UNTIL = "filter_lock_until"
    private const val K_RETENTION = "log_retention_days"
    private const val K_PURGE_AT_END = "log_purge_at_challenge_end"
    private const val K_PURGED_AT_END = "log_purged_at_challenge_end"
    private const val K_CHALLENGE_LISTS = "challenge_use_filter_lists"
    private const val K_ADDED_AT = "filter_added_at_"
    const val ADDED_APP = "app"
    const val ADDED_DOMAIN = "dom"
    const val ADDED_SWITCH = "switch"

    internal fun sp(ctx: Context): SharedPreferences = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun lockActivatedAt(ctx: Context): Long = sp(ctx).getLong(KEY_LOCK_AT, 0L)

    fun vpnWanted(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_VPN_WANTED, false)
    fun setVpnWanted(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean(KEY_VPN_WANTED, v).apply() }

    internal fun setLockActivatedAt(ctx: Context, v: Long) { sp(ctx).edit().putLong(KEY_LOCK_AT, v).commit() }

    /** Saved challenge end; falls back to the built-in period for challenges started before it was saved. */
    fun lockEndAt(ctx: Context): Long = sp(ctx).getLong(KEY_LOCK_END, 0L).takeIf { it > 0 } ?: LockPolicy.LOCK_END_MILLIS
    internal fun setLockEndAt(ctx: Context, v: Long) { sp(ctx).edit().putLong(KEY_LOCK_END, v).commit() }

    /**
     * The running (or last) challenge run, null if none was ever started. Runs from 0.5.3 and earlier are migrated to
     * No Nut November 2026 (Budapest time) by [migrate]; until then they read the same way.
     */
    fun challengeSpec(ctx: Context): ChallengeSpec? {
        val p = sp(ctx)
        if (p.getLong(KEY_LOCK_AT, 0L) <= 0) return null
        val start = p.getLong(KEY_START, 0L)
        val end = lockEndAt(ctx)
        if (start <= 0 || end <= start) return ChallengeSpec.legacyNnn2026(end.takeIf { it > ChallengeSpec.legacyNnn2026().startAt } ?: LockPolicy.LEGACY_NNN_2026_END)
        val zone = try { ZoneId.of(p.getString(KEY_ZONE, null) ?: ChallengeSpec.LEGACY_ZONE.id) } catch (_: Exception) { ChallengeSpec.LEGACY_ZONE }
        return ChallengeSpec(start, end, ChallengeKind.of(p.getString(KEY_KIND, null)), zone)
    }

    /** Saves a new run (all keys in one commit) and resets the per-run flags. */
    internal fun startChallenge(ctx: Context, spec: ChallengeSpec, activatedAt: Long) {
        sp(ctx).edit()
            .putLong(KEY_LOCK_AT, activatedAt)
            .putLong(KEY_START, spec.startAt)
            .putLong(KEY_LOCK_END, spec.endAt)
            .putString(KEY_KIND, spec.kind.id)
            .putString(KEY_ZONE, spec.zone.id)
            .putBoolean(KEY_SLIP, false)
            .putBoolean(K_PURGED_AT_END, false)
            .putInt(KEY_SCHEMA, SCHEMA)
            .commit()
    }

    /** Forgets an armed run that has not started yet. */
    internal fun clearChallenge(ctx: Context) {
        sp(ctx).edit().putLong(KEY_LOCK_AT, 0L).remove(KEY_START).remove(KEY_LOCK_END).remove(KEY_KIND).remove(KEY_ZONE)
            .putBoolean(KEY_SLIP, false).commit()
    }

    fun selfReportedSlip(ctx: Context) = sp(ctx).getBoolean(KEY_SLIP, false)
    internal fun setSelfReportedSlip(ctx: Context) { sp(ctx).edit().putBoolean(KEY_SLIP, true).commit() }

    fun schema(ctx: Context): Int = sp(ctx).getInt(KEY_SCHEMA, 1)

    /**
     * Idempotent upgrade to [SCHEMA]: a challenge started by 0.5.3 or earlier becomes an explicit
     * No Nut November 2026 run (Budapest time, end [LockPolicy.LEGACY_NNN_2026_END] unless one was saved).
     */
    fun migrate(ctx: Context) {
        val p = sp(ctx)
        if (p.getInt(KEY_SCHEMA, 1) >= SCHEMA && (p.getLong(KEY_LOCK_AT, 0L) <= 0 || p.contains(KEY_START))) return
        val e = p.edit()
        LegacyMigration.plan(p.getLong(KEY_LOCK_AT, 0L), p.getLong(KEY_LOCK_END, 0L), p.contains(KEY_START))?.let { legacy ->
            e.putLong(KEY_LOCK_END, legacy.endAt).putLong(KEY_START, legacy.startAt).putString(KEY_KIND, legacy.kind.id)
                .putString(KEY_ZONE, legacy.zone.id)
            if (!p.contains(KEY_SLIP)) e.putBoolean(KEY_SLIP, false)
        }
        e.putInt(KEY_SCHEMA, SCHEMA).commit()
    }

    // ---- child-lock view
    fun childLockSetting(ctx: Context): String = ChildLock.normalize(sp(ctx).getString(K_CHILD_LOCK, ChildLock.AUTO))
    fun setChildLockSetting(ctx: Context, v: String) { sp(ctx).edit().putString(K_CHILD_LOCK, ChildLock.normalize(v)).apply() }

    // ---- mode
    fun mode(ctx: Context): String = if (sp(ctx).getString(K_MODE, MODE_CHALLENGE) == MODE_FILTER) MODE_FILTER else MODE_CHALLENGE
    fun isFilterMode(ctx: Context) = mode(ctx) == MODE_FILTER
    fun setMode(ctx: Context, m: String) {
        if (m != mode(ctx)) BadgeStore.resetSupervision(ctx) // switching mode breaks the supervision streak
        sp(ctx).edit().putString(K_MODE, m).commit()
        Blocklist.invalidateRules()
    }

    // ---- appearance
    fun theme(ctx: Context): String = sp(ctx).getString(K_THEME, THEME_DARK) ?: THEME_DARK
    fun setTheme(ctx: Context, t: String) { sp(ctx).edit().putString(K_THEME, t).apply() }
    fun nightMode(theme: String): Int = when (theme) {
        THEME_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        else -> AppCompatDelegate.MODE_NIGHT_YES
    }
    fun applyTheme(ctx: Context) = AppCompatDelegate.setDefaultNightMode(nightMode(theme(ctx)))

    // ---- content filter
    fun appBlockingEnabled(ctx: Context) = sp(ctx).getBoolean(K_APPS_ENABLED, false)
    fun setAppBlockingEnabled(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean(K_APPS_ENABLED, v).apply() }
    /** null until the user saved a selection (the picker then preselects the suggestions). */
    fun blockedApps(ctx: Context): Set<String>? = sp(ctx).getStringSet(K_APPS, null)?.toSet()
    fun setBlockedApps(ctx: Context, v: Set<String>) { sp(ctx).edit().putStringSet(K_APPS, HashSet(v)).apply() }

    fun blockedDomains(ctx: Context): Set<String> = sp(ctx).getStringSet(K_BLOCKED, emptySet())!!.toSortedSet()
    fun allowedDomains(ctx: Context): Set<String> = sp(ctx).getStringSet(K_ALLOWED, emptySet())!!.toSortedSet()
    fun setBlockedDomains(ctx: Context, v: Set<String>) { sp(ctx).edit().putStringSet(K_BLOCKED, HashSet(v)).commit(); Blocklist.invalidateRules() }
    fun setAllowedDomains(ctx: Context, v: Set<String>) { sp(ctx).edit().putStringSet(K_ALLOWED, HashSet(v)).commit(); Blocklist.invalidateRules() }

    /**
     * Opt-in: the challenge also enforces the user's own blocked apps and blocked sites (never the exceptions).
     * Off by default, also for installs updated from older versions.
     */
    fun challengeUsesFilterLists(ctx: Context) = sp(ctx).getBoolean(K_CHALLENGE_LISTS, false)
    fun setChallengeUsesFilterLists(ctx: Context, v: Boolean) {
        sp(ctx).edit().putBoolean(K_CHALLENGE_LISTS, v).commit()
        Blocklist.invalidateRules()
    }

    /** The own lists are in force right now (content-filter mode, or the challenge with the switch on). */
    fun filterListsEnforced(ctx: Context) = isFilterMode(ctx) || challengeUsesFilterLists(ctx)

    /** When an entry was added (trusted time), for the short undo window; 0 if unknown. */
    fun addedAt(ctx: Context, kind: String, item: String): Long = sp(ctx).getLong(K_ADDED_AT + kind + "_" + item, 0L)
    fun markAdded(ctx: Context, kind: String, items: Collection<String>, at: Long) {
        if (items.isEmpty()) return
        val e = sp(ctx).edit()
        items.forEach { e.putLong(K_ADDED_AT + kind + "_" + it, at) }
        e.commit()
    }
    fun clearAdded(ctx: Context, kind: String, items: Collection<String>) {
        if (items.isEmpty()) return
        val e = sp(ctx).edit()
        items.forEach { e.remove(K_ADDED_AT + kind + "_" + it) }
        e.apply()
    }

    /** Cloudflare for Families upstream. Always on in challenge mode; optional (default on) in filter mode. */
    fun familyDns(ctx: Context): Boolean = !isFilterMode(ctx) || sp(ctx).getBoolean(K_FAMILY, true)
    fun familyDnsSetting(ctx: Context): Boolean = sp(ctx).getBoolean(K_FAMILY, true)
    fun setFamilyDns(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean(K_FAMILY, v).apply() }

    fun lockType(ctx: Context): String = when (sp(ctx).getString(K_LOCK_TYPE, LOCK_NONE)) {
        LOCK_TIME -> LOCK_TIME
        LOCK_PIN -> LOCK_PIN
        else -> LOCK_NONE
    }
    fun lockStart(ctx: Context): Long = sp(ctx).getLong(K_LOCK_START, 0L)
    fun lockUntil(ctx: Context): Long = sp(ctx).getLong(K_LOCK_UNTIL, 0L)
    internal fun setLock(ctx: Context, type: String, until: Long = 0L, startAt: Long = 0L) {
        sp(ctx).edit().putString(K_LOCK_TYPE, type).putLong(K_LOCK_UNTIL, until).putLong(K_LOCK_START, startAt).commit()
    }

    // ---- privacy
    fun retentionDays(ctx: Context): Int = sp(ctx).getInt(K_RETENTION, HistoryLogic.DEFAULT_RETENTION_DAYS)
    fun setRetentionDays(ctx: Context, d: Int) { sp(ctx).edit().putInt(K_RETENTION, d).apply() }
    fun purgeAtChallengeEnd(ctx: Context) = sp(ctx).getBoolean(K_PURGE_AT_END, false)
    fun setPurgeAtChallengeEnd(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean(K_PURGE_AT_END, v).apply() }
    fun purgedAtChallengeEnd(ctx: Context) = sp(ctx).getBoolean(K_PURGED_AT_END, false)
    fun setPurgedAtChallengeEnd(ctx: Context) { sp(ctx).edit().putBoolean(K_PURGED_AT_END, true).apply() }
}

/** Parent PIN: salted PBKDF2 hash, rate-limited tries and a short unlock session after a correct PIN. */
object Pin {
    private const val FILE = "pblock_pin"
    private const val K_HASH = "hash"
    private const val K_FAILS = "fails"
    private const val K_LAST_FAIL = "last_fail"
    private const val K_SESSION_E = "session_until_elapsed"
    private const val K_SESSION_B = "session_boot"
    const val SESSION_MS = 5 * 60_000L

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isSet(ctx: Context) = !sp(ctx).getString(K_HASH, null).isNullOrEmpty()

    /** Slow (PBKDF2): call off the main thread. */
    fun set(ctx: Context, pin: String) {
        require(PinHasher.isValidPin(pin))
        sp(ctx).edit().putString(K_HASH, PinHasher.hash(pin)).putInt(K_FAILS, 0).putLong(K_LAST_FAIL, 0L).commit()
    }

    fun clear(ctx: Context) { sp(ctx).edit().clear().commit() }

    fun waitMs(ctx: Context): Long {
        val p = sp(ctx)
        return PinThrottle.waitMs(p.getInt(K_FAILS, 0), p.getLong(K_LAST_FAIL, 0L), TrustedTime.now(ctx))
    }

    sealed interface Result {
        data object Ok : Result
        data class Wrong(val waitMs: Long) : Result
        data class TooSoon(val waitMs: Long) : Result
    }

    /** Slow (PBKDF2): call off the main thread. A correct PIN opens an unlock session. */
    @Synchronized
    fun check(ctx: Context, pin: String): Result {
        val wait = waitMs(ctx)
        if (wait > 0) return Result.TooSoon(wait)
        val p = sp(ctx)
        if (PinHasher.verify(pin, p.getString(K_HASH, null))) {
            p.edit().putInt(K_FAILS, 0).putLong(K_LAST_FAIL, 0L).commit()
            startSession(ctx)
            return Result.Ok
        }
        p.edit().putInt(K_FAILS, p.getInt(K_FAILS, 0) + 1).putLong(K_LAST_FAIL, TrustedTime.now(ctx)).commit()
        return Result.Wrong(waitMs(ctx))
    }

    private fun startSession(ctx: Context) {
        sp(ctx).edit().putLong(K_SESSION_E, SystemClock.elapsedRealtime() + SESSION_MS)
            .putInt(K_SESSION_B, TrustedTime.bootCount(ctx)).commit()
    }

    fun endSession(ctx: Context) { sp(ctx).edit().remove(K_SESSION_E).remove(K_SESSION_B).commit() }

    /** Remaining unlock-session time (elapsed-realtime based: the device clock cannot extend it). */
    fun sessionLeftMs(ctx: Context): Long {
        val p = sp(ctx)
        if (p.getInt(K_SESSION_B, -2) != TrustedTime.bootCount(ctx)) return 0L
        val left = p.getLong(K_SESSION_E, 0L) - SystemClock.elapsedRealtime()
        return if (left in 1..SESSION_MS) left else 0L
    }
}

object Lock {
    // ---- challenge (No Nut November preset or custom length)
    fun spec(ctx: Context): ChallengeSpec? = Prefs.challengeSpec(ctx)

    /**
     * Locked from the run's first day until trusted time confirms its end; device clock changes cannot end it.
     * Before the first day the run is armed (not yet locked).
     */
    fun challengeLocked(ctx: Context): Boolean {
        val s = spec(ctx) ?: return false
        return TimeModel.isLocked(Prefs.lockActivatedAt(ctx), TrustedTime.lowerBound(ctx), s.endAt, s.startAt, TrustedTime.now(ctx))
    }

    /** Started but waiting for its first day (it starts by itself). */
    fun challengeArmed(ctx: Context): Boolean {
        val s = spec(ctx) ?: return false
        return TimeModel.isArmed(Prefs.lockActivatedAt(ctx), s.startAt, TrustedTime.now(ctx))
    }

    fun isFinished(ctx: Context): Boolean {
        val s = spec(ctx) ?: return false
        return TimeModel.isFinished(Prefs.lockActivatedAt(ctx), TrustedTime.lowerBound(ctx), s.endAt)
    }

    /** The last run ended by trusted time. */
    fun challengeOver(ctx: Context): Boolean = isFinished(ctx)

    // ---- content filter
    /** Scheduled content-filter time lock waiting for its start (cancellable until then). */
    fun timeLockArmed(ctx: Context): Boolean = Prefs.isFilterMode(ctx) && Prefs.lockType(ctx) == Prefs.LOCK_TIME &&
        TimeModel.isTimeLockArmed(Prefs.lockStart(ctx), Prefs.lockUntil(ctx), TrustedTime.now(ctx))

    fun timeLocked(ctx: Context): Boolean = Prefs.isFilterMode(ctx) && Prefs.lockType(ctx) == Prefs.LOCK_TIME &&
        TimeModel.isLockedUntil(Prefs.lockUntil(ctx), TrustedTime.lowerBound(ctx), Prefs.lockStart(ctx), TrustedTime.now(ctx))

    fun pinConfigured(ctx: Context): Boolean = Prefs.isFilterMode(ctx) && Prefs.lockType(ctx) == Prefs.LOCK_PIN && Pin.isSet(ctx)

    fun pinLocked(ctx: Context): Boolean = pinConfigured(ctx) && Pin.sessionLeftMs(ctx) <= 0

    /**
     * Protections may not be loosened: the challenge is running, a time lock holds, or the parent PIN is set
     * and not currently unlocked. While true the settings guard bounces PBlock's Settings pages.
     */
    fun isLocked(ctx: Context): Boolean =
        if (Prefs.isFilterMode(ctx)) timeLocked(ctx) || pinLocked(ctx) else challengeLocked(ctx)

    /** Time-based locks also guard the clock (Date & time page, tamper log). */
    fun isTimeLocked(ctx: Context): Boolean = if (Prefs.isFilterMode(ctx)) timeLocked(ctx) else challengeLocked(ctx)

    /** The device clock says the lock is over but no trusted time has confirmed it yet (e.g. offline). */
    fun awaitingTrustedEnd(ctx: Context): Boolean = if (Prefs.isFilterMode(ctx)) {
        Prefs.lockType(ctx) == Prefs.LOCK_TIME &&
            TimeModel.awaitingTrustedUntil(Prefs.lockUntil(ctx), TrustedTime.lowerBound(ctx), TrustedTime.now(ctx), Prefs.lockStart(ctx))
    } else {
        val s = spec(ctx)
        s != null && TimeModel.awaitingTrustedEnd(Prefs.lockActivatedAt(ctx), TrustedTime.lowerBound(ctx), TrustedTime.now(ctx), s.endAt)
    }

    /**
     * Starts [spec] (armed until its first day if that is in the future). Refused while a run is locked or armed. The
     * previous run's badges are evaluated (archived) first, because its dates are overwritten.
     */
    fun activate(ctx: Context, spec: ChallengeSpec, now: Long = TrustedTime.now(ctx)): Boolean {
        if (!LockPolicy.canActivate(spec, now) || challengeLocked(ctx) || challengeArmed(ctx)) return false
        try { BadgeEngine.evaluate(ctx, force = true) } catch (_: Exception) {}
        Prefs.setMode(ctx, Prefs.MODE_CHALLENGE)
        Prefs.startChallenge(ctx, spec, now)
        Prefs.setVpnWanted(ctx, true)
        return true
    }

    /** Moves the end of the running (or armed) run later; never earlier. */
    fun extend(ctx: Context, newEndAt: Long): Boolean {
        val s = spec(ctx) ?: return false
        if (!challengeLocked(ctx) && !challengeArmed(ctx)) return false
        if (!ChallengeSpec.canExtend(s, newEndAt, TrustedTime.now(ctx))) return false
        Prefs.setLockEndAt(ctx, newEndAt)
        return true
    }

    /** Cancels a run that is still armed (before its first day). */
    fun cancelArmed(ctx: Context): Boolean {
        if (!challengeArmed(ctx)) return false
        Prefs.clearChallenge(ctx)
        return true
    }

    /** Honest self-report of a slip in the running challenge: the run's clean-challenge badges are not awarded. */
    fun reportSlip(ctx: Context): Boolean {
        if (!challengeLocked(ctx)) return false
        Prefs.setSelfReportedSlip(ctx)
        return true
    }

    /** Starts a content-filter time lock until [until] (armed until [startAt] if [startAt] is in the future). */
    fun activateTimeLock(ctx: Context, until: Long, startAt: Long = 0L): Boolean {
        val now = TrustedTime.now(ctx)
        if (isLocked(ctx) || timeLockArmed(ctx) || until <= now) return false
        if (startAt > 0L && until <= startAt) return false
        val savedStart = if (startAt > now) startAt else 0L
        Prefs.setLock(ctx, Prefs.LOCK_TIME, until, savedStart)
        Prefs.setVpnWanted(ctx, true)
        return true
    }

    /** Cancels a scheduled content-filter time lock that is still armed (before its start). */
    fun cancelArmedTimeLock(ctx: Context): Boolean {
        if (!timeLockArmed(ctx)) return false
        Prefs.setLock(ctx, Prefs.LOCK_NONE)
        return true
    }

    /** Parent PIN lock; the PIN must already be stored with [Pin.set]. */
    fun activatePinLock(ctx: Context) {
        Prefs.setLock(ctx, Prefs.LOCK_PIN)
        Prefs.setVpnWanted(ctx, true)
        Pin.endSession(ctx)
    }

    /** Removes the filter lock (only when not locked, i.e. after the PIN was entered or the time is up). */
    fun removeFilterLock(ctx: Context): Boolean {
        if (isLocked(ctx)) return false
        Prefs.setLock(ctx, Prefs.LOCK_NONE)
        Pin.clear(ctx)
        BadgeStore.resetSupervision(ctx) // removing the PIN lock ends the supervision streak
        return true
    }

    /** Switching mode drops nothing that is locked. */
    fun canSwitchMode(ctx: Context): Boolean = !challengeLocked(ctx) && !challengeArmed(ctx) && !timeLocked(ctx) && !timeLockArmed(ctx) && !pinLocked(ctx)
}

/** Which apps the app blocker closes, per mode. */
object AppRules {
    /** Package -> display name of the app to block, or null. */
    fun blockedLabel(ctx: Context, pkg: String): String? {
        if (AppSafety.neverBlock(pkg, defaultDialer(ctx))) return null
        if (!Prefs.isFilterMode(ctx)) {
            BlockerAccessibilityService.BLOCKED_APPS[pkg]?.let { return it }
            if (!Prefs.challengeUsesFilterLists(ctx)) return null
        }
        if (!Prefs.appBlockingEnabled(ctx)) return null
        if (pkg !in (Prefs.blockedApps(ctx) ?: return null)) return null
        return BlockerAccessibilityService.BLOCKED_APPS[pkg] ?: labelOf(ctx, pkg)
    }

    @Volatile private var dialer: Pair<Long, String?>? = null

    /** The default phone app (cached for a minute; it is checked on every window change). */
    fun defaultDialer(ctx: Context): String? {
        val now = SystemClock.elapsedRealtime()
        dialer?.let { (at, pkg) -> if (now - at < 60_000) return pkg }
        val pkg = try {
            (ctx.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager)?.defaultDialerPackage
        } catch (_: Exception) { null }
        dialer = now to pkg
        return pkg
    }

    private val labels = HashMap<String, String>()

    fun labelOf(ctx: Context, pkg: String): String = synchronized(labels) {
        labels.getOrPut(pkg) {
            try {
                val pm = ctx.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                pkg
            }
        }
    }
}
