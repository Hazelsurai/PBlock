package com.saworks.pblock.core

import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Kind of a challenge run: the yearly No Nut November preset or a custom (any length) abstinence challenge. */
enum class ChallengeKind(val id: String) {
    NNN("nnn"),
    CUSTOM("custom");

    companion object {
        fun of(id: String?): ChallengeKind = entries.firstOrNull { it.id == id } ?: CUSTOM
    }
}

/**
 * One challenge run: [startAt] is the inclusive start (00:00 of the first day in [zone]), [endAt] the exclusive end
 * (00:00 after the last day in [zone]). Before [startAt] a started challenge is "armed": it waits and starts by itself.
 * Pure Kotlin, unit-tested.
 */
data class ChallengeSpec(val startAt: Long, val endAt: Long, val kind: ChallengeKind, val zone: ZoneId) {
    init { require(endAt > startAt) }

    val firstDay: LocalDate get() = Instant.ofEpochMilli(startAt).atZone(zone).toLocalDate()

    /** Last (inclusive) calendar day. */
    val lastDay: LocalDate get() = Instant.ofEpochMilli(endAt - 1).atZone(zone).toLocalDate()

    /** Length in calendar days. */
    val days: Int get() = (ChronoUnit.DAYS.between(firstDay, lastDay) + 1).toInt()

    fun toChallenge(): Challenge = Challenge(firstDay, lastDay, zone)

    /** Waiting for its start: started (activated) but [now] is before [startAt]. */
    fun isArmed(activatedAt: Long, now: Long): Boolean = activatedAt > 0 && now < startAt

    companion object {
        const val MIN_DAYS = 1
        const val MAX_DAYS = 365
        /** Length of the NNN window (November). */
        const val NNN_DAYS = 30
        /** The NNN preset can be chosen from this day every year (it waits armed until November 1). */
        val NNN_OPEN_FROM: MonthDay = MonthDay.of(10, 25)
        val LEGACY_ZONE: ZoneId = ZoneId.of("Europe/Budapest")

        fun startOf(day: LocalDate, zone: ZoneId): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

        /** Whole calendar days [from]..[toInclusive] in [zone]. */
        fun custom(from: LocalDate, toInclusive: LocalDate, zone: ZoneId): ChallengeSpec =
            ChallengeSpec(startOf(from, zone), startOf(toInclusive.plusDays(1), zone), ChallengeKind.CUSTOM, zone)

        enum class RangeCheck { OK, START_IN_PAST, END_BEFORE_START, TOO_LONG }

        /** Validates a picked from–to range (inclusive) against [today]. */
        fun checkRange(from: LocalDate, toInclusive: LocalDate, today: LocalDate): RangeCheck {
            if (from.isBefore(today)) return RangeCheck.START_IN_PAST
            if (toInclusive.isBefore(from)) return RangeCheck.END_BEFORE_START
            val days = ChronoUnit.DAYS.between(from, toInclusive) + 1
            if (days > MAX_DAYS) return RangeCheck.TOO_LONG
            return RangeCheck.OK
        }

        /** The NNN preset is offered from October 25 to November 30 every year. */
        fun nnnAvailable(today: LocalDate): Boolean {
            val open = NNN_OPEN_FROM.atYear(today.year)
            val close = LocalDate.of(today.year, 11, 30)
            return !today.isBefore(open) && !today.isAfter(close)
        }

        /**
         * The NNN preset for [today]. Started on or before November 1: a real NNN run (armed until November 1 00:00,
         * ends December 1 00:00). Started later: there are no late NNN starters, so it becomes a standard 30-day
         * abstinence challenge from today, pushed into December by the missed days (kind CUSTOM, no NNN badges).
         */
        fun nnn(today: LocalDate, zone: ZoneId): ChallengeSpec {
            val nov1 = LocalDate.of(today.year, 11, 1)
            if (!today.isAfter(nov1)) {
                return ChallengeSpec(startOf(nov1, zone), startOf(nov1.plusDays(NNN_DAYS.toLong()), zone), ChallengeKind.NNN, zone)
            }
            val missed = ChronoUnit.DAYS.between(nov1, today)
            val end = nov1.plusDays(NNN_DAYS + missed)
            return ChallengeSpec(startOf(today, zone), startOf(end, zone), ChallengeKind.CUSTOM, zone)
        }

        /** Calendar days missed from November when the NNN preset is started on [today] (0 on time). */
        fun nnnMissedDays(today: LocalDate): Int =
            ChronoUnit.DAYS.between(LocalDate.of(today.year, 11, 1), today).toInt().coerceAtLeast(0)

        /** The No Nut November 2026 run started by 0.5.3 and earlier. */
        fun legacyNnn2026(endAt: Long = LockPolicy.LEGACY_NNN_2026_END): ChallengeSpec =
            ChallengeSpec(startOf(LocalDate.of(2026, 11, 1), LEGACY_ZONE), endAt, ChallengeKind.NNN, LEGACY_ZONE)

        /**
         * A running (or armed) challenge may only be extended: the new exclusive end must be later than the current
         * one, and the whole run stays within [MAX_DAYS]. Never shortened.
         */
        fun canExtend(current: ChallengeSpec, newEndAt: Long, now: Long): Boolean {
            if (newEndAt <= current.endAt || newEndAt <= now) return false
            val newLast = Instant.ofEpochMilli(newEndAt - 1).atZone(current.zone).toLocalDate()
            return ChronoUnit.DAYS.between(current.firstDay, newLast) + 1 <= MAX_DAYS
        }

        /** [current] extended to end after [newLastDay] (inclusive) in its zone. */
        fun extendedTo(current: ChallengeSpec, newLastDay: LocalDate): ChallengeSpec =
            current.copy(endAt = startOf(newLastDay.plusDays(1), current.zone))
    }
}

/**
 * Upgrade of a challenge started by 0.5.3 or earlier (pure part of Prefs.migrate, unit-tested). Returns the run to store,
 * or null when nothing has to change (no run, or already migrated). Idempotent: a migrated run has a start.
 */
object LegacyMigration {
    fun plan(lockActivatedAt: Long, savedEnd: Long, hasStart: Boolean): ChallengeSpec? {
        if (lockActivatedAt <= 0 || hasStart) return null
        val end = savedEnd.takeIf { it > 0 } ?: LockPolicy.LEGACY_NNN_2026_END
        return ChallengeSpec.legacyNnn2026(end)
    }
}
