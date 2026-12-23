package com.saworks.pblock.ui

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.saworks.pblock.R
import com.saworks.pblock.core.DateRangeSelection
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Reusable booking-style From -> To date-range picker dialog (with optional start/end time pickers
 * for scheduled content-filter time locks).
 */
object RangePickerDialog {

    /**
     * Picks a whole-day inclusive range [[from], [to]] (used for custom challenges).
     * Starts with an empty selection so picking a future start date (e.g. Dec 31) is effortless.
     */
    fun showDateRange(
        ctx: Context,
        titleRes: Int,
        today: LocalDate,
        maxSpanDays: Int,
        onPicked: (from: LocalDate, to: LocalDate) -> Unit,
    ) {
        showInternal(
            ctx = ctx,
            titleRes = titleRes,
            today = today,
            nowMillis = System.currentTimeMillis(),
            zone = ZoneId.systemDefault(),
            maxSpanDays = maxSpanDays,
            withTime = false,
            onDatePicked = onPicked,
            onDateTimePicked = null,
        )
    }

    /**
     * Picks a start and end date + time for a content-filter time lock.
     * [startAt] is 0L when starting immediately ("Now"), or epoch millis in the future when scheduled.
     */
    fun showTimeLockRange(
        ctx: Context,
        titleRes: Int,
        today: LocalDate,
        nowMillis: Long,
        zone: ZoneId,
        maxSpanDays: Int,
        onPicked: (startAt: Long, until: Long) -> Unit,
    ) {
        showInternal(
            ctx = ctx,
            titleRes = titleRes,
            today = today,
            nowMillis = nowMillis,
            zone = zone,
            maxSpanDays = maxSpanDays,
            withTime = true,
            onDatePicked = null,
            onDateTimePicked = onPicked,
        )
    }

    private fun showInternal(
        ctx: Context,
        titleRes: Int,
        today: LocalDate,
        nowMillis: Long,
        zone: ZoneId,
        maxSpanDays: Int,
        withTime: Boolean,
        onDatePicked: ((LocalDate, LocalDate) -> Unit)?,
        onDateTimePicked: ((Long, Long) -> Unit)?,
    ) {
        val view = LayoutInflater.from(ctx).inflate(R.layout.dialog_range_picker, null)
        val cardFrom = view.findViewById<MaterialCardView>(R.id.cardFrom)
        val cardTo = view.findViewById<MaterialCardView>(R.id.cardTo)
        val tvFrom = view.findViewById<TextView>(R.id.tvFromDate)
        val tvTo = view.findViewById<TextView>(R.id.tvToDate)
        val tvSummary = view.findViewById<TextView>(R.id.tvRangeSummary)
        val btnPrev = view.findViewById<MaterialButton>(R.id.btnPrevMonth)
        val btnNext = view.findViewById<MaterialButton>(R.id.btnNextMonth)
        val tvMonth = view.findViewById<TextView>(R.id.tvMonthTitle)
        val cal = view.findViewById<RangeCalendarView>(R.id.rangeCalendar)
        val rowTime = view.findViewById<View>(R.id.rowTimePickers)
        val btnStartTime = view.findViewById<MaterialButton>(R.id.btnStartTime)
        val btnEndTime = view.findViewById<MaterialButton>(R.id.btnEndTime)

        val dateFmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault())
        val timeFmt = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a", Locale.getDefault())

        val colorPrimary = ContextCompat.getColor(ctx, R.color.pb_primary)
        val colorOutline = ContextCompat.getColor(ctx, R.color.pb_outline_variant)

        cal.today = today
        cal.minDate = today
        cal.maxDate = today.plusYears(2)
        cal.maxSpanDays = maxSpanDays
        cal.displayedMonth = YearMonth.from(today)
        cal.selection = DateRangeSelection()

        val nowLocal = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalTime()
        var startImmediate = true
        var startTime = LocalTime.MIDNIGHT
        var endTime = LocalTime.of(23, 59)
        var userPickedStartTime = false
        var userPickedEndTime = false

        rowTime.isVisible = withTime

        var positiveBtn: View? = null

        fun syncMonthHeader() {
            val raw = cal.displayedMonth.atDay(1).format(monthFmt)
            tvMonth.text = raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            btnPrev.isEnabled = cal.canGoPrev()
            btnNext.isEnabled = cal.canGoNext()
        }

