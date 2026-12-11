package com.saworks.pblock.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Usage-based badges. Pure Kotlin, unit-tested. Badges are only ever added, never revoked.
 *
 * IDs:
 *  - nnn:<year>:w1|w2|w3|full   No Nut November, calendar weeks Nov 1–7, 8–14, 15–21 and the whole month (Nov 1–30)
 *  - custom:<year>:done|w1|w2|m1|m3   a completed custom challenge (any length), and by length (7/14/30/90 days)
 *  - sup:3|7|14|30   days in a row under parent-PIN protection
 *  - hm:1|5|10|25   completed Hard moment / Relaxation breathing sessions
 */
object BadgeRules {
    /** One warning day (bug, outage) is forgiven over a whole challenge run. */
    const val MAX_FORGIVEN_WARN_DAYS = 1

    val NNN_TIERS = listOf("w1", "w2", "w3", "full")
    /** Last day of month (November) of each NNN tier. */
    private val NNN_TIER_LAST_DAY = mapOf("w1" to 7, "w2" to 14, "w3" to 21, "full" to 30)

    val CUSTOM_LENGTH_TIERS = linkedMapOf("w1" to 7, "w2" to 14, "m1" to 30, "m3" to 90)
    val SUPERVISION_TIERS = listOf(3, 7, 14, 30)
    val HARD_MOMENT_TIERS = listOf(1, 5, 10, 25)

    const val CAT_NNN = "nnn"
    const val CAT_CUSTOM = "custom"
    const val CAT_SUP = "sup"
    const val CAT_HM = "hm"

    fun nnnId(year: Int, tier: String) = "nnn:$year:$tier"
    fun customId(year: Int, tier: String) = "custom:$year:$tier"
    fun supId(days: Int) = "sup:$days"
    fun hmId(n: Int) = "hm:$n"

    data class ParsedId(val category: String, val year: Int?, val tier: String)

    fun parse(id: String): ParsedId? {
        val p = id.split(':')
        return when {
            p.size == 3 && (p[0] == CAT_NNN || p[0] == CAT_CUSTOM) -> p[1].toIntOrNull()?.let { ParsedId(p[0], it, p[2]) }
            p.size == 2 && (p[0] == CAT_SUP || p[0] == CAT_HM) -> ParsedId(p[0], null, p[1])
            else -> null
        }
    }

    /** What a challenge run looked like, as far as the badges care. */
    data class Run(
        val kind: ChallengeKind,
        val firstDay: LocalDate,
        val lastDay: LocalDate,
        /** Days with a WARN mark (protections down, safe mode, clock change). */
        val warnDays: Set<LocalDate>,
        /** The user honestly reported a slip during this run. */
        val selfReportedSlip: Boolean,
    )

    /**
     * NNN tiers earned so far. [lastCompleteDay] is the last day that trusted time says is fully over (null: none).
     * Requires an on-time NNN run (kind NNN), no self-reported slip, at most one warning day up to the tier's end.
     * Blocked attempts never count against it.
     */
    fun nnnBadges(run: Run, lastCompleteDay: LocalDate?): List<String> {
        if (run.kind != ChallengeKind.NNN || run.selfReportedSlip || lastCompleteDay == null) return emptyList()
        val year = run.firstDay.year
        val nov1 = LocalDate.of(year, 11, 1)
        if (run.firstDay.isAfter(nov1)) return emptyList() // late start: no NNN badges
        val out = ArrayList<String>()
        for (tier in NNN_TIERS) {
            val tierEnd = LocalDate.of(year, 11, NNN_TIER_LAST_DAY.getValue(tier))
            if (lastCompleteDay.isBefore(tierEnd)) break
            if (run.lastDay.isBefore(tierEnd)) break
            if (warnDays(run.warnDays, nov1, tierEnd) > MAX_FORGIVEN_WARN_DAYS) break
            out += nnnId(year, tier)
        }
        return out
    }

    /**
     * Custom challenge badges, only once the run is over by trusted time ([finished]): completion plus the length tiers
     * it reaches. Year = the year of the last day. At most one warning day, no self-reported slip.
     */
    fun customBadges(run: Run, finished: Boolean): List<String> {
        if (run.kind != ChallengeKind.CUSTOM || !finished || run.selfReportedSlip) return emptyList()
        if (warnDays(run.warnDays, run.firstDay, run.lastDay) > MAX_FORGIVEN_WARN_DAYS) return emptyList()
        val year = run.lastDay.year
        val days = ChronoUnit.DAYS.between(run.firstDay, run.lastDay) + 1
        val out = arrayListOf(customId(year, "done"))
        CUSTOM_LENGTH_TIERS.forEach { (tier, min) -> if (days >= min) out += customId(year, tier) }
        return out
    }

    fun supervisionBadges(streakDays: Int): List<String> = SUPERVISION_TIERS.filter { streakDays >= it }.map { supId(it) }

    fun hardMomentBadges(completedSessions: Int): List<String> = HARD_MOMENT_TIERS.filter { completedSessions >= it }.map { hmId(it) }

    /** The next tier to reach, or null when all are done. */
    fun nextSupervisionGoal(streakDays: Int): Int? = SUPERVISION_TIERS.firstOrNull { it > streakDays }
    fun nextHardMomentGoal(completed: Int): Int? = HARD_MOMENT_TIERS.firstOrNull { it > completed }

    private fun warnDays(days: Set<LocalDate>, from: LocalDate, to: LocalDate) = days.count { !it.isBefore(from) && !it.isAfter(to) }
}

/**
 * Parental supervision streak: days in a row on a device in content-filter mode with a parent PIN. Blocked attempts and
 * parent PIN unlocks never break it; protections down, safe mode or a clock change (warning events), removing the PIN
 * lock or switching mode do. Pure Kotlin, unit-tested.
 */
object Supervision {
    private const val DAY_MS = 24 * 60 * 60_000L

    /**
     * The new streak start. [prevSince] = 0 when no streak runs. Not supervised: 0. A warning after the streak start
     * restarts the streak from the last warning.
     */
    fun streakSince(prevSince: Long, supervised: Boolean, now: Long, warningTimes: List<Long>): Long {
        if (!supervised || now <= 0) return 0L
        var since = if (prevSince <= 0 || prevSince > now) now else prevSince
        warningTimes.filter { it in since..now }.maxOrNull()?.let { since = it }
        return since
    }

    /** Whole days of protection since [since] (by trusted time [lowerBound]). */
    fun streakDays(since: Long, lowerBound: Long): Int =
        if (since <= 0 || lowerBound <= since) 0 else ((lowerBound - since) / DAY_MS).toInt()
}

/** Hard moment sessions: a session only counts when all breathing rounds were done. No cooldown. */
object HardMomentBadges {
    fun isCompleted(elapsedMs: Long): Boolean = elapsedMs >= BoxBreathing.TOTAL_MS
}
