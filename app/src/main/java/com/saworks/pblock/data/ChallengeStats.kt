package com.saworks.pblock.data

import android.content.Context
import com.saworks.pblock.core.CalendarLogic
import com.saworks.pblock.core.DayCount
import com.saworks.pblock.core.Events
import com.saworks.pblock.core.HistoryLogic
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Challenge history (live log + counters of deleted entries) and the Hard moment statistics. */
object ChallengeStats {
    data class Summary(val streak: Int, val daysRemaining: Int, val hardMoments: Int)

    /** Zone of the calendar days: the run's zone, the device zone without a run. */
    fun zone(ctx: Context): ZoneId = Prefs.challengeSpec(ctx)?.zone ?: ZoneId.systemDefault()

    /** Events count for the run from its first day (or from the start time, if that is later). 0 = no run. */
    fun countFrom(ctx: Context): Long {
        val activatedAt = Prefs.lockActivatedAt(ctx)
        if (activatedAt <= 0) return 0L
        val spec = Prefs.challengeSpec(ctx) ?: return activatedAt
        return maxOf(activatedAt, spec.startAt)
    }

    /** Per-day counts since the challenge start. */
    fun dayCounts(ctx: Context, all: List<AttemptLog.Attempt> = AttemptLog.readAll(ctx)): Map<LocalDate, DayCount> {
        val from = countFrom(ctx)
        if (from <= 0) return emptyMap()
        val live = HistoryLogic.summarize(all.map { HistoryLogic.Event(it.time, it.kind) }, zone(ctx), from)
        return HistoryLogic.merge(AttemptLog.readSummary(ctx), live)
    }

    fun summary(ctx: Context): Summary {
        val spec = Prefs.challengeSpec(ctx)
        val zone = spec?.zone ?: ZoneId.systemDefault()
        val today: LocalDate = Instant.ofEpochMilli(TrustedTime.now(ctx)).atZone(zone).toLocalDate()
        val all = AttemptLog.readAll(ctx)
        val hard = all.count { it.kind == Events.HARD_MOMENT } + AttemptLog.readSummary(ctx).values.sumOf { it.hard }
        if (spec == null) return Summary(0, 0, hard)
        val counts = dayCounts(ctx, all)
        val per = counts.mapValues { it.value.attempts }.filterValues { it > 0 }
        val warn = counts.mapValues { it.value.warnings }.filterValues { it > 0 }
        val ch = spec.toChallenge()
        val cells = ch.months.flatMap { CalendarLogic.buildMonth(it, spec.firstDay, today, per, warn, spec.lastDay) }
        return Summary(CalendarLogic.currentStreak(cells, today), CalendarLogic.daysRemaining(today, ch), hard)
    }
}

/** Applies the history retention settings (throttled; called from the monitor and app start). */
object HistoryRetention {
    @Volatile private var lastRun = 0L

    fun apply(ctx: Context, force: Boolean = false) {
        val el = android.os.SystemClock.elapsedRealtime()
        if (!force && lastRun != 0L && el - lastRun < 30 * 60_000L) return
        lastRun = el
        // Badges first: they read the log before any clean-up (the kept day counts would do, but this is cheaper).
        try { BadgeEngine.evaluate(ctx, force = true) } catch (_: Exception) {}
        val now = TrustedTime.now(ctx)
        AttemptLog.purge(ctx, HistoryLogic.cutoff(now, Prefs.retentionDays(ctx)))
        if (Prefs.purgeAtChallengeEnd(ctx) && !Prefs.purgedAtChallengeEnd(ctx) && Lock.isFinished(ctx)) {
            AttemptLog.purge(ctx, null, all = true)
            Prefs.setPurgedAtChallengeEnd(ctx)
        }
    }
}
