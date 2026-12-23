package com.saworks.pblock.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.saworks.pblock.R
import com.saworks.pblock.core.CalendarLogic
import com.saworks.pblock.core.DateRangeSelection
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.min

/**
 * Custom booking-style month calendar view (XML Views, dark/light theme aware):
 * - Solid circular start & end caps, continuous tinted pill band for days in between.
 * - Subtle ring on today, dimmed non-clickable past / out-of-bounds days.
 * - Two-tap range selection delegated to [DateRangeSelection].
 */
class RangeCalendarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var today: LocalDate = LocalDate.now()
        set(value) { field = value; invalidate() }

    var minDate: LocalDate = LocalDate.now()
        set(value) { field = value; invalidate() }

    var maxDate: LocalDate = LocalDate.now().plusYears(2)
        set(value) { field = value; invalidate() }

    var maxSpanDays: Int = 365
        set(value) { field = value; invalidate() }

    var displayedMonth: YearMonth = YearMonth.now()
        set(value) { field = value; invalidate() }

    var selection: DateRangeSelection = DateRangeSelection()
        set(value) { field = value; invalidate() }

    var onSelectionChanged: ((DateRangeSelection) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val headerHeightPx = 28f * density
    private val rowHeightPx = 42f * density
    private val todayStrokePx = 1.5f * density

    private val colorPrimary = ContextCompat.getColor(context, R.color.pb_primary)
    private val colorOnPrimary = ContextCompat.getColor(context, R.color.pb_on_primary)
    private val colorBand = ContextCompat.getColor(context, R.color.pb_primary_container)
    private val colorOnBand = ContextCompat.getColor(context, R.color.pb_on_primary_container)
    private val colorText = ContextCompat.getColor(context, R.color.pb_text)
    private val colorMuted = ContextCompat.getColor(context, R.color.pb_muted)

    private val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = colorPrimary
    }
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = colorBand
    }
    private val todayRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = todayStrokePx
        color = colorPrimary
    }
    private val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11.5f * scaledDensity
        color = colorMuted
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 14f * scaledDensity
    }
    private val dayBoldTypeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private val dayNormalTypeface = Typeface.DEFAULT

    private val bandPath = Path()
    private val bandRect = RectF()
    private val weekdayLabels: List<String> = DayOfWeek.entries.map {
        it.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault()).take(3)
    }

    private var downDay: LocalDate? = null

    fun canGoPrev(): Boolean = displayedMonth.isAfter(YearMonth.from(minDate))
    fun canGoNext(): Boolean = displayedMonth.isBefore(YearMonth.from(maxDate))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val desiredH = (headerHeightPx + 6 * rowHeightPx + paddingTop + paddingBottom).toInt()
        setMeasuredDimension(w, resolveSize(desiredH, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val contentW = (width - paddingLeft - paddingRight).toFloat()
        if (contentW <= 0f) return
        val colW = contentW / 7f

        // 1. Weekday header row (Monday-first)
        val hFm = headerPaint.fontMetrics
        val headerY = paddingTop + headerHeightPx / 2f - (hFm.ascent + hFm.descent) / 2f
        for (col in 0..6) {
            val cx = paddingLeft + col * colW + colW / 2f
            canvas.drawText(weekdayLabels[col], cx, headerY, headerPaint)
        }

        // 2. Day cells
        val blanks = CalendarLogic.leadingBlanks(displayedMonth)
        val daysInMonth = displayedMonth.lengthOfMonth()
        val capRadius = min(colW, rowHeightPx) * 0.42f
        val dFm = dayPaint.fontMetrics
        val hasMultiDay = selection.isComplete && selection.start != selection.end

        for (d in 1..daysInMonth) {
            val slot = blanks + (d - 1)
            val row = slot / 7
            val col = slot % 7
            val cellLeft = paddingLeft + col * colW
            val cellRight = cellLeft + colW
            val cellTop = paddingTop + headerHeightPx + row * rowHeightPx
            val cx = cellLeft + colW / 2f
            val cy = cellTop + rowHeightPx / 2f

            val date = displayedMonth.atDay(d)
            val selectable = selection.isSelectable(date, minDate, maxDate, maxSpanDays)
            val isStart = date == selection.start
            val isEnd = date == selection.end
            val isBetween = selection.isBetween(date)
            val isToday = date == today

            // Continuous tinted band
            if (hasMultiDay) {
                val bandTop = cy - capRadius
                val bandBottom = cy + capRadius
                when {
                    isStart && col < 6 -> {
                        canvas.drawRect(cx, bandTop, cellRight, bandBottom, bandPaint)
                    }
                    isEnd && col > 0 -> {
                        canvas.drawRect(cellLeft, bandTop, cx, bandBottom, bandPaint)
                    }
                    isBetween -> {
                        val roundLeft = col == 0
                        val roundRight = col == 6
                        if (roundLeft || roundRight) {
                            val rL = if (roundLeft) capRadius else 0f
                            val rR = if (roundRight) capRadius else 0f
                            bandPath.reset()
                            bandRect.set(cellLeft, bandTop, cellRight, bandBottom)
                            bandPath.addRoundRect(
                                bandRect,
                                floatArrayOf(rL, rL, rR, rR, rR, rR, rL, rL),
                                Path.Direction.CW,
                            )
                            canvas.drawPath(bandPath, bandPaint)
                        } else {
                            canvas.drawRect(cellLeft, bandTop, cellRight, bandBottom, bandPaint)
                        }
                    }
                }
            }

            // Solid cap on start / end
            if (isStart || isEnd) {
                canvas.drawCircle(cx, cy, capRadius, capPaint)
            } else if (isToday) {
                canvas.drawCircle(cx, cy, capRadius - todayStrokePx / 2f, todayRingPaint)
            }

            // Day number
            dayPaint.typeface = if (isStart || isEnd || isToday || isBetween) dayBoldTypeface else dayNormalTypeface
            when {
                isStart || isEnd -> {
                    dayPaint.color = colorOnPrimary
                    dayPaint.alpha = 255
                }
                !selectable -> {
                    dayPaint.color = colorMuted
                    dayPaint.alpha = 90
                }
                isBetween -> {
                    dayPaint.color = colorOnBand
                    dayPaint.alpha = 255
                }
                isToday -> {
                    dayPaint.color = colorPrimary
                    dayPaint.alpha = 255
                }
                else -> {
                    dayPaint.color = colorText
                    dayPaint.alpha = 255
                }
            }
            val textY = cy - (dFm.ascent + dFm.descent) / 2f
            canvas.drawText(d.toString(), cx, textY, dayPaint)
        }
    }

    private fun hitDay(x: Float, y: Float): LocalDate? {
        val contentW = (width - paddingLeft - paddingRight).toFloat()
        if (contentW <= 0f) return null
        val relX = x - paddingLeft
        val relY = y - paddingTop - headerHeightPx
        if (relX < 0f || relX >= contentW || relY < 0f) return null
        val col = (relX / (contentW / 7f)).toInt().coerceIn(0, 6)
        val row = (relY / rowHeightPx).toInt()
        if (row !in 0..5) return null
        val blanks = CalendarLogic.leadingBlanks(displayedMonth)
        val day = row * 7 + col - blanks + 1
        if (day < 1 || day > displayedMonth.lengthOfMonth()) return null
        return displayedMonth.atDay(day)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downDay = hitDay(event.x, event.y)
                return downDay != null
            }
            MotionEvent.ACTION_UP -> {
                val upDay = hitDay(event.x, event.y)
                val target = downDay
                downDay = null
                if (target != null && target == upDay) {
                    val next = selection.tap(target, minDate, maxDate, maxSpanDays)
                    if (next != selection) {
                        selection = next
                        onSelectionChanged?.invoke(next)
                    }
                    performClick()
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                downDay = null
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
