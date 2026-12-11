package com.saworks.pblock.ui

import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.saworks.pblock.R
import com.saworks.pblock.Workers
import com.saworks.pblock.core.BadgeRules
import com.saworks.pblock.data.BadgeEngine
import com.saworks.pblock.data.BadgeStore
import com.saworks.pblock.data.Protections
import com.saworks.pblock.databinding.ActivityBadgesBinding
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * All earned badges, grouped by category and year, plus the next goal per category. Open without the PIN: badges are
 * encouragement, not settings. Data stays on this device.
 */
class BadgesActivity : AppCompatActivity() {
    private lateinit var b: ActivityBadgesBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        b = ActivityBadgesBinding.inflate(layoutInflater)
        setContentView(b.root)
        ViewCompat.setOnApplyWindowInsetsListener(b.root) { v, insets ->
            val s = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(s.left, s.top, s.right, s.bottom)
            insets
        }
        b.toolbar.setNavigationOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        render()
        Workers.run("badges.eval", this) {
            if (BadgeEngine.evaluate(applicationContext, force = true).isNotEmpty()) runOnUiThread { if (!isFinishing) render() }
        }
    }

    private fun render() {
        val child = Protections.childLock(this)
        val list = b.list
        while (list.childCount > 1) list.removeViewAt(1) // keep the intro
        val earned = BadgeStore.earned(this)
        val infos = earned.keys.mapNotNull { BadgeUi.info(this, it) }.filter { BadgeUi.visible(it.category, child) }
        BadgeStore.markSeen(this, infos.map { it.id })
        val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(resources.configuration.locales[0])
        if (infos.isEmpty()) list.addView(text(getString(R.string.badges_none), R.color.pb_muted, 15f))

        for (cat in BadgeUi.CATEGORIES.filter { BadgeUi.visible(it, child) }) {
            val inCat = infos.filter { it.category == cat }
            list.addView(header(BadgeUi.categoryTitle(this, cat, child)))
            if (inCat.isEmpty()) list.addView(text(getString(R.string.badges_cat_empty), R.color.pb_muted, 14f))
            val byYear = inCat.groupBy { it.year }.toSortedMap(compareByDescending { it ?: Int.MAX_VALUE })
            for ((year, items) in byYear) {
                if (year != null) list.addView(text(year.toString(), R.color.pb_muted, 13f, bold = true))
                for (i in items.sortedBy { order(it.id) }) {
                    val at = earned[i.id]?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(fmt) }
                    list.addView(text("${i.emoji}  ${i.name}", R.color.pb_text, 16f, bold = true, top = 6))
                    list.addView(text(i.desc + (at?.let { "\n" + getString(R.string.badge_earned_on, it) } ?: ""), R.color.pb_muted, 13f))
                }
            }
            nextGoal(cat)?.let { list.addView(text(getString(R.string.badges_next_fmt, it), R.color.pb_muted, 13f, top = 6)) }
        }
    }

    /** Next badge of a category that has a simple counter (supervision days, breathing sessions). */
    private fun nextGoal(cat: String): String? = when (cat) {
        BadgeRules.CAT_SUP -> BadgeRules.nextSupervisionGoal(BadgeEngine.supervisionDays(this))
            ?.let { BadgeUi.info(this, BadgeRules.supId(it)) }?.let { "${it.emoji} ${it.name} – ${it.desc}" }
        BadgeRules.CAT_HM -> BadgeRules.nextHardMomentGoal(BadgeStore.hmCompleted(this))
            ?.let { BadgeUi.info(this, BadgeRules.hmId(it)) }?.let { "${it.emoji} ${it.name} – ${it.desc}" }
        else -> null
    }

    private fun order(id: String): Int {
        val t = BadgeRules.parse(id)?.tier ?: return 99
        return listOf("done", "w1", "w2", "w3", "full", "m1", "m3").indexOf(t).takeIf { it >= 0 } ?: (t.toIntOrNull() ?: 99)
    }

    private fun header(s: String) = TextView(this).apply {
        text = s
        setTextColor(ContextCompat.getColor(context, R.color.pb_text))
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(16), 0, dp(4))
    }

    private fun text(s: String, color: Int, size: Float, bold: Boolean = false, top: Int = 0) = TextView(this).apply {
        text = s
        setTextColor(ContextCompat.getColor(context, color))
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(top), 0, 0)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
