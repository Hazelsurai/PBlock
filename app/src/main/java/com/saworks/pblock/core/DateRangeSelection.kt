package com.saworks.pblock.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure booking-style two-tap date-range state machine (unit-tested).
 *
 * Interaction rules (same as Booking.com / Airbnb / Google Flights):
 * - Tap when empty or when a complete range is already selected -> start a fresh range (start = day, end = null).
 * - Tap when only start is set:
 *   - day < start -> move start to day (end stays null).
 *   - day >= start and within [maxSpanDays] -> complete the range (end = day).
 *   - day beyond [maxSpanDays] -> ignored (disabled in the calendar).
 * - Taps outside [[minDate], [maxDate]] are ignored.
 */
data class DateRangeSelection(
    val start: LocalDate? = null,
    val end: LocalDate? = null,
) {
    val isComplete: Boolean get() = start != null && end != null

    /** Inclusive number of calendar days in a completed range, or 0 if incomplete. */
    val days: Int get() = if (start != null && end != null) {
        (ChronoUnit.DAYS.between(start, end) + 1).toInt()
    } else {
        0
    }

    /** True if [day] can be tapped right now given [minDate], [maxDate] and [maxSpanDays]. */
    fun isSelectable(day: LocalDate, minDate: LocalDate, maxDate: LocalDate, maxSpanDays: Int): Boolean {
        if (day.isBefore(minDate) || day.isAfter(maxDate)) return false
        if (start != null && end == null && maxSpanDays > 0 && !day.isBefore(start)) {
            val span = ChronoUnit.DAYS.between(start, day) + 1
            if (span > maxSpanDays) return false
        }
        return true
    }

    /** Returns the updated selection after tapping [day]. */
    fun tap(day: LocalDate, minDate: LocalDate, maxDate: LocalDate, maxSpanDays: Int): DateRangeSelection {
        if (!isSelectable(day, minDate, maxDate, maxSpanDays)) return this
        if (start == null || end != null) return DateRangeSelection(start = day, end = null)
        if (day.isBefore(start)) return DateRangeSelection(start = day, end = null)
        return DateRangeSelection(start = start, end = day)
    }

    /** True if [day] lies strictly between [start] and [end]. */
    fun isBetween(day: LocalDate): Boolean =
        start != null && end != null && day.isAfter(start) && day.isBefore(end)
}
