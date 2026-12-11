package com.saworks.pblock.core

import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/** A challenge period: [start]..[endInclusive] (whole days) in [zone]. */
data class Challenge(val start: LocalDate, val endInclusive: LocalDate, val zone: ZoneId) {
    init { require(!endInclusive.isBefore(start)) }

    /** Exclusive end: midnight after the last day. */
    val end: ZonedDateTime get() = endInclusive.plusDays(1).atStartOfDay(zone)
    val endMillis: Long get() = end.toInstant().toEpochMilli()

    /** Calendar months the challenge spans, in order. */
    val months: List<YearMonth>
        get() {
            val out = ArrayList<YearMonth>()
            var ym = YearMonth.from(start)
            val last = YearMonth.from(endInclusive)
            while (!ym.isAfter(last)) { out += ym; ym = ym.plusMonths(1) }
            return out
        }
}

/**
 * Challenge lock rules. Since 0.6.0 every run has its own start and end ([ChallengeSpec]); the built-in
 * No Nut November 2026 period below is only kept for runs started by 0.5.3 and earlier.
 */
object LockPolicy {
    val ZONE: ZoneId = ZoneId.of("Europe/Budapest")

    /** No Nut November 2026, the fixed period of 0.5.3 and earlier (legacy runs only). */
    val CHALLENGE = Challenge(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), ZONE)

    /** Exclusive end of the legacy period: the lock held through 2026-11-30 23:59:59 Budapest time. */
    val LOCK_END: ZonedDateTime = CHALLENGE.end
    val LOCK_END_MILLIS: Long = CHALLENGE.endMillis
    val LEGACY_NNN_2026_END: Long = LOCK_END_MILLIS

    fun isLocked(activatedAtMillis: Long, nowMillis: Long, endMillis: Long = LOCK_END_MILLIS): Boolean =
        activatedAtMillis > 0 && nowMillis < endMillis

    /** Legacy check against the fixed 2026 period. */
    fun canActivate(nowMillis: Long): Boolean = nowMillis < LOCK_END_MILLIS

    /** A new run can start if it has not ended yet and its length is within the limits. */
    fun canActivate(spec: ChallengeSpec, nowMillis: Long): Boolean =
        spec.endAt > nowMillis && spec.days in ChallengeSpec.MIN_DAYS..ChallengeSpec.MAX_DAYS

    fun isFinished(activatedAtMillis: Long, nowMillis: Long, endMillis: Long = LOCK_END_MILLIS): Boolean =
        activatedAtMillis > 0 && nowMillis >= endMillis

    fun remaining(nowMillis: Long, endMillis: Long = LOCK_END_MILLIS): Duration =
        Duration.ofMillis((endMillis - nowMillis).coerceAtLeast(0))
}
