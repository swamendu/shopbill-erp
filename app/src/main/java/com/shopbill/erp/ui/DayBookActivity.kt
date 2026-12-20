package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * P1S22: the day book — every entry the shop posted, day by day, in one list.
 *
 * This is the screen an accountant reads first. Each line is one side of an entry, with
 * the bill or purchase it came from, and the period totals are shown at the top so the
 * two sides can be compared without scrolling to the bottom of a page.
 */
class DayBookActivity : BaseActivity() {

    private var from: Long = 0
    private var to: Long = 0
    private var label = "Today"
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setToday()
        screen("Day book", back = true) { root ->
            val row = Ui.row(this)
            for ((name, action) in listOf<Pair<String, () -> Unit>>(
                "Today" to { setToday() },
                "7 days" to { setDays(7) },
                "30 days" to { setDays(30) }
            )) {
                val b = Ui.btn(this, name, false)
                b.setOnClickListener { action(); render() }
                row.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(Ui.gap(this, 0f).also { it.layoutParams = LinearLayout.LayoutParams(dp(6f), 1) })
            }
            root.addView(row)
            root.addView(Ui.gap(this, 10f))
            box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            root.addView(box)
            render()
        }
    }

    override fun onResume() { super.onResume(); if (this::box.isInitialized) render() }

    private fun setToday() {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        from = c.timeInMillis; to = System.currentTimeMillis(); label = "Today"
    }

    private fun setDays(d: Int) {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -(d - 1))
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        from = c.timeInMillis; to = System.currentTimeMillis(); label = "Last $d days"
    }

    private fun render() {
        box.removeAllViews()
        box.addView(Ui.tv(this, label, 13f, Ui.MUTED))
        box.addView(Ui.gap(this, 8f))

        val t = try { db.ledgerRangeTotals(from, to) } catch (e: Exception) { arrayOf(0L, 0L) }
        val head = Ui.card(this)
        head.addView(Ui.kv(this, "Debits", "\u20B9" + Money.fmt(t[0])))
        head.addView(Ui.kv(this, "Credits", "\u20B9" + Money.fmt(t[1])))
        if (t[0] == t[1]) head.addView(Ui.tv(this, "Balanced for this period.", 12f, Ui.BRAND, true))
        else head.addView(Ui.tv(this, "Out by \u20B9" + Money.fmt(Math.abs(t[0] - t[1])) +
            " \u2014 do not file from this book until that is understood.", 12f, Ui.DANGER, true))
        box.addView(head)
        box.addView(Ui.gap(this, 12f))

        val rows = try { db.ledgerRange(from, to) } catch (e: Exception) { emptyList<Array<String>>() }
        if (rows.isEmpty()) {
            val empty = Ui.card(this)
            empty.addView(Ui.tv(this, "Nothing posted in this period. Bill something, or record a purchase, and it appears here.", 12f, Ui.MUTED))
            box.addView(empty)
            return
        }

        if (rows.size >= 2000) {
            val cap = Ui.card(this)
            cap.addView(Ui.tv(this, "Showing the first 2,000 entries of this period. Narrow the period, or export the ledger for your CA, to see the whole book.", 11f, Ui.DANGER))
            box.addView(cap)
            box.addView(Ui.gap(this, 10f))
        }

        // grouped by day, because that is how a day book is read and how a close is argued
        var lastDay = ""
        var card = Ui.card(this)
        for (r in rows) {
            if (r[0] != lastDay) {
                if (lastDay.isNotBlank()) {
                    box.addView(card)
                    box.addView(Ui.gap(this, 10f))
                    card = Ui.card(this)
                }
                lastDay = r[0]
                val pretty = try {
                    SimpleDateFormat("EEE, dd MMM yyyy", Locale.US)
                        .format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(r[0])!!)
                } catch (e: Exception) { r[0] }
                card.addView(Ui.tv(this, pretty, 13f, Ui.INK, true))
            }
            val line = Ui.row(this)
            line.addView(Ui.tv(this, r[1] + "  " + r[2], 11f, Ui.INK),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f))
            line.addView(Ui.tv(this, if (r[3].isNotBlank() && r[3] != "0.00") "Dr " + r[3] else "Cr " + r[4], 11f, Ui.MUTED),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(line)
            if (r[5].isNotBlank()) card.addView(Ui.tv(this, r[5], 10f, Ui.MUTED))
        }
        box.addView(card)
        box.addView(Ui.gap(this, 12f))
        val note = Ui.card(this)
        note.addView(Ui.tv(this, "Every line is one side of an entry. A bill shows as cash or credit coming in, and sales and GST going out; the two sides of a day always add to the same figure.", 11f, Ui.MUTED))
        box.addView(note)
    }
}