        fun syncTimeButtons() {
            if (!withTime) return
            val sLabel = if (startImmediate) ctx.getString(R.string.range_time_now) else startTime.format(timeFmt)
            btnStartTime.text = ctx.getString(R.string.range_time_start, sLabel)
            btnEndTime.text = ctx.getString(R.string.range_time_end, endTime.format(timeFmt))
        }

        fun syncSummary() {
            val sel = cal.selection
            tvFrom.text = sel.start?.format(dateFmt) ?: "—"
            tvTo.text = sel.end?.format(dateFmt) ?: "—"

            val awaitingStart = sel.start == null || sel.isComplete
            cardFrom.strokeColor = if (awaitingStart) colorPrimary else colorOutline
            cardTo.strokeColor = if (!awaitingStart) colorPrimary else colorOutline

            tvSummary.text = when {
                sel.start == null -> ctx.getString(R.string.range_hint_start)
                sel.end == null -> ctx.getString(R.string.range_hint_end)
                else -> {
                    val daysText = ctx.resources.getQuantityString(R.plurals.range_days, sel.days, sel.days)
                    if (sel.start.isAfter(today)) {
                        ctx.getString(R.string.range_starts_later, sel.start.format(dateFmt), daysText)
                    } else {
                        daysText
                    }
                }
            }
            positiveBtn?.isEnabled = sel.isComplete
            syncTimeButtons()
        }

        cal.onSelectionChanged = { sel ->
            if (withTime && sel.start != null) {
                if (!userPickedStartTime) {
                    if (sel.start.isAfter(today)) {
                        startImmediate = false
                        startTime = LocalTime.MIDNIGHT
                    } else {
                        startImmediate = true
                    }
                } else if (sel.start.isAfter(today)) {
                    startImmediate = false
                }
                if (!userPickedEndTime && sel.end != null) {
                    endTime = if (sel.start == today && sel.end == today) {
                        val plus1h = nowLocal.plusHours(1)
                        if (plus1h.isBefore(nowLocal)) LocalTime.of(23, 59) else plus1h.withSecond(0).withNano(0)
                    } else {
                        LocalTime.of(23, 59)
                    }
                }
            }
            syncSummary()
        }

        btnPrev.setOnClickListener {
            if (cal.canGoPrev()) {
                cal.displayedMonth = cal.displayedMonth.minusMonths(1)
                syncMonthHeader()
            }
        }
        btnNext.setOnClickListener {
            if (cal.canGoNext()) {
                cal.displayedMonth = cal.displayedMonth.plusMonths(1)
                syncMonthHeader()
            }
        }

        btnStartTime.setOnClickListener {
            val init = if (startImmediate) nowLocal else startTime
            TimePickerDialog(
                ctx,
                { _, h, m ->
                    startTime = LocalTime.of(h, m)
                    startImmediate = false
                    userPickedStartTime = true
                    syncTimeButtons()
                },
                init.hour,
                init.minute,
                DateFormat.is24HourFormat(ctx),
            ).show()
        }

        btnEndTime.setOnClickListener {
            TimePickerDialog(
                ctx,
                { _, h, m ->
                    endTime = LocalTime.of(h, m)
                    userPickedEndTime = true
                    syncTimeButtons()
                },
                endTime.hour,
                endTime.minute,
                DateFormat.is24HourFormat(ctx),
            ).show()
        }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(titleRes)
            .setView(view)
            .setPositiveButton(R.string.btn_continue) { _, _ ->
                val sel = cal.selection
                val s = sel.start ?: return@setPositiveButton
                val e = sel.end ?: return@setPositiveButton
                if (withTime) {
                    val startAt = if (startImmediate && !s.isAfter(today)) {
                        0L
                    } else {
                        LocalDateTime.of(s, startTime).atZone(zone).toInstant().toEpochMilli()
                    }
                    val until = LocalDateTime.of(e, endTime).atZone(zone).toInstant().toEpochMilli()
                    onDateTimePicked?.invoke(startAt, until)
                } else {
                    onDatePicked?.invoke(s, e)
                }
            }
            .setNegativeButton(R.string.btn_cancel, null)
            .create()

        dialog.setOnShowListener {
            positiveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            syncMonthHeader()
            syncSummary()
        }
        syncMonthHeader()
        syncSummary()
        dialog.show()
    }
}
