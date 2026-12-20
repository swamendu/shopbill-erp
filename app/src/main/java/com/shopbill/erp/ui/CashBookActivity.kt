package com.shopbill.erp.ui

import android.os.Bundle
import android.widget.LinearLayout
import com.shopbill.erp.util.Money
import java.util.Calendar

/**
 * P1S22: the cash book — what the drawer actually did, with a running balance.
 *
 * A shopkeeper can answer the two questions a cash book exists for without arithmetic:
 * what should be in the drawer, and where the last few rupees went. The opening balance
 * carries everything before the period, so a book opened mid-month still starts right.
 */
class CashBookActivity : BaseActivity() {

    private var from: Long = 0
    private var to: Long = 0
    private var label = "Today"
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setToday()
        screen("Cash book", back = true) { root ->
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

        val rows = try { db.cashBook(from, to) } catch (e: Exception) { emptyList<Array<String>>() }
        val closing = rows.lastOrNull()?.get(5) ?: "0.00"
        val head = Ui.card(this)
        head.addView(Ui.tv(this, "In the drawer at the end of this period", 12f, Ui.MUTED))
        head.addView(Ui.tv(this, "\u20B9" + closing, 24f, Ui.INK, true))
        box.addView(head)
        box.addView(Ui.gap(this, 12f))

        val card = Ui.card(this)
        for (r in rows) {
            val line = Ui.row(this)
            val isBalance = r[2].startsWith("Opening") || r[2].startsWith("Closing")
            line.addView(Ui.tv(this, if (isBalance) r[2] else r[1] + "  " + r[2], 11f, if (isBalance) Ui.INK else Ui.MUTED),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f))
            val movement = if (r[3].isNotBlank()) "+" + r[3] else if (r[4].isNotBlank()) "\u2212" + r[4] else ""
            line.addView(Ui.tv(this, movement, 11f, if (r[3].isNotBlank()) Ui.BRAND else Ui.INK),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f))
            line.addView(Ui.tv(this, r[5], 11f, Ui.INK, true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            card.addView(line)
        }
        box.addView(card)
        box.addView(Ui.gap(this, 12f))
        val note = Ui.card(this)
        note.addView(Ui.tv(this, "Cash only: this is the drawer, not UPI or card. A day close trues this balance up to what was counted, and the difference shows here as cash over or short.", 11f, Ui.MUTED))
        box.addView(note)
    }
}
