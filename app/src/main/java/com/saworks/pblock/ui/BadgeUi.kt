package com.saworks.pblock.ui

import android.app.Activity
import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.saworks.pblock.R
import com.saworks.pblock.core.BadgeRules
import com.saworks.pblock.data.BadgeStore

/** Names, descriptions and grouping of the badges in the UI language. */
object BadgeUi {
    data class Info(val id: String, val category: String, val year: Int?, val emoji: String, val name: String, val desc: String)

    /** Categories in display order. */
    val CATEGORIES = listOf(BadgeRules.CAT_NNN, BadgeRules.CAT_CUSTOM, BadgeRules.CAT_SUP, BadgeRules.CAT_HM)

    /** In the child-lock view only the supervision and Relaxation badges are shown (the others are kept, not deleted). */
    fun visible(category: String, childLock: Boolean): Boolean =
        !childLock || category == BadgeRules.CAT_SUP || category == BadgeRules.CAT_HM

    fun categoryTitle(ctx: Context, category: String, childLock: Boolean): String = ctx.getString(
        when (category) {
            BadgeRules.CAT_NNN -> R.string.badges_cat_nnn
            BadgeRules.CAT_CUSTOM -> R.string.badges_cat_custom
            BadgeRules.CAT_SUP -> R.string.badges_cat_sup
            else -> if (childLock) R.string.badges_cat_relax else R.string.badges_cat_hm
        }
    )

    fun info(ctx: Context, id: String): Info? {
        val p = BadgeRules.parse(id) ?: return null
        val r = ctx.resources
        return when (p.category) {
            BadgeRules.CAT_NNN -> {
                val (emoji, name) = when (p.tier) {
                    "w1" -> "🥉" to R.string.badge_nnn_w1
                    "w2" -> "🥈" to R.string.badge_nnn_w2
                    "w3" -> "🥇" to R.string.badge_nnn_w3
                    "full" -> "💎" to R.string.badge_nnn_full
                    else -> return null
                }
                val week = BadgeRules.NNN_TIERS.indexOf(p.tier) + 1
                val desc = if (p.tier == "full") ctx.getString(R.string.badge_desc_nnn_full) else ctx.getString(R.string.badge_desc_nnn_week, week)
                Info(id, p.category, p.year, emoji, ctx.getString(name), desc)
            }
            BadgeRules.CAT_CUSTOM -> {
                val days = BadgeRules.CUSTOM_LENGTH_TIERS[p.tier]
                val (emoji, name) = when (p.tier) {
                    "done" -> "🤝" to R.string.badge_custom_done
                    "w1" -> "📅" to R.string.badge_custom_w1
                    "w2" -> "🎯" to R.string.badge_custom_w2
                    "m1" -> "🏅" to R.string.badge_custom_m1
                    "m3" -> "🏆" to R.string.badge_custom_m3
                    else -> return null
                }
                val desc = if (days == null) ctx.getString(R.string.badge_desc_custom_done) else r.getQuantityString(R.plurals.badge_desc_custom_len, days, days)
                Info(id, p.category, p.year, emoji, ctx.getString(name), desc)
            }
            BadgeRules.CAT_SUP -> {
                val days = p.tier.toIntOrNull() ?: return null
                val (emoji, name) = when (days) {
                    3 -> "🌱" to R.string.badge_sup_3
                    7 -> "🛡" to R.string.badge_sup_7
                    14 -> "🏰" to R.string.badge_sup_14
                    30 -> "👑" to R.string.badge_sup_30
                    else -> return null
                }
                Info(id, p.category, null, emoji, ctx.getString(name), r.getQuantityString(R.plurals.badge_desc_sup, days, days))
            }
            else -> {
                val n = p.tier.toIntOrNull() ?: return null
                val (emoji, name) = when (n) {
                    1 -> "🌬" to R.string.badge_hm_1
                    5 -> "🌿" to R.string.badge_hm_5
                    10 -> "🎵" to R.string.badge_hm_10
                    25 -> "🧘" to R.string.badge_hm_25
                    else -> return null
                }
                Info(id, p.category, null, emoji, ctx.getString(name), r.getQuantityString(R.plurals.badge_desc_hm, n, n))
            }
        }
    }

    fun line(i: Info): String = "${i.emoji} ${i.name}" + (i.year?.let { " ($it)" } ?: "") + " – ${i.desc}"

    /** One-time congratulation for badges not shown yet (only those visible in the current view are marked seen). */
    fun congratulateIfNew(a: Activity, childLock: Boolean) {
        val fresh = BadgeStore.unseen(a).mapNotNull { info(a, it) }.filter { visible(it.category, childLock) }
        if (fresh.isEmpty()) return
        BadgeStore.markSeen(a, fresh.map { it.id })
        MaterialAlertDialogBuilder(a)
            .setTitle(a.resources.getQuantityString(R.plurals.badges_new_title, fresh.size, fresh.size))
            .setMessage(fresh.joinToString("\n\n") { line(it) } + "\n\n" + a.getString(R.string.badges_new_footer))
            .setPositiveButton(R.string.btn_ok, null)
            .setNeutralButton(R.string.btn_badges) { _, _ -> a.startActivity(android.content.Intent(a, BadgesActivity::class.java)) }
            .show()
    }
}
