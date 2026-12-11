package com.saworks.pblock.data

import android.content.Context
import android.content.SharedPreferences
import com.saworks.pblock.BuildConfig
import com.saworks.pblock.core.BadgeRules
import com.saworks.pblock.core.Events
import com.saworks.pblock.core.Supervision
import java.time.Instant

/**
 * Earned badges, in their own preferences file: never touched by the log retention, "delete log", the purge at the
 * challenge end or removing the PIN. Badges are only added (idempotent), never revoked. Debug builds use a separate
 * file so testing cannot pollute real badges. Stays on this device only (no cloud, no export).
 */
object BadgeStore {
    private val FILE = if (BuildConfig.DEBUG) "pblock_badges_debug" else "pblock_badges"
    private const val P_BADGE = "b:"
    private const val P_SEEN = "s:"
    private const val K_HM = "hm_completed"
    private const val K_SUP_SINCE = "sup_since"

    private fun sp(ctx: Context): SharedPreferences = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Badge id -> time earned. */
    fun earned(ctx: Context): Map<String, Long> =
        sp(ctx).all.filterKeys { it.startsWith(P_BADGE) }.mapNotNull { (k, v) -> (v as? Long)?.let { k.removePrefix(P_BADGE) to it } }.toMap()

    fun has(ctx: Context, id: String) = sp(ctx).contains(P_BADGE + id)

    /** Adds the badges not yet earned; returns the new ones. */
    @Synchronized
    fun award(ctx: Context, ids: Collection<String>, now: Long): List<String> {
        val p = sp(ctx)
        val fresh = ids.distinct().filter { BadgeRules.parse(it) != null && !p.contains(P_BADGE + it) }
        if (fresh.isEmpty()) return emptyList()
        val e = p.edit()
        fresh.forEach { e.putLong(P_BADGE + it, now) }
        e.commit()
        return fresh
    }

    /** Earned badges the user has not been congratulated for yet. */
    fun unseen(ctx: Context): List<String> {
        val all = sp(ctx).all
        return all.keys.filter { it.startsWith(P_BADGE) }.map { it.removePrefix(P_BADGE) }.filter { (P_SEEN + it) !in all }.sorted()
    }

    @Synchronized
    fun markSeen(ctx: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val e = sp(ctx).edit()
        ids.forEach { e.putBoolean(P_SEEN + it, true) }
        e.commit()
    }

    fun hmCompleted(ctx: Context): Int = sp(ctx).getInt(K_HM, 0)

    /** One more fully completed breathing session (no cooldown). */
    @Synchronized
    fun addHmCompleted(ctx: Context): Int {
        val n = hmCompleted(ctx) + 1
        sp(ctx).edit().putInt(K_HM, n).commit()
        return n
    }

    fun supSince(ctx: Context): Long = sp(ctx).getLong(K_SUP_SINCE, 0L)

    @Synchronized
    fun setSupSince(ctx: Context, v: Long) {
        if (supSince(ctx) != v) sp(ctx).edit().putLong(K_SUP_SINCE, v).commit()
    }

    /** Removing the PIN lock or switching mode breaks the supervision streak (earned badges stay). */
    fun resetSupervision(ctx: Context) = setSupSince(ctx, 0L)
}

/**
 * Evaluates [BadgeRules] against the current state. Called from the protection monitor (throttled), app start /
 * main screen resume, before the history retention, before a new challenge overwrites the previous run, and when a
 * Hard moment session is completed. The first run on 0.6.0 also awards the year-bound badges of the 2026 run
 * (retroactive), from the kept per-day counts.
 */
object BadgeEngine {
    private const val THROTTLE_MS = 10 * 60_000L
    @Volatile private var lastRun = 0L

    @Synchronized
    fun evaluate(ctx: Context, force: Boolean = false): List<String> {
        val el = android.os.SystemClock.elapsedRealtime()
        if (!force && lastRun != 0L && el - lastRun < THROTTLE_MS) return emptyList()
        lastRun = el
        val app = ctx.applicationContext
        val now = TrustedTime.now(app)
        val lb = TrustedTime.lowerBound(app)
        val ids = ArrayList<String>()

        val spec = Prefs.challengeSpec(app)
        if (spec != null && lb > 0) {
            val warnDays = ChallengeStats.dayCounts(app).filterValues { it.warnings > 0 }.keys
            val run = BadgeRules.Run(spec.kind, spec.firstDay, spec.lastDay, warnDays, Prefs.selfReportedSlip(app))
            val lastComplete = Instant.ofEpochMilli(lb).atZone(spec.zone).toLocalDate().minusDays(1)
            ids += BadgeRules.nnnBadges(run, lastComplete)
            ids += BadgeRules.customBadges(run, finished = lb >= spec.endAt)
        }

        val supervised = Prefs.isFilterMode(app) && Lock.pinConfigured(app)
        val warnings = if (supervised) AttemptLog.readAll(app).filter { Events.isWarning(it.kind) }.map { it.time } else emptyList()
        val since = Supervision.streakSince(BadgeStore.supSince(app), supervised, now, warnings)
        BadgeStore.setSupSince(app, since)
        ids += BadgeRules.supervisionBadges(Supervision.streakDays(since, lb))

        ids += BadgeRules.hardMomentBadges(BadgeStore.hmCompleted(app))
        return BadgeStore.award(app, ids, now)
    }

    /** A Hard moment / Relaxation session ran through all rounds. */
    fun onHardMomentCompleted(ctx: Context): List<String> {
        val n = BadgeStore.addHmCompleted(ctx)
        return BadgeStore.award(ctx, BadgeRules.hardMomentBadges(n), TrustedTime.now(ctx))
    }

    /** Current supervision streak in days (for the main screen). */
    fun supervisionDays(ctx: Context): Int = Supervision.streakDays(BadgeStore.supSince(ctx), TrustedTime.lowerBound(ctx))
}
